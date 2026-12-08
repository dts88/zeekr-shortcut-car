/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class LaneTrackAttachTest {

    private static final long T0 = 1_790_000_000_000L;
    private static final long MIN = 60_000L;
    private static final long SEC = 1_000L;

    private static RecordingTimeline.Session session() {
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(Arrays.asList(
                new RecordingTimeline.Source("s1.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("s2.mp4", T0 + MIN, MIN, 10),
                new RecordingTimeline.Source("s3.mp4", T0 + 2 * MIN + 4 * SEC, MIN, 10)));
        assertEquals(1, sessions.size());
        return sessions.get(0);
    }

    private static LaneTrack owned() {
        return LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("before.mp4", T0 - MIN, MIN, 1),
                new RecordingTimeline.Source("inside.mp4", T0 + 10 * SEC, MIN, 1),
                new RecordingTimeline.Source("gapMiddle.mp4", T0 + 2 * MIN + SEC, 2 * SEC, 1),
                new RecordingTimeline.Source("gapLate.mp4", T0 + 2 * MIN + 2500L, SEC, 1),
                new RecordingTimeline.Source("after.mp4", T0 + 3 * MIN + 24 * SEC, MIN, 1)));
    }

    private static LaneTrack.Clip clip(String path) {
        for (LaneTrack.Clip clip : owned().clips()) {
            if (clip.path.equals(path)) {
                return clip;
            }
        }
        throw new AssertionError(path);
    }

    private static List<String> pathsOf(LaneTrack track) {
        List<String> paths = new ArrayList<>();
        for (LaneTrack.Clip clip : track.clips()) {
            paths.add(clip.path);
        }
        return paths;
    }

    @Test
    public void aClipOnScreenIsNotAttached() {
        assertEquals(-1, LaneTrack.attachedSegment(clip("inside.mp4"), session()));
    }

    @Test
    public void anOutsideClipAttachesToTheNearestSegment() {
        RecordingTimeline.Session session = session();
        assertEquals("环视加入之前的：第一段", 0, LaneTrack.attachedSegment(clip("before.mp4"), session));
        assertEquals("环视停了之后的：最后一段", 2, LaneTrack.attachedSegment(clip("after.mp4"), session));
        assertEquals("空里离第三段近", 2, LaneTrack.attachedSegment(clip("gapLate.mp4"), session));
    }

    @Test
    public void equallyNearAttachesToTheEarlierSegment() {
        assertEquals(1, LaneTrack.attachedSegment(clip("gapMiddle.mp4"), session()));
    }

    @Test
    public void attachedToPicksTheOutsideClipsOfThatSegment() {
        RecordingTimeline.Session session = session();
        LaneTrack owned = owned();
        assertEquals(Arrays.asList("before.mp4"), pathsOf(owned.attachedTo(session, 0)));
        assertEquals(Arrays.asList("gapMiddle.mp4"), pathsOf(owned.attachedTo(session, 1)));
        assertEquals(Arrays.asList("gapLate.mp4", "after.mp4"), pathsOf(owned.attachedTo(session, 2)));
        assertTrue("此刻没有环视那一段：什么都不挂", owned.attachedTo(session, -1).isEmpty());
    }

    @Test
    public void theLockStripDrawsAnOutsideClipAtTheEdgeOfItsSegment() {
        RecordingTimeline.Session session = session();
        assertPoint(session, clip("before.mp4"), session.segments.get(0).timelineOffsetMs);
        assertPoint(session, clip("after.mp4"), session.segments.get(2).timelineEndMs());
        assertPoint(session, clip("gapMiddle.mp4"), session.segments.get(1).timelineEndMs());
        assertPoint(session, clip("gapLate.mp4"), session.segments.get(2).timelineOffsetMs);
    }

    private static void assertPoint(RecordingTimeline.Session session, LaneTrack.Clip clip, long at) {
        assertEquals(clip.path, at, session.positionAt(clip.startEpochMs));
        assertEquals(clip.path, at, session.positionAt(clip.endEpochMs()));
    }

    @Test
    public void cabinFootageBeforeTheSurroundJoinedLocksWithTheFirstSegment() {
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(Arrays.asList(
                new RecordingTimeline.Source("s1.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("s2.mp4", T0 + MIN, MIN, 10)));
        assertEquals(1, sessions.size());
        RecordingTimeline.Session session = sessions.get(0);
        LaneTrack rear = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("early.mp4", T0 - MIN - 20 * SEC, MIN, 1),
                new RecordingTimeline.Source("joined.mp4", T0 - 20 * SEC, MIN, 1),
                new RecordingTimeline.Source("next.mp4", T0 + 40 * SEC, MIN, 1)));
        LaneTrack owned = rear.belongingTo(sessions, 0, MIN);
        assertEquals(3, owned.size());
        assertEquals("环视加入之前那一段不在画面上", Arrays.asList("joined.mp4", "next.mp4"),
                pathsOf(rear.shownIn(session)));
        assertEquals(Arrays.asList("early.mp4"), pathsOf(owned.attachedTo(session, 0)));
        assertTrue(owned.attachedTo(session, 1).isEmpty());
    }
}
