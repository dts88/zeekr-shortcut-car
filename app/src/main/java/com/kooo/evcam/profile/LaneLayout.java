/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class LaneLayout {

    public int laneIndex = -1;

    public float x;
    public float y;

    public float width = 1f;
    public float height = 1f;

    public int rotation;

    public boolean mirrored;

    public float cropTop;
    public float cropBottom;
    public float cropLeft;
    public float cropRight;

    public float scaleX = 1f;
    public float scaleY = 1f;
    public float translateX;
    public float translateY;

    public String fit = FIT;

    public String fitCorrected = FILL;

    public static final String FIT = "fit";
    public static final String FILL = "fill";

    public static String normaliseFit(String value) {
        return FILL.equals(value) ? FILL : FIT;
    }

    public static String normaliseFitCorrected(String value) {
        return FIT.equals(value) ? FIT : FILL;
    }

    public static LaneLayout cell(int laneIndex, float x, float y, float width, float height) {
        LaneLayout layout = new LaneLayout();
        layout.laneIndex = laneIndex;
        layout.x = x;
        layout.y = y;
        layout.width = width;
        layout.height = height;
        return layout;
    }

    public Map<String, String> toMap() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("laneIndex", String.valueOf(laneIndex));
        out.put("x", fraction(x));
        out.put("y", fraction(y));
        out.put("width", fraction(width));
        out.put("height", fraction(height));
        out.put("rotation", String.valueOf(rotation));
        out.put("mirrored", String.valueOf(mirrored));
        out.put("cropTop", fraction(cropTop));
        out.put("cropBottom", fraction(cropBottom));
        out.put("cropLeft", fraction(cropLeft));
        out.put("cropRight", fraction(cropRight));
        out.put("scaleX", fraction(scaleX));
        out.put("scaleY", fraction(scaleY));
        out.put("translateX", fraction(translateX));
        out.put("translateY", fraction(translateY));
        out.put("fit", fit);
        out.put("fitCorrected", fitCorrected);
        return out;
    }

    public static LaneLayout fromMap(Map<String, String> values) {
        LaneLayout layout = new LaneLayout();
        if (values == null) {
            return layout;
        }
        layout.laneIndex = integer(values, "laneIndex", -1);
        layout.x = decimal(values, "x", 0f);
        layout.y = decimal(values, "y", 0f);
        layout.width = decimal(values, "width", 1f);
        layout.height = decimal(values, "height", 1f);
        layout.rotation = integer(values, "rotation", 0);
        layout.mirrored = Boolean.parseBoolean(values.get("mirrored"));
        layout.cropTop = decimal(values, "cropTop", 0f);
        layout.cropBottom = decimal(values, "cropBottom", 0f);
        layout.cropLeft = decimal(values, "cropLeft", 0f);
        layout.cropRight = decimal(values, "cropRight", 0f);
        layout.scaleX = decimal(values, "scaleX", 1f);
        layout.scaleY = decimal(values, "scaleY", 1f);
        layout.translateX = decimal(values, "translateX", 0f);
        layout.translateY = decimal(values, "translateY", 0f);
        layout.fit = normaliseFit(values.get("fit"));
        layout.fitCorrected = normaliseFitCorrected(values.get("fitCorrected"));
        return layout;
    }

    private static String fraction(float value) {
        return String.format(Locale.US, "%.4f", value);
    }

    private static float decimal(Map<String, String> values, String key, float fallback) {
        try {
            String value = values.get(key);
            return value == null || value.isEmpty() ? fallback : Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int integer(Map<String, String> values, String key, int fallback) {
        try {
            String value = values.get(key);
            return value == null || value.isEmpty() ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "lane%d (%.2f,%.2f) %.2fx%.2f%s%s",
                laneIndex, x, y, width, height,
                rotation != 0 ? " 旋转" + rotation : "",
                mirrored ? " 镜像" : "")
                + (scaleX != 1f || scaleY != 1f
                        ? String.format(Locale.US, " 缩放%.2fx%.2f", scaleX, scaleY) : "")
                + (translateX != 0f || translateY != 0f
                        ? String.format(Locale.US, " 平移%.2f,%.2f", translateX, translateY) : "")
                + (cropTop != 0f || cropBottom != 0f || cropLeft != 0f || cropRight != 0f
                        ? String.format(Locale.US, " 裁切%.2f/%.2f/%.2f/%.2f",
                                cropTop, cropBottom, cropLeft, cropRight) : "");
    }
}
