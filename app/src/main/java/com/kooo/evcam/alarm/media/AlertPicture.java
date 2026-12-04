/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.media;

import android.graphics.Bitmap;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.zeekr.FisheyeCorrector;

import java.io.ByteArrayOutputStream;

public final class AlertPicture {

    public static final int COLUMNS = 2;
    public static final int ROWS = 2;

    private static final String TAG = "AlertPicture";

    private AlertPicture() {
    }

    public static Bitmap straighten(Bitmap grid, boolean straighten, float fovDegrees,
                                    String projection) {
        if (!straighten || grid == null || grid.isRecycled()) {
            return grid;
        }
        try {
            return FisheyeCorrector.correctGrid(grid, COLUMNS, ROWS, fovDegrees, projection);
        } catch (RuntimeException | OutOfMemoryError e) {
            AppLog.w(TAG, "straighten failed, sending the picture as it is: " + e);
            return grid;
        }
    }

    public static byte[] jpegUnder(Bitmap bitmap, int maxBytes) {
        if (bitmap == null || bitmap.isRecycled()) {
            return null;
        }
        int budget = maxBytes > 0 ? maxBytes : PictureBudget.ALERT_BYTES;
        for (int step = 0; step < PictureBudget.steps(); step++) {
            float[] plan = PictureBudget.step(step);
            if (plan == null) {
                break;
            }
            float scale = plan[0];
            int quality = (int) plan[1];
            Bitmap source = bitmap;
            Bitmap scaled = null;
            if (PictureBudget.shrinks(scale)) {
                int width = Math.max(1, Math.round(bitmap.getWidth() * scale));
                int height = Math.max(1, Math.round(bitmap.getHeight() * scale));
                scaled = Bitmap.createScaledBitmap(bitmap, width, height, true);
                source = scaled;
            }
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                source.compress(Bitmap.CompressFormat.JPEG, quality, bytes);
                byte[] encoded = bytes.toByteArray();
                if (PictureBudget.fits(encoded.length, budget)) {
                    return encoded;
                }
            } finally {
                if (scaled != null && scaled != bitmap && !scaled.isRecycled()) {
                    scaled.recycle();
                }
            }
        }
        return null;
    }

    public static Bitmap stamped(Bitmap source, String text) {
        if (source == null || source.isRecycled()) {
            return null;
        }
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= 0 || height <= 0) {
            return null;
        }
        try {
            Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(out);
            canvas.drawBitmap(source, 0f, 0f, null);
            if (text == null || text.isEmpty()) {
                return out;
            }
            float margin = width * 0.02f;
            float size = height * 0.035f;
            android.graphics.Paint paint = new android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            paint.setTextSize(size);
            float baseline = height - margin;
            float offset = Math.max(1f, size * 0.08f);
            android.graphics.Paint shadow = new android.graphics.Paint(paint);
            shadow.setColor(android.graphics.Color.argb(220, 0, 0, 0));
            canvas.drawText(text, margin + offset, baseline + offset, shadow);
            paint.setColor(android.graphics.Color.WHITE);
            canvas.drawText(text, margin, baseline, paint);
            return out;
        } catch (RuntimeException | OutOfMemoryError e) {
            AppLog.w(TAG, "could not stamp the moment onto the picture: " + e);
            return null;
        }
    }
}
