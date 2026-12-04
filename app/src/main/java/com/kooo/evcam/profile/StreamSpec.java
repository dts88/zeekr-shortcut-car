/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import java.util.LinkedHashMap;
import java.util.Map;

public final class StreamSpec {

    public static final String RESOLUTION_MAX = "max";

    public static final String RESOLUTION_AUTO = "auto";

    public static final String FPS_UNLIMITED = "unlimited";

    public static final String BITRATE_AUTO = "auto";

    public static final String BITRATE_VERY_LOW = "verylow";
    public static final String BITRATE_LOW = "low";
    public static final String BITRATE_MEDIUM = "medium";
    public static final String BITRATE_HIGH = "high";

    public String resolution = RESOLUTION_AUTO;

    public String fps = FPS_UNLIMITED;

    public String bitrate = BITRATE_AUTO;

    public String codec = "auto";

    public int segmentMinutes;

    public boolean grid = true;

    public int jpegQuality = 95;

    public static StreamSpec preview(String resolution) {
        StreamSpec spec = new StreamSpec();
        spec.resolution = resolution;
        return spec;
    }

    public static StreamSpec record(String resolution, String fps, String bitrate,
                                    String codec, int segmentMinutes) {
        StreamSpec spec = new StreamSpec();
        spec.resolution = resolution;
        spec.fps = fps;
        spec.bitrate = bitrate;
        spec.codec = codec;
        spec.segmentMinutes = segmentMinutes;
        return spec;
    }

    public static StreamSpec photo(String resolution, int jpegQuality) {
        StreamSpec spec = new StreamSpec();
        spec.resolution = resolution;
        spec.jpegQuality = jpegQuality;
        return spec;
    }

    public Map<String, String> toMap() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("resolution", resolution);
        out.put("fps", fps);
        out.put("bitrate", bitrate);
        out.put("codec", codec);
        out.put("segmentMinutes", String.valueOf(segmentMinutes));
        out.put("grid", String.valueOf(grid));
        out.put("jpegQuality", String.valueOf(jpegQuality));
        return out;
    }

    public static StreamSpec fromMap(Map<String, String> values) {
        StreamSpec spec = new StreamSpec();
        if (values == null) {
            return spec;
        }
        spec.resolution = text(values, "resolution", RESOLUTION_AUTO);
        spec.fps = text(values, "fps", FPS_UNLIMITED);
        spec.bitrate = text(values, "bitrate", BITRATE_AUTO);
        spec.codec = text(values, "codec", "auto");
        spec.segmentMinutes = number(values, "segmentMinutes", 0);
        spec.grid = !"false".equals(values.get("grid"));
        spec.jpegQuality = number(values, "jpegQuality", 95);
        return spec;
    }

    private static String text(Map<String, String> values, String key, String fallback) {
        String value = values.get(key);
        return value == null || value.isEmpty() ? fallback : value;
    }

    private static int number(Map<String, String> values, String key, int fallback) {
        try {
            String value = values.get(key);
            return value == null || value.isEmpty() ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public String toString() {
        return "分辨率=" + resolution + " 帧率=" + fps + " 码率=" + bitrate
                + " 编码=" + codec + " 分段=" + segmentMinutes + "分钟"
                + " 排列=" + (grid ? "四宫格" : "原始长条");
    }
}
