/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.storage;

import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.camera.CodecVideoRecorder;
import com.kooo.evcam.camera.MultiCameraManager;
import com.kooo.evcam.camera.StoragePlan;
import com.kooo.evcam.zeekr.RecordingTimeline;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class LockWindow {

    public static final long BEFORE_MS = 10_000L;
    public static final long AFTER_MS = 10_000L;
    public static final long HAZARD_BEFORE_MS = 60_000L;
    public static final long SLACK_MS = MultiCameraManager.TIMESTAMP_CACHE_DURATION_MS + 1_000L;
    public static final long SECOND_PASS_DELAY_MS = SLACK_MS + CodecVideoRecorder.MAX_FILE_LAG_MS + 1_000L;
    public static final long NEXT_FILE_TOLERANCE_MS = 20_000L;

    public final long startMs;
    public final long endMs;

    LockWindow(long startMs, long endMs) {
        this.startMs = startMs;
        this.endMs = endMs;
    }

    public static LockWindow around(long momentMs) {
        return new LockWindow(momentMs - BEFORE_MS, momentMs + AFTER_MS);
    }

    public static LockWindow hazard(long onMs, long offMs) {
        return new LockWindow(onMs - HAZARD_BEFORE_MS, Math.max(onMs, offMs));
    }

    public Set<String> overlapping(Collection<String> names, Map<String, Long> segmentMsBySlot,
                                   long fallbackSegmentMs) {
        Map<String, Long> lengths = new HashMap<>();
        if (segmentMsBySlot != null) {
            for (Map.Entry<String, Long> e : segmentMsBySlot.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    lengths.put(canonicalSlot(e.getKey()), e.getValue());
                }
            }
        }

        Map<String, List<Clip>> bySlot = new HashMap<>();
        Set<String> unique = new LinkedHashSet<>();
        if (names != null) {
            for (String name : names) {
                if (StoragePlan.isOwnClip(name)) {
                    unique.add(name);
                }
            }
        }
        for (String name : unique) {
            long start = RecordingTimeline.parseStartEpochMs(name);
            String slot = RecordingTimeline.parseCameraSlot(name);
            if (start < 0 || slot == null) {
                continue;
            }
            String key = canonicalSlot(slot);
            List<Clip> clips = bySlot.get(key);
            if (clips == null) {
                clips = new ArrayList<>();
                bySlot.put(key, clips);
            }
            clips.add(new Clip(name, start));
        }

        Set<String> hit = new TreeSet<>();
        for (Map.Entry<String, List<Clip>> e : bySlot.entrySet()) {
            List<Clip> clips = e.getValue();
            Collections.sort(clips);
            Long nominal = lengths.get(e.getKey());
            long length = nominal != null && nominal > 0 ? nominal : fallbackSegmentMs;
            for (int i = 0; i < clips.size(); i++) {
                Clip clip = clips.get(i);
                long end = clip.startMs + length;
                for (int j = i + 1; j < clips.size(); j++) {
                    long next = clips.get(j).startMs;
                    if (next > clip.startMs) {
                        if (next <= clip.startMs + length + NEXT_FILE_TOLERANCE_MS) {
                            end = next;
                        }
                        break;
                    }
                }
                end += SLACK_MS;
                if (clip.startMs <= endMs && end >= startMs) {
                    hit.add(clip.name);
                }
            }
        }
        return hit;
    }

    private static String canonicalSlot(String slot) {
        return CameraSlots.canonical(slot.toLowerCase(Locale.US));
    }

    private static final class Clip implements Comparable<Clip> {
        final String name;
        final long startMs;

        Clip(String name, long startMs) {
            this.name = name;
            this.startMs = startMs;
        }

        @Override
        public int compareTo(Clip other) {
            int byStart = Long.compare(startMs, other.startMs);
            return byStart != 0 ? byStart : name.compareTo(other.name);
        }
    }
}
