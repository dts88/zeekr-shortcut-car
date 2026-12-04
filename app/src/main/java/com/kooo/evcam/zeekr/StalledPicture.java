/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Canvas;
import android.graphics.Paint;

final class StalledPicture {

    static final long AFTER_MS = 2500L;
    static final int SCRIM = 0xCC000000;
    static final int TEXT = 0xFFF2F2F3;

    private StalledPicture() {
    }

    static void draw(Canvas canvas, Paint scrim, Paint text, float left, float top, float width, float height,
                     String hint, float maxTextPx) {
        scrim.setColor(SCRIM);
        canvas.drawRect(left, top, left + width, top + height, scrim);
        if (hint == null || hint.isEmpty()) {
            return;
        }
        text.setColor(TEXT);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(Math.max(1f, Math.min(maxTextPx,
                Math.min(height * 0.17f, width / (hint.length() * 0.56f)))));
        Paint.FontMetrics fm = text.getFontMetrics();
        canvas.drawText(hint, left + width / 2f, top + height / 2f - (fm.ascent + fm.descent) / 2f, text);
    }
}
