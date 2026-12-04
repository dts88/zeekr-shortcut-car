/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.service;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import androidx.core.content.ContextCompat;
import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.MainActivity;
import com.kooo.evcam.R;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.button.ButtonAction;
import com.kooo.evcam.button.ButtonActions;

public class RecordingFloatingService extends Service {
    private static final String TAG = "RecordingFloatingService";
    private static final int NOTIFICATION_ID = 1002;

    public static final String ACTION_SHOW = "com.kooo.evcam.action.SHOW_RECORDING_FLOATING";
    public static final String ACTION_HIDE = "com.kooo.evcam.action.HIDE_RECORDING_FLOATING";

    public static final String ACTION_UPDATE_STYLE = "com.kooo.evcam.action.UPDATE_FLOATING_STYLE";
    public static final String ACTION_RESET_POSITION = "com.kooo.evcam.action.RESET_FLOATING_POSITION";

    private final com.kooo.evcam.camera.CameraKeeper.Listener keeperListener =
            new com.kooo.evcam.camera.CameraKeeper.Listener() {
                @Override
                public void onRecordingStarted() {
                }

                @Override
                public void onRecordingViewChanged() {
                    if (com.kooo.evcam.camera.CameraKeeper.get(RecordingFloatingService.this).view() != renderedView) {
                        renderRecordingState();
                    }
                }

                @Override
                public void onRecordingStopped(com.kooo.evcam.camera.ChannelRules.RecordStop reason, long lastedMs,
                                               boolean willResume) {
                }

                @Override
                public void onRecordingRefused(String reason) {
                }
            };

    private com.kooo.evcam.camera.CameraKeeper.View renderedView;

    private static final long LONG_PRESS_MS = 600;

    private final IBinder binder = new Binder();
    private Handler mainHandler;
    private AppConfig appConfig;
    private WindowManager windowManager;

    private boolean longPressFired = false;
    private boolean slidWhileLocked = false;
    private final Runnable longPressRunnable = () -> {
        longPressFired = true;
        perform(ButtonAction.forFloating(appConfig.getFloatingLongPressAction()));
    };

    private FrameLayout floatingContainer;
    private RecordingButtonView recordingButton;
    private TextView timeTextView;
    private com.kooo.evcam.speedlimit.LimitDisplay speedLimits;
    private ClusterLimitBadge clusterBadge;

    private WindowManager.LayoutParams layoutParams;
    private int screenWidth;
    private int screenHeight;

    private int initialX, initialY;
    private float initialTouchX, initialTouchY;
    private boolean isDragging = false;
    private static final int CLICK_THRESHOLD = 10;

    private boolean isServiceBound = false;

    private boolean isRecording = false;
    private boolean waitingForCameras = false;
    private long recordingStartTime = 0;
    private Runnable timeUpdateRunnable;


    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            isServiceBound = true;

            renderRecordingState();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            isServiceBound = false;
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        com.kooo.evcam.blackbox.BlackBox.attach(this, "Service:RecordingFloatingService");
        com.kooo.evcam.blackbox.BlackBox.noteImportant("后台服务 RecordingFloatingService onCreate");
        running = true;
        AppLog.d(TAG, "录制悬浮服务创建");

        mainHandler = new Handler(Looper.getMainLooper());
        appConfig = new AppConfig(this);
        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        DisplayMetrics metrics = new DisplayMetrics();
        windowManager.getDefaultDisplay().getMetrics(metrics);
        screenWidth = metrics.widthPixels;
        screenHeight = metrics.heightPixels;

        new Thread(() -> bindRecordingService()).start();

