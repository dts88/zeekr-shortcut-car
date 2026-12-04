/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

public final class PushedValue {

    private static final PushedValue EMPTY = new PushedValue(Float.NaN, 0L, 0L, -1f);

    public final float value;
    public final long atMs;
    public final long count;
    public final float everyMs;

    PushedValue(float value, long atMs, long count, float everyMs) {
        this.value = value;
        this.atMs = atMs;
        this.count = count;
        this.everyMs = everyMs;
    }

    PushedValue next(float newValue, long newAtMs) {
        float every = everyMs;
        long gap = newAtMs - atMs;
        if (count > 0L && gap > 0L && gap < 500L) {
            every = every < 0f ? gap : every + (gap - every) * 0.1f;
        }
        return new PushedValue(newValue, newAtMs, count + 1, every);
    }

    public static PushedValue empty() {
        return EMPTY;
    }
}
