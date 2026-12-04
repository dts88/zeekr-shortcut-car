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

final class TimelineScan {

    static final class Named {
        final String path;
        final long startEpochMs;
        final long sizeBytes;

        Named(String path, long startEpochMs, long sizeBytes) {
            this.path = path;
            this.startEpochMs = startEpochMs;
            this.sizeBytes = sizeBytes;
        }
    }

    interface Durations {
        long of(String path);
    }

    interface Sink {
        void accept(Batch batch);
    }

    interface Cancelled {
        boolean get();
    }

    interface Clock {
        long now();
    }

    static final class Batch {
        final List<RecordingTimeline.Source> composite;
        final Map<String, List<RecordingTimeline.Source>> others;
        final boolean done;

        Batch(List<RecordingTimeline.Source> composite, Map<String, List<RecordingTimeline.Source>> others,
              boolean done) {
            this.composite = composite;
            this.others = others;
            this.done = done;
        }
    }

    private TimelineScan() {
    }

    static void run(List<Named> composite, Map<String, List<Named>> others, long gapMs, long reachMs,
                    long minIntervalMs, Durations durations, Clock clock, Cancelled cancelled, Sink sink) {
        List<Named> newestFirst = new ArrayList<>(composite);
        Collections.sort(newestFirst, (a, b) -> Long.compare(b.startEpochMs, a.startEpochMs));
        Map<String, Lane> lanes = new HashMap<>();
        for (Map.Entry<String, List<Named>> entry : others.entrySet()) {
            lanes.put(entry.getKey(), new Lane(entry.getValue()));
        }

        List<RecordingTimeline.Source> closed = new ArrayList<>();
        List<RecordingTimeline.Source> open = new ArrayList<>();
        long openStart = 0L;
        long openEnd = 0L;
        boolean sent = false;
        long lastSent = 0L;

        for (Named named : newestFirst) {
            if (cancelled.get()) {
                return;
            }
            long duration = durations.of(named.path);
            if (duration <= 0) {
                continue;
            }
            long end = named.startEpochMs + duration;
            if (!open.isEmpty() && openStart - end > gapMs) {
                closed.addAll(open);
                open.clear();
                if (!readNear(lanes, openStart - reachMs, openEnd + reachMs, durations, cancelled)) {
                    return;
                }
                if (!sent || clock.now() - lastSent >= minIntervalMs) {
                    sink.accept(new Batch(new ArrayList<>(closed), snapshot(lanes), false));
                    sent = true;
                    lastSent = clock.now();
                }
            }
            if (open.isEmpty()) {
                openEnd = end;
            } else {
                openEnd = Math.max(openEnd, end);
            }
            openStart = named.startEpochMs;
            open.add(new RecordingTimeline.Source(named.path, named.startEpochMs, duration, named.sizeBytes));
        }
        closed.addAll(open);
        if (!readNear(lanes, Long.MIN_VALUE, Long.MAX_VALUE, durations, cancelled)) {
            return;
        }
        sink.accept(new Batch(new ArrayList<>(closed), snapshot(lanes), true));
    }

    private static boolean readNear(Map<String, Lane> lanes, long from, long to, Durations durations,
                                    Cancelled cancelled) {
        for (Lane lane : lanes.values()) {
            for (int i = 0; i < lane.files.size(); i++) {
                if (lane.read[i]) {
                    continue;
                }
                Named named = lane.files.get(i);
                if (named.startEpochMs < from || named.startEpochMs > to) {
                    continue;
                }
                if (cancelled.get()) {
                    return false;
                }
                lane.read[i] = true;
                long duration = durations.of(named.path);
                if (duration > 0) {
                    lane.measured.add(new RecordingTimeline.Source(named.path, named.startEpochMs, duration,
                            named.sizeBytes));
                }
            }
        }
        return true;
    }

    private static Map<String, List<RecordingTimeline.Source>> snapshot(Map<String, Lane> lanes) {
        Map<String, List<RecordingTimeline.Source>> out = new HashMap<>();
        for (Map.Entry<String, Lane> entry : lanes.entrySet()) {
            if (!entry.getValue().measured.isEmpty()) {
                out.put(entry.getKey(), new ArrayList<>(entry.getValue().measured));
            }
        }
        return out;
    }

    private static final class Lane {
        final List<Named> files;
        final boolean[] read;
        final List<RecordingTimeline.Source> measured = new ArrayList<>();

        Lane(List<Named> files) {
            this.files = files;
            this.read = new boolean[files.size()];
        }
    }
}
