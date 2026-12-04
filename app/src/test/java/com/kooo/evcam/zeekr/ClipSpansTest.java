/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class ClipSpansTest {

    private static final long MINUTE = 60_000L;

    private static ClipSpans.Timed clip(String path, long start, long modified) {
        return new ClipSpans.Timed(path, start, modified);
    }

    @Test
    public void aClipThatRunsIntoTheNextOneLastsUntilItStarts() {
        long t = 1_000_000_000L;
        List<ClipSpans.Timed> lane = new ArrayList<>();
        lane.add(clip("a", t, t + MINUTE + 100));
        lane.add(clip("b", t + MINUTE, t + 2 * MINUTE - 300));
        lane.add(clip("c", t + 2 * MINUTE, t + 2 * MINUTE + 41_000));
        Map<String, Long> known = ClipSpans.known(lane);
        assertEquals(Long.valueOf(MINUTE), known.get("a"));
        assertEquals(Long.valueOf(MINUTE), known.get("b"));
        assertFalse("最新的那一段要打开看", known.containsKey("c"));
    }

    @Test
    public void aClipThatStoppedOnItsOwnLastsUntilItWasSealed() {
        long t = 1_500_000_000L;
        List<ClipSpans.Timed> lane = new ArrayList<>();
        lane.add(clip("full", t, t + MINUTE + 200));
        lane.add(clip("stopped", t + MINUTE, t + MINUTE + 20_400));
        lane.add(clip("later", t + 30 * MINUTE, t + 31 * MINUTE));
        lane.add(clip("newest", t + 31 * MINUTE, t + 31 * MINUTE + 5_000));
        Map<String, Long> known = ClipSpans.known(lane);
        assertEquals(Long.valueOf(MINUTE), known.get("full"));
        assertEquals(Long.valueOf(20_400L), known.get("stopped"));
        assertEquals(Long.valueOf(MINUTE), known.get("later"));
        assertFalse(known.containsKey("newest"));
    }

    @Test
    public void orderDoesNotMatter() {
        long t = 2_000_000_000L;
        List<ClipSpans.Timed> lane = new ArrayList<>();
        lane.add(clip("c", t + 2 * MINUTE, t + 3 * MINUTE));
        lane.add(clip("a", t, t + MINUTE));
        lane.add(clip("b", t + MINUTE, t + 2 * MINUTE));
        Map<String, Long> known = ClipSpans.known(lane);
        assertEquals(2, known.size());
        assertEquals(Long.valueOf(MINUTE), known.get("a"));
        assertEquals(Long.valueOf(MINUTE), known.get("b"));
    }

    @Test
    public void aFileWhoseTimeCannotBeRightIsLeftToBeRead() {
        long t = 3_000_000_000L;
        List<ClipSpans.Timed> lane = new ArrayList<>();
        lane.add(clip("no-time", t, 0));
        lane.add(clip("before-start", t + MINUTE, t + MINUTE - 5_000));
        lane.add(clip("too-long", t + 2 * MINUTE, t + 2 * MINUTE + ClipSpans.LIMIT_MS + 1));
        lane.add(clip("touched", t + 60 * MINUTE, t + 61 * MINUTE + 25_000));
        lane.add(clip("twin-1", t + 61 * MINUTE, t + 62 * MINUTE));
        lane.add(clip("twin-2", t + 61 * MINUTE, t + 62 * MINUTE));
        lane.add(clip("edge-early", t + 62 * MINUTE, t + 63 * MINUTE - ClipSpans.TOLERANCE_MS));
        lane.add(clip("edge-late", t + 63 * MINUTE, t + 64 * MINUTE + ClipSpans.TOLERANCE_MS));
        lane.add(clip("edge-out", t + 64 * MINUTE, t + 65 * MINUTE + ClipSpans.TOLERANCE_MS + 1));
        lane.add(clip("own-end", t + 65 * MINUTE, t + 66 * MINUTE - ClipSpans.TOLERANCE_MS - 1));
        lane.add(clip("newest", t + 66 * MINUTE, t + 67 * MINUTE));
        Map<String, Long> known = ClipSpans.known(lane);
        assertFalse(known.containsKey("no-time"));
        assertFalse(known.containsKey("before-start"));
        assertFalse(known.containsKey("too-long"));
        assertFalse(known.containsKey("touched"));
        assertFalse("同一刻开录的两个：名字说不清谁先谁后", known.containsKey("twin-1"));
        assertEquals("早 2 秒封好：算录到了下一段", Long.valueOf(MINUTE), known.get("edge-early"));
        assertEquals("晚 2 秒封好：算录到了下一段", Long.valueOf(MINUTE), known.get("edge-late"));
        assertFalse("晚过 2 秒：不给", known.containsKey("edge-out"));
        assertEquals("早过 2 秒：它自己停的", Long.valueOf(MINUTE - ClipSpans.TOLERANCE_MS - 1), known.get("own-end"));
        assertFalse(known.containsKey("newest"));
        assertTrue(ClipSpans.known(new ArrayList<>()).isEmpty());
        assertTrue("只有一个文件：它就是最新的", ClipSpans.known(
                Collections.singletonList(clip("only", t, t + MINUTE))).isEmpty());
    }

    @Test
    public void groupingMatchesReadingEveryFileWhenTheTimesAreRight() {
        Random random = new Random(20261114);
        for (int round = 0; round < 300; round++) {
            List<ClipSpans.Timed> lane = new ArrayList<>();
            List<RecordingTimeline.Source> exact = new ArrayList<>();
            long at = 4_000_000_000L;
            int recordings = 1 + random.nextInt(10);
            for (int r = 0; r < recordings; r++) {
                long segment = (1 + random.nextInt(3)) * MINUTE;
                int count = 1 + random.nextInt(20);
                for (int i = 0; i < count; i++) {
                    boolean lastOne = i == count - 1;
                    long real = lastOne ? 5_000 + random.nextInt((int) segment - 6_000)
                            : segment - (100 + random.nextInt(400));
                    long modified = at + real + 100 + random.nextInt(700);
                    String path = "clip" + lane.size();
                    lane.add(clip(path, at, modified));
                    exact.add(new RecordingTimeline.Source(path, at, real));
                    at += lastOne ? real : segment;
                }
                at += new long[] {6_000, 8_000, 30_000, 5 * MINUTE, 3 * 60 * MINUTE}[random.nextInt(5)];
            }
            Map<String, Long> known = ClipSpans.known(lane);
            List<RecordingTimeline.Source> mixed = new ArrayList<>();
            int read = 0;
            for (RecordingTimeline.Source source : exact) {
                Long span = known.get(source.path);
                if (span == null) {
                    read++;
                }
                mixed.add(new RecordingTimeline.Source(source.path, source.startEpochMs,
                        span != null ? span : source.durationMs));
            }
            List<RecordingTimeline.Session> byReading = RecordingTimeline.build(exact);
            List<RecordingTimeline.Session> byNames = RecordingTimeline.build(mixed);
            assertEquals("第 " + round + " 轮：几条", byReading.size(), byNames.size());
            for (int i = 0; i < byReading.size(); i++) {
                assertEquals(byReading.get(i).startEpochMs, byNames.get(i).startEpochMs);
                assertEquals(byReading.get(i).segmentCount(), byNames.get(i).segmentCount());
                long longer = byNames.get(i).totalDurationMs - byReading.get(i).totalDurationMs;
                assertTrue("每段只比读出来的长零点几秒：" + longer,
                        longer >= 0 && longer <= 800L * byReading.get(i).segmentCount());
            }
            assertEquals("要打开的只有最新的那一个", 1, read);
        }
    }

    @Test
    public void aWrongFileTimeCanJoinTwoRecordings() {
        long t = 5_000_000_000L;
        List<ClipSpans.Timed> lane = new ArrayList<>();
        lane.add(clip("first", t, t + 20_000 + 27_000));
        lane.add(clip("second", t + 50_000, t + 50_000 + MINUTE));
        lane.add(clip("newest", t + 50_000 + MINUTE, t + 50_000 + 2 * MINUTE));
        Map<String, Long> known = ClipSpans.known(lane);
        assertEquals(Long.valueOf(47_000L), known.get("first"));

        List<RecordingTimeline.Source> byTime = new ArrayList<>();
        byTime.add(new RecordingTimeline.Source("first", t, known.get("first")));
        byTime.add(new RecordingTimeline.Source("second", t + 50_000, known.get("second")));
        assertEquals(1, RecordingTimeline.build(byTime).size());

        List<RecordingTimeline.Source> byReading = new ArrayList<>();
        byReading.add(new RecordingTimeline.Source("first", t, 20_000));
        byReading.add(new RecordingTimeline.Source("second", t + 50_000, MINUTE));
        assertEquals(2, RecordingTimeline.build(byReading).size());
    }
}
