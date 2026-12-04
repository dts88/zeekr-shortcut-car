/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class LaneOrientation {

    public static final boolean CROP_SUPPORTED = false;

    public final float cropTop;
    public final float cropBottom;
    public final float cropLeft;
    public final float cropRight;

    public final float scaleX;
    public final float scaleY;

    public final float translateX;
    public final float translateY;

    private LaneOrientation(float cropTop, float cropBottom, float cropLeft, float cropRight,
                            float scaleX, float scaleY, float translateX, float translateY) {
        this.cropTop = cropTop;
        this.cropBottom = cropBottom;
        this.cropLeft = cropLeft;
        this.cropRight = cropRight;
        this.scaleX = scaleX;
        this.scaleY = scaleY;
        this.translateX = translateX;
        this.translateY = translateY;
    }

    public static int normalise(int rotation) {
        int turns = Math.round(((rotation % 360) + 360) % 360 / 90f) % 4;
        return turns * 90;
    }

    public static boolean quarterTurn(int rotation) {
        int normalised = normalise(rotation);
        return normalised == 90 || normalised == 270;
    }

    public static LaneOrientation sourceSpace(int rotation,
                                              float cropTop, float cropBottom,
                                              float cropLeft, float cropRight,
                                              float scaleX, float scaleY,
                                              float translateX, float translateY) {
        switch (normalise(rotation)) {
            case 90:
                return new LaneOrientation(cropRight, cropLeft, cropTop, cropBottom,
                        scaleY, scaleX, translateY, -translateX);
            case 180:
                return new LaneOrientation(cropBottom, cropTop, cropRight, cropLeft,
                        scaleX, scaleY, -translateX, -translateY);
            case 270:
                return new LaneOrientation(cropLeft, cropRight, cropBottom, cropTop,
                        scaleY, scaleX, -translateY, translateX);
            default:
                return new LaneOrientation(cropTop, cropBottom, cropLeft, cropRight,
                        scaleX, scaleY, translateX, translateY);
        }
    }
}
