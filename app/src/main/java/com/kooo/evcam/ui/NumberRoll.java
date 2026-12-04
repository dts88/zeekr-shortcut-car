/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.widget.TextView;

public final class NumberRoll {

    private static final long OUT_MS = Motion.FAST * 2 / 5;
    private static final long IN_MS = Motion.FAST - OUT_MS;
    private static final float DISTANCE_RATIO = 0.6f;

    private NumberRoll() {
    }

    public static void set(TextView view, CharSequence next) {
        if (view == null) {
            return;
        }
        CharSequence target = next == null ? "" : next;
        CharSequence current = view.getText();
        if (current != null && current.toString().contentEquals(target)) {
            return;
        }

        view.animate().cancel();
        view.setAlpha(1f);
        view.setTranslationY(0f);

        if (!MotionPolicy.decorative(view.getContext())) {
            view.setText(target);
            return;
        }

        float distance = view.getTextSize() * DISTANCE_RATIO;
        view.animate()
                .alpha(0f)
                .translationY(-distance)
                .setDuration(OUT_MS)
                .setInterpolator(Motion.exit())
                .withEndAction(() -> {
                    view.setText(target);
                    view.setTranslationY(distance);
                    view.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setDuration(IN_MS)
                            .setInterpolator(Motion.enter())
                            .start();
                })
                .start();
    }
}
