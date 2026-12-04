/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;

public class LockedRangeStrip extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint locked = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long[] ranges = new long[0];
    private long total = 1;

    public LockedRangeStrip(Context context) {
        this(context, null);
    }

    public LockedRangeStrip(Context context, AttributeSet attrs) {
        super(context, attrs);
        track.setColor(ContextCompat.getColor(context, R.color.line));
        locked.setColor(ContextCompat.getColor(context, R.color.locked));
    }

    public void alignTo(View seekBar) {
        setPadding(seekBar.getPaddingLeft(), 0, seekBar.getPaddingRight(), 0);
    }

    public void setRanges(long[] ranges, long total) {
        this.ranges = ranges != null ? ranges : new long[0];
        this.total = Math.max(1, total);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float left = getPaddingLeft();
        float width = getWidth() - getPaddingLeft() - getPaddingRight();
        float height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float radius = height / 2f;
        canvas.drawRoundRect(left, 0, left + width, height, radius, radius, track);
        for (int i = 0; i + 1 < ranges.length; i += 2) {
            float x0 = left + width * clamp(ranges[i]) / total;
            float x1 = left + width * clamp(ranges[i + 1]) / total;
            if (x1 - x0 < height) {
                x1 = Math.min(left + width, x0 + height);
            }
            canvas.drawRoundRect(x0, 0, x1, height, radius, radius, locked);
        }
    }

    private long clamp(long ms) {
        return Math.max(0, Math.min(ms, total));
    }
}
