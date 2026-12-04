/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class FastReads {

    static final long MIN_INTERVAL_MS = 20L;

    static final class Plan {
        final Set<Signal> signals;
        final long intervalMs;

        Plan(Set<Signal> signals, long intervalMs) {
            this.signals = Collections.unmodifiableSet(EnumSet.copyOf(signals));
            this.intervalMs = intervalMs;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Plan)) {
                return false;
            }
            Plan other = (Plan) o;
            return intervalMs == other.intervalMs && signals.equals(other.signals);
        }

        @Override
        public int hashCode() {
            return signals.hashCode() * 31 + (int) intervalMs;
        }

        @Override
        public String toString() {
            return signals + " every " + intervalMs + " ms";
        }
    }

    private final Map<String, Plan> users = new LinkedHashMap<>();

    Plan acquire(String who, Set<Signal> signals, long intervalMs) {
        Set<Signal> floats = EnumSet.noneOf(Signal.class);
        if (signals != null) {
            for (Signal s : signals) {
                if (s != null && s.isFloat()) {
                    floats.add(s);
                }
            }
        }
        if (floats.isEmpty()) {
            users.remove(who);
        } else {
            long interval = Math.max(MIN_INTERVAL_MS, Math.min(EcarxSource.FLOAT_POLL_MS, intervalMs));
            users.put(who, new Plan(floats, interval));
        }
        return plan();
    }

    Plan release(String who) {
        users.remove(who);
        return plan();
    }

    Plan plan() {
        if (users.isEmpty()) {
            return null;
        }
        Set<Signal> all = EnumSet.noneOf(Signal.class);
        long interval = Long.MAX_VALUE;
        for (Plan p : users.values()) {
            all.addAll(p.signals);
            interval = Math.min(interval, p.intervalMs);
        }
        return new Plan(all, interval);
    }

    List<String> names() {
        return new ArrayList<>(users.keySet());
    }
}
