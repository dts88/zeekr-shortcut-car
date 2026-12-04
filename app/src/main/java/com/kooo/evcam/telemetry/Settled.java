/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

final class Settled {

    private final long settleMs;
    private Boolean shown;
    private boolean pending;
    private long since;

    Settled(long settleMs) {
        this.settleMs = settleMs;
    }

    Boolean update(long nowMs, Boolean raw) {
        if (raw == null || shown == null || raw.equals(shown)) {
            shown = raw;
            pending = false;
        } else if (!pending) {
            pending = true;
            since = nowMs;
        } else if (nowMs - since >= settleMs) {
            shown = raw;
            pending = false;
        }
        return shown;
    }
}
