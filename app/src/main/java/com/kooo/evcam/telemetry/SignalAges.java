/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SignalAges {

    private static final Map<Signal, Long> CHANGED_AT = new ConcurrentHashMap<>();

    private SignalAges() {
    }

    public static void changed(Signal signal, Object before, Object after, long nowMs) {
        if (signal != null && before != null && after != null && !before.equals(after)) {
            CHANGED_AT.put(signal, nowMs);
        }
    }

    public static long ageMs(Signal signal, long nowMs) {
        Long at = signal == null ? null : CHANGED_AT.get(signal);
        return at == null ? -1 : Math.max(0, nowMs - at);
    }

    static void clear() {
        CHANGED_AT.clear();
    }
}
