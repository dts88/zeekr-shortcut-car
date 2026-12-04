/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Canvas;
import android.graphics.Matrix;

public final class FisheyeMesh {

    public static final float TILE_PX = 50f;
    public static final int MIN_DIVISIONS = 8;
    public static final int MAX_DIVISIONS = 24;

    public interface Painter {
        void paint(Canvas canvas);
    }

    private float fovDegrees = FisheyeProjection.PHOTO_FOV_DEGREES;
    private String projection = FisheyeProjection.PROJECTION_RECTILINEAR;

    private int divisions;
    private float[] grid = new float[0];
    private final float[] point = new float[2];
    private final float[] source = new float[8];
    private final float[] dest = new float[8];
    private Matrix matrix;

    public void setCorrection(float fovDegrees, String projection) {
        this.projection = projection == null ? FisheyeProjection.PROJECTION_RECTILINEAR : projection;
        this.fovDegrees = FisheyeProjection.clampFov(fovDegrees, this.projection);
    }

    public float fovDegrees() {
        return fovDegrees;
    }

    public String projection() {
        return projection;
    }

    public static int divisionsFor(float displayedPx) {
        int wanted = Math.round(displayedPx / TILE_PX);
        return Math.max(MIN_DIVISIONS, Math.min(MAX_DIVISIONS, wanted));
    }

    public void prepare(int divisions,
                        float laneLeft, float laneTop, float laneWidth, float laneHeight,
                        float windowLeft, float windowTop, float windowWidth, float windowHeight) {
        this.divisions = Math.max(1, divisions);
        int side = this.divisions + 1;
        if (grid.length != side * side * 2) {
            grid = new float[side * side * 2];
        }
        int index = 0;
        for (int row = 0; row < side; row++) {
            float v = windowTop + windowHeight * row / this.divisions;
            for (int column = 0; column < side; column++) {
                float u = windowLeft + windowWidth * column / this.divisions;
                FisheyeProjection.sourcePoint(u, v, fovDegrees, projection, point, 0);
                grid[index++] = laneLeft + point[0] * laneWidth;
                grid[index++] = laneTop + point[1] * laneHeight;
            }
        }
    }

    public interface SourceMap {
        void map(float u, float v, float[] out);
    }

    public void prepare(int divisions, float laneLeft, float laneTop, float laneWidth, float laneHeight,
                        SourceMap map) {
        this.divisions = Math.max(1, divisions);
        int side = this.divisions + 1;
        if (grid.length != side * side * 2) {
            grid = new float[side * side * 2];
        }
        int index = 0;
        for (int row = 0; row < side; row++) {
            float v = (float) row / this.divisions;
            for (int column = 0; column < side; column++) {
                float u = (float) column / this.divisions;
                map.map(u, v, point);
                grid[index++] = laneLeft + point[0] * laneWidth;
                grid[index++] = laneTop + point[1] * laneHeight;
            }
        }
    }

    public int divisions() {
        return divisions;
    }

    public float sourceX(int row, int column) {
        return grid[(row * (divisions + 1) + column) * 2];
    }

    public float sourceY(int row, int column) {
        return grid[(row * (divisions + 1) + column) * 2 + 1];
    }

    public int draw(Canvas canvas, float targetLeft, float targetTop,
                    float targetWidth, float targetHeight, Painter painter) {
        if (matrix == null) {
            matrix = new Matrix();
        }
        int drawn = 0;
        for (int row = 0; row < divisions; row++) {
            float top = targetTop + targetHeight * row / divisions;
            float bottom = targetTop + targetHeight * (row + 1) / divisions;
            for (int column = 0; column < divisions; column++) {
                float left = targetLeft + targetWidth * column / divisions;
                float right = targetLeft + targetWidth * (column + 1) / divisions;

                dest[0] = left;  dest[1] = top;
                dest[2] = right; dest[3] = top;
                dest[4] = right; dest[5] = bottom;
                dest[6] = left;  dest[7] = bottom;
                source[0] = sourceX(row, column);         source[1] = sourceY(row, column);
                source[2] = sourceX(row, column + 1);     source[3] = sourceY(row, column + 1);
                source[4] = sourceX(row + 1, column + 1); source[5] = sourceY(row + 1, column + 1);
                source[6] = sourceX(row + 1, column);     source[7] = sourceY(row + 1, column);

                matrix.reset();
                if (!matrix.setPolyToPoly(source, 0, dest, 0, 4)) {
                    continue;
                }
                int save = canvas.save();
                canvas.clipRect(left, top, right, bottom);
                canvas.concat(matrix);
                painter.paint(canvas);
                canvas.restoreToCount(save);
                drawn++;
            }
        }
        return drawn;
    }
}
