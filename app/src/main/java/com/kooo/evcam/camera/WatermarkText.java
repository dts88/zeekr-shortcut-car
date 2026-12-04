/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class WatermarkText {

    private static final String SEP = "  ";

    private WatermarkText() {
    }

    public static String brandLine(String appName, String version, String plate) {
        StringBuilder sb = new StringBuilder();
        sb.append(appName == null ? "" : appName);
        if (version != null && !version.isEmpty()) {
            sb.append(" v").append(version);
        }
        if (plate != null && !plate.isEmpty()) {
            sb.append(SEP).append(plate);
        }
        return sb.toString().trim();
    }

    public static String photoSpecLine(int width, int height) {
        if (width <= 0 || height <= 0) {
            return "";
        }
        return width + "x" + height;
    }

    public static java.util.List<String> photoLines(String brandLine, String time,
                                                    int width, int height, boolean withTime) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (brandLine != null && !brandLine.isEmpty()) {
            lines.add(brandLine);
        }
        if (withTime) {
            if (time != null && !time.isEmpty()) {
                lines.add(time);
            }
            String spec = photoSpecLine(width, height);
            if (!spec.isEmpty()) {
                lines.add(spec);
            }
        }
        return lines;
    }
}
