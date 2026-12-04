/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

public final class ExpandGeometry {

    public final float scale;
    public final float translationX;
    public final float translationY;
    public final float clipLeft;
    public final float clipTop;
    public final float clipRight;
    public final float clipBottom;

    private ExpandGeometry(float scale, float translationX, float translationY,
                           float clipLeft, float clipTop, float clipRight, float clipBottom) {
        this.scale = scale;
        this.translationX = translationX;
        this.translationY = translationY;
        this.clipLeft = clipLeft;
        this.clipTop = clipTop;
        this.clipRight = clipRight;
        this.clipBottom = clipBottom;
    }

    public static ExpandGeometry frame(float[] laidOut, float[] shown) {
        float width = laidOut[2];
        float height = laidOut[3];
        if (width <= 0f || height <= 0f || shown[2] <= 0f || shown[3] <= 0f) {
            return new ExpandGeometry(1f, 0f, 0f, 0f, 0f, Math.max(width, 0f), Math.max(height, 0f));
        }
        float scale = Math.max(shown[2] / width, shown[3] / height);
        float clipWidth = shown[2] / scale;
        float clipHeight = shown[3] / scale;
        float clipLeft = (width - clipWidth) / 2f;
        float clipTop = (height - clipHeight) / 2f;
        float translationX = shown[0] - laidOut[0] - scale * clipLeft;
        float translationY = shown[1] - laidOut[1] - scale * clipTop;
        return new ExpandGeometry(scale, translationX, translationY,
                clipLeft, clipTop, clipLeft + clipWidth, clipTop + clipHeight);
    }

    public static float[] lerp(float[] from, float[] to, float t) {
        float[] out = new float[4];
        for (int i = 0; i < 4; i++) {
            out[i] = from[i] + (to[i] - from[i]) * t;
        }
        return out;
    }
}
