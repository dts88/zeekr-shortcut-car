/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class HudPicture {

    public static final int MIN_SIZE_PX = 48;
    public static final float TONE_PIVOT = 153f;

    private HudPicture() {
    }

    public static final class Rect {
        public final int left;
        public final int top;
        public final int width;
        public final int height;

        Rect(int left, int top, int width, int height) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }
    }

    public static Rect place(int hudWidth, int hudHeight, int heightPercent, int shapePercent,
                             int edgePercent, int verticalPercent, boolean rightSide) {
        int height = Math.round(hudHeight * heightPercent / 100f);
        height = Math.max(Math.min(MIN_SIZE_PX, hudHeight), Math.min(height, hudHeight));
        int width = Math.round(height * shapePercent / 100f);
        width = Math.max(Math.min(MIN_SIZE_PX, hudWidth), Math.min(width, hudWidth));
        int fromEdge = Math.round(Math.max(0, hudWidth - width) * clampPercent(edgePercent) / 100f);
        int left = rightSide ? hudWidth - width - fromEdge : fromEdge;
        int top = Math.round(Math.max(0, hudHeight - height) * clampPercent(verticalPercent) / 100f);
        return new Rect(left, top, width, height);
    }

    public static boolean toneIsIdentity(int contrastPercent) {
        return contrastPercent == 100;
    }

    public static float[] toneMatrix(int contrastPercent) {
        float k = contrastPercent / 100f;
        float offset = (1f - k) * TONE_PIVOT;
        return new float[]{
                k, 0, 0, 0, offset,
                0, k, 0, 0, offset,
                0, 0, k, 0, offset,
                0, 0, 0, 1, 0,
        };
    }

    public static float tone(int contrastPercent, float grey) {
        float k = contrastPercent / 100f;
        return Math.max(0f, Math.min(255f, k * grey + (1f - k) * TONE_PIVOT));
    }

    public static float opacity(int opacityPercent, int nightPercent, boolean night) {
        float base = opacityPercent / 100f;
        return night ? base * nightPercent / 100f : base;
    }

    public static float fadePx(int percent, int width, int height) {
        if (percent <= 0 || width <= 0 || height <= 0) {
            return 0f;
        }
        float shorter = Math.min(width, height);
        return Math.min(shorter / 2f, shorter * percent / 100f);
    }

    private static int clampPercent(int percent) {
        return Math.max(0, Math.min(100, percent));
    }
}
