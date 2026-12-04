/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class StallRules {

    public static final long MIRROR_STALL_MS = 1500L;

    public static final long ENCODER_STALL_MS = 3000L;

    public static final long WRITER_STALL_MS = 3000L;

    public static final long LOOPER_STALL_MS = 1000L;

    public static final long ARM_GRACE_MS = 4000L;

    public static final long REST_AFTER_DARK_MS = ChannelRules.HOLD_MS;

    public static final int MAX_REPORTS_PER_HOUR = 6;

    static final long HOUR_MS = 60L * 60L * 1000L;

    private StallRules() {
    }

    public enum Transition { NONE, STALLED, RECOVERED }

    public static final class State {
        private boolean stalled;
        private long stalledSinceMs;

        public boolean isStalled() {
            return stalled;
        }

        public long stalledSinceMs() {
            return stalledSinceMs;
        }
    }

    public static Transition step(State state, boolean watched, long ageMs, long thresholdMs, long nowMs) {
        boolean late = watched && ageMs > thresholdMs;
        if (late && !state.stalled) {
            state.stalled = true;
            state.stalledSinceMs = nowMs - ageMs;
            return Transition.STALLED;
        }
        if (!late && state.stalled) {
            state.stalled = false;
            return Transition.RECOVERED;
        }
        return Transition.NONE;
    }

    public static boolean rests(boolean dark, long darkForMs, boolean busy) {
        return dark && !busy && (darkForMs < 0 || darkForMs >= REST_AFTER_DARK_MS);
    }

    public static final class Budget {
        private final long[] stamps = new long[MAX_REPORTS_PER_HOUR];
        private int used;
        private int next;

        public boolean tryTake(long nowMs) {
            int recent = 0;
            for (int i = 0; i < used; i++) {
                if (nowMs - stamps[i] < HOUR_MS) {
                    recent++;
                }
            }
            if (recent >= stamps.length) {
                return false;
            }
            stamps[next] = nowMs;
            next = (next + 1) % stamps.length;
            used = Math.min(used + 1, stamps.length);
            return true;
        }
    }
}
