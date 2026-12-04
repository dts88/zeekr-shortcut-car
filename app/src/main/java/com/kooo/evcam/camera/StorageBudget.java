/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class StorageBudget {

    private static final long SECONDS_PER_HOUR = 3600L;

    private StorageBudget() {
    }

    public static long bytesPerHour(int... bitsPerSecond) {
        long total = 0;
        if (bitsPerSecond != null) {
            for (int bits : bitsPerSecond) {
                if (bits > 0) {
                    total += bits;
                }
            }
        }
        return total / 8L * SECONDS_PER_HOUR;
    }

    public static float gigabytesPerHour(long bytesPerHour) {
        return bytesPerHour / 1_000_000_000f;
    }

    public static float hours(long freeBytes, long bytesPerHour) {
        if (freeBytes <= 0 || bytesPerHour <= 0) {
            return 0f;
        }
        return (float) freeBytes / bytesPerHour;
    }
}
