/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

final class MinimumOn {

    private final long holdMs;
    private boolean ever;
    private long lastOnMs;

    MinimumOn(long holdMs) {
        this.holdMs = holdMs;
    }

    Boolean update(long nowMs, Boolean on) {
        if (Boolean.TRUE.equals(on)) {
            ever = true;
            lastOnMs = nowMs;
            return Boolean.TRUE;
        }
        if (ever && nowMs - lastOnMs < holdMs) {
            return Boolean.TRUE;
        }
        return on;
    }
}
