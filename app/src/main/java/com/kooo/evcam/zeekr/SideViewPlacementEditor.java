/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.ui.CamDialogs;

public final class SideViewPlacementEditor {

    private static final String TAG = "SideViewPlacementEditor";

    private static final int DIM = 0x99000000;
    private static final int LABEL_BACKGROUND = 0xB3000000;
    private static final float STROKE_DP = 3f;
    private static final float HANDLE_RADIUS_DP = 11f;
    private static final float REACH_DP = 40f;
    private static final float MARGIN_DP = 32f;

    public interface Listener {
        void onSaved();
    }

    private static SideViewPlacementEditor current;

    private final Context context;
    private final AppConfig appConfig;
    private final WindowManager windowManager;
    private final Listener listener;
    private final FrameView frameView;
    private final View root;

    public static void show(Context context, AppConfig appConfig, Listener listener) {
        if (current != null) {
            return;
        }
        SideViewPlacementEditor editor = new SideViewPlacementEditor(context, appConfig, listener);
        if (editor.attach()) {
            current = editor;
        }
    }

    public static void cancel() {
        if (current != null) {
            current.dismiss();
        }
    }

    private SideViewPlacementEditor(Context context, AppConfig appConfig, Listener listener) {
        this.context = new ContextThemeWrapper(context, R.style.Theme_Cam);
        this.appConfig = appConfig;
        this.listener = listener;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.frameView = new FrameView(this.context);
        this.root = buildRoot();
    }

    private boolean attach() {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, 0, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        params.windowAnimations = com.kooo.evcam.ui.MotionPolicy.overlayWindowAnimations(root.getContext());
        try {
            windowManager.addView(root, params);
            root.requestFocus();
            return true;
        } catch (Exception e) {
            AppLog.e(TAG, "盲区画面编辑框添加失败", e);
            return false;
        }
    }

    private void dismiss() {
        if (current == this) {
            current = null;
        }
        try {
            windowManager.removeView(root);
        } catch (Exception e) {
            AppLog.w(TAG, "盲区画面编辑框移除失败: " + e);
        }
    }

    private void save() {
        DisplayMetrics metrics = displayMetrics();
        SideViewPlacement.Spec spec = SideViewPlacement.toSpec(metrics.widthPixels, metrics.heightPixels, frameView.left);
        appConfig.setSideViewPlacement(spec);
        AppLog.i(TAG, "盲区画面编辑框：保存左侧 " + frameView.left.left + "," + frameView.left.top + " "
                + frameView.left.width + "×" + frameView.left.height + "（千分比 高 " + spec.height + " 离边 " + spec.edge
                + " 上 " + spec.top + "）");
        SideViewService.applyPlacement();
        dismiss();
        if (listener != null) {
            listener.onSaved();
        }
    }

