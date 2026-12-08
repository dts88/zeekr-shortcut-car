/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.AutoFitTextureView;
import com.kooo.evcam.R;

public class RearViewMirrorView extends ViewGroup {

    private static final String TAG = "RearViewMirror";

    private static final int PEEK_WIDTH_PX = 72;

    private static final int DRAG_SLOP_PX = 12;
    private static final int LANE_SWIPE_MIN_PX = 90;
    private static final int UNDOCK_MIN_PX = 60;
    private static final long GLIDE_MIN_MS = 120L;
    private static final long GLIDE_MAX_MS = 380L;

    private final WindowManager windowManager;
    private final AppConfig appConfig;
    private final AutoFitTextureView textureView;
    private final AutoFitTextureView cabinTextureView;
    private final CameraLabel cameraLabel;
    private int cabinBufferWidth;
    private int cabinBufferHeight;
    private int cabinRotation;
    private boolean cabinSourceMirrored;
    private final Matrix cabinMatrix = new Matrix();

    private WindowManager.LayoutParams params;
    private boolean attached;

    private CompositeStreamGeometry.Plan plan;
    private int laneIndex;
    private float pan;

    private RearViewTouchModel.Zone activeZone = RearViewTouchModel.Zone.MOVE_WINDOW;
    private float touchStartX;
    private float touchStartY;
    private int windowStartX;
    private int windowStartY;
    private float panAtTouchStart;
    private Boolean horizontalDrag;
    private float lastDx;
    private float lastDy;
    private ValueAnimator glide;
    private boolean fisheyeCorrection;
    private float fovDegrees;
    private String projection;
    private final FisheyeMesh mesh = new FisheyeMesh();
    private final FisheyeMesh.Painter paintTexture = this::drawTextureOnce;
    private static final long IDLE_TICK_MS = 1000L;

    private static final long TAP_FLASH_MS = com.kooo.evcam.ui.Motion.SLOW;
    private static final float TAP_FLASH_ALPHA = 0.5f;

    private final Handler idleHandler = new Handler(Looper.getMainLooper());
    private boolean idlePaused;
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long lastFrameUptimeMs;
    private long lastCabinFrameUptimeMs;
    private boolean skipSurroundLatch;
    private boolean skipCabinLatch;
    private CanvasHost canvasHost;
    private boolean frozen;
    private boolean docked;
    private boolean buttonMode;
    private float tapX = Float.NaN;
    private float tapY = Float.NaN;
    private int flashLane = -1;
    private MirrorViews flashViews = MirrorViews.FOUR;
    private float flashLevel;
    private ValueAnimator flashAnimator;
    private final Path flashPath = new Path();
    private Runnable resumeAction;
    private DockListener dockListener;

    private boolean dragging;
    private VelocityTracker velocityTracker;
    private final int minFlingVelocity;
    private boolean pinching;
    private boolean pinchedThisGesture;
    private float pinchStartSpan;
    private int pinchStartWidth;
    private int pinchStartHeight;
    private float pinchAnchorRatioX;
    private float pinchAnchorRatioY;

    private final Matrix drawMatrix = new Matrix();
    private final RectF sourceRect = new RectF();
    private final RectF destRect = new RectF();

    public RearViewMirrorView(Context context, AppConfig appConfig) {
        super(context);
        this.appConfig = appConfig;
        this.cameraLabel = new CameraLabel(context);
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.pan = appConfig.getRearViewPan();
        this.laneIndex = appConfig.getRearViewLane();
        this.minFlingVelocity =
                ViewConfiguration.get(context).getScaledMinimumFlingVelocity();
        this.fisheyeCorrection = appConfig.isRearViewFisheyeCorrection();
        this.fovDegrees = appConfig.getRearViewFov();
        this.projection = appConfig.getFisheyeProjection();

        setBackgroundColor(0xFF000000);

        textureView = new AutoFitTextureView(context);
        addView(textureView);
        cabinTextureView = new AutoFitTextureView(context);
        addView(cabinTextureView);
        syncTextureVisibility();
    }

