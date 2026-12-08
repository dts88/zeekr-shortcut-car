/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import com.kooo.evcam.zeekr.CompositeStreamGeometry;

public final class EncodeSize {

    public static final int MAX_SIDE = 4096;

    public final int width;
    public final int height;

    public final boolean grid;

    public final int infoBar;

    private EncodeSize(int width, int height, boolean grid) {
        this(width, height, grid, 0);
    }

    private EncodeSize(int width, int height, boolean grid, int infoBar) {
        this.width = width;
        this.height = height;
        this.grid = grid;
        this.infoBar = infoBar;
    }

    public EncodeSize withInfoBar(int barHeight) {
        if (barHeight <= 0 || width <= 0 || height <= 0) {
            return this;
        }
        int bar = even(barHeight);
        int w = width;
        int h = height;
        if (h + bar > MAX_SIDE) {
            float scale = (float) (MAX_SIDE - bar) / h;
            w = even((int) (w * scale));
            h = even((int) (h * scale));
        }
        return new EncodeSize(w, h + bar, grid, bar);
    }

    public int contentHeight() {
        return height - infoBar;
    }

    public static EncodeSize forSource(int sourceWidth, int sourceHeight, boolean gridRequested) {
        return forSource(null, sourceWidth, sourceHeight, gridRequested);
    }

    public static EncodeSize forSource(String cameraId, int sourceWidth, int sourceHeight,
                                       boolean gridRequested) {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return new EncodeSize(0, 0, false);
        }
        if (gridRequested
                && CompositeStreamGeometry.looksLikeComposite(cameraId, sourceWidth, sourceHeight)) {
            CompositeStreamGeometry.Plan plan =
                    CompositeStreamGeometry.analyse(cameraId, sourceWidth, sourceHeight);
            if (plan.isComposite()) {
                CompositeStreamGeometry.Lane lane = plan.lanes[0];
                return clamp(lane.width * 2, lane.height * 2, true);
            }
        }
        return clamp(sourceWidth, sourceHeight, false);
    }

    private static EncodeSize clamp(int width, int height, boolean grid) {
        if (width <= MAX_SIDE && height <= MAX_SIDE) {
            return new EncodeSize(even(width), even(height), grid);
        }
        float scale = Math.min((float) MAX_SIDE / width, (float) MAX_SIDE / height);
        return new EncodeSize(even((int) (width * scale)), even((int) (height * scale)), grid);
    }

    private static int even(int value) {
        int result = (value / 2) * 2;
        return Math.max(2, result);
    }

    @Override
    public String toString() {
        return width + "x" + height;
    }
}
