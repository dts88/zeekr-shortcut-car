/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

final class RecordRetries {

    interface Due {
        void retry(String lane);
    }

    interface Timer {
        void after(long delayMs, Runnable task);
    }

    private static final class Refusal {
        int count;
        long retryAt;
    }

    private final Due due;
    private final Timer timer;
    private final LongSupplier clock;
    private final Map<String, Refusal> refusals = new HashMap<>();
    private int generation;

    RecordRetries(Due due, Timer timer, LongSupplier clock) {
        this.due = due;
        this.timer = timer;
        this.clock = clock;
    }

    int refuse(String lane) {
        Refusal refusal = refusals.get(lane);
        if (refusal == null) {
            refusal = new Refusal();
            refusals.put(lane, refusal);
        }
        refusal.count++;
        long after = ChannelRules.recordRetryAfter(refusal.count);
        if (after > 0) {
            refusal.retryAt = clock.getAsLong() + after;
            final int gen = generation;
            timer.after(after, () -> {
                if (gen == generation) {
                    due.retry(lane);
                }
            });
        }
        return refusal.count;
    }

    boolean refused(String lane) {
        Refusal refusal = refusals.get(lane);
        return refusal != null && (untilGone(refusal) || clock.getAsLong() < refusal.retryAt);
    }

    boolean refusedUntilGone(String lane) {
        Refusal refusal = refusals.get(lane);
        return refusal != null && untilGone(refusal);
    }

    private static boolean untilGone(Refusal refusal) {
        return ChannelRules.recordRetryAfter(refusal.count) == 0;
    }

    void joined(String lane) {
        refusals.remove(lane);
    }

    boolean cameraGone(String lane) {
        return refusals.remove(lane) != null;
    }

    List<String> lift(Collection<String> lanes) {
        List<String> lifted = new ArrayList<>();
        for (String lane : new ArrayList<>(refusals.keySet())) {
            if ((lanes == null || lanes.contains(lane)) && refusedUntilGone(lane)) {
                refusals.remove(lane);
                lifted.add(lane);
            }
        }
        return lifted;
    }

    void clear() {
        refusals.clear();
        generation++;
    }
}
