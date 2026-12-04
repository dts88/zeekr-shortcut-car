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

import java.util.Arrays;
import java.util.List;

public class PlaybackLeadTest {

    private static final long T0 = 1_790_000_000_000L;
    private static final long MIN = 60_000L;
    private static final long SEC = 1_000L;

    private static RecordingTimeline.Session session() {
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(Arrays.asList(
                new RecordingTimeline.Source("s1.mp4", T0, 5 * MIN, 10),
                new RecordingTimeline.Source("s2.mp4", T0 + 5 * MIN, 5 * MIN, 10)));
        assertEquals(1, sessions.size());
        assertEquals(T0 + 10 * MIN, sessions.get(0).endEpochMs());
        return sessions.get(0);
    }

    private static LaneTrack rear() {
        return LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("a.mp4", T0 + SEC, 3 * MIN - SEC, 1),
                new RecordingTimeline.Source("b.mp4", T0 + 6 * MIN, MIN, 1),
                new RecordingTimeline.Source("c.mp4", T0 + 7 * MIN + 3 * SEC,
                        2 * MIN + 27 * SEC, 1)));
    }

    @Test
    public void aCabinLeadsInsideItsFootage() {
        assertTrue(PlaybackLead.cabinLeads(rear(), session(), T0 + MIN));
        assertTrue(PlaybackLead.cabinLeads(rear(), session(), T0 + 8 * MIN));
    }

    @Test
    public void shortGapsCountAsFootage() {
        assertTrue("比环视晚 1 秒开录", PlaybackLead.cabinLeads(rear(), session(), T0));
        assertTrue("分段之间空 3 秒", PlaybackLead.cabinLeads(rear(), session(), T0 + 7 * MIN + SEC));
        assertTrue("接回前 4 秒", PlaybackLead.cabinLeads(rear(), session(), T0 + 6 * MIN - 4 * SEC));
    }

    @Test
    public void aCabinDoesNotLeadWhereItHasNoFootage() {
        assertFalse("被占用、停着的那 3 分钟", PlaybackLead.cabinLeads(rear(), session(), T0 + 4 * MIN));
        assertFalse("刚停下那一刻", PlaybackLead.cabinLeads(rear(), session(), T0 + 3 * MIN));
        assertFalse("比环视早结束", PlaybackLead.cabinLeads(rear(), session(), T0 + 9 * MIN + 40 * SEC));
        assertFalse("这一条里没有这一路", PlaybackLead.cabinLeads(LaneTrack.EMPTY, session(), T0));
    }

    @Test
    public void footageAfterTheSurroundEndsDoesNotLead() {
        LaneTrack startsAfter = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("late.mp4", T0 + 10 * MIN + 2 * SEC, MIN, 1)));
        assertFalse(PlaybackLead.cabinLeads(startsAfter, session(), T0 + 10 * MIN - SEC));

        LaneTrack runsPast = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("long.mp4", T0 + 9 * MIN, 2 * MIN, 1)));
        assertTrue(PlaybackLead.cabinLeads(runsPast, session(), T0 + 10 * MIN - 1));
        assertFalse(PlaybackLead.cabinLeads(runsPast, session(), T0 + 10 * MIN));
    }

    @Test
    public void clampKeepsTheMomentInsideTheRecording() {
        RecordingTimeline.Session session = session();
        assertEquals(T0, PlaybackLead.clamp(session, T0 - 3 * SEC));
        assertEquals(T0 + 4 * MIN, PlaybackLead.clamp(session, T0 + 4 * MIN));
        assertEquals(T0 + 10 * MIN - 1, PlaybackLead.clamp(session, T0 + 10 * MIN));
        assertEquals(T0 + 10 * MIN - 1, PlaybackLead.clamp(session, T0 + 12 * MIN));
    }

    @Test
    public void theSurroundGoesOnUntilItsLastClip() {
        RecordingTimeline.Session session = session();
        LaneTrack surround = LaneTrack.of(session);
        assertEquals(PlaybackLead.AfterClip.NEXT_CLIP,
                PlaybackLead.afterClip(true, surround, 0, session));
        assertEquals(PlaybackLead.AfterClip.END, PlaybackLead.afterClip(true, surround, 1, session));
    }

    @Test
    public void aCabinWithMinutesMissingHandsBackToTheSurround() {
        assertEquals(PlaybackLead.AfterClip.SURROUND,
                PlaybackLead.afterClip(false, rear(), 0, session()));
    }

    @Test
    public void aCabinGoesOnAcrossAShortGap() {
        assertEquals(PlaybackLead.AfterClip.NEXT_CLIP,
                PlaybackLead.afterClip(false, rear(), 1, session()));
    }

    @Test
    public void aCabinEndingBeforeTheSurroundHandsBackToTheSurround() {
        assertEquals(PlaybackLead.AfterClip.SURROUND,
                PlaybackLead.afterClip(false, rear(), 2, session()));
    }

    @Test
    public void aCabinEndingWithTheSurroundEndsTheRecording() {
        LaneTrack almost = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("a.mp4", T0 + SEC, 10 * MIN - 4 * SEC, 1)));
        assertEquals(PlaybackLead.AfterClip.END,
                PlaybackLead.afterClip(false, almost, 0, session()));

        LaneTrack past = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("long.mp4", T0 + 9 * MIN, 2 * MIN, 1),
                new RecordingTimeline.Source("later.mp4", T0 + 11 * MIN, MIN, 1)));
        assertEquals("放过了环视的末尾，后面的不放", PlaybackLead.AfterClip.END,
                PlaybackLead.afterClip(false, past, 0, session()));
    }
}