    public AutoFitTextureView getCabinTextureView() {
        return cabinTextureView;
    }

    public boolean isShowingCabin() {
        return laneIndex == LaneCycle.CABIN_REAR;
    }

    public void setCabinSource(int bufferWidth, int bufferHeight, int rotation, boolean sourceMirrored) {
        cabinBufferWidth = bufferWidth;
        cabinBufferHeight = bufferHeight;
        cabinRotation = rotation;
        cabinSourceMirrored = sourceMirrored;
        applyCabinTransform();
    }

    private void applyCabinTransform() {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || cabinBufferWidth <= 0 || cabinBufferHeight <= 0) {
            return;
        }
        com.kooo.evcam.camera.LaneSurfaceMatrix.build(cabinMatrix, width, height,
                cabinBufferWidth, cabinBufferHeight, cabinRotation, false,
                0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, com.kooo.evcam.profile.LaneLayout.FILL);
        if (cabinSourceMirrored) {
            cabinMatrix.preScale(-1f, 1f, width / 2f, height / 2f);
        }
        if (LaneCycle.isMirrored(LaneCycle.CABIN_REAR)) {
            cabinMatrix.postScale(-1f, 1f, width / 2f, height / 2f);
        }
        cabinTextureView.setTransform(cabinMatrix);
    }

    public void noteFrame(boolean cabin) {
        if (cabin ? skipCabinLatch : skipSurroundLatch) {
            if (cabin) {
                skipCabinLatch = false;
            } else {
                skipSurroundLatch = false;
            }
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (cabin) {
            lastCabinFrameUptimeMs = now;
        } else {
            lastFrameUptimeMs = now;
        }
        if (frozen && cabin == isShowingCabin()) {
            frozen = false;
            invalidate();
        }
        if (idlePaused) {
            resumeIdleTick();
        }
    }

    public interface CanvasHost {
        boolean streaming(boolean cabin);

        void shown(boolean cabin);

        void beforeDraw(boolean cabin);
    }

    public void setCanvasHost(CanvasHost host) {
        this.canvasHost = host;
    }

    private final ViewTreeObserver.OnPreDrawListener askBeforeDraw = () -> {
        if (canvasHost != null && !docked) {
            canvasHost.beforeDraw(isShowingCabin());
        }
        return true;
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(askBeforeDraw);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(askBeforeDraw);
        super.onDetachedFromWindow();
    }

    private void syncTextureVisibility() {
        boolean cabin = isShowingCabin();
        setCanvasVisible(textureView, !docked && !cabin, false);
        setCanvasVisible(cabinTextureView, !docked && cabin, true);
    }

    private void setCanvasVisible(AutoFitTextureView view, boolean visible, boolean cabin) {
        boolean was = view.getVisibility() == View.VISIBLE;
        view.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        if (visible && !was) {
            if (cabin) {
                skipCabinLatch = true;
            } else {
                skipSurroundLatch = true;
            }
            if (canvasHost != null) {
                canvasHost.shown(cabin);
            }
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == View.VISIBLE && canvasHost != null && !docked) {
            canvasHost.shown(isShowingCabin());
        }
    }

    private void onLaneChanged(int previous) {
        boolean cabin = isShowingCabin();
        if ((previous == LaneCycle.CABIN_REAR) != cabin) {
            boolean live = canvasHost == null || canvasHost.streaming(cabin);
            long since = live ? SystemClock.uptimeMillis() : 0L;
            if (cabin) {
                lastCabinFrameUptimeMs = since;
            } else {
                lastFrameUptimeMs = since;
            }
            frozen = !live && !docked;
            if (frozen) {
                AppLog.i(TAG, "换到「" + LaneCycle.labelOf(laneIndex) + "」：这一路此刻不在出画面，直接显示「点击恢复」");
            }
            syncTextureVisibility();
        }
        invalidate();
    }

    public AutoFitTextureView getTextureView() {
        return textureView;
    }

    public void setSourceSize(Size size) {
        if (size == null || size.getWidth() <= 0 || size.getHeight() <= 0) {
            return;
        }
        if (!CompositeStreamGeometry.looksLikeComposite(StreamLayoutTable.compositeCameraId(), size.getWidth(), size.getHeight())) {
            AppLog.d(TAG, "忽略非合成流尺寸 " + size + "（多半是 HAL 的小尺寸提示）");
            return;
        }
        plan = CompositeStreamGeometry.analyse(StreamLayoutTable.compositeCameraId(), size.getWidth(), size.getHeight());
        AppLog.i(TAG, "后视镜取景: " + plan + " 第 " + laneIndex + " 路");
        invalidate();
    }

    public void show() {
        if (attached) {
            return;
        }
        int width = appConfig.getRearViewWidth(screenWidth());
        int height = appConfig.getRearViewHeight(screenHeight());
        params = new WindowManager.LayoutParams(
                width, height,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        setLayoutDirection(LAYOUT_DIRECTION_LTR);

        int savedX = appConfig.getRearViewX();
        int savedY = appConfig.getRearViewY();
        if (savedX < 0 || savedY < 0) {
            savedX = screenWidth() - width - 40;
            savedY = 40;
        }
        params.x = RearViewTouchModel.clampX(savedX, width, screenWidth(), PEEK_WIDTH_PX);
        params.y = RearViewTouchModel.clampY(savedY, height, screenHeight());

        try {
            windowManager.addView(this, params);
            attached = true;
            lastFrameUptimeMs = SystemClock.uptimeMillis();
            lastCabinFrameUptimeMs = lastFrameUptimeMs;
            buttonMode = appConfig.isRearViewButtonMode();
            docked = RearViewTouchModel.dockedAt(params.x, params.width, screenWidth())
                    != RearViewTouchModel.Dock.NONE;
            syncTextureVisibility();
            idleHandler.postDelayed(idleTick, IDLE_TICK_MS);
        } catch (Exception e) {
            AppLog.e(TAG, "后视镜窗口添加失败", e);
        }
    }

    public void applyButtonModeFromConfig() {
        buttonMode = appConfig.isRearViewButtonMode();
    }

    public void setResumeAction(Runnable action) {
        this.resumeAction = action;
    }

    public void setDockListener(DockListener listener) {
        this.dockListener = listener;
    }

    public boolean isDocked() {
        return docked;
    }

    public interface DockListener {
        void onDockChanged(boolean docked);
    }

    private final Runnable idleTick = new Runnable() {
        @Override
        public void run() {
            if (!attached) {
                return;
            }
            long lastFrame = isShowingCabin() ? lastCabinFrameUptimeMs : lastFrameUptimeMs;
            boolean nowFrozen = !docked
                    && SystemClock.uptimeMillis() - lastFrame > StalledPicture.AFTER_MS;
            if (nowFrozen != frozen) {
                frozen = nowFrozen;
                AppLog.i(TAG, frozen ? "后视镜画面停了，改显示「点击恢复」" : "后视镜画面回来了");
                invalidate();
            }
            syncDockState();
            if (com.kooo.evcam.screen.ScreenState.dark() && (frozen || docked)) {
                idlePaused = true;
                return;
            }
            idleHandler.postDelayed(this, IDLE_TICK_MS);
        }
    };

    public void screenLit() {
        resumeIdleTick();
    }

    private void resumeIdleTick() {
        if (!attached || !idlePaused) {
            return;
        }
        idlePaused = false;
        idleHandler.post(idleTick);
    }

    private void syncDockState() {
        if (params == null) {
            return;
        }
        if (dragging || pinching || glide != null) {
            return;
        }
        boolean nowDocked = RearViewTouchModel.dockedAt(
                params.x, params.width, screenWidth()) != RearViewTouchModel.Dock.NONE;
        if (nowDocked == docked) {
            return;
        }
        docked = nowDocked;
        if (docked) {
            frozen = false;
        } else {
            lastFrameUptimeMs = SystemClock.uptimeMillis();
            lastCabinFrameUptimeMs = lastFrameUptimeMs;
        }
        syncTextureVisibility();
        AppLog.i(TAG, docked ? "后视镜贴边收起：画布设为不可见，不再逐帧画" : "后视镜放回来：画布设回可见，接着画");
        invalidate();
        if (dockListener != null) {
            dockListener.onDockChanged(docked);
        }
    }

    public void hide() {
        idleHandler.removeCallbacks(idleTick);
        cancelGlide();
        cancelTapFlash();
        if (!attached) {
            return;
        }
        try {
            windowManager.removeViewImmediate(this);
        } catch (Exception e) {
            AppLog.w(TAG, "后视镜窗口移除失败: " + e);
        }
        attached = false;
    }

    private void selectLane(int lane) {
        if (lane == laneIndex) {
            return;
        }
        int previous = laneIndex;
        laneIndex = lane;
        appConfig.setRearViewLane(laneIndex);
        AppLog.i(TAG, "按键模式：切到「" + LaneCycle.labelOf(laneIndex) + "」路");
        onLaneChanged(previous);
    }

    private void switchLane(boolean clockwise) {
        int next = LaneCycle.next(laneIndex, clockwise, appConfig.getRearViewViews());
        if (next == laneIndex) {
            return;
        }
        int previous = laneIndex;
        laneIndex = next;
        appConfig.setRearViewLane(laneIndex);
        AppLog.i(TAG, "后视镜切到「" + LaneCycle.labelOf(laneIndex) + "」路"
                + (LaneCycle.isMirrored(laneIndex) ? "（镜像）" : "（不镜像）"));
        onLaneChanged(previous);
    }

    public void applyLaneModeFromConfig() {
        if (LaneCycle.isOnRing(laneIndex, appConfig.getRearViewViews())) {
            return;
        }
        int previous = laneIndex;
        laneIndex = LaneCycle.REAR;
        appConfig.setRearViewLane(laneIndex);
        AppLog.i(TAG, "后视镜回到「" + LaneCycle.labelOf(laneIndex) + "」路");
        onLaneChanged(previous);
    }

    public void applySizeFromConfig() {
        if (params == null) {
            return;
        }
        params.width = appConfig.getRearViewWidth(screenWidth());
        params.height = appConfig.getRearViewHeight(screenHeight());
        params.x = RearViewTouchModel.clampX(params.x, params.width, screenWidth(), PEEK_WIDTH_PX);
        params.y = RearViewTouchModel.clampY(params.y, params.height, screenHeight());
        applyLayout();
    }

    public boolean isShowing() {
        return attached;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        textureView.layout(0, 0, getWidth(), getHeight());
        cabinTextureView.layout(0, 0, getWidth(), getHeight());
        if (changed) {
            applyCabinTransform();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        measureChildren(widthSpec, heightSpec);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (docked) {
            drawDockedLabel(canvas, width, height);
            return;
        }
        if (isShowingCabin()) {
            drawChild(canvas, cabinTextureView, getDrawingTime());
            drawOverlays(canvas, width, height);
            return;
        }
        if (plan == null || !plan.isComposite()) {
            super.dispatchDraw(canvas);
            if (frozen) {
                drawFrozenHint(canvas, width, height);
            }
            return;
        }

        RearViewGeometry.Viewport viewport = viewport();
        float[] rect = RearViewGeometry.combinedSourceRect(plan, laneIndex, viewport);

        int mirrorSave = canvas.save();
        if (LaneCycle.isMirrored(laneIndex)) {
            canvas.scale(-1f, 1f, width / 2f, height / 2f);
        }

        if (fisheyeCorrection) {
            drawCorrected(canvas, width, height, viewport);
        } else {
            sourceRect.set(rect[0] * width, rect[1] * height,
                    (rect[0] + rect[2]) * width, (rect[1] + rect[3]) * height);
            destRect.set(0, 0, width, height);

            drawMatrix.setRectToRect(sourceRect, destRect, Matrix.ScaleToFit.FILL);

            int save = canvas.save();
            canvas.clipRect(destRect);
            canvas.concat(drawMatrix);
            drawChild(canvas, textureView, getDrawingTime());
            canvas.restoreToCount(save);
        }

        canvas.restoreToCount(mirrorSave);
        drawOverlays(canvas, width, height);
    }

    private void drawOverlays(Canvas canvas, int width, int height) {
        if (frozen) {
            drawFrozenHint(canvas, width, height);
        }
        if (flashLane >= 0 && flashLevel > 0f) {
            drawTapFlash(canvas, width, height);
        }
        if (!frozen && appConfig.isRearViewCameraLabelEnabled()) {
            cameraLabel.draw(canvas, laneIndex, width, height);
        }
    }

    private void drawTapFlash(Canvas canvas, int width, int height) {
        float[] points = LaneTapZones.outline(flashLane, width, height, flashViews);
        flashPath.rewind();
        flashPath.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            flashPath.lineTo(points[i], points[i + 1]);
        }
        flashPath.close();
        scrimPaint.setColor(androidx.core.content.ContextCompat.getColor(
                getContext(), R.color.energy));
        scrimPaint.setAlpha(Math.round(255 * TAP_FLASH_ALPHA * flashLevel));
        canvas.drawPath(flashPath, scrimPaint);
    }

    private void startTapFlash(int lane, MirrorViews views) {
        cancelTapFlash();
        flashLane = lane;
        flashViews = views;
        flashAnimator = ValueAnimator.ofFloat(1f, 0f);
        flashAnimator.setDuration(TAP_FLASH_MS);
        flashAnimator.setInterpolator(new AccelerateInterpolator());
        flashAnimator.addUpdateListener(animation -> {
            flashLevel = (Float) animation.getAnimatedValue();
            invalidate();
        });
        flashAnimator.start();
    }

    private void cancelTapFlash() {
        if (flashAnimator != null) {
            flashAnimator.cancel();
            flashAnimator = null;
        }
        flashLane = -1;
        flashLevel = 0f;
    }

    private RearViewGeometry.Viewport viewport() {
        float fraction = fisheyeCorrection
                ? 1f
                : RearViewGeometry.visibleFractionForFov(fovDegrees);
        return RearViewGeometry.Viewport.forWindow(getWidth(), getHeight(), pan, fraction);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain();
                } else {
                    velocityTracker.clear();
                }
                velocityTracker.addMovement(event);
                beginTouch(event);
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() == 2) {
                    beginPinch(event);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) {
                    velocityTracker.addMovement(event);
                }
                if (pinching && event.getPointerCount() >= 2) {
                    updatePinch(event);
                } else if (!pinching) {
                    updateDrag(event);
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerCount() <= 2 && pinching) {
                    pinching = false;
                    pinchedThisGesture = true;
                    savePosition();
                }
                return true;

            case MotionEvent.ACTION_UP:
                tapX = event.getX();
                tapY = event.getY();
                endTouch(takeXVelocity(event));
                return true;

            case MotionEvent.ACTION_CANCEL:
                tapX = Float.NaN;
                tapY = Float.NaN;
                endTouch(takeXVelocity(event));
                return true;

            default:
                return super.onTouchEvent(event);
        }
    }

    private void beginTouch(MotionEvent event) {
        cancelGlide();
        activeZone = RearViewTouchModel.zoneFor(event.getX(), getWidth());
        touchStartX = event.getRawX();
        touchStartY = event.getRawY();
        windowStartX = params != null ? params.x : 0;
        windowStartY = params != null ? params.y : 0;
        panAtTouchStart = pan;
        horizontalDrag = null;
        lastDx = 0f;
        lastDy = 0f;
        dragging = false;
        pinching = false;
        pinchedThisGesture = false;
    }

    private void beginPinch(MotionEvent event) {
        pinching = true;
        dragging = false;
        pinchStartSpan = spanOf(event);
        pinchStartWidth = params != null ? params.width : appConfig.getRearViewWidth(screenWidth());
        pinchStartHeight = params != null ? params.height : appConfig.getRearViewHeight(screenHeight());

        float focusInViewX = (event.getX(0) + event.getX(1)) / 2f;
        float focusInViewY = (event.getY(0) + event.getY(1)) / 2f;
        pinchAnchorRatioX = clamp01(focusInViewX / Math.max(1, pinchStartWidth));
        pinchAnchorRatioY = clamp01(focusInViewY / Math.max(1, pinchStartHeight));
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static float rawFocusX(MotionEvent event) {
        return event.getRawX() + (event.getX(1) - event.getX(0)) / 2f;
    }

    private static float rawFocusY(MotionEvent event) {
        return event.getRawY() + (event.getY(1) - event.getY(0)) / 2f;
    }

    private void updatePinch(MotionEvent event) {
        if (params == null || pinchStartSpan <= 0f) {
            return;
        }
        float span = spanOf(event);
        if (span <= 0f) {
            return;
        }

        RearViewTouchModel.PinchResult result = RearViewTouchModel.pinch(
                params.x, params.y, pinchStartWidth, pinchStartHeight,
                pinchAnchorRatioX, pinchAnchorRatioY,
                rawFocusX(event), rawFocusY(event), span / pinchStartSpan,
                AppConfig.REARVIEW_MIN_SIZE, screenWidth(), screenHeight());

        params.width = result.width;
        params.height = result.height;
        params.x = RearViewTouchModel.clampX(
                result.x, result.width, screenWidth(), PEEK_WIDTH_PX);
        params.y = RearViewTouchModel.clampY(result.y, result.height, screenHeight());
        applyLayout();
    }

    private void updateDrag(MotionEvent event) {
        float dx = event.getRawX() - touchStartX;
        float dy = event.getRawY() - touchStartY;
        if (!dragging && Math.abs(dx) < DRAG_SLOP_PX && Math.abs(dy) < DRAG_SLOP_PX) {
            return;
        }
        dragging = true;
        lastDx = dx;
        lastDy = dy;

        if (activeZone == RearViewTouchModel.Zone.ADJUST_CROP) {
            if (horizontalDrag == null) {
                horizontalDrag = RearViewTouchModel.isHorizontalIntent(dx, dy);
            }
            if (horizontalDrag || isShowingCabin()) {
                return;
            }
            float shift = RearViewTouchModel.panShiftForDrag(
                    dy, getHeight(), viewport().verticalHeadroom());
            pan = RearViewGeometry.clampPan(panAtTouchStart + shift);
            invalidate();
            return;
        }

        if (params == null) {
            return;
        }
        params.x = RearViewTouchModel.clampX(
                windowStartX + (int) dx, params.width, screenWidth(), PEEK_WIDTH_PX);
        params.y = RearViewTouchModel.clampY(
                windowStartY + (int) dy, params.height, screenHeight());
        applyLayout();
    }

    private float takeXVelocity(MotionEvent event) {
        if (velocityTracker == null) {
            return 0f;
        }
        float velocity = 0f;
        try {
            velocityTracker.addMovement(event);
            velocityTracker.computeCurrentVelocity(1000);
            velocity = velocityTracker.getXVelocity();
        } catch (Exception e) {
            AppLog.w(TAG, "取速度失败: " + e);
        } finally {
            velocityTracker.recycle();
            velocityTracker = null;
        }
        return velocity;
    }

    private void endTouch(float velocityX) {
        if (!dragging && !pinching) {
            if (params != null) {
                RearViewTouchModel.Dock dock = RearViewTouchModel.dockedAt(
                        params.x, params.width, screenWidth());
                if (dock != RearViewTouchModel.Dock.NONE) {
                    glideTo(RearViewTouchModel.flushX(dock, params.width, screenWidth()), 0f);
                } else {
                    MirrorViews views = appConfig.getRearViewViews();
                    int lane = buttonMode && !pinchedThisGesture && !Float.isNaN(tapX)
                            ? LaneTapZones.laneAt(tapX, tapY, getWidth(), getHeight(), views) : -1;
                    boolean otherCamera = lane >= 0 && (lane == LaneCycle.CABIN_REAR) != isShowingCabin();
                    if (frozen && resumeAction != null && !otherCamera) {
                        AppLog.i(TAG, "点了停住的后视镜，重新接相机");
                        resumeAction.run();
                    } else if (lane >= 0) {
                        selectLane(lane);
                        startTapFlash(lane, views);
                    }
                }
            }
            return;
        }

        if (activeZone == RearViewTouchModel.Zone.ADJUST_CROP && dragging) {
            if (horizontalDrag != null && horizontalDrag) {
                if (!buttonMode && RearViewTouchModel.isDeliberateSwipe(
                        lastDx, velocityX, LANE_SWIPE_MIN_PX, minFlingVelocity)) {
                    switchLane(lastDx > 0f);
                }
            } else {
                appConfig.setRearViewPan(pan);
            }
        } else if (params != null && (dragging || pinching || pinchedThisGesture)) {
            settleAfterDrag(velocityX);
        }
        dragging = false;
        pinching = false;
        pinchedThisGesture = false;
        syncDockState();
    }

    private void settleAfterDrag(float velocityX) {
        int screenW = screenWidth();
        RearViewTouchModel.Dock wasDocked = RearViewTouchModel.dockedAt(
                windowStartX, params.width, screenW);

        if (wasDocked != RearViewTouchModel.Dock.NONE) {
            if (RearViewTouchModel.shouldUndock(wasDocked, lastDx, velocityX,
                    UNDOCK_MIN_PX, minFlingVelocity)) {
                glideTo(RearViewTouchModel.flushX(wasDocked, params.width, screenW), velocityX);
            } else {
                glideTo(RearViewTouchModel.dockedX(
                        wasDocked, params.x, params.width, screenW, PEEK_WIDTH_PX), velocityX);
            }
            savePosition();
            return;
        }

        RearViewTouchModel.Dock dock = RearViewTouchModel.deliberateDock(
                params.x, params.width, screenW, velocityX, minFlingVelocity);
        if (dock != RearViewTouchModel.Dock.NONE) {
            glideTo(RearViewTouchModel.dockedX(
                    dock, params.x, params.width, screenW, PEEK_WIDTH_PX), velocityX);
            AppLog.d(TAG, "后视镜贴边: " + dock + "，露出 " + PEEK_WIDTH_PX + "px");
        } else {
            int onScreen = Math.max(0, Math.min(screenW - params.width, params.x));
            if (onScreen != params.x) {
                glideTo(onScreen, velocityX);
            }
        }
        savePosition();
    }

    private void savePosition() {
        appConfig.setRearViewPosition(params.x, params.y);
        appConfig.setRearViewSize(params.width, params.height,
                screenWidth(), screenHeight());
    }

    private void glideTo(int targetX, float velocityX) {
        if (params == null || targetX == params.x) {
            return;
        }
        cancelGlide();
        final int from = params.x;
        long duration = RearViewTouchModel.glideDurationMs(
                targetX - from, velocityX, GLIDE_MIN_MS, GLIDE_MAX_MS);

        glide = ValueAnimator.ofInt(from, targetX);
        glide.setDuration(duration);
        glide.setInterpolator(new DecelerateInterpolator());
        glide.addUpdateListener(animation -> {
            if (params == null) {
                return;
            }
            params.x = (Integer) animation.getAnimatedValue();
            applyLayout();
        });
        glide.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                glide = null;
                savePosition();
                syncDockState();
            }
        });
        glide.start();
    }

    private void cancelGlide() {
        if (glide != null) {
            glide.cancel();
            glide = null;
        }
    }

    private static float spanOf(MotionEvent event) {
        float dx = event.getX(0) - event.getX(1);
        float dy = event.getY(0) - event.getY(1);
        return (float) Math.hypot(dx, dy);
    }

    private void applyLayout() {
        if (!attached || params == null) {
            return;
        }
        try {
            windowManager.updateViewLayout(this, params);
        } catch (Exception e) {
            AppLog.w(TAG, "后视镜窗口更新失败: " + e);
        }
        syncDockState();
    }


    private static final int DOCK_BACKGROUND = 0xFF1A1C1F;
    private static final int DOCK_TEXT = 0xFFF0F1F2;
    private static final float DOCK_EDGE_DP = 3f;

    private void drawDockedLabel(Canvas canvas, int width, int height) {
        float left = 0f;
        if (params != null && RearViewTouchModel.dockedAt(params.x, params.width, screenWidth())
                == RearViewTouchModel.Dock.LEFT) {
            left = Math.max(0f, width - PEEK_WIDTH_PX);
        }
        float right = Math.min(width, left + PEEK_WIDTH_PX);
        scrimPaint.setColor(DOCK_BACKGROUND);
        canvas.drawRect(left, 0, right, height, scrimPaint);

        float edge = DOCK_EDGE_DP * getResources().getDisplayMetrics().density;
        scrimPaint.setColor(androidx.core.content.ContextCompat.getColor(
                getContext(), R.color.energy));
        if (left > 0) {
            canvas.drawRect(right - edge, 0, right, height, scrimPaint);
        } else {
            canvas.drawRect(left, 0, left + edge, height, scrimPaint);
        }

        String label = getContext().getString(R.string.mirror_dock_label);
        if (label.isEmpty() || height <= 0) {
            return;
        }
        float centerX = (left + right) / 2f;
        labelPaint.setColor(DOCK_TEXT);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(Math.max(1f,
                Math.min(PEEK_WIDTH_PX * 0.62f, height * 1.7f / label.length())));
        int save = canvas.save();
        canvas.rotate(90f, centerX, height / 2f);
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        canvas.drawText(label, centerX, height / 2f - (fm.ascent + fm.descent) / 2f, labelPaint);
        canvas.restoreToCount(save);
    }

    private void drawFrozenHint(Canvas canvas, int width, int height) {
        StalledPicture.draw(canvas, scrimPaint, labelPaint, 0, 0, width, height,
                getContext().getString(R.string.mirror_paused_tap), Float.MAX_VALUE);
    }

    private int screenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int screenHeight() {
        return getResources().getDisplayMetrics().heightPixels;
    }

    private void drawCorrected(Canvas canvas, int width, int height,
                               RearViewGeometry.Viewport viewport) {
        RearViewGeometry.ShaderRects r =
                RearViewGeometry.toShaderRects(plan, laneIndex, viewport);
        mesh.setCorrection(fovDegrees, projection);
        mesh.prepare(FisheyeProjection.MESH_DIVISIONS,
                r.laneOffsetX * width, r.laneOffsetY * height,
                r.laneScaleX * width, r.laneScaleY * height,
                r.viewOffsetX, r.viewOffsetY, r.viewScaleX, r.viewScaleY);
        mesh.draw(canvas, 0f, 0f, width, height, paintTexture);
    }

    private void drawTextureOnce(Canvas canvas) {
        drawChild(canvas, textureView, getDrawingTime());
    }

    public void applyCorrectionFromConfig() {
        fisheyeCorrection = appConfig.isRearViewFisheyeCorrection();
        fovDegrees = appConfig.getRearViewFov();
        projection = appConfig.getFisheyeProjection();
        AppLog.i(TAG, "鱼眼校正 " + (fisheyeCorrection ? "开，" + projection + "，视野 " + fovDegrees + "°" : "关"));
        invalidate();
    }
}
