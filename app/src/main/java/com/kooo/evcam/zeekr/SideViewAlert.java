/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class SideViewAlert {

    public static final int NONE = 0;
    public static final int CAUTION = 1;
    public static final int WARNING = 2;
    public static final int CAUTION_BLINK = 3;

    static final int YELLOW = 0xFFFFD54F;
    static final int RED = 0xFFF0555A;
    static final long BLINK_HALF_MS = 250L;
    static final int DIM_ALPHA = 0x59;

    private SideViewAlert() {
    }

    public static int level(SideViewDecision.Input in, int lane) {
        if (SideViewDecision.doorWarningLit(in, lane)) {
            return WARNING;
        }
        if (SideViewDecision.blindSpotLit(in, lane)) {
            return SideViewDecision.signalsToward(in, lane) ? CAUTION_BLINK : CAUTION;
        }
        return NONE;
    }

    static boolean blinks(int level) {
        return level == WARNING || level == CAUTION_BLINK;
    }

    static int color(int level, boolean bright) {
        int color = level == WARNING ? RED : level == CAUTION || level == CAUTION_BLINK ? YELLOW : 0;
        if (color == 0 || bright || !blinks(level)) {
            return color;
        }
        return (color & 0x00FFFFFF) | (DIM_ALPHA << 24);
    }

    static float hudStrokePx(int width, int height) {
        return Math.max(4f, Math.round(Math.min(width, height) * 0.04f));
    }
}
