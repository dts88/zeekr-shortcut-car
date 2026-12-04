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
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;

public final class RowFlash {

    private RowFlash() {
    }

    public static void play(View row) {
        Context context = row.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable mark = new GradientDrawable();
        mark.setCornerRadius(context.getResources().getDimension(R.dimen.corner_radius));
        mark.setColor(ContextCompat.getColor(context, R.color.energy_quiet));
        mark.setStroke(Math.round(3 * density), ContextCompat.getColor(context, R.color.energy));
        mark.setBounds(0, 0, row.getWidth(), row.getHeight());
        row.getOverlay().add(mark);

        if (!MotionPolicy.decorative(context)) {
            mark.setAlpha(110);
            row.postDelayed(() -> row.getOverlay().remove(mark), Motion.FLASH * 3);
            return;
        }
        ValueAnimator blink = ValueAnimator.ofInt(0, 130, 0, 130, 0);
        blink.setDuration(Motion.FLASH * 4);
        blink.setInterpolator(Motion.standard());
        blink.addUpdateListener(animation -> {
            mark.setAlpha((Integer) animation.getAnimatedValue());
            row.invalidate();
        });
        blink.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                row.getOverlay().remove(mark);
            }
        });
        blink.start();
    }
}