    private DisplayMetrics displayMetrics() {
        return context.getApplicationContext().getResources().getDisplayMetrics();
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    @SuppressLint("ViewConstructor")
    private View buildRoot() {
        FrameLayout layout = new FrameLayout(context) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (event.getAction() == KeyEvent.ACTION_UP) {
                        dismiss();
                    }
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        layout.setFocusableInTouchMode(true);
        layout.addView(frameView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams bottomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bottomParams.bottomMargin = dp(MARGIN_DP);
        layout.addView(bottom, bottomParams);

        TextView hint = new TextView(context);
        hint.setTextAppearance(R.style.TextAppearance_Cam_Caption);
        hint.setTextColor(ContextCompat.getColor(context, R.color.status_overlay_text));
        hint.setText(R.string.side_view_editor_hint);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(20), dp(10), dp(20), dp(10));
        hint.setBackground(pill(LABEL_BACKGROUND));
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.bottomMargin = dp(16);
        bottom.addView(hint, hintParams);

        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bottom.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        MaterialButton cancel = new MaterialButton(context);
        cancel.setText(R.string.action_cancel);
        cancel.setOnClickListener(v -> dismiss());
        bar.addView(cancel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        CamDialogs.paintButton(cancel, false);
        MaterialButton save = new MaterialButton(context);
        save.setText(R.string.action_save);
        save.setOnClickListener(v -> save());
        bar.addView(save, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        CamDialogs.paintButton(save, true);
        return layout;
    }

    private GradientDrawable pill(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(10));
        return shape;
    }

    @SuppressLint("ViewConstructor")
    private final class FrameView extends View {

        SideViewPlacement.Rect left;
        private SideViewPlacement.Rect start;
        private SideViewFrames.Grab grab = new SideViewFrames.Grab(SideViewFrames.NO_FRAME, RearViewFrameModel.NONE);
        private boolean pinching;
        private boolean pinchMirrored;
        private float downX;
        private float downY;
        private float pinchStartSpan;
        private float pinchAnchorX;
        private float pinchAnchorY;
        private boolean originNoted;

        private final String leftLabel;
        private final String rightLabel;
        private final Paint dimPaint = new Paint();
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handleFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handleStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect textBounds = new Rect();
        private final RectF labelRect = new RectF();

        FrameView(Context context) {
            super(context);
            DisplayMetrics metrics = displayMetrics();
            left = SideViewPlacement.compute(metrics.widthPixels, metrics.heightPixels, LaneCycle.LEFT,
                    appConfig.getSideViewPlacement());
            leftLabel = context.getString(R.string.side_view_editor_left);
            rightLabel = context.getString(R.string.side_view_editor_right);
            dimPaint.setColor(DIM);
            int energy = ContextCompat.getColor(context, R.color.energy);
            strokePaint.setColor(energy);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(STROKE_DP));
            handleFill.setColor(Color.WHITE);
            handleStroke.setColor(energy);
            handleStroke.setStyle(Paint.Style.STROKE);
            handleStroke.setStrokeWidth(dp(STROKE_DP));
            labelPaint.setColor(ContextCompat.getColor(context, R.color.status_overlay_text));
            labelPaint.setTextSize(context.getResources().getDimension(R.dimen.text_caption));
            labelBackground.setColor(LABEL_BACKGROUND);
        }

        private int boundsWidth() {
            return displayMetrics().widthPixels;
        }

        private int boundsHeight() {
            return displayMetrics().heightPixels;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (!originNoted && w > 0 && h > 0) {
                originNoted = true;
                int[] origin = new int[2];
                getLocationOnScreen(origin);
                AppLog.i(TAG, "盲区画面编辑框：原点 " + origin[0] + "," + origin[1] + "，大小 " + w + "×" + h
                        + "，屏幕 " + boundsWidth() + "×" + boundsHeight());
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            SideViewPlacement.Rect l = left;
            SideViewPlacement.Rect r = SideViewFrames.right(l, boundsWidth());
            canvas.save();
            canvas.clipOutRect(l.left, l.top, l.right(), l.bottom());
            canvas.clipOutRect(r.left, r.top, r.right(), r.bottom());
            canvas.drawColor(DIM);
            canvas.restore();
            drawFrame(canvas, l);
            drawFrame(canvas, r);
            drawLabel(canvas, l, leftLabel, true);
            drawLabel(canvas, r, rightLabel, false);
        }

        private void drawFrame(Canvas canvas, SideViewPlacement.Rect f) {
            canvas.drawRect(f.left, f.top, f.right(), f.bottom(), strokePaint);
            float cx = f.left + f.width / 2f;
            float cy = f.top + f.height / 2f;
            float r = dp(HANDLE_RADIUS_DP);
            float[] xs = {f.left, cx, f.right()};
            float[] ys = {f.top, cy, f.bottom()};
            for (float hx : xs) {
                for (float hy : ys) {
                    if (hx == cx && hy == cy) {
                        continue;
                    }
                    canvas.drawCircle(hx, hy, r, handleFill);
                    canvas.drawCircle(hx, hy, r, handleStroke);
                }
            }
        }

        private void drawLabel(Canvas canvas, SideViewPlacement.Rect f, String label, boolean atLeft) {
            labelPaint.getTextBounds(label, 0, label.length(), textBounds);
            float padH = dp(14);
            float padV = dp(8);
            float labelW = textBounds.width() + 2 * padH;
            float labelH = -labelPaint.ascent() + labelPaint.descent() + 2 * padV;
            float inset = dp(HANDLE_RADIUS_DP) + dp(6);
            float x = atLeft ? f.left + inset : f.right() - inset - labelW;
            float y = f.top + inset;
            labelRect.set(x, y, x + labelW, y + labelH);
            canvas.drawRoundRect(labelRect, dp(10), dp(10), labelBackground);
            canvas.drawText(label, x + padH, y + padV - labelPaint.ascent(), labelPaint);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start = left;
                    downX = event.getX();
                    downY = event.getY();
                    pinching = false;
                    grab = SideViewFrames.hit(left, boundsWidth(), downX, downY, dp(REACH_DP));
                    return true;

                case MotionEvent.ACTION_POINTER_DOWN:
                    if (event.getPointerCount() == 2) {
                        beginPinch(event);
                    }
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (pinching && event.getPointerCount() >= 2) {
                        updatePinch(event);
                    } else if (!pinching && grab.any()) {
                        left = SideViewFrames.drag(start, grab, event.getX() - downX, event.getY() - downY,
                                boundsWidth(), boundsHeight());
                        invalidate();
                    }
                    return true;

                case MotionEvent.ACTION_POINTER_UP:
                    if (pinching) {
                        pinching = false;
                        grab = new SideViewFrames.Grab(SideViewFrames.NO_FRAME, RearViewFrameModel.NONE);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    pinching = false;
                    grab = new SideViewFrames.Grab(SideViewFrames.NO_FRAME, RearViewFrameModel.NONE);
                    return true;

                default:
                    return super.onTouchEvent(event);
            }
        }

        private void beginPinch(MotionEvent event) {
            pinching = true;
            start = left;
            pinchStartSpan = span(event);
            float focusX = (event.getX(0) + event.getX(1)) / 2f;
            float focusY = (event.getY(0) + event.getY(1)) / 2f;
            int frame = SideViewFrames.hit(left, boundsWidth(), focusX, focusY, 0).frame;
            pinchMirrored = frame == SideViewFrames.RIGHT_FRAME
                    || (frame == SideViewFrames.NO_FRAME && focusX > boundsWidth() / 2f);
            float x = pinchMirrored ? boundsWidth() - focusX : focusX;
            pinchAnchorX = clamp01((x - start.left) / Math.max(1, start.width));
            pinchAnchorY = clamp01((focusY - start.top) / Math.max(1, start.height));
        }

        private void updatePinch(MotionEvent event) {
            float span = span(event);
            if (pinchStartSpan <= 0f || span <= 0f) {
                return;
            }
            float focusX = (event.getX(0) + event.getX(1)) / 2f;
            float focusY = (event.getY(0) + event.getY(1)) / 2f;
            float x = pinchMirrored ? boundsWidth() - focusX : focusX;
            left = SideViewFrames.pinch(start, pinchAnchorX, pinchAnchorY, x, focusY, span / pinchStartSpan,
                    boundsWidth(), boundsHeight());
            invalidate();
        }

        private float span(MotionEvent event) {
            float dx = event.getX(0) - event.getX(1);
            float dy = event.getY(0) - event.getY(1);
            return (float) Math.sqrt(dx * dx + dy * dy);
        }

        private float clamp01(float value) {
            return Math.max(0f, Math.min(1f, value));
        }
    }
}
