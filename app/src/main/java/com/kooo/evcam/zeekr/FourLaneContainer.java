/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.Size;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.camera.LaneOrientation;
import com.kooo.evcam.AutoFitTextureView;
import com.kooo.evcam.R;
import com.kooo.evcam.ui.MotionPolicy;

public class FourLaneContainer extends ViewGroup {

    private static final String TAG = "FourLaneContainer";

    public enum ScaleMode {
        FIT,
        FILL
    }

    public enum DisplayMode {
        GRID,
        SINGLE,
        RAW
    }

    public static final class Cell {
        public int laneIndex;
        public ScaleMode fit;
        public ScaleMode fitCorrected;
        public float x;
        public float y;
        public float width = 1f;
        public float height = 1f;
        public int rotation;
        public boolean mirrored;
        public float cropTop;
        public float cropBottom;
        public float cropLeft;
        public float cropRight;
        public float scaleX = 1f;
        public float scaleY = 1f;
        public float translateX;
        public float translateY;
    }

    private Cell[] cells;

    private final Matrix drawMatrix = new Matrix();
    private final RectF sourceRect = new RectF();
    private final RectF destinationRect = new RectF();

    private AutoFitTextureView textureView;

    private int sourceWidth;
    private int sourceHeight;
    private CompositeStreamGeometry.Plan plan;

    private ScaleMode scaleMode = ScaleMode.FIT;
    private final ScaleMode correctedScaleMode = ScaleMode.FILL;
    private DisplayMode displayMode = DisplayMode.GRID;
    private int focusedLane;
    private int[] laneOrder = {0, 1, 2, 3};

    private float lastTouchX = -1f;
    private float lastTouchY = -1f;

    private static final long GROW_MS = com.kooo.evcam.ui.Motion.SLOW;
    private ValueAnimator growAnimator;
    private boolean transitioning;
    private int transitionLane;
    private float growProgress = 1f;
    private final RectF gridRect = new RectF();
    private final Paint backdrop = new Paint();

    private static volatile java.lang.ref.WeakReference<FourLaneContainer> lastAttached;

    private String drawPath = "";
    private static final String[][] DRAW_PATHS = {
            {"grid", "grid, fisheye corrected", "grid, fisheye on GPU"},
            {"single lane", "single lane, fisheye corrected", "single lane, fisheye on GPU"},
            {"grow transition", "grow transition, fisheye corrected", "grow transition, fisheye on GPU"},
    };

    private boolean fisheye;
    private boolean meshThisFrame;
    private final FisheyeMesh mesh = new FisheyeMesh();
    private final FisheyeMesh.Painter paintTexture =
            canvas -> drawChild(canvas, textureView, getDrawingTime());
    private final Matrix cellMatrix = new Matrix();
    private SharedPreferences.OnSharedPreferenceChangeListener fisheyeListener;

    public FourLaneContainer(Context context) {
        this(context, null);
    }

