/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class StoragePlan {

    public static final long MIN_MARGIN_BYTES = 512L * 1024 * 1024;

    public static final long DEFAULT_SEGMENT_BYTES = 1024L * 1024 * 1024;

    private static final Pattern OWN_CLIP = Pattern.compile("^\\p{Nd}{8}_\\p{Nd}{6}_[a-z0-9]+\\.mp4$");
    private static final Pattern OWN_PHOTO = Pattern.compile("^\\p{Nd}{8}_\\p{Nd}{6}_[a-z0-9]+\\.jpe?g$");

    private StoragePlan() {
    }

    public static boolean isOwnClip(String name) {
        return name != null && OWN_CLIP.matcher(name).matches();
    }

    public static boolean isOwnPhoto(String name) {
        return name != null && OWN_PHOTO.matcher(name).matches();
    }

    public static String groupOf(String name) {
        return name != null && name.length() >= 15 ? SharedSegmentName.asciiDigits(name.substring(0, 15)) : "";
    }

    static String slotOf(String name) {
        String slot = com.kooo.evcam.zeekr.RecordingTimeline.parseCameraSlot(name);
        return slot == null ? "" : CameraSlots.canonical(slot);
    }

    private static Map<String, List<Clip>> newestFirstBySlot(List<Clip> clips) {
        Map<String, List<Clip>> bySlot = new LinkedHashMap<>();
        for (Clip clip : clips) {
            String slot = slotOf(clip.name);
            List<Clip> list = bySlot.get(slot);
            if (list == null) {
                list = new ArrayList<>();
                bySlot.put(slot, list);
            }
            list.add(clip);
        }
        for (List<Clip> list : bySlot.values()) {
            Collections.sort(list, (a, b) ->
                    SharedSegmentName.asciiDigits(b.name).compareTo(SharedSegmentName.asciiDigits(a.name)));
        }
        return bySlot;
    }

    public static Set<String> newestOfEachSlot(List<Clip> clips) {
        Set<String> newest = new HashSet<>();
        for (List<Clip> list : newestFirstBySlot(clips).values()) {
            newest.add(list.get(0).name);
        }
        return newest;
    }

    public static long margin(long segmentBytes) {
        return Math.max(MIN_MARGIN_BYTES, 2 * Math.max(0, segmentBytes));
    }

    public static final class Clip {
        public final String name;
        public final long bytes;

        public Clip(String name, long bytes) {
            this.name = name;
            this.bytes = bytes;
        }
    }

    public enum Verdict {
        OK,
        DELETE,
        FULL
    }

    public static final class Decision {
        public final Verdict verdict;
        public final List<String> toDelete;
        public final long deleteBytes;
        public final long marginBytes;
        public final boolean capless;
        public final boolean lockedFull;

        Decision(Verdict verdict, List<String> toDelete, long deleteBytes, long marginBytes,
                 boolean capless) {
            this(verdict, toDelete, deleteBytes, marginBytes, capless, false);
        }

        Decision(Verdict verdict, List<String> toDelete, long deleteBytes, long marginBytes,
                 boolean capless, boolean lockedFull) {
            this.verdict = verdict;
            this.toDelete = toDelete;
            this.deleteBytes = deleteBytes;
            this.marginBytes = marginBytes;
            this.capless = capless;
            this.lockedFull = lockedFull;
        }
    }

    public static long estimateSegmentBytes(List<Clip> clips) {
        long bytes = 0;
        for (List<Clip> list : newestFirstBySlot(clips).values()) {
            if (list.size() >= 2) {
                bytes += Math.max(0, list.get(1).bytes);
            }
        }
        return bytes > 0 ? bytes : DEFAULT_SEGMENT_BYTES;
    }

    public static Decision decide(List<Clip> clips, long capBytes, long freeBytes,
                                  long segmentBytes) {
        return decide(clips, Collections.<String>emptySet(), capBytes, freeBytes, segmentBytes);
    }

    public static Decision decide(List<Clip> clips, Set<String> locked, long capBytes, long freeBytes,
                                  long segmentBytes) {
        long margin = margin(segmentBytes);
        boolean capless = capBytes <= 0;

        if (capless) {
            return freeBytes >= margin
                    ? new Decision(Verdict.OK, Collections.emptyList(), 0, margin, true)
                    : new Decision(Verdict.FULL, Collections.emptyList(), 0, margin, true);
        }

        long used = 0;
        for (Clip clip : clips) {
            used += Math.max(0, clip.bytes);
        }
        long needForCap = Math.max(0, used + Math.max(0, segmentBytes) - capBytes);
        long needForFree = Math.max(0, margin - freeBytes);
        long need = Math.max(needForCap, needForFree);
        if (need == 0) {
            return new Decision(Verdict.OK, Collections.emptyList(), 0, margin, false);
        }

        Set<String> newest = newestOfEachSlot(clips);
        Map<String, List<Clip>> groups = new LinkedHashMap<>();
        Set<String> kept = new HashSet<>();
        for (Clip clip : clips) {
            String key = groupOf(clip.name);
            if (!groups.containsKey(key)) {
                groups.put(key, new ArrayList<>());
            }
            groups.get(key).add(clip);
            if (newest.contains(clip.name)) {
                kept.add(key);
            }
        }
        List<String> order = new ArrayList<>(groups.keySet());
        order.removeAll(kept);
        Collections.sort(order);

        long deletable = 0;
        long lockedOld = 0;
        for (String key : order) {
            for (Clip clip : groups.get(key)) {
                if (locked.contains(clip.name)) {
                    lockedOld += Math.max(0, clip.bytes);
                } else {
                    deletable += Math.max(0, clip.bytes);
                }
            }
        }
        if (deletable < need && lockedOld > 0 && deletable + lockedOld >= need) {
            return new Decision(Verdict.FULL, Collections.emptyList(), 0, margin, false, true);
        }
        if (deletable < needForFree) {
            return new Decision(Verdict.FULL, Collections.emptyList(), 0, margin, false);
        }

        List<String> toDelete = new ArrayList<>();
        long freed = 0;
        for (String key : order) {
            if (freed >= need) {
                break;
            }
            for (Clip clip : groups.get(key)) {
                if (locked.contains(clip.name)) {
                    continue;
                }
                toDelete.add(clip.name);
                freed += Math.max(0, clip.bytes);
            }
        }
        if (toDelete.isEmpty()) {
            return new Decision(Verdict.OK, Collections.emptyList(), 0, margin, false);
        }
        return new Decision(Verdict.DELETE, toDelete, freed, margin, false);
    }
}
