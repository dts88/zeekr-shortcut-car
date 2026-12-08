/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class TargetBitrate {

    public static final int MAX = 24_000_000;

    public static final int MIN_H264 = 1_500_000;
    public static final int MIN_HEVC = 1_000_000;

    private TargetBitrate() {
    }

    public static int compute(int qualityLevel, int width, int height,
                              int frameRate, boolean hevc) {
        if (width <= 0 || height <= 0 || frameRate <= 0) {
            return hevc ? MIN_HEVC : MIN_H264;
        }
        double bpp = baseBitsPerPixel(qualityLevel);

        long pixels = (long) width * height;
        if (pixels > 2_073_600L) {
            bpp *= 0.85;
        } else if (pixels > 921_600L) {
            bpp *= 0.90;
        }

        if (hevc) {
            bpp *= 0.55;
        }

        long bitrate = (long) ((double) width * height * frameRate * bpp);
        bitrate = Math.min(bitrate, MAX);
        bitrate = Math.max(bitrate, hevc ? MIN_HEVC : MIN_H264);
        return (int) (((bitrate + 50_000) / 100_000) * 100_000);
    }

    private static double baseBitsPerPixel(int qualityLevel) {
        switch (qualityLevel) {
            case 0:
                return 0.035;
            case 1:
                return 0.070;
            case 3:
                return 0.260;
            case 2:
            default:
                return 0.130;
        }
    }

    public static String format(int bitrate) {
        if (bitrate >= 1_000_000) {
            return String.format(java.util.Locale.US, "%.1f Mbps", bitrate / 1_000_000f);
        }
        return (bitrate / 1000) + " Kbps";
    }
}
