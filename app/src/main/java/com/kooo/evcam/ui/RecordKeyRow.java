/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import com.kooo.evcam.R;

public class RecordKeyRow extends ViewGroup {

    public interface OnSplitListener {
        void onSplit(float split);
    }

    static final long ENTER_DELAY_MS = Motion.SLOW;
    static final long ENTER_MS = Motion.SLOW;
    static final long LEAVE_MS = 2 * Motion.MEDIUM;

    private View record;
    private View key;
    private final int gutter;
    private float split;
    private boolean open;
    private int keyWidth;
    @Nullable
    private ValueAnimator animator;
    @Nullable
    private OnSplitListener listener;

    public RecordKeyRow(Context context) {
        this(context, null);
    }

    public RecordKeyRow(Context context, AttributeSet attrs) {
        super(context, attrs);
        gutter = getResources().getDimensionPixelSize(R.dimen.gutter);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        record = getChildAt(0);
        key = getChildAt(1);
        applySplit(0f);
    }

    public void setOnSplitListener(@Nullable OnSplitListener listener) {
        this.listener = listener;
    }

    public float split() {
        return split;
    }

    public boolean isOpen() {
        return open;
    }

    public void splitTo(boolean open, boolean animate) {
        if (this.open == open && (animator != null || split == (open ? 1f : 0f))) {
            return;
        }
        this.open = open;
        cancel();
        float target = open ? 1f : 0f;
        if (!animate || !isLaidOut() || !MotionPolicy.decorative(getContext())) {
            applySplit(target);
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(split, target);
        a.setDuration(Math.max(1, Math.round((open ? ENTER_MS : LEAVE_MS) * Math.abs(target - split))));
        a.setStartDelay(open && split == 0f ? ENTER_DELAY_MS : 0);
        a.setInterpolator(Motion.standard());
        a.addUpdateListener(v -> applySplit((float) v.getAnimatedValue()));
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (animator == animation) {
                    animator = null;
                }
            }
        });
        animator = a;
        a.start();
    }

    private void cancel() {
        if (animator != null) {
            ValueAnimator running = animator;
            animator = null;
            running.cancel();
        }
    }

    private void applySplit(float value) {
        split = Math.max(0f, Math.min(1f, value));
        if (key != null) {
            key.setVisibility(split > 0f ? VISIBLE : GONE);
            key.setAlpha(split);
            placeKey();
        }
        if (listener != null) {
            listener.onSplit(split);
        }
        requestLayout();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE && (open || split > 0f)) {
            open = false;
            cancel();
            applySplit(0f);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancel();
        super.onDetachedFromWindow();
    }

    static int widestKey(int rowWidth, int gutter) {
        return Math.max(0, Math.round((rowWidth - gutter) / 4f));
    }

    static int recordWidth(int rowWidth, int gutter, int keyWidth, float split) {
        return rowWidth - Math.round(split * (keyWidth + gutter));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int exactHeight = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        keyWidth = 0;
        if (key != null && key.getVisibility() != GONE) {
            int cap = widestKey(width, gutter);
            int wanted = key.getLayoutParams().width;
            key.measure(wanted > 0 ? MeasureSpec.makeMeasureSpec(Math.min(wanted, cap), MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST), exactHeight);
            keyWidth = key.getMeasuredWidth();
        }
        if (record != null) {
            record.measure(MeasureSpec.makeMeasureSpec(recordWidth(width, gutter, keyWidth, split), MeasureSpec.EXACTLY),
                    exactHeight);
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int height = b - t;
        if (record != null) {
            record.layout(0, 0, recordWidth(width, gutter, keyWidth, split), height);
        }
        if (key != null && key.getVisibility() != GONE) {
            key.layout(width - keyWidth, 0, width, height);
            placeKey();
        }
    }

    private void placeKey() {
        if (key != null && keyWidth > 0) {
            key.setTranslationX((1f - split) * (keyWidth + gutter));
        }
    }
}
