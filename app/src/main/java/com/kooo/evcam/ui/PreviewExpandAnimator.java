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
import android.graphics.Rect;
import android.view.View;
import android.view.ViewTreeObserver;

public final class PreviewExpandAnimator {

    private static final long DURATION_MS = Motion.SLOW;

    private final Rect clip = new Rect();
    private ValueAnimator running;
    private int generation;

    public static float[] screenRect(View view) {
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        return new float[]{at[0], at[1], view.getWidth(), view.getHeight()};
    }

    public void grow(View view, float[] from) {
        finishNow();
        if (view == null || from == null || !MotionPolicy.decorative(view.getContext())) {
            return;
        }
        final int mine = generation;
        final ViewTreeObserver observer = view.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (observer.isAlive()) {
                    observer.removeOnPreDrawListener(this);
                } else {
                    view.getViewTreeObserver().removeOnPreDrawListener(this);
                }
                if (mine == generation) {
                    float[] to = screenRect(view);
                    start(view, to, from, to, null);
                }
                return true;
            }
        });
    }

    public void shrink(View view, float[] to, Runnable onEnd) {
        finishNow();
        if (view == null || to == null || !MotionPolicy.decorative(view.getContext())) {
            if (onEnd != null) {
                onEnd.run();
            }
            return;
        }
        float[] from = screenRect(view);
        start(view, from, from, to, onEnd);
    }

    public void finishNow() {
        generation++;
        ValueAnimator animator = running;
        running = null;
        if (animator != null) {
            animator.end();
        }
    }

    private void start(View view, float[] laidOut, float[] from, float[] to, Runnable onEnd) {
        view.setPivotX(0f);
        view.setPivotY(0f);
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(Motion.standard());
        animator.addUpdateListener(animation -> apply(view, laidOut,
                ExpandGeometry.lerp(from, to, (float) animation.getAnimatedValue())));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (running == animation) {
                    running = null;
                }
                reset(view);
                if (onEnd != null) {
                    onEnd.run();
                }
            }
        });
        apply(view, laidOut, from);
        running = animator;
        animator.start();
    }

    private void apply(View view, float[] laidOut, float[] shown) {
        ExpandGeometry frame = ExpandGeometry.frame(laidOut, shown);
        view.setScaleX(frame.scale);
        view.setScaleY(frame.scale);
        view.setTranslationX(frame.translationX);
        view.setTranslationY(frame.translationY);
        clip.set(Math.round(frame.clipLeft), Math.round(frame.clipTop),
                Math.round(frame.clipRight), Math.round(frame.clipBottom));
        view.setClipBounds(clip);
    }

    private static void reset(View view) {
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
        view.setClipBounds(null);
    }
}
