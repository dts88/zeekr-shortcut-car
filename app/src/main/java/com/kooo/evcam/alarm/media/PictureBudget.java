/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.media;

public final class PictureBudget {

    public static final int ALERT_BYTES = 100 * 1024;

    static final int[] QUALITIES = {70, 60, 50, 45};

    static final float[] SCALES = {1.0f, 0.85f, 0.7f};

    static final float MIN_SCALE = 0.7f;

    private PictureBudget() {
    }

    public static float[] step(int step) {
        if (step < 0 || step >= SCALES.length * QUALITIES.length) {
            return null;
        }
        int scale = step / QUALITIES.length;
        int quality = step % QUALITIES.length;
        return new float[] {SCALES[scale], QUALITIES[quality]};
    }

    public static int steps() {
        return SCALES.length * QUALITIES.length;
    }

    public static boolean fits(long bytes, int maxBytes) {
        return bytes > 0 && bytes <= maxBytes;
    }

    public static boolean shrinks(float scale) {
        return scale < 1.0f;
    }

    public static String size(long bytes) {
        if (bytes <= 0) {
            return "0 kB";
        }
        long kb = (bytes + 1023) / 1024;
        if (kb < 1024) {
            return kb + " kB";
        }
        long tenths = (bytes * 10 + 512 * 1024) / (1024 * 1024);
        return (tenths / 10) + "." + (tenths % 10) + " MB";
    }
}
