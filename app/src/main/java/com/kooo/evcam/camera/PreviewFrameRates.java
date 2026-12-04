/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class PreviewFrameRates {

    private static final Map<String, FrameRateMeter> METERS = new ConcurrentHashMap<>();

    private PreviewFrameRates() {
    }

    public static void onFrame(String cameraKey) {
        if (cameraKey == null) {
            return;
        }
        FrameRateMeter meter = METERS.get(cameraKey);
        if (meter == null) {
            meter = new FrameRateMeter();
            METERS.put(cameraKey, meter);
        }
        meter.onFrame(android.os.SystemClock.elapsedRealtime());
    }

    public static float fps(String cameraKey) {
        FrameRateMeter meter = METERS.get(cameraKey);
        return meter == null ? 0f : meter.fps();
    }

    public static long totalFrames(String cameraKey) {
        FrameRateMeter meter = METERS.get(cameraKey);
        return meter == null ? 0L : meter.totalFrames();
    }

    public static String describe() {
        if (METERS.isEmpty()) {
            return "没有任何一路在出帧（主界面没打开过，或相机没起来）";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, FrameRateMeter> entry : METERS.entrySet()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            FrameRateMeter meter = entry.getValue();
            sb.append(String.format(Locale.US, "  %-6s %s   累计 %d 帧",
                    entry.getKey(), meter, meter.totalFrames()));
        }
        return sb.toString();
    }

    public static void reset() {
        METERS.clear();
    }
}
