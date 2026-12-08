/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class CameraSlots {

    public static final String SURROUND = "surround";
    public static final String CABIN_FRONT = "cabinfront";
    public static final String CABIN_REAR = "cabinrear";

    public static final String KEY_SURROUND = "front";
    public static final String KEY_CABIN_FRONT = "back";
    public static final String KEY_CABIN_REAR = "left";
    public static final String KEY_FOURTH = "right";

    private CameraSlots() {
    }

    public static String suffixFor(String cameraKey) {
        if (KEY_SURROUND.equals(cameraKey)) {
            return SURROUND;
        }
        if (KEY_CABIN_FRONT.equals(cameraKey)) {
            return CABIN_FRONT;
        }
        if (KEY_CABIN_REAR.equals(cameraKey)) {
            return CABIN_REAR;
        }
        return cameraKey;
    }

    public static String keyForSuffix(String suffix) {
        if (SURROUND.equals(suffix) || KEY_SURROUND.equals(suffix)) {
            return KEY_SURROUND;
        }
        if (CABIN_FRONT.equals(suffix) || KEY_CABIN_FRONT.equals(suffix)) {
            return KEY_CABIN_FRONT;
        }
        if (CABIN_REAR.equals(suffix) || KEY_CABIN_REAR.equals(suffix)) {
            return KEY_CABIN_REAR;
        }
        return suffix;
    }

    public static String canonical(String suffix) {
        return suffixFor(keyForSuffix(suffix));
    }

    private static final String[] OPEN_ORDER = {KEY_SURROUND, KEY_CABIN_REAR, KEY_CABIN_FRONT};

    public static java.util.List<String> openOrder(java.util.Collection<String> keys) {
        java.util.List<String> order = new java.util.ArrayList<>();
        for (String key : OPEN_ORDER) {
            if (keys.contains(key)) {
                order.add(key);
            }
        }
        for (String key : keys) {
            if (!order.contains(key)) {
                order.add(key);
            }
        }
        return order;
    }

    public static java.util.List<String> closeOrder(java.util.Collection<String> keys) {
        return openOrder(keys);
    }

    public static boolean isLegacySuffix(String suffix) {
        return KEY_SURROUND.equals(suffix)
                || KEY_CABIN_FRONT.equals(suffix)
                || KEY_CABIN_REAR.equals(suffix);
    }
}
