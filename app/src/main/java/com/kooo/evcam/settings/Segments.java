/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;
import com.kooo.evcam.ui.SegmentThumb;

final class Segments {

    interface OnPick {
        void pick(int index);
    }

    private static final int SEGMENT_HEIGHT_DP = 46;
    private static final int SEGMENT_MIN_WIDTH_DP = 96;
    private static final int SEGMENT_PADDING_DP = 18;
    private static final float DISABLED_ALPHA = 0.38f;

    private Segments() {
    }

    static void fill(ViewGroup track, CharSequence[] labels, int chosen, boolean enabled, OnPick onPick) {
        fill(track, labels, chosen, enabled, null, onPick);
    }

    static void fill(ViewGroup track, CharSequence[] labels, int chosen, boolean enabled, boolean[] usable,
                     OnPick onPick) {
        SegmentThumb.on(track).show(track, labels, chosen, enabled);
        track.removeAllViews();
        Context context = track.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean on = enabled && (usable == null || i >= usable.length || usable[i]);
            TextView view = segment(context, density, labels[i], i == chosen, on);
            if (on) {
                view.setOnClickListener(v -> {
                    if (index != chosen) {
                        onPick.pick(index);
                    }
                });
            }
            track.addView(view);
        }
    }

    private static TextView segment(Context context, float density, CharSequence label, boolean chosen,
                                    boolean enabled) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setGravity(Gravity.CENTER);
        view.setTextAppearance(R.style.TextAppearance_Cam_Caption);
        view.setTextColor(ContextCompat.getColor(context,
                chosen ? R.color.on_energy : R.color.text_secondary));
        int padding = Math.round(SEGMENT_PADDING_DP * density);
        view.setPadding(padding, 0, padding, 0);
        view.setMinWidth(Math.round(SEGMENT_MIN_WIDTH_DP * density));
        view.setEnabled(enabled);
        if (!enabled) {
            view.setAlpha(DISABLED_ALPHA);
        }
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(SEGMENT_HEIGHT_DP * density)));
        return view;
    }
}
