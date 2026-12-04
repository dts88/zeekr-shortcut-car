/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.hardware.camera2.CameraCharacteristics;
import android.util.Range;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CameraCapabilities {

    private static final Map<String, Integer> MAX_FPS = new ConcurrentHashMap<>();
    private static final Map<String, int[][]> FPS_RANGES = new ConcurrentHashMap<>();
    private static final Map<String, CameraCharacteristics> CHARACTERISTICS = new ConcurrentHashMap<>();

    private CameraCapabilities() {
    }

    public static void record(String cameraId, CameraCharacteristics characteristics) {
        if (cameraId == null || characteristics == null) {
            return;
        }
        CHARACTERISTICS.put(cameraId, characteristics);
        Range<Integer>[] ranges =
                characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null || ranges.length == 0) {
            return;
        }
        int highest = 0;
        for (Range<Integer> range : ranges) {
            if (range != null && range.getUpper() != null) {
                highest = Math.max(highest, range.getUpper());
            }
        }
        if (highest > 0) {
            MAX_FPS.put(cameraId, highest);
        }
        int[][] pairs = new int[ranges.length][2];
        for (int i = 0; i < ranges.length; i++) {
            pairs[i][0] = ranges[i] == null || ranges[i].getLower() == null ? 0 : ranges[i].getLower();
            pairs[i][1] = ranges[i] == null || ranges[i].getUpper() == null ? 0 : ranges[i].getUpper();
        }
        FPS_RANGES.put(cameraId, pairs);
    }

    public static CameraCharacteristics characteristics(String cameraId) {
        return cameraId == null ? null : CHARACTERISTICS.get(cameraId);
    }

    public static int[][] fpsRanges(String cameraId) {
        return cameraId == null ? null : FPS_RANGES.get(cameraId);
    }

    public static int declaredMaxFps() {
        int highest = 0;
        for (Integer value : MAX_FPS.values()) {
            if (value != null) {
                highest = Math.max(highest, value);
            }
        }
        return highest;
    }

    public static boolean hasDeclaredFps() {
        return declaredMaxFps() > 0;
    }

    public static void reset() {
        MAX_FPS.clear();
        FPS_RANGES.clear();
        CHARACTERISTICS.clear();
    }
}
