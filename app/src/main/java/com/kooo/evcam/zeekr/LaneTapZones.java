/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class LaneTapZones {

    private LaneTapZones() {
    }

    public static int laneAt(float x, float y, int width, int height, MirrorViews views) {
        if (width <= 0 || height <= 0) {
            return -1;
        }
        if (views.twoViews()) {
            return y < height / 2f ? upper(views) : LaneCycle.REAR;
        }
        float u = x / width;
        float v = y / height;
        boolean belowMain = v > u;
        boolean belowAnti = v > 1f - u;
        if (!belowMain && !belowAnti) {
            return LaneCycle.FRONT;
        }
        if (belowMain && belowAnti) {
            return LaneCycle.REAR;
        }
        return belowMain ? LaneCycle.LEFT : LaneCycle.RIGHT;
    }

    public static float[] outline(int lane, int width, int height, MirrorViews views) {
        float cx = width / 2f;
        float cy = height / 2f;
        if (views.twoViews()) {
            return lane == LaneCycle.REAR
                    ? new float[]{0f, cy, width, cy, width, height, 0f, height}
                    : new float[]{0f, 0f, width, 0f, width, cy, 0f, cy};
        }
        switch (lane) {
            case LaneCycle.REAR:
                return new float[]{0f, height, width, height, cx, cy};
            case LaneCycle.LEFT:
                return new float[]{0f, 0f, 0f, height, cx, cy};
            case LaneCycle.RIGHT:
                return new float[]{width, 0f, width, height, cx, cy};
            default:
                return new float[]{0f, 0f, width, 0f, cx, cy};
        }
    }

    private static int upper(MirrorViews views) {
        return views == MirrorViews.REAR_CABIN ? LaneCycle.CABIN_REAR : LaneCycle.FRONT;
    }
}
