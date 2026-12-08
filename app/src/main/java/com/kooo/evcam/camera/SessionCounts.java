/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SessionCounts {

    public enum Kind {
        NOT_CONFIGURED,
        FRAMED,
        HAL_HOLDING,
        STARVING,
        LATE_START,
        HAL_FAILING
    }

    public static final class Snapshot {
        public final long configuredAt;
        public final long repeatingAt;
        public final long starts;
        public final long results;
        public final long failures;
        public final long firstFailAt;
        public final int firstFailReason;
        public final long firstFailFrame;
        public final Map<String, Long> lost;

        Snapshot(long configuredAt, long repeatingAt, long starts, long results, long failures, long firstFailAt,
                 int firstFailReason, long firstFailFrame, Map<String, Long> lost) {
            this.configuredAt = configuredAt;
            this.repeatingAt = repeatingAt;
            this.starts = starts;
            this.results = results;
            this.failures = failures;
            this.firstFailAt = firstFailAt;
            this.firstFailReason = firstFailReason;
            this.firstFailFrame = firstFailFrame;
            this.lost = Collections.unmodifiableMap(new LinkedHashMap<>(lost));
        }

        public long lostTotal() {
            long total = 0;
            for (long n : lost.values()) {
                total += n;
            }
            return total;
        }

        public Kind kind() {
            return classify(configuredAt != 0, starts, results, failures, lostTotal());
        }

        @Override
        public String toString() {
            return kind() + " starts=" + starts + " results=" + results + " failures=" + failures + " lost=" + lost;
        }
    }

    public static Kind classify(boolean configured, long starts, long results, long failures, long lost) {
        if (!configured) {
            return Kind.NOT_CONFIGURED;
        }
        if (results > 0) {
            return Kind.FRAMED;
        }
        if (starts > 0) {
            return lost > 0 ? Kind.STARVING : Kind.LATE_START;
        }
        if (failures <= 1 && lost == 0) {
            return Kind.HAL_HOLDING;
        }
        return Kind.HAL_FAILING;
    }

    static final Snapshot NONE = new Snapshot(0, 0, 0, 0, 0, 0, -1, -1, Collections.<String, Long>emptyMap());

    private long configuredAt;
    private long repeatingAt;
    private long starts;
    private long results;
    private long failures;
    private long firstFailAt;
    private int firstFailReason = -1;
    private long firstFailFrame = -1;
    private final Map<String, Long> lost = new LinkedHashMap<>();

    synchronized void clear() {
        reset(0);
    }

    synchronized void reset(long configuredAtUptime) {
        configuredAt = configuredAtUptime;
        repeatingAt = 0;
        starts = 0;
        results = 0;
        failures = 0;
        firstFailAt = 0;
        firstFailReason = -1;
        firstFailFrame = -1;
        lost.clear();
    }

    synchronized void repeating(long atUptime) {
        if (repeatingAt == 0) {
            repeatingAt = atUptime;
        }
    }

    synchronized void started() {
        starts++;
    }

    synchronized void completed() {
        results++;
    }

    synchronized void failed(long atUptime, int reason, long frameNumber) {
        if (failures == 0) {
            firstFailAt = atUptime;
            firstFailReason = reason;
            firstFailFrame = frameNumber;
        }
        failures++;
    }

    synchronized void lost(String target) {
        String key = target == null ? "?" : target;
        Long n = lost.get(key);
        lost.put(key, n == null ? 1L : n + 1);
    }

    synchronized Snapshot snapshot() {
        return new Snapshot(configuredAt, repeatingAt, starts, results, failures, firstFailAt, firstFailReason,
                firstFailFrame, lost);
    }
}
