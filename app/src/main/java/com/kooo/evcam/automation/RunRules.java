/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 calvinbui - https://github.com/calvinbui
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import com.kooo.evcam.telemetry.Signal;

final class RunRules {

    static final long SETTLE_MS = 2_000L;
    static final long WINDOW_MS = 30_000L;
    static final long RETRY_MS = 3_000L;
    static final int MAX_WRITES = 3;
    static final long TICK_MS = 500L;
    static final long WATCH_MS = 1_000L;
    static final long OWN_WRITE_MS = 10_000L;

    enum Step {
        WAIT,
        ASK,
        WRITE,
        LEFT_PARK,
        TIMED_OUT,
        FAILED
    }

    private RunRules() {
    }

    static Step decide(long sinceStartMs, boolean ready, boolean parkOnly, String gear, boolean waitsAvailable,
                       boolean available, long sinceAskMs, int writes, long sinceLastWriteMs) {
        return decide(sinceStartMs, ready, parkOnly, gear, waitsAvailable, available, sinceAskMs, writes, sinceLastWriteMs,
                MAX_WRITES);
    }

    static Step decide(long sinceStartMs, boolean ready, boolean parkOnly, String gear, boolean waitsAvailable,
                       boolean available, long sinceAskMs, int writes, long sinceLastWriteMs, int maxWrites) {
        if (writes >= maxWrites) {
            return Step.FAILED;
        }
        if (parkOnly && gear != null && !"P".equals(gear)) {
            return Step.LEFT_PARK;
        }
        if (!waitsAvailable && writes == 0 && sinceStartMs > WINDOW_MS) {
            return Step.TIMED_OUT;
        }
        if (!ready || (parkOnly && gear == null)) {
            return Step.WAIT;
        }
        if (waitsAvailable && !available) {
            return sinceAskMs >= WATCH_MS ? Step.ASK : Step.WAIT;
        }
        if (writes > 0 && sinceLastWriteMs < RETRY_MS) {
            return Step.WAIT;
        }
        return Step.WRITE;
    }

    static boolean powered(Integer ignition) {
        return ignition != null && (ignition == Signal.IGNITION_ON || ignition == Signal.IGNITION_DRIVING);
    }

    static boolean startsAtProcessStart(boolean awaitingNextDrive, boolean rebooted) {
        return awaitingNextDrive || rebooted;
    }
}
