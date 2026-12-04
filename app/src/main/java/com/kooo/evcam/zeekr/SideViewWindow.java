/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.AutoFitTextureView;
import com.kooo.evcam.R;

public class SideViewWindow extends ViewGroup implements SideViewOutputWindow {

    private static final String TAG = "SideViewWindow";

    private static final long TICK_MS = 250L;
    private static final float CLOSE_SIZE_DP = 48f;
    private static final float CLOSE_MARGIN_DP = 10f;
    private static final float EDGE_DP = 6f;

    private final WindowManager windowManager;
    private final AppConfig appConfig;
    private final AutoFitTextureView textureView;
    private final CloseButton closeButton;
    private final SideViewPicture picture;
    private final SideViewEdge edge = new SideViewEdge();
    private final FisheyeMesh.Painter paintTexture = this::drawTextureOnce;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SideViewFade fadeAway = new SideViewFade(this::setAlpha);

    private WindowManager.LayoutParams params;
    private boolean attached;
    private boolean shown;
    private int lane = LaneCycle.LEFT;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!attached || !shown) {
                return;
            }
            boolean redraw = false;
            if (picture.checkStale(SystemClock.uptimeMillis())) {
                if (picture.isStale()) {
                    AppLog.i(TAG, "盲区画面 " + SideViewPicture.STALE_MS + " ms 没有新帧：盖上");
                }
                redraw = true;
            }
            redraw |= edge.tick(lane == LaneCycle.LEFT, lane == LaneCycle.RIGHT);
            if (redraw) {
                invalidate();
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    interface CloseListener {
        void onClose(int lane);
    }

    public SideViewWindow(Context context, AppConfig appConfig, CloseListener onClose) {
        super(context);
        this.picture = new SideViewPicture(appConfig);
        this.appConfig = appConfig;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        setBackgroundColor(0xFF000000);
        textureView = new AutoFitTextureView(context);
        addView(textureView);
        closeButton = new CloseButton(context);
        closeButton.setOnClickListener(v -> {
            if (shown && onClose != null) {
                onClose.onClose(lane);
            }
        });
        addView(closeButton);
    }

    @Override
    public AutoFitTextureView getTextureView() {
        return textureView;
    }

    @Override
    public void setSourceSize(Size size) {
        if (picture.setSourceSize(size)) {
            invalidate();
        }
    }

    @Override
    public boolean hasGeometry() {
        return picture.hasGeometry();
    }

    @Override
    public boolean isAttached() {
        return attached;
    }

    @Override
    public boolean isShowing() {
        return attached && shown;
    }

    @Override
    public boolean isShowing(int side) {
        return attached && shown && lane == side;
    }

    @Override
    public void applyAim() {
        invalidate();
    }

    @Override
    public void setAlert(int side, int level) {
        if (edge.set(side, level) && attached && shown && lane == side) {
            invalidate();
        }
    }

    @Override
    public void attachHidden(int side) {
        attachAt(side, false);
    }

    @Override
    public void show(int side) {
        attachAt(side, true);
    }

    @Override
    public void conceal(int side) {
        if (lane != side) {
            return;
        }
        fadeAway.stop();
        if (!attached || !shown) {
            return;
        }
        shown = false;
        handler.removeCallbacks(tick);
        applyWindowState();
        update();
    }

    @Override
    public void fadeOut(int side, long durationMs) {
        if (isShowing(side)) {
            fadeAway.start(durationMs);
        }
    }

    @Override
    public boolean isFading(int side) {
        return lane == side && fadeAway.isFading();
    }

    @Override
    public void detach() {
        handler.removeCallbacks(tick);
        fadeAway.stop();
        if (!attached) {
            return;
        }
        attached = false;
        shown = false;
        try {
            windowManager.removeViewImmediate(this);
        } catch (Exception e) {
            AppLog.w(TAG, "盲区画面窗口移除失败: " + e);
        }
    }

    private void attachAt(int side, boolean show) {
        boolean wasShown = attached && shown;
        lane = side;
        if (show) {
            fadeAway.restore();
        }
        if (show && !wasShown) {
            picture.beginShowing(SystemClock.uptimeMillis());
            closeButton.refreshLabel();
        }
        shown = show;
        if (!attached) {
            params = new WindowManager.LayoutParams(
                    1, 1,
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            setLayoutDirection(LAYOUT_DIRECTION_LTR);
            place();
            applyWindowState();
            try {
                windowManager.addView(this, params);
                attached = true;
            } catch (Exception e) {
                AppLog.e(TAG, "盲区画面窗口添加失败", e);
                shown = false;
                return;
            }
        } else {
            place();
            applyWindowState();
            update();
        }
        if (shown) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, TICK_MS);
        }
        invalidate();
    }

    public void applyPlacement() {
        if (!attached || params == null) {
            return;
        }
        place();
        update();
    }

    private void place() {
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        SideViewPlacement.Rect rect = SideViewPlacement.compute(w, h, lane, appConfig.getSideViewPlacement());
        params.x = rect.left;
        params.y = rect.top;
        params.width = rect.width;
        params.height = rect.height;
    }

    private void applyWindowState() {
        params.alpha = shown ? 1f : 0f;
        if (shown) {
            params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        syncCanvas();
    }

    @Override
    public void syncCanvas() {
        int visibility = shown || !textureView.isAvailable() ? View.VISIBLE : View.INVISIBLE;
        if (textureView.getVisibility() != visibility) {
            textureView.setVisibility(visibility);
        }
    }

    private void update() {
        if (!attached || params == null) {
            return;
        }
        try {
            windowManager.updateViewLayout(this, params);
        } catch (Exception e) {
            AppLog.w(TAG, "盲区画面窗口更新失败: " + e);
        }
    }

    @Override
    public void noteFrame() {
        if (picture.noteFrame(SystemClock.uptimeMillis(), shown)) {
            invalidate();
        }
    }

    @Override
    public String describe() {
        return "attached=" + attached + " shown=" + shown + " lane=" + LaneCycle.labelOf(lane)
                + " canvas=" + (textureView.isAvailable() ? "ready" : "none")
                + " geometry=" + (hasGeometry() ? "known" : "unknown")
                + " covered=" + (shown && picture.covered())
                + " edge=" + edge.describe(lane)
                + " fov=" + Math.round(picture.effectiveFovDegrees()) + "°";
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        int width = getMeasuredWidth();
        int height = getMeasuredHeight();
        textureView.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        int size = closeSize();
        closeButton.measure(MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = getWidth();
        textureView.layout(0, 0, width, getHeight());
        int size = closeSize();
        int margin = Math.round(CLOSE_MARGIN_DP * getResources().getDisplayMetrics().density);
        closeButton.layout(width - margin - size, margin, width - margin, margin + size);
    }

    private int closeSize() {
        return Math.round(CLOSE_SIZE_DP * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (!shown) {
            if (!textureView.isAvailable()) {
                drawTextureOnce(canvas);
            }
            return;
        }
        picture.draw(canvas, width, height, lane, paintTexture);
        edge.draw(canvas, lane, width, height, EDGE_DP * getResources().getDisplayMetrics().density);
        drawChild(canvas, closeButton, getDrawingTime());
    }

    private void drawTextureOnce(Canvas canvas) {
        drawChild(canvas, textureView, getDrawingTime());
    }

    private static final class CloseButton extends View {
        private static final int FILL = 0x8C000000;
        private static final int FILL_PRESSED = 0xCC000000;
        private static final int CROSS = 0xFFF2F2F3;

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);

        CloseButton(Context context) {
            super(context);
            setClickable(true);
            refreshLabel();
            cross.setColor(CROSS);
            cross.setStyle(Paint.Style.STROKE);
            cross.setStrokeCap(Paint.Cap.ROUND);
            cross.setStrokeWidth(2.5f * context.getResources().getDisplayMetrics().density);
        }

        void refreshLabel() {
            setContentDescription(com.kooo.evcam.settings.Languages.localized(getContext())
                    .getString(R.string.side_view_close));
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float radius = Math.min(getWidth(), getHeight()) / 2f;
            fill.setColor(isPressed() ? FILL_PRESSED : FILL);
            canvas.drawCircle(cx, cy, radius, fill);
            float arm = radius * 0.36f;
            canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, cross);
            canvas.drawLine(cx - arm, cy + arm, cx + arm, cy - arm, cross);
        }
    }
}
