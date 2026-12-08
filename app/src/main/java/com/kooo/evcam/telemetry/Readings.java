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

public final class Readings {

    private static final Readings EMPTY = new Readings(new EnumMap<>(Signal.class), 0);

    private final Map<Signal, Object> values;
    public final long version;

    Readings(Map<Signal, Object> values, long version) {
        this.values = Collections.unmodifiableMap(new EnumMap<>(values));
        this.version = version;
    }

    public static Readings empty() {
        return EMPTY;
    }

    public Object get(Signal signal) {
        return values.get(signal);
    }

    public Boolean bool(Signal signal) {
        Object v = values.get(signal);
        return v instanceof Boolean ? (Boolean) v : null;
    }

    public Float number(Signal signal) {
        Object v = values.get(signal);
        return v instanceof Float ? (Float) v : null;
    }

    public Integer code(Signal signal) {
        Object v = values.get(signal);
        return v instanceof Integer ? (Integer) v : null;
    }

    public String text(Signal signal) {
        Object v = values.get(signal);
        return v instanceof String ? (String) v : null;
    }

    public Readings usableOnly() {
        Map<Signal, Object> kept = new EnumMap<>(Signal.class);
        for (Map.Entry<Signal, Object> e : values.entrySet()) {
            if (e.getKey().usable()) {
                kept.put(e.getKey(), e.getValue());
            }
        }
        return new Readings(kept, version);
    }

    public Readings usableOr(java.util.Set<String> ticked) {
        Map<Signal, Object> kept = new EnumMap<>(Signal.class);
        for (Map.Entry<Signal, Object> e : values.entrySet()) {
            if (e.getKey().usable() || ticked.contains(e.getKey().name())) {
                kept.put(e.getKey(), e.getValue());
            }
        }
        return new Readings(kept, version);
    }

    public int knownCount() {
        return values.size();
    }

    public String describe() {
        StringBuilder sb = new StringBuilder();
        for (Signal s : Signal.values()) {
            if (!s.viaCarInterface()) {
                continue;
            }
            Object v = values.get(s);
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(s.name().toLowerCase(java.util.Locale.US)).append('=');
            if (v == null) {
                sb.append('?');
            } else if (v instanceof Boolean) {
                sb.append((Boolean) v ? '1' : '0');
            } else if (v instanceof Float) {
                sb.append(String.format(java.util.Locale.US, "%.2f", (Float) v));
            } else if (v instanceof Integer) {
                sb.append(Integer.toHexString((Integer) v));
            } else {
                sb.append(v);
            }
        }
        return sb.toString();
    }
}