        com.kooo.evcam.camera.CameraKeeper.get(this).addListener(keeperListener);
    }

    private void updateFloatingSize(int buttonSizeDp, int textSizeSp) {
        if (floatingContainer == null || recordingButton == null || timeTextView == null) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;

        if (buttonSizeDp > 0) {
            int buttonSize = (int) (buttonSizeDp * density);
            recordingButton.getLayoutParams().width = buttonSize;
            recordingButton.getLayoutParams().height = buttonSize;
            recordingButton.setButtonSize(buttonSize);
            recordingButton.requestLayout();
        }

        if (textSizeSp > 0) {
            timeTextView.setTextSize(textSizeSp);
            int buttonSize = recordingButton.getLayoutParams().width;
            int padding = Math.max(8, buttonSize / 8);
            timeTextView.setPadding(padding, padding / 2, padding, padding / 2);
            timeTextView.requestLayout();
        }

        windowManager.updateViewLayout(floatingContainer, layoutParams);
        AppLog.d(TAG, "悬浮按钮大小已更新");
    }

    private void applyStyle() {
        if (floatingContainer == null || recordingButton == null || timeTextView == null) {
            return;
        }
        updateFloatingSize(appConfig.getRecordingFloatingButtonSizeDp(),
                appConfig.getRecordingFloatingTimeTextSizeSp());
        floatingContainer.setAlpha(appConfig.getFloatingWindowAlpha() / 100f);
        timeTextView.setVisibility(isRecording && !waitingForCameras && appConfig.isFloatingDurationVisible()
                ? View.VISIBLE : View.GONE);
        syncSpeedLimit();
        AppLog.d(TAG, "悬浮按钮外观已更新: 大小 "
                + appConfig.getRecordingFloatingButtonSizeDp() + "dp, 透明度 "
                + appConfig.getFloatingWindowAlpha() + "%, 时长 "
                + (appConfig.isFloatingDurationVisible() ? "显示" : "隐藏"));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (com.kooo.evcam.UserExit.blocks(this, "RecordingFloatingService")) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (flags != 0 || intent == null) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("RecordingFloatingService onStartCommand flags=" + flags
                    + (intent == null ? " intent=null(sticky重启)" : "")
                    + " startId=" + startId);
        }
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_HIDE.equals(action)) {
                hideFloatingWindow();
            } else if (ACTION_UPDATE_STYLE.equals(action)) {
                if (floatingContainer != null) {
                    mainHandler.post(this::applyStyle);
                }
            } else if (ACTION_RESET_POSITION.equals(action)) {
                if (floatingContainer != null) {
                    mainHandler.post(this::resetPosition);
                }
            } else {
                placeFloatingWindow();
            }
        }
        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onConfigurationChanged(@androidx.annotation.NonNull android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (recordingButton != null) {
            recordingButton.invalidate();
        }
        if (timeTextView != null) {
            paintTimeText(timeTextView);
        }
    }

    static void paintTimeText(TextView view) {
        Context context = view.getContext();
        view.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        view.setBackgroundColor(ContextCompat.getColor(context, R.color.surface));
    }

    @Override
    public void onDestroy() {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("RecordingFloatingService onDestroy");
        running = false;
        super.onDestroy();
        hideFloatingWindow();

        if (isServiceBound) {
            unbindService(serviceConnection);
        }

        com.kooo.evcam.camera.CameraKeeper.get(this).removeListener(keeperListener);

        stopTimeUpdate();
    }

    private void bindRecordingService() {
        Intent intent = new Intent(this, CameraRecordingService.class);
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private static volatile boolean mainScreenInFront;
    private static volatile boolean running;

    public static boolean isRunning() {
        return running;
    }

    public static boolean setMainScreenInFront(boolean inFront) {
        if (mainScreenInFront == inFront) {
            return false;
        }
        mainScreenInFront = inFront;
        return true;
    }

    private void placeFloatingWindow() {
        if (mainScreenInFront) {
            hideFloatingWindow();
        } else {
            showFloatingWindow();
        }
    }

    private void showFloatingWindow() {
        if (floatingContainer != null) {
            return;
        }

        if (!WakeUpHelper.hasOverlayPermission(this)) {
            AppLog.e(TAG, "没有悬浮窗权限");
            stopSelf();
            return;
        }

        createFloatingWindow();
    }

    private void hideFloatingWindow() {
        stopSpeedLimit();
        if (floatingContainer != null && windowManager != null) {
            windowManager.removeView(floatingContainer);
            floatingContainer = null;
            recordingButton = null;
            timeTextView = null;
        }
        stopTimeUpdate();
    }

    private void placeAtSavedOrDefault(int buttonSizePx) {
        int x = appConfig.getRecordingFloatingX();
        int y = appConfig.getRecordingFloatingY();
        if (x < 0 || y < 0) {
            float density = getResources().getDisplayMetrics().density;
            x = AppConfig.defaultFloatingX(screenWidth, buttonSizePx, density);
            y = AppConfig.defaultFloatingY(density);
        }
        layoutParams.x = Math.min(x, Math.max(0, screenWidth - buttonSizePx));
        layoutParams.y = Math.min(y, Math.max(0, screenHeight - buttonSizePx));
    }

    private void resetPosition() {
        if (floatingContainer == null || recordingButton == null) {
            return;
        }
        applyStyle();
        placeAtSavedOrDefault(recordingButton.getLayoutParams().width);
        windowManager.updateViewLayout(floatingContainer, layoutParams);
        AppLog.i(TAG, "悬浮按钮已回到默认位置: " + layoutParams.x + "," + layoutParams.y);
    }

    private void createFloatingWindow() {
        int buttonSizeDp = appConfig.getRecordingFloatingButtonSizeDp();
        int timeTextSizeSp = appConfig.getRecordingFloatingTimeTextSizeSp();
        float density = getResources().getDisplayMetrics().density;
        int buttonSize = (int) (buttonSizeDp * density);

        floatingContainer = new FrameLayout(this);
        floatingContainer.setAlpha(appConfig.getFloatingWindowAlpha() / 100f);

        LinearLayout horizontalContainer = new LinearLayout(this);
        horizontalContainer.setOrientation(LinearLayout.HORIZONTAL);
        horizontalContainer.setGravity(Gravity.CENTER_VERTICAL);

        recordingButton = new RecordingButtonView(this, buttonSize);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(buttonSize, buttonSize);
        horizontalContainer.addView(recordingButton, buttonParams);

        timeTextView = new TextView(this);
        paintTimeText(timeTextView);
        timeTextView.setTextSize(timeTextSizeSp);
        int padding = Math.max(8, buttonSize / 8);
        timeTextView.setPadding(padding, padding / 2, padding, padding / 2);
        timeTextView.setVisibility(View.GONE);
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        timeParams.leftMargin = Math.max(4, buttonSize / 16);
        horizontalContainer.addView(timeTextView, timeParams);

        floatingContainer.addView(horizontalContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));

        int windowType;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            windowType = WindowManager.LayoutParams.TYPE_PHONE;
        }

        layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);

        layoutParams.gravity = Gravity.TOP | Gravity.LEFT;
        layoutParams.windowAnimations = com.kooo.evcam.ui.MotionPolicy.overlayWindowAnimations(this);

        placeAtSavedOrDefault(buttonSize);

        floatingContainer.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = layoutParams.x;
                        initialY = layoutParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        isDragging = false;
                        longPressFired = false;
                        mainHandler.postDelayed(longPressRunnable, LONG_PRESS_MS);
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int deltaX = (int) (event.getRawX() - initialTouchX);
                        int deltaY = (int) (event.getRawY() - initialTouchY);

                        if (Math.abs(deltaX) > CLICK_THRESHOLD || Math.abs(deltaY) > CLICK_THRESHOLD) {
                            isDragging = !appConfig.isFloatingPositionLocked();
                            mainHandler.removeCallbacks(longPressRunnable);
                            if (!isDragging) {
                                slidWhileLocked = true;
                            }
                        }

                        if (isDragging) {
                            int newX = initialX + deltaX;
                            int newY = initialY + deltaY;

                            newX = Math.max(0, Math.min(newX, screenWidth - buttonSize));
                            newY = Math.max(0, Math.min(newY, screenHeight - buttonSize));

                            layoutParams.x = newX;
                            layoutParams.y = newY;
                            windowManager.updateViewLayout(floatingContainer, layoutParams);
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                        mainHandler.removeCallbacks(longPressRunnable);
                        if (slidWhileLocked) {
                            slidWhileLocked = false;
                            return true;
                        }
                        if (!isDragging && !longPressFired) {
                            perform(ButtonAction.forFloating(appConfig.getFloatingTapAction()));
                        } else if (!isDragging) {
                            AppLog.d(TAG, "长按已处理，忽略这次抬手");
                        } else {
                            appConfig.setRecordingFloatingPosition(layoutParams.x, layoutParams.y);
                        }
                        return true;
                }
                return false;
            }
        });

        try {
            floatingContainer.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
            windowManager.addView(floatingContainer, layoutParams);
            renderRecordingState();
            applyStyle();
            AppLog.d(TAG, "录制悬浮窗创建成功");
        } catch (Exception e) {
            AppLog.e(TAG, "添加悬浮窗失败", e);
            stopSelf();
        }
    }

    private void syncSpeedLimit() {
        boolean on = floatingContainer != null && appConfig.isSpeedLimitOnButton();
        if (on && speedLimits == null) {
            speedLimits = new com.kooo.evcam.speedlimit.LimitDisplay(this, match -> {
                if (recordingButton != null) {
                    recordingButton.setLimit(match != null && match.shown() ? String.valueOf(match.limit) : null);
                }
            });
            speedLimits.start();
        } else if (!on) {
            stopSpeedLimit();
        }
        syncClusterBadge(on);
    }

    private void syncClusterBadge(boolean on) {
        int size = appConfig.getClusterLimitSize();
        if (clusterBadge != null && (!on || clusterBadge.size() != size)) {
            stopClusterBadge();
        }
        if (on && clusterBadge == null) {
            clusterBadge = new ClusterLimitBadge(this, size);
        }
        if (clusterBadge != null && recordingButton != null) {
            recordingButton.setMirror(clusterBadge);
        }
    }

    private void stopClusterBadge() {
        if (recordingButton != null) {
            recordingButton.setMirror(null);
        }
        if (clusterBadge != null) {
            clusterBadge.stop();
            clusterBadge = null;
        }
    }

    private void stopSpeedLimit() {
        if (speedLimits != null) {
            speedLimits.stop();
            speedLimits = null;
        }
        if (recordingButton != null) {
            recordingButton.setLimit(null);
        }
        stopClusterBadge();
    }

    private void perform(ButtonAction action) {
        ButtonActions.perform(getApplicationContext(), action, com.kooo.evcam.camera.CameraKeeper.Why.FLOATING);
    }

    private void renderRecordingState() {
        com.kooo.evcam.camera.CameraKeeper keeper = com.kooo.evcam.camera.CameraKeeper.get(this);
        com.kooo.evcam.camera.CameraKeeper.View view = keeper.view();
        renderedView = view;
        isRecording = view != com.kooo.evcam.camera.CameraKeeper.View.IDLE;
        waitingForCameras = view == com.kooo.evcam.camera.CameraKeeper.View.WAITING;

        if (recordingButton != null) {
            recordingButton.setRecording(isRecording, waitingForCameras);
        }

        if (isRecording && !waitingForCameras) {
            long startedAt = keeper.startedAtElapsedMs();
            recordingStartTime = startedAt > 0 ? startedAt : android.os.SystemClock.elapsedRealtime();
            startTimeUpdate();
            if (timeTextView != null) {
                timeTextView.setVisibility(appConfig.isFloatingDurationVisible()
                        ? View.VISIBLE : View.GONE);
            }
        } else {
            stopTimeUpdate();
            if (recordingButton != null) {
                recordingButton.setProgress(0f);
            }
            if (timeTextView != null) {
                timeTextView.setVisibility(View.GONE);
                timeTextView.setText("00:00");
            }
        }
    }

    private void startTimeUpdate() {
        stopTimeUpdate();

        timeUpdateRunnable = new Runnable() {
            @Override
            public void run() {
                if (isRecording && timeTextView != null) {
                    long now = android.os.SystemClock.elapsedRealtime();
                    long duration = Math.max(0, now - recordingStartTime);
                    String timeStr = formatDuration(duration);
                    timeTextView.setText(timeStr);
                    long liveSince = com.kooo.evcam.camera.CameraKeeper.get(RecordingFloatingService.this)
                            .liveSinceElapsedMs();
                    updateRingProgress(liveSince > 0 ? Math.max(0, now - liveSince) : duration);
                    mainHandler.postDelayed(this, 1000);
                }
            }
        };

        mainHandler.post(timeUpdateRunnable);
    }

    private void stopTimeUpdate() {
        if (timeUpdateRunnable != null) {
            mainHandler.removeCallbacks(timeUpdateRunnable);
            timeUpdateRunnable = null;
        }
    }

    private void updateRingProgress(long elapsedMs) {
        if (recordingButton == null) {
            return;
        }
        long segment = com.kooo.evcam.profile.RecordSpecs.segmentMs(
                com.kooo.evcam.profile.RecordSpecs.forCameraKey(this, com.kooo.evcam.profile.RecordSpecs.shownCameraKey(this)).segmentMinutes);
        if (segment <= 0) {
            return;
        }
        recordingButton.setProgress((elapsedMs % segment) / (float) segment);
    }

    private String formatDuration(long durationMs) {
        long seconds = durationMs / 1000;
        long minutes = seconds / 60;
        long hours = minutes / 60;

        seconds = seconds % 60;
        minutes = minutes % 60;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%02d:%02d", minutes, seconds);
        }
    }

    static class RecordingButtonView extends View {
        private Paint backgroundPaint;
        private Paint iconPaint;
        private Paint shadowPaint;
        private Paint ringPaint;
        private Paint progressPaint;
        private final android.graphics.RectF ringRect = new android.graphics.RectF();
        private boolean isRecording = false;
        private boolean waiting = false;
        private float progress = 0f;
        private String limitText;
        private Paint limitPaint;
        private final android.graphics.Rect limitBounds = new android.graphics.Rect();
        private float centerX, centerY;
        private float radius;
        private int buttonSize;
        private float cornerRadius;
        private final boolean badge;
        private Mirror mirror;

        private static final float RING = 0.72f;
        private static final float STROKE = 0.14f;

        interface Mirror {
            void setLimit(String text);
        }

        RecordingButtonView(Context context, int buttonSize) {
            this(context, buttonSize, false);
        }

        RecordingButtonView(Context context, int buttonSize, boolean badge) {
            super(context);
            this.buttonSize = buttonSize;
            this.badge = badge;
            init();
        }

        void setMirror(Mirror mirror) {
            this.mirror = mirror;
            if (mirror != null) {
                mirror.setLimit(limitText);
            }
        }

        private void init() {
            backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            backgroundPaint.setStyle(Paint.Style.FILL);

            iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            iconPaint.setStyle(Paint.Style.FILL);
            iconPaint.setColor(ContextCompat.getColor(getContext(), R.color.recording));

            shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            shadowPaint.setStyle(Paint.Style.FILL);
            shadowPaint.setColor(Color.parseColor("#20000000"));

            ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeCap(Paint.Cap.ROUND);

            progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            progressPaint.setStyle(Paint.Style.STROKE);
            progressPaint.setStrokeCap(Paint.Cap.ROUND);

            limitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            limitPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            limitPaint.setTextAlign(Paint.Align.CENTER);
        }

        public void setLimit(String text) {
            if (!java.util.Objects.equals(text, limitText)) {
                limitText = text;
                invalidate();
                if (mirror != null) {
                    mirror.setLimit(text);
                }
            }
        }

        public void setProgress(float value) {
            float clamped = value < 0f ? 0f : (value > 1f ? 1f : value);
            if (Math.abs(clamped - progress) > 0.002f) {
                progress = clamped;
                invalidate();
            }
        }

        public void setRecording(boolean recording, boolean waitingForCameras) {
            isRecording = recording;
            waiting = waitingForCameras;
            invalidate();
        }

        public void setButtonSize(int size) {
            this.buttonSize = size;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            centerX = w / 2f;
            centerY = h / 2f;
            radius = badge ? Math.min(w, h) / (2f * (RING + STROKE / 2f)) : Math.min(w, h) / 2f - 6;
            cornerRadius = radius * 0.25f;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            boolean recording = isRecording && !badge;
            boolean live = recording && !waiting;
            backgroundPaint.setColor(ContextCompat.getColor(getContext(),
                    live ? R.color.recording_quiet : R.color.sunken));
            progressPaint.setColor(ContextCompat.getColor(getContext(), R.color.recording));
            limitPaint.setColor(ContextCompat.getColor(getContext(), R.color.text_primary));

            if (badge) {
                canvas.drawCircle(centerX, centerY, radius * RING, backgroundPaint);
            } else {
                float shadowOffset = radius * 0.08f;
                canvas.drawRoundRect(
                        centerX - radius + shadowOffset,
                        centerY - radius + shadowOffset,
                        centerX + radius + shadowOffset,
                        centerY + radius + shadowOffset,
                        cornerRadius,
                        cornerRadius,
                        shadowPaint
                );

                canvas.drawRoundRect(
                        centerX - radius,
                        centerY - radius,
                        centerX + radius,
                        centerY + radius,
                        cornerRadius,
                        cornerRadius,
                        backgroundPaint
                );
            }

            float stroke = radius * STROKE;
            float ringRadius = radius * RING;
            ringPaint.setStrokeWidth(stroke);
            progressPaint.setStrokeWidth(stroke);
            int ring = R.color.text_tertiary;
            if (live) {
                ring = R.color.recording_track;
            } else if (!recording && limitText != null) {
                ring = R.color.recording;
            }
            ringPaint.setColor(ContextCompat.getColor(getContext(), ring));
            canvas.drawCircle(centerX, centerY, ringRadius, ringPaint);

            if (recording) {
                if (live) {
                    ringRect.set(centerX - ringRadius, centerY - ringRadius,
                            centerX + ringRadius, centerY + ringRadius);
                    canvas.drawArc(ringRect, -90f, 360f * progress, false, progressPaint);
                }

                if (limitText != null) {
                    drawLimit(canvas, ringRadius - stroke / 2f);
                    return;
                }
                iconPaint.setColor(ContextCompat.getColor(getContext(),
                        live ? R.color.recording : R.color.text_tertiary));
                float rectSize = radius * 0.42f;
                float iconCornerRadius = rectSize * 0.2f;
                canvas.drawRoundRect(
                        centerX - rectSize / 2,
                        centerY - rectSize / 2,
                        centerX + rectSize / 2,
                        centerY + rectSize / 2,
                        iconCornerRadius,
                        iconCornerRadius,
                        iconPaint
                );
            } else {
                if (limitText != null) {
                    drawLimit(canvas, ringRadius - stroke / 2f);
                    return;
                }
                iconPaint.setColor(ContextCompat.getColor(getContext(), R.color.text_tertiary));
                canvas.drawCircle(centerX, centerY, radius * 0.32f, iconPaint);
                iconPaint.setColor(ContextCompat.getColor(getContext(), R.color.recording));
            }
        }

        private void drawLimit(Canvas canvas, float inner) {
            float size = inner * 1.2f;
            limitPaint.setTextSize(size);
            float width = limitPaint.measureText(limitText);
            float room = inner * 1.6f;
            if (width > room) {
                limitPaint.setTextSize(size * room / width);
            }
            limitPaint.getTextBounds(limitText, 0, limitText.length(), limitBounds);
            canvas.drawText(limitText, centerX, centerY - limitBounds.exactCenterY(), limitPaint);
        }
    }
}
