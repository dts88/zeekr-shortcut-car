/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;

final class SideViewFade {

    interface Target {
        void setFade(float alpha);
    }

    private final Target target;
    private ValueAnimator animator;

    SideViewFade(Target target) {
        this.target = target;
    }

    void start(long durationMs) {
        if (animator != null) {
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(1f, 0f);
        a.setDuration(Math.max(0L, durationMs));
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(v -> target.setFade((Float) v.getAnimatedValue()));
        animator = a;
        a.start();
    }

    void restore() {
        stop();
        target.setFade(1f);
    }

    void stop() {
        ValueAnimator a = animator;
        animator = null;
        if (a != null) {
            a.cancel();
        }
    }

    boolean isFading() {
        return animator != null;
    }
}
