/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;

public class SegmentedBar extends LinearLayout {

    public interface OnPick {
        void pick(String value);
    }

    private String[] values = new String[0];
    private OnPick onPick;

    public SegmentedBar(Context context) {
        this(context, null);
    }

    public SegmentedBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setBackgroundResource(R.drawable.bg_segment_track);
        int pad = dp(3);
        setPadding(pad, pad, pad, pad);
    }

    public void bind(String[] labels, String[] values, String current, OnPick onPick) {
        if (labels == null || values == null || labels.length != values.length) {
            throw new IllegalArgumentException("labels and values must pair up");
        }
        this.values = values;
        this.onPick = onPick;
        int chosen = -1;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                chosen = i;
            }
        }
        SegmentThumb.on(this).show(this, labels, chosen, true);
        removeAllViews();
        for (int i = 0; i < labels.length; i++) {
            addView(segment(labels[i], values[i], values[i].equals(current)));
        }
    }

    private TextView segment(String label, String value, boolean active) {
        TextView view = new TextView(getContext());
        LayoutParams params = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        view.setLayoutParams(params);
        view.setGravity(Gravity.CENTER);
        int padV = dp(13);
        view.setPadding(dp(6), padV, dp(6), padV);
        view.setMaxLines(1);
        view.setText(label);
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimension(R.dimen.text_body));
        view.setTextColor(ContextCompat.getColor(getContext(),
                active ? R.color.on_energy : R.color.text_primary));
        view.setOnClickListener(v -> {
            if (onPick != null) {
                onPick.pick(value);
            }
        });
        return view;
    }

    public boolean has(String value) {
        for (String candidate : values) {
            if (candidate.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
