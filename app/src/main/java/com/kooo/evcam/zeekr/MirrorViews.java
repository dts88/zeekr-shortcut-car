/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public enum MirrorViews {

    FOUR("four"),
    FRONT_REAR("front_rear"),
    REAR_CABIN("rear_cabin");

    public final String key;

    MirrorViews(String key) {
        this.key = key;
    }

    public static MirrorViews fromKey(String key) {
        if (key != null) {
            for (MirrorViews views : values()) {
                if (views.key.equals(key)) {
                    return views;
                }
            }
        }
        return FOUR;
    }

    public boolean twoViews() {
        return this != FOUR;
    }
}
