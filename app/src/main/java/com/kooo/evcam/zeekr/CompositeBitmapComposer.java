/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import com.kooo.evcam.AppLog;

public final class CompositeBitmapComposer {

    private static final String TAG = "CompositeBitmapComposer";

    private CompositeBitmapComposer() {
    }

    public static Bitmap toGrid(String cameraId, Bitmap source, int[] order) {
        if (source == null || source.isRecycled()) {
            return source;
        }

        int srcWidth = source.getWidth();
        int srcHeight = source.getHeight();
        if (!CompositeStreamGeometry.looksLikeComposite(cameraId, srcWidth, srcHeight)) {
            return source;
        }

        CompositeStreamGeometry.Plan plan =
                CompositeStreamGeometry.analyse(cameraId, srcWidth, srcHeight);
        if (!plan.isComposite() || plan.laneCount() < CompositeStreamGeometry.LANE_COUNT) {
            return source;
        }

        int[] cellOrder = {0, 1, 2, 3};
        if (order != null && order.length == CompositeStreamGeometry.LANE_COUNT) {
            cellOrder = order;
        }

        CompositeStreamGeometry.Lane first = plan.lane(0);
        int outWidth = first.width * 2;
        int outHeight = first.height * 2;
        if (outWidth <= 0 || outHeight <= 0) {
            return source;
        }

        Bitmap grid;
        try {
            grid = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            AppLog.e(TAG, "内存不足，无法生成 " + outWidth + "x" + outHeight
                    + " 四宫格图，保存原图");
            return source;
        }

        Canvas canvas = new Canvas(grid);
        canvas.drawColor(0xFF000000);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

        Rect srcRect = new Rect();
        Rect dstRect = new Rect();
        for (int cell = 0; cell < CompositeStreamGeometry.LANE_COUNT; cell++) {
            int laneIndex = cellOrder[cell];
            if (laneIndex < 0 || laneIndex >= plan.laneCount()) {
                continue;
            }
            CompositeStreamGeometry.Lane l = plan.lane(laneIndex);

            srcRect.set(l.x, l.y, l.x + l.width, l.y + l.height);
            int cellWidth = outWidth / 2;
            int cellHeight = outHeight / 2;
            int left = (cell % 2) * cellWidth;
            int top = (cell / 2) * cellHeight;
            dstRect.set(left, top, left + cellWidth, top + cellHeight);

            canvas.drawBitmap(source, srcRect, dstRect, paint);
        }

        AppLog.d(TAG, "照片已重排为四宫格: " + srcWidth + "x" + srcHeight
                + " -> " + outWidth + "x" + outHeight);
        return grid;
    }
}
