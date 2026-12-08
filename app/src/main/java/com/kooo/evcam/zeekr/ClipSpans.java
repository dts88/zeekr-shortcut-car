/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class ClipSpans {

    static final long TOLERANCE_MS = 2_000L;
    static final long LIMIT_MS = 15 * 60_000L;

    static final class Timed {
        final String path;
        final long startEpochMs;
        final long modifiedMs;

        Timed(String path, long startEpochMs, long modifiedMs) {
            this.path = path;
            this.startEpochMs = startEpochMs;
            this.modifiedMs = modifiedMs;
        }
    }

    private ClipSpans() {
    }

    static Map<String, Long> known(List<Timed> lane) {
        List<Timed> sorted = new ArrayList<>(lane);
        Collections.sort(sorted, (a, b) -> Long.compare(a.startEpochMs, b.startEpochMs));
        Map<String, Long> out = new HashMap<>();
        for (int i = 0; i + 1 < sorted.size(); i++) {
            Timed clip = sorted.get(i);
            Timed next = sorted.get(i + 1);
            long byTime = clip.modifiedMs - clip.startEpochMs;
            long toNext = next.startEpochMs - clip.startEpochMs;
            if (clip.modifiedMs <= 0 || byTime <= 0 || byTime > LIMIT_MS || toNext <= 0) {
                continue;
            }
            long sealedBeforeNext = next.startEpochMs - clip.modifiedMs;
            if (sealedBeforeNext < -TOLERANCE_MS) {
                continue;
            }
            out.put(clip.path, sealedBeforeNext <= TOLERANCE_MS ? toNext : byTime);
        }
        return out;
    }
}
