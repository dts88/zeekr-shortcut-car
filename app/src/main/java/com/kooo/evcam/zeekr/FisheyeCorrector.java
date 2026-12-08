/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Bitmap;

import com.kooo.evcam.AppLog;

public final class FisheyeCorrector {

    private static final String TAG = "FisheyeCorrector";


    private FisheyeCorrector() {
    }

    public static Bitmap correctGrid(Bitmap source, int columns, int rows,
                                     float fovDegrees, String projection) {
        if (source == null || source.isRecycled() || columns < 1 || rows < 1) {
            return source;
        }
        int cellWidth = source.getWidth() / columns;
        int cellHeight = source.getHeight() / rows;
        if (cellWidth < 2 || cellHeight < 2) {
            return source;
        }
        if (columns > 1 || rows > 1) {
            float ratio = (float) cellWidth / cellHeight;
            if (ratio < 0.96f || ratio > 1.04f) {
                AppLog.i(TAG, "这张图的格子是 " + cellWidth + "x" + cellHeight
                        + "，不是方的，按整张处理，不做校正");
                return source;
            }
        }

        Bitmap corrected;
        int[] cell;
        int[] remapped;
        try {
            corrected = Bitmap.createBitmap(source.getWidth(), source.getHeight(),
                    Bitmap.Config.ARGB_8888);
            cell = new int[cellWidth * cellHeight];
            remapped = new int[cellWidth * cellHeight];
        } catch (OutOfMemoryError e) {
            AppLog.w(TAG, "校正用的缓冲申请不下来，原图照旧: " + e);
            return source;
        }

        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                try {
                    source.getPixels(cell, 0, cellWidth,
                            column * cellWidth, row * cellHeight, cellWidth, cellHeight);
                    remapCell(cell, remapped, cellWidth, cellHeight, fovDegrees, projection);
                    corrected.setPixels(remapped, 0, cellWidth,
                            column * cellWidth, row * cellHeight, cellWidth, cellHeight);
                } catch (Exception e) {
                    AppLog.w(TAG, "第 " + row + "," + column + " 格校正失败: " + e);
                }
            }
        }
        return corrected;
    }

    private static void remapCell(int[] cell, int[] out, int width, int height,
                                  float fovDegrees, String projection) {
        float[] point = new float[2];
        int index = 0;
        for (int y = 0; y < height; y++) {
            float v = (y + 0.5f) / height;
            for (int x = 0; x < width; x++, index++) {
                float u = (x + 0.5f) / width;
                FisheyeProjection.sourcePoint(u, v, fovDegrees, projection, point, 0);
                out[index] = sample(cell, width, height,
                        point[0] * width - 0.5f, point[1] * height - 0.5f);
            }
        }
    }

    private static int sample(int[] cell, int width, int height, float x, float y) {
        if (x < 0f) {
            x = 0f;
        } else if (x > width - 1) {
            x = width - 1;
        }
        if (y < 0f) {
            y = 0f;
        } else if (y > height - 1) {
            y = height - 1;
        }
        int left = (int) x;
        int top = (int) y;
        int right = Math.min(left + 1, width - 1);
        int bottom = Math.min(top + 1, height - 1);
        float fx = x - left;
        float fy = y - top;

        int topLeft = cell[top * width + left];
        int topRight = cell[top * width + right];
        int bottomLeft = cell[bottom * width + left];
        int bottomRight = cell[bottom * width + right];

        float wTopLeft = (1f - fx) * (1f - fy);
        float wTopRight = fx * (1f - fy);
        float wBottomLeft = (1f - fx) * fy;
        float wBottomRight = fx * fy;

        int alpha = blend(topLeft, topRight, bottomLeft, bottomRight,
                wTopLeft, wTopRight, wBottomLeft, wBottomRight, 24);
        int red = blend(topLeft, topRight, bottomLeft, bottomRight,
                wTopLeft, wTopRight, wBottomLeft, wBottomRight, 16);
        int green = blend(topLeft, topRight, bottomLeft, bottomRight,
                wTopLeft, wTopRight, wBottomLeft, wBottomRight, 8);
        int blue = blend(topLeft, topRight, bottomLeft, bottomRight,
                wTopLeft, wTopRight, wBottomLeft, wBottomRight, 0);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static int blend(int topLeft, int topRight, int bottomLeft, int bottomRight,
                             float wTopLeft, float wTopRight, float wBottomLeft,
                             float wBottomRight, int shift) {
        float value = ((topLeft >>> shift) & 0xFF) * wTopLeft
                + ((topRight >>> shift) & 0xFF) * wTopRight
                + ((bottomLeft >>> shift) & 0xFF) * wBottomLeft
                + ((bottomRight >>> shift) & 0xFF) * wBottomRight;
        int rounded = (int) (value + 0.5f);
        return rounded < 0 ? 0 : Math.min(rounded, 255);
    }
}
