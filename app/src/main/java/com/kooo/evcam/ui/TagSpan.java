/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;

public final class TagSpan extends ReplacementSpan {

    private final float textSize;
    private final int textColor;
    private final int strokeColor;
    private final float gap;
    private final float padding;
    private final float stroke;
    private final Paint tagPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    private TagSpan(Context context) {
        TypedArray array = context.obtainStyledAttributes(R.style.TextAppearance_Cam_Micro,
                new int[] {android.R.attr.textSize});
        textSize = array.getDimension(0, 0f);
        array.recycle();
        textColor = ContextCompat.getColor(context, R.color.text_secondary);
        strokeColor = ContextCompat.getColor(context, R.color.text_tertiary);
        float density = context.getResources().getDisplayMetrics().density;
        gap = 10 * density;
        padding = 10 * density;
        stroke = Math.max(1f, density);
    }

    public static CharSequence append(Context context, CharSequence name, int tagRes) {
        SpannableStringBuilder out = new SpannableStringBuilder(name == null ? "" : name);
        int start = out.length();
        out.append(context.getString(tagRes));
        out.setSpan(new TagSpan(context), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return out;
    }

    @Override
    public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
        tagPaint.set(paint);
        tagPaint.setTextSize(textSize);
        tagPaint.setFakeBoldText(false);
        return Math.round(gap + padding * 2 + tagPaint.measureText(text, start, end));
    }

    @Override
    public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                     @NonNull Paint paint) {
        tagPaint.set(paint);
        tagPaint.setTextSize(textSize);
        tagPaint.setFakeBoldText(false);
        float width = tagPaint.measureText(text, start, end);
        Paint.FontMetrics metrics = tagPaint.getFontMetrics();
        float height = (metrics.descent - metrics.ascent) + 4 * stroke;
        float middle = (top + bottom) / 2f;
        box.set(x + gap, middle - height / 2f, x + gap + padding * 2 + width, middle + height / 2f);
        tagPaint.setStyle(Paint.Style.STROKE);
        tagPaint.setStrokeWidth(stroke);
        tagPaint.setColor(strokeColor);
        canvas.drawRoundRect(box, height / 2f, height / 2f, tagPaint);
        tagPaint.setStyle(Paint.Style.FILL);
        tagPaint.setColor(textColor);
        canvas.drawText(text, start, end, box.left + padding, middle - (metrics.ascent + metrics.descent) / 2f, tagPaint);
    }
}
