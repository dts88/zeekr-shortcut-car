/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public final class FastReadings {

    private static final FastReadings EMPTY = new FastReadings(new EnumMap<>(Signal.class), 0L, 0L);

    private final Map<Signal, Float> values;
    public final long atMs;
    public final long version;

    FastReadings(Map<Signal, Float> values, long atMs, long version) {
        this.values = Collections.unmodifiableMap(new EnumMap<>(values));
        this.atMs = atMs;
        this.version = version;
    }

    public static FastReadings empty() {
        return EMPTY;
    }

    public Float number(Signal signal) {
        return values.get(signal);
    }

    public long ageMs(long nowMs) {
        return atMs <= 0L ? -1L : Math.max(0L, nowMs - atMs);
    }
}
