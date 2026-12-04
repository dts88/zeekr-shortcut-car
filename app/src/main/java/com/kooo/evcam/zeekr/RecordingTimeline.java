/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class RecordingTimeline {

    public static final long DEFAULT_MAX_GAP_MS = 5_000L;

    private RecordingTimeline() {
    }

    public static final class Segment {
        public final String path;
        public final long startEpochMs;
        public final long durationMs;
        public final long timelineOffsetMs;
        public final long sizeBytes;

        Segment(String path, long startEpochMs, long durationMs, long timelineOffsetMs,
                long sizeBytes) {
            this.path = path;
            this.startEpochMs = startEpochMs;
            this.durationMs = durationMs;
            this.timelineOffsetMs = timelineOffsetMs;
            this.sizeBytes = sizeBytes;
        }

        public long timelineEndMs() {
            return timelineOffsetMs + durationMs;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "Segment[%s +%dms len=%dms]",
                    path, timelineOffsetMs, durationMs);
        }
    }

    public static final class Session {
        public final List<Segment> segments;
        public final long totalDurationMs;
        public final long startEpochMs;
        public final long totalSizeBytes;

        Session(List<Segment> segments, long totalDurationMs, long startEpochMs) {
            this.segments = Collections.unmodifiableList(segments);
            this.totalDurationMs = totalDurationMs;
            this.startEpochMs = startEpochMs;
            long bytes = 0L;
            for (Segment segment : segments) {
                bytes += segment.sizeBytes;
            }
            this.totalSizeBytes = bytes;
        }

        public int segmentCount() {
            return segments.size();
        }

        public long endEpochMs() {
            if (segments.isEmpty()) {
                return startEpochMs;
            }
            Segment last = segments.get(segments.size() - 1);
            return last.startEpochMs + last.durationMs;
        }

        public long epochAt(long positionMs) {
            Locator locator = locate(positionMs);
            if (locator == null) {
                return startEpochMs;
            }
            return locator.segment.startEpochMs + locator.offsetInSegmentMs;
        }

        public long positionAt(long epochMs) {
            for (Segment seg : segments) {
                if (epochMs < seg.startEpochMs) {
                    return seg.timelineOffsetMs;
                }
                if (epochMs < seg.startEpochMs + seg.durationMs) {
                    return seg.timelineOffsetMs + (epochMs - seg.startEpochMs);
                }
            }
            return totalDurationMs;
        }

        public Locator locate(long positionMs) {
            if (segments.isEmpty()) {
                return null;
            }
            long clamped = Math.max(0L, Math.min(positionMs, Math.max(0L, totalDurationMs - 1)));
            for (int i = 0; i < segments.size(); i++) {
                Segment seg = segments.get(i);
                if (clamped < seg.timelineEndMs()) {
                    return new Locator(i, seg, clamped - seg.timelineOffsetMs);
                }
            }
            Segment last = segments.get(segments.size() - 1);
            return new Locator(segments.size() - 1, last, Math.max(0L, last.durationMs - 1));
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "Session[%d segments, %dms]",
                    segments.size(), totalDurationMs);
        }
    }

    public static final class Locator {
        public final int segmentIndex;
        public final Segment segment;
        public final long offsetInSegmentMs;

        Locator(int segmentIndex, Segment segment, long offsetInSegmentMs) {
            this.segmentIndex = segmentIndex;
            this.segment = segment;
            this.offsetInSegmentMs = offsetInSegmentMs;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "Locator[#%d %s +%dms]",
                    segmentIndex, segment.path, offsetInSegmentMs);
        }
    }

    public static final class Source {
        public final String path;
        public final long startEpochMs;
        public final long durationMs;

        public final long sizeBytes;

        public Source(String path, long startEpochMs, long durationMs) {
            this(path, startEpochMs, durationMs, 0L);
        }

        public Source(String path, long startEpochMs, long durationMs, long sizeBytes) {
            this.path = path;
            this.startEpochMs = startEpochMs;
            this.durationMs = durationMs;
            this.sizeBytes = sizeBytes;
        }
    }

    public static List<Session> build(List<Source> sources, long maxGapMs) {
        List<Session> sessions = new ArrayList<>();
        if (sources == null || sources.isEmpty()) {
            return sessions;
        }
        final long gapLimit = maxGapMs > 0 ? maxGapMs : DEFAULT_MAX_GAP_MS;

        List<Source> sorted = new ArrayList<>(sources);
        Collections.sort(sorted, new Comparator<Source>() {
            @Override
            public int compare(Source a, Source b) {
                return Long.compare(a.startEpochMs, b.startEpochMs);
            }
        });

        List<Segment> current = new ArrayList<>();
        long offset = 0L;
        long sessionStart = 0L;
        long previousEndEpoch = 0L;

        for (Source src : sorted) {
            if (src == null || src.durationMs <= 0) {
                continue;
            }
            boolean startsNewSession = current.isEmpty()
                    || (src.startEpochMs - previousEndEpoch) > gapLimit;

            if (startsNewSession && !current.isEmpty()) {
                sessions.add(new Session(current, offset, sessionStart));
                current = new ArrayList<>();
                offset = 0L;
            }
            if (current.isEmpty()) {
                sessionStart = src.startEpochMs;
            }

            current.add(new Segment(src.path, src.startEpochMs, src.durationMs, offset,
                    src.sizeBytes));
            offset += src.durationMs;
            previousEndEpoch = src.startEpochMs + src.durationMs;
        }

        if (!current.isEmpty()) {
            sessions.add(new Session(current, offset, sessionStart));
        }
        return sessions;
    }

    public static List<Session> build(List<Source> sources) {
        return build(sources, DEFAULT_MAX_GAP_MS);
    }

    public static String parseCameraSlot(String fileName) {
        if (fileName == null) {
            return null;
        }
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0) {
            return null;
        }
        String stem = fileName.substring(0, dot);
        int underscore = stem.lastIndexOf('_');
        if (underscore < 0 || underscore == stem.length() - 1) {
            return null;
        }
        return stem.substring(underscore + 1);
    }

    public static boolean isSlot(String fileName, String slot) {
        String parsed = parseCameraSlot(fileName);
        if (parsed == null || slot == null) {
            return false;
        }
        return com.kooo.evcam.camera.CameraSlots.canonical(parsed.toLowerCase(Locale.US))
                .equals(com.kooo.evcam.camera.CameraSlots.canonical(slot.toLowerCase(Locale.US)));
    }

    public static long parseStartEpochMs(String fileName) {
        if (fileName == null || fileName.length() < 15) {
            return -1L;
        }
        String stamp = fileName.substring(0, 15);
        if (stamp.charAt(8) != '_') {
            return -1L;
        }
        try {
            int year = Integer.parseInt(stamp.substring(0, 4));
            int month = Integer.parseInt(stamp.substring(4, 6));
            int day = Integer.parseInt(stamp.substring(6, 8));
            int hour = Integer.parseInt(stamp.substring(9, 11));
            int minute = Integer.parseInt(stamp.substring(11, 13));
            int second = Integer.parseInt(stamp.substring(13, 15));
            if (month < 1 || month > 12 || day < 1 || day > 31
                    || hour > 23 || minute > 59 || second > 59) {
                return -1L;
            }
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.clear();
            cal.set(year, month - 1, day, hour, minute, second);
            return cal.getTimeInMillis();
        } catch (NumberFormatException e) {
            return -1L;
        }
    }
}