    public FourLaneContainer(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        setClipChildren(true);
        backdrop.setColor(ContextCompat.getColor(context, R.color.preview_frame_background));
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof AutoFitTextureView) {
                textureView = (AutoFitTextureView) child;
                break;
            }
        }
        if (textureView == null) {
            AppLog.e(TAG, "布局里没有 AutoFitTextureView 子视图，四宫格无法工作");
        }
    }

    public AutoFitTextureView getTextureView() {
        return textureView;
    }

    public void setSourceSize(Size size) {
        if (size != null) {
            setSourceSize(size.getWidth(), size.getHeight());
        }
    }

    public void setSourceSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (!CompositeStreamGeometry.looksLikeComposite(StreamLayoutTable.compositeCameraId(), width, height)) {
            AppLog.d(TAG, "忽略非合成流尺寸 " + width + "x" + height + "（可能是 HAL 的小尺寸提示）"
                    + " compositeCamera=" + StreamLayoutTable.compositeCameraId() + " " + instanceTag());
            return;
        }
        if (width == sourceWidth && height == sourceHeight) {
            return;
        }
        sourceWidth = width;
        sourceHeight = height;
        rebuildPlan();
    }

    public void setScaleMode(ScaleMode mode) {
        if (mode != null && mode != scaleMode) {
            scaleMode = mode;
            invalidate();
        }
    }

    public ScaleMode getScaleMode() {
        return scaleMode;
    }

    public DisplayMode getDisplayMode() {
        return displayMode;
    }

    public int getFocusedLane() {
        return focusedLane;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent event) {
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            lastTouchX = event.getX();
            lastTouchY = event.getY();
        }
        return super.onTouchEvent(event);
    }

    public int laneAtLastTouch() {
        return laneAt(lastTouchX, lastTouchY);
    }

    public int laneAt(float x, float y) {
        int width = getWidth();
        int height = getHeight();
        if (displayMode != DisplayMode.GRID || width <= 0 || height <= 0 || x < 0f || y < 0f) {
            return -1;
        }
        Cell[] activeCells = cells;
        if (activeCells != null) {
            for (int i = activeCells.length - 1; i >= 0; i--) {
                Cell cell = activeCells[i];
                if (cell == null || cell.laneIndex < 0
                        || cell.laneIndex >= CompositeStreamGeometry.LANE_COUNT) {
                    continue;
                }
                if (x >= cell.x * width && x < (cell.x + cell.width) * width
                        && y >= cell.y * height && y < (cell.y + cell.height) * height) {
                    return cell.laneIndex;
                }
            }
            return -1;
        }
        int column = x < width / 2f ? 0 : 1;
        int row = y < height / 2f ? 0 : 1;
        return laneOrder[row * 2 + column];
    }

    public void focusLane(int index) {
        focusLane(index, true);
    }

    public void focusLane(int index, boolean animate) {
        if (index < 0 || index >= CompositeStreamGeometry.LANE_COUNT) {
            return;
        }
        boolean fromGrid = displayMode == DisplayMode.GRID;
        focusedLane = index;
        displayMode = DisplayMode.SINGLE;
        if (fromGrid && animate) {
            animateGrow(0f, 1f);
        } else {
            stopGrow();
            invalidate();
        }
    }

    public void showGrid() {
        showGrid(true);
    }

    public void showGrid(boolean animate) {
        boolean fromSingle = displayMode == DisplayMode.SINGLE;
        displayMode = DisplayMode.GRID;
        if (fromSingle && animate) {
            animateGrow(1f, 0f);
        } else {
            stopGrow();
            invalidate();
        }
    }

    public void showRaw() {
        stopGrow();
        displayMode = DisplayMode.RAW;
        invalidate();
    }

    private void animateGrow(float from, float to) {
        stopGrow();
        if (getWidth() <= 0 || getHeight() <= 0 || !MotionPolicy.decorative(getContext())) {
            invalidate();
            return;
        }
        transitionLane = focusedLane;
        growProgress = from;
        transitioning = true;
        growAnimator = ValueAnimator.ofFloat(from, to);
        growAnimator.setDuration(GROW_MS);
        growAnimator.setInterpolator(com.kooo.evcam.ui.Motion.standard());
        growAnimator.addUpdateListener(animation -> {
            growProgress = (float) animation.getAnimatedValue();
            invalidate();
        });
        growAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                transitioning = false;
                invalidate();
            }
        });
        growAnimator.start();
    }

    private void stopGrow() {
        if (growAnimator != null) {
            growAnimator.cancel();
            growAnimator = null;
        }
        transitioning = false;
    }

    public void setLaneOrder(int[] order) {
        if (order == null || order.length != CompositeStreamGeometry.LANE_COUNT) {
            return;
        }
        boolean[] seen = new boolean[CompositeStreamGeometry.LANE_COUNT];
        for (int value : order) {
            if (value < 0 || value >= CompositeStreamGeometry.LANE_COUNT || seen[value]) {
                AppLog.w(TAG, "忽略非法的画面排列");
                return;
            }
            seen[value] = true;
        }
        laneOrder = order.clone();
        invalidate();
    }

    public int[] getLaneOrder() {
        return laneOrder.clone();
    }

    public void setCells(Cell[] value) {
        cells = value == null || value.length == 0 ? null : value.clone();
        invalidate();
    }

    public boolean isCompositeActive() {
        return plan != null && plan.isComposite() && displayMode != DisplayMode.RAW;
    }

    public String describePlan() {
        return plan == null ? "no composite size yet" : plan.toString();
    }

    public String describeState() {
        CompositeStreamGeometry.Plan current = plan;
        Cell[] activeCells = cells;
        return instanceTag()
                + " attached=" + isAttachedToWindow()
                + " shown=" + isShown()
                + " size=" + getWidth() + "x" + getHeight()
                + " source=" + sourceWidth + "x" + sourceHeight
                + " compositeCamera=" + StreamLayoutTable.compositeCameraId()
                + " plan=" + (current == null ? "none"
                        : current.isComposite() ? "split into " + current.laneCount() : "not split")
                + " mode=" + displayMode
                + " cells=" + (activeCells == null ? "default 2x2" : String.valueOf(activeCells.length))
                + " fisheye=" + (!fisheye ? "off"
                        : PreviewDewarp.isActive(textureView) ? "gpu" : "mesh")
                + " drawing=" + (drawPath.isEmpty() ? "not drawn yet" : drawPath);
    }

    public static String describeAttached() {
        java.lang.ref.WeakReference<FourLaneContainer> ref = lastAttached;
        FourLaneContainer container = ref == null ? null : ref.get();
        return container == null ? "no container attached" : container.describeState();
    }

    private String instanceTag() {
        return "container@" + Integer.toHexString(System.identityHashCode(this));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastAttached = new java.lang.ref.WeakReference<>(this);
        readFisheye();
        fisheyeListener = new AppConfig(getContext()).onFisheyeChanged(this::readFisheye);
        AppLog.i(TAG, "attached: " + describeState());
    }

    @Override
    protected void onDetachedFromWindow() {
        AppLog.i(TAG, "detached: " + describeState());
        new AppConfig(getContext()).removeFisheyeListener(fisheyeListener);
        fisheyeListener = null;
        super.onDetachedFromWindow();
    }

    private void readFisheye() {
        AppConfig config = new AppConfig(getContext());
        fisheye = config.isFisheyeCorrection();
        mesh.setCorrection(config.getFisheyeFov(), config.getFisheyeProjection());
        AppLog.i(TAG, "鱼眼校正 " + (fisheye
                ? "开：" + mesh.projection() + " " + mesh.fovDegrees() + "°"
                : "关") + " " + instanceTag());
        invalidate();
    }

    private void noteDrawPath(String path) {
        if (!path.equals(drawPath)) {
            drawPath = path;
            AppLog.i(TAG, "now drawing " + path + ": " + describeState());
        }
    }

    private void rebuildPlan() {
        if (sourceWidth > 0 && sourceHeight > 0) {
            plan = CompositeStreamGeometry.analyse(
                    StreamLayoutTable.compositeCameraId(), sourceWidth, sourceHeight);
            AppLog.i(TAG, "合成流拆分方案: " + plan);
        } else {
            plan = null;
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int childWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        int childHeight = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE) {
                child.measure(childWidth, childHeight);
            }
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int height = b - t;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE) {
                child.layout(0, 0, width, height);
            }
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        CompositeStreamGeometry.Plan current = plan;
        if (textureView == null || current == null || !current.isComposite()
                || displayMode == DisplayMode.RAW) {
            noteDrawPath(textureView == null ? "whole frame (no texture view)"
                    : current == null ? "whole frame (no source size set on this container)"
                    : !current.isComposite() ? "whole frame (plan says not composite)"
                    : "whole frame (raw mode)");
            super.dispatchDraw(canvas);
            return;
        }

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        boolean gpu = PreviewDewarp.isActive(textureView);
        meshThisFrame = fisheye && !gpu;
        noteDrawPath(DRAW_PATHS[transitioning ? 2 : displayMode == DisplayMode.SINGLE ? 1 : 0]
                [!fisheye ? 0 : gpu ? 2 : 1]);

        if (transitioning) {
            int index = Math.min(transitionLane, current.laneCount() - 1);
            drawGrid(canvas, current, width, height, index);
            gridRectFor(index, width, height, gridRect);
            float t = growProgress;
            float left = gridRect.left * (1f - t);
            float top = gridRect.top * (1f - t);
            float right = gridRect.right + (width - gridRect.right) * t;
            float bottom = gridRect.bottom + (height - gridRect.bottom) * t;
            canvas.drawRect(left, top, right, bottom, backdrop);
            drawLane(canvas, current.lane(index), cellFor(index),
                    left, top, right - left, bottom - top, ScaleMode.FILL);
            return;
        }

        if (displayMode == DisplayMode.SINGLE) {
            int index = Math.min(focusedLane, current.laneCount() - 1);
            drawLane(canvas, current.lane(index), cellFor(index), 0f, 0f, width, height,
                    ScaleMode.FILL);
            return;
        }

        drawGrid(canvas, current, width, height, -1);
    }

    private void drawGrid(Canvas canvas, CompositeStreamGeometry.Plan current,
                          int width, int height, int skipLane) {
        Cell[] activeCells = cells;
        if (activeCells != null) {
            for (Cell cell : activeCells) {
                if (cell == null || cell.laneIndex < 0
                        || cell.laneIndex >= current.laneCount()
                        || cell.laneIndex == skipLane) {
                    continue;
                }
                drawLane(canvas, current.lane(cell.laneIndex), cell,
                        cell.x * width, cell.y * height,
                        cell.width * width, cell.height * height, null);
            }
            return;
        }

        float cellWidth = width / 2f;
        float cellHeight = height / 2f;
        for (int cell = 0; cell < CompositeStreamGeometry.LANE_COUNT; cell++) {
            int laneIndex = laneOrder[cell];
            if (laneIndex >= current.laneCount() || laneIndex == skipLane) {
                continue;
            }
            float left = (cell % 2) * cellWidth;
            float top = (cell / 2) * cellHeight;
            drawLane(canvas, current.lane(laneIndex), null, left, top, cellWidth, cellHeight, null);
        }
    }

    public boolean laneBounds(int laneIndex, RectF out) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return false;
        }
        gridRectFor(laneIndex, width, height, out);
        return true;
    }

    private void gridRectFor(int laneIndex, int width, int height, RectF out) {
        if (cells != null) {
            Cell cell = cellFor(laneIndex);
            if (cell != null) {
                out.set(cell.x * width, cell.y * height,
                        (cell.x + cell.width) * width, (cell.y + cell.height) * height);
            } else {
                out.set(0f, 0f, width, height);
            }
            return;
        }
        float cellWidth = width / 2f;
        float cellHeight = height / 2f;
        for (int position = 0; position < CompositeStreamGeometry.LANE_COUNT; position++) {
            if (laneOrder[position] == laneIndex) {
                float left = (position % 2) * cellWidth;
                float top = (position / 2) * cellHeight;
                out.set(left, top, left + cellWidth, top + cellHeight);
                return;
            }
        }
        out.set(0f, 0f, width, height);
    }

    private float applyCropAndPan(Cell cell, int rotation, float laneAspectPx) {
        boolean crop = LaneOrientation.CROP_SUPPORTED;
        LaneOrientation o = LaneOrientation.sourceSpace(rotation,
                crop ? cell.cropTop : 0f, crop ? cell.cropBottom : 0f,
                crop ? cell.cropLeft : 0f, crop ? cell.cropRight : 0f,
                cell.scaleX, cell.scaleY, cell.translateX, cell.translateY);
        float keepX = 1f - clampFraction(o.cropLeft) - clampFraction(o.cropRight);
        float keepY = 1f - clampFraction(o.cropTop) - clampFraction(o.cropBottom);
        if (keepX <= 0.01f || keepY <= 0.01f) {
            return laneAspectPx;
        }
        float width = sourceRect.width();
        float height = sourceRect.height();
        float left = sourceRect.left + width * clampFraction(o.cropLeft);
        float top = sourceRect.top + height * clampFraction(o.cropTop);
        sourceRect.set(left, top, left + width * keepX, top + height * keepY);

        float scaleX = o.scaleX > 0.05f ? o.scaleX : 1f;
        float scaleY = o.scaleY > 0.05f ? o.scaleY : 1f;
        if (scaleX != 1f || scaleY != 1f) {
            float cx = sourceRect.centerX();
            float cy = sourceRect.centerY();
            float halfW = sourceRect.width() / 2f / scaleX;
            float halfH = sourceRect.height() / 2f / scaleY;
            sourceRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        }
        if (o.translateX != 0f || o.translateY != 0f) {
            sourceRect.offset(-o.translateX * sourceRect.width(),
                    -o.translateY * sourceRect.height());
        }
        return laneAspectPx * (keepX / keepY);
    }

    private static float clampFraction(float value) {
        return value < 0f ? 0f : (value > 0.9f ? 0.9f : value);
    }

    private Cell cellFor(int laneIndex) {
        if (cells == null) {
            return null;
        }
        for (Cell cell : cells) {
            if (cell != null && cell.laneIndex == laneIndex) {
                return cell;
            }
        }
        return null;
    }

    private void drawLane(Canvas canvas, CompositeStreamGeometry.Lane lane, Cell cell,
                          float cellLeft, float cellTop, float cellWidth, float cellHeight,
                          ScaleMode forced) {
        if (cellWidth <= 0f || cellHeight <= 0f) {
            return;
        }
        float childWidth = getWidth();
        float childHeight = getHeight();
        sourceRect.set(
                lane.u0 * childWidth,
                lane.v0 * childHeight,
                lane.u1 * childWidth,
                lane.v1 * childHeight);
        if (sourceRect.width() <= 0f || sourceRect.height() <= 0f) {
            return;
        }

        int rotation = cell == null ? 0 : LaneOrientation.normalise(cell.rotation);
        boolean quarterTurn = LaneOrientation.quarterTurn(rotation);

        float laneAspectPx = lane.aspect();
        if (cell != null) {
            laneAspectPx = applyCropAndPan(cell, rotation, laneAspectPx);
        }

        float destLeft = cellLeft;
        float destTop = cellTop;
        float destWidth = cellWidth;
        float destHeight = cellHeight;

        float laneAspect = quarterTurn && laneAspectPx > 0f ? 1f / laneAspectPx : laneAspectPx;
        float cellAspect = cellWidth / cellHeight;
        ScaleMode own = cell == null ? null : fisheye ? cell.fitCorrected : cell.fit;
        ScaleMode mode = forced != null ? forced
                : own != null ? own : fisheye ? correctedScaleMode : scaleMode;
        if (mode == ScaleMode.FIT && laneAspect > 0f && cellAspect > 0f) {
            if (laneAspect < cellAspect) {
                destWidth = cellHeight * laneAspect;
                destLeft = cellLeft + (cellWidth - destWidth) / 2f;
            } else if (laneAspect > cellAspect) {
                destHeight = cellWidth / laneAspect;
                destTop = cellTop + (cellHeight - destHeight) / 2f;
            }
        } else if (mode == ScaleMode.FILL && laneAspect > 0f && cellAspect > 0f) {
            if (laneAspect < cellAspect) {
                float keep = laneAspect / cellAspect;
                float centre = sourceRect.centerY();
                float half = sourceRect.height() / 2f * keep;
                sourceRect.top = centre - half;
                sourceRect.bottom = centre + half;
            } else if (laneAspect > cellAspect) {
                float keep = cellAspect / laneAspect;
                float centre = sourceRect.centerX();
                float half = sourceRect.width() / 2f * keep;
                sourceRect.left = centre - half;
                sourceRect.right = centre + half;
            }
        }

        destinationRect.set(destLeft, destTop, destLeft + destWidth, destTop + destHeight);
        if (quarterTurn) {
            float cx = destinationRect.centerX();
            float cy = destinationRect.centerY();
            float halfW = destinationRect.height() / 2f;
            float halfH = destinationRect.width() / 2f;
            destinationRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        }
        if (sourceRect.width() <= 0f || sourceRect.height() <= 0f
                || destinationRect.width() <= 0f || destinationRect.height() <= 0f) {
            return;
        }
        if (meshThisFrame) {
            drawLaneCorrected(canvas, lane, cell, rotation, childWidth, childHeight,
                    cellLeft, cellTop, cellWidth, cellHeight);
            return;
        }
        drawMatrix.setRectToRect(sourceRect, destinationRect, Matrix.ScaleToFit.FILL);
        if (cell != null) {
            float cx = destinationRect.centerX();
            float cy = destinationRect.centerY();
            if (rotation != 0) {
                drawMatrix.postRotate(rotation, cx, cy);
            }
            if (cell.mirrored) {
                drawMatrix.postScale(-1f, 1f, cx, cy);
            }
        }

        int save = canvas.save();
        canvas.clipRect(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight);
        canvas.drawRect(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight, backdrop);
        canvas.concat(drawMatrix);
        canvas.clipRect(sourceRect);
        drawChild(canvas, textureView, getDrawingTime());
        canvas.restoreToCount(save);
    }

    private void drawLaneCorrected(Canvas canvas, CompositeStreamGeometry.Lane lane, Cell cell,
                                   int rotation, float childWidth, float childHeight,
                                   float cellLeft, float cellTop, float cellWidth, float cellHeight) {
        float laneLeft = lane.u0 * childWidth;
        float laneTop = lane.v0 * childHeight;
        float laneWidth = (lane.u1 - lane.u0) * childWidth;
        float laneHeight = (lane.v1 - lane.v0) * childHeight;
        mesh.prepare(FisheyeMesh.divisionsFor(
                        Math.max(destinationRect.width(), destinationRect.height())),
                laneLeft, laneTop, laneWidth, laneHeight,
                (sourceRect.left - laneLeft) / laneWidth, (sourceRect.top - laneTop) / laneHeight,
                sourceRect.width() / laneWidth, sourceRect.height() / laneHeight);

        int save = canvas.save();
        canvas.clipRect(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight);
        canvas.drawRect(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight, backdrop);
        if (cell != null && (rotation != 0 || cell.mirrored)) {
            float cx = destinationRect.centerX();
            float cy = destinationRect.centerY();
            cellMatrix.setRotate(rotation, cx, cy);
            if (cell.mirrored) {
                cellMatrix.postScale(-1f, 1f, cx, cy);
            }
            canvas.concat(cellMatrix);
        }
        mesh.draw(canvas, destinationRect.left, destinationRect.top,
                destinationRect.width(), destinationRect.height(), paintTexture);
        canvas.restoreToCount(save);
    }
}
