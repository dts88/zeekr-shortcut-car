/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class RecordingTimelineTest {

    private static long epoch(int y, int mo, int d, int h, int mi, int s) {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(y, mo - 1, d, h, mi, s);
        return cal.getTimeInMillis();
    }

    private static final long MIN = 60_000L;

    @Test
    public void parsesTimestampFromRecordingFileName() {
        long parsed = RecordingTimeline.parseStartEpochMs("20260828_221530_front.mp4");
        assertEquals(epoch(2026, 8, 28, 22, 15, 30), parsed);
    }

    @Test
    public void rejectsNamesThatAreNotRecordings() {
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs(null));
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs("short.mp4"));
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs("2026082822153_x.mp4"));
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs("20260828-221530_f.mp4"));
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs("2026ab28_221530_f.mp4"));
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs("20261328_221530_f.mp4"));
        assertEquals(-1L, RecordingTimeline.parseStartEpochMs("20260828_251530_f.mp4"));
    }

    @Test
    public void parsesCameraSlotFromFileName() {
        assertEquals("front", RecordingTimeline.parseCameraSlot("20260829_100000_front.mp4"));
        assertEquals("back", RecordingTimeline.parseCameraSlot("20260829_100000_back.mp4"));
        assertEquals("left", RecordingTimeline.parseCameraSlot("20260829_100000_left.mp4"));
    }

    @Test
    public void returnsNullForNamesWithoutASlot() {
        assertNull(RecordingTimeline.parseCameraSlot(null));
        assertNull(RecordingTimeline.parseCameraSlot("noextension"));
        assertNull(RecordingTimeline.parseCameraSlot("20260829_100000_.mp4"));
    }

    @Test
    public void keepsOnlyTheRequestedSlot() {
        assertTrue(RecordingTimeline.isSlot("20260829_100000_front.mp4", "front"));
        assertFalse(RecordingTimeline.isSlot("20260829_100000_back.mp4", "front"));
        assertFalse(RecordingTimeline.isSlot("20260829_100000_left.mp4", "front"));
    }

    @Test
    public void slotMatchIsCaseInsensitive() {
        assertTrue(RecordingTimeline.isSlot("20260829_100000_FRONT.mp4", "front"));
    }

    @Test
    public void mergesBackToBackSegmentsIntoOneTimeline() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN, 3 * MIN),
                new RecordingTimeline.Source("c.mp4", t0 + 6 * MIN, 3 * MIN));

        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);

        assertEquals("首尾相接应合成一条时间轴", 1, sessions.size());
        RecordingTimeline.Session s = sessions.get(0);
        assertEquals(3, s.segmentCount());
        assertEquals(9 * MIN, s.totalDurationMs);
        assertEquals(0L, s.segments.get(0).timelineOffsetMs);
        assertEquals(3 * MIN, s.segments.get(1).timelineOffsetMs);
        assertEquals(6 * MIN, s.segments.get(2).timelineOffsetMs);
    }

    @Test
    public void splitsWhenRecordingWasStoppedAndRestarted() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN, 3 * MIN),
                new RecordingTimeline.Source("c.mp4", t0 + 26 * MIN, 3 * MIN));

        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);

        assertEquals("断档处应另起一条时间轴", 2, sessions.size());
        assertEquals(2, sessions.get(0).segmentCount());
        assertEquals(6 * MIN, sessions.get(0).totalDurationMs);
        assertEquals(1, sessions.get(1).segmentCount());
        assertEquals(3 * MIN, sessions.get(1).totalDurationMs);
        assertEquals("新会话的偏移应从 0 重新开始",
                0L, sessions.get(1).segments.get(0).timelineOffsetMs);
    }

    @Test
    public void toleratesTheSmallGapBetweenSegments() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN + 1000L, 3 * MIN));

        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);
        assertEquals(1, sessions.size());
        assertEquals(2, sessions.get(0).segmentCount());
    }

    @Test
    public void sortsUnorderedInput() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("c.mp4", t0 + 6 * MIN, 3 * MIN),
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN, 3 * MIN));

        RecordingTimeline.Session s = RecordingTimeline.build(sources).get(0);
        assertEquals("a.mp4", s.segments.get(0).path);
        assertEquals("b.mp4", s.segments.get(1).path);
        assertEquals("c.mp4", s.segments.get(2).path);
    }

    @Test
    public void locatesPositionsAcrossSegmentBoundaries() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN, 3 * MIN),
                new RecordingTimeline.Source("c.mp4", t0 + 6 * MIN, 3 * MIN));
        RecordingTimeline.Session s = RecordingTimeline.build(sources).get(0);

        RecordingTimeline.Locator at0 = s.locate(0);
        assertEquals("a.mp4", at0.segment.path);
        assertEquals(0L, at0.offsetInSegmentMs);

        RecordingTimeline.Locator at4 = s.locate(4 * MIN);
        assertEquals("b.mp4", at4.segment.path);
        assertEquals(1 * MIN, at4.offsetInSegmentMs);

        RecordingTimeline.Locator at8 = s.locate(8 * MIN);
        assertEquals("c.mp4", at8.segment.path);
        assertEquals(2 * MIN, at8.offsetInSegmentMs);
    }

    @Test
    public void boundaryBelongsToTheFollowingSegment() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN, 3 * MIN));
        RecordingTimeline.Session s = RecordingTimeline.build(sources).get(0);

        RecordingTimeline.Locator at = s.locate(3 * MIN);
        assertEquals("b.mp4", at.segment.path);
        assertEquals(0L, at.offsetInSegmentMs);

        RecordingTimeline.Locator just = s.locate(3 * MIN - 1);
        assertEquals("a.mp4", just.segment.path);
    }

    @Test
    public void clampsPositionsOutsideTheTimeline() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN));
        RecordingTimeline.Session s = RecordingTimeline.build(sources).get(0);

        assertEquals("a.mp4", s.locate(-5000).segment.path);
        assertEquals(0L, s.locate(-5000).offsetInSegmentMs);

        RecordingTimeline.Locator past = s.locate(99 * MIN);
        assertNotNull(past);
        assertEquals("a.mp4", past.segment.path);
        assertTrue(past.offsetInSegmentMs < 3 * MIN);
    }

    @Test
    public void sumsFileSizesPerSession() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        long mb = 1024L * 1024L;
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN, 100 * mb),
                new RecordingTimeline.Source("b.mp4", t0 + 3 * MIN, 3 * MIN, 120 * mb),
                new RecordingTimeline.Source("c.mp4", t0 + 30 * MIN, 3 * MIN, 90 * mb));

        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);

        assertEquals(2, sessions.size());
        assertEquals(220 * mb, sessions.get(0).totalSizeBytes);
        assertEquals(90 * mb, sessions.get(1).totalSizeBytes);
    }

    @Test
    public void sizeDefaultsToZeroWhenNotSupplied() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 3 * MIN));

        RecordingTimeline.Session s = RecordingTimeline.build(sources).get(0);
        assertEquals(0L, s.totalSizeBytes);
        assertEquals("—", TimelineFormat.size(s.totalSizeBytes));
    }

    @Test
    public void formatsSizeAtEachScale() {
        assertEquals("—", TimelineFormat.size(0));
        assertEquals("512 KB", TimelineFormat.size(512L * 1024L));
        assertEquals("1.5 MB", TimelineFormat.size(3L * 512L * 1024L));
        assertEquals("2.00 GB", TimelineFormat.size(2L * 1024 * 1024 * 1024));
    }

    @Test
    public void formatsDurationWithHoursOnlyWhenNeeded() {
        assertEquals("00:45", TimelineFormat.duration(45_000L));
        assertEquals("27:04", TimelineFormat.duration(27 * MIN + 4_000L));
        assertEquals("1:05:00", TimelineFormat.duration(65 * MIN));
    }

    @Test
    public void handlesEmptyAndUnusableInput() {
        assertTrue(RecordingTimeline.build(null).isEmpty());
        assertTrue(RecordingTimeline.build(new ArrayList<>()).isEmpty());

        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("bad.mp4", t0, 0),
                new RecordingTimeline.Source("good.mp4", t0 + MIN, 3 * MIN));
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);
        assertEquals(1, sessions.size());
        assertEquals(1, sessions.get(0).segmentCount());
        assertEquals("good.mp4", sessions.get(0).segments.get(0).path);
    }

    @Test
    public void offsetsRemainContiguousRegardlessOfSegmentLength() {
        long t0 = epoch(2026, 8, 28, 10, 0, 0);
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("a.mp4", t0, 5 * MIN),
                new RecordingTimeline.Source("b.mp4", t0 + 5 * MIN, 5 * MIN),
                new RecordingTimeline.Source("c.mp4", t0 + 10 * MIN, 47_000L));
        RecordingTimeline.Session s = RecordingTimeline.build(sources).get(0);

        assertEquals(10 * MIN + 47_000L, s.totalDurationMs);
        long expected = 0L;
        for (RecordingTimeline.Segment seg : s.segments) {
            assertEquals("每段的起点必须紧接上一段的终点", expected, seg.timelineOffsetMs);
            expected = seg.timelineEndMs();
        }
    }
}
