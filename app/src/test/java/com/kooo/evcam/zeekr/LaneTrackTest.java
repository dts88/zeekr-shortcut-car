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
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class LaneTrackTest {

    private static final long T0 = 1_790_000_000_000L;
    private static final long MIN = 60_000L;
    private static final long SEC = 1_000L;

    private static RecordingTimeline.Session surround() {
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("s1.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("s2.mp4", T0 + MIN, MIN, 10),
                new RecordingTimeline.Source("s3.mp4", T0 + 2 * MIN + 2 * SEC, MIN, 10));
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);
        assertEquals(1, sessions.size());
        return sessions.get(0);
    }

    @Test
    public void positionAndEpochRoundTripInsideASegment() {
        RecordingTimeline.Session session = surround();
        long position = MIN + 30 * SEC;
        long epoch = session.epochAt(position);
        assertEquals(T0 + MIN + 30 * SEC, epoch);
        assertEquals(position, session.positionAt(epoch));
    }

    @Test
    public void epochSkipsTheGapTheTimelineSqueezedOut() {
        RecordingTimeline.Session session = surround();
        assertEquals(T0 + 2 * MIN + 2 * SEC, session.epochAt(2 * MIN));
    }

    @Test
    public void epochInsideAGapMapsToTheNextSegmentStart() {
        RecordingTimeline.Session session = surround();
        assertEquals(2 * MIN, session.positionAt(T0 + 2 * MIN + SEC));
    }

    @Test
    public void epochOutsideTheSessionIsClamped() {
        RecordingTimeline.Session session = surround();
        assertEquals(0L, session.positionAt(T0 - 5 * SEC));
        assertEquals(session.totalDurationMs, session.positionAt(T0 + 10 * MIN));
        assertEquals(T0 + 3 * MIN + 2 * SEC, session.endEpochMs());
    }

    private static LaneTrack cabin() {
        return LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("c2.mp4", T0 + SEC + 2 * MIN, 30 * SEC, 5),
                new RecordingTimeline.Source("c1.mp4", T0 + SEC, 2 * MIN, 5)));
    }

    @Test
    public void findsTheClipAndOffsetForAMoment() {
        LaneTrack.Hit hit = cabin().at(T0 + MIN + SEC);
        assertNotNull(hit);
        assertEquals("c1.mp4", hit.clip.path);
        assertEquals(0, hit.index);
        assertEquals(MIN, hit.offsetMs);
    }

    @Test
    public void noClipBeforeTheLaneStartedOrAfterItStopped() {
        assertNull(cabin().at(T0));
        assertNull(cabin().at(T0 + SEC + 2 * MIN + 30 * SEC));
    }

    @Test
    public void atOrAfterJumpsOverAGapToTheNextClip() {
        LaneTrack.Hit hit = cabin().atOrAfter(T0);
        assertNotNull(hit);
        assertEquals("c1.mp4", hit.clip.path);
        assertEquals(0L, hit.offsetMs);
        assertNull(cabin().atOrAfter(T0 + 10 * MIN));
    }

    @Test
    public void surroundTrackIsTheSessionItself() {
        LaneTrack track = LaneTrack.of(surround());
        assertEquals(3, track.size());
        LaneTrack.Hit hit = track.at(T0 + 2 * MIN + 12 * SEC);
        assertNotNull(hit);
        assertEquals(2, hit.index);
        assertEquals(10 * SEC, hit.offsetMs);
    }

    private static List<RecordingTimeline.Session> twoRecordings() {
        List<RecordingTimeline.Source> sources = Arrays.asList(
                new RecordingTimeline.Source("s1.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("s2.mp4", T0 + MIN, MIN, 10),
                new RecordingTimeline.Source("s3.mp4", T0 + 2 * MIN + 2 * SEC, MIN, 10),
                new RecordingTimeline.Source("t1.mp4", T0 + 10 * MIN, MIN, 10),
                new RecordingTimeline.Source("t2.mp4", T0 + 11 * MIN, MIN, 10));
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(sources);
        assertEquals(2, sessions.size());
        return sessions;
    }

    private static List<String> pathsOf(LaneTrack track) {
        List<String> paths = new ArrayList<>();
        for (LaneTrack.Clip clip : track.clips()) {
            paths.add(clip.path);
        }
        return paths;
    }

    @Test
    public void aClipIsShownWhereverItOverlapsTheRecording() {
        RecordingTimeline.Session session = surround();
        LaneTrack lane = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("old.mp4", T0 - 10 * MIN, MIN, 1),
                new RecordingTimeline.Source("across.mp4", T0 - 40 * SEC, MIN, 1),
                new RecordingTimeline.Source("inside.mp4", T0 + 20 * SEC, MIN, 1),
                new RecordingTimeline.Source("after.mp4", T0 + 3 * MIN + 2 * SEC, MIN, 1)));
        LaneTrack shown = lane.shownIn(session);
        assertEquals(Arrays.asList("across.mp4", "inside.mp4"), pathsOf(shown));
        LaneTrack.Hit hit = shown.at(T0);
        assertNotNull(hit);
        assertEquals("across.mp4", hit.clip.path);
        assertEquals(40 * SEC, hit.offsetMs);
    }

    @Test
    public void aClipEndingExactlyWhenTheRecordingStartsIsNotShown() {
        LaneTrack lane = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("touching.mp4", T0 - MIN, MIN, 1)));
        assertTrue(lane.shownIn(surround()).isEmpty());
    }

    private static final long SEGMENT = MIN;

    @Test
    public void everyClipBelongsToAtMostOneRecording() {
        List<RecordingTimeline.Session> sessions = twoRecordings();
        LaneTrack lane = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("older.mp4", T0 - 10 * MIN, MIN, 1),
                new RecordingTimeline.Source("early.mp4", T0 - 2 * SEC, MIN, 1),
                new RecordingTimeline.Source("inside.mp4", T0 + MIN, MIN, 1),
                new RecordingTimeline.Source("after.mp4", T0 + 3 * MIN + 10 * SEC, MIN, 1),
                new RecordingTimeline.Source("gap.mp4", T0 + 5 * MIN, MIN, 1),
                new RecordingTimeline.Source("early2.mp4", T0 + 10 * MIN - 3 * SEC, MIN, 1),
                new RecordingTimeline.Source("later.mp4", T0 + 20 * MIN, MIN, 1)));
        LaneTrack first = lane.belongingTo(sessions, 0, SEGMENT);
        LaneTrack second = lane.belongingTo(sessions, 1, SEGMENT);
        assertEquals(Arrays.asList("early.mp4", "inside.mp4", "after.mp4"), pathsOf(first));
        assertEquals(Arrays.asList("early2.mp4"), pathsOf(second));
        assertEquals("不重：两条加起来再加三个不归的，正好是全部",
                lane.size(), first.size() + second.size() + 3);
        assertEquals(3L, first.totalBytes());
    }

    @Test
    public void byRecordingSplitsTheSameWayAsBelongingTo() {
        List<RecordingTimeline.Session> sessions = twoRecordings();
        LaneTrack lane = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("early.mp4", T0 - 2 * SEC, MIN, 1),
                new RecordingTimeline.Source("after.mp4", T0 + 3 * MIN + 10 * SEC, MIN, 1),
                new RecordingTimeline.Source("gap.mp4", T0 + 5 * MIN, MIN, 1),
                new RecordingTimeline.Source("near2.mp4", T0 + 9 * MIN, MIN, 1),
                new RecordingTimeline.Source("t.mp4", T0 + 11 * MIN, MIN, 1)));
        List<LaneTrack> split = lane.byRecording(sessions, SEGMENT);
        assertEquals(sessions.size(), split.size());
        for (int i = 0; i < sessions.size(); i++) {
            assertEquals(pathsOf(lane.belongingTo(sessions, i, SEGMENT)), pathsOf(split.get(i)));
        }
        assertEquals(Arrays.asList("early.mp4", "after.mp4"), pathsOf(split.get(0)));
        assertEquals(Arrays.asList("near2.mp4", "t.mp4"), pathsOf(split.get(1)));
    }

    @Test
    public void aClipAcrossTheSurroundRestartBelongsToTheRecordingItShowsIn() {
        List<RecordingTimeline.Session> sessions = twoRecordings();
        LaneTrack lane = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("across.mp4", T0 + 10 * MIN - 40 * SEC, MIN, 1)));
        assertTrue(lane.shownIn(sessions.get(0)).isEmpty());
        assertEquals(1, lane.shownIn(sessions.get(1)).size());
        assertTrue(lane.belongingTo(sessions, 0, SEGMENT).isEmpty());
        assertEquals(1, lane.belongingTo(sessions, 1, SEGMENT).size());
    }

    @Test
    public void aClipBetweenTwoRecordingsBelongsToTheNearerOne() {
        List<RecordingTimeline.Session> sessions = twoRecordings();
        LaneTrack lane = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("near1.mp4", T0 + 3 * MIN + 20 * SEC, MIN, 1),
                new RecordingTimeline.Source("near2.mp4", T0 + 9 * MIN, MIN, 1),
                new RecordingTimeline.Source("near2b.mp4", T0 + 8 * MIN + 30 * SEC, MIN, 1)));
        assertEquals(Arrays.asList("near1.mp4"), pathsOf(lane.belongingTo(sessions, 0, 10 * MIN)));
        assertEquals(Arrays.asList("near2b.mp4", "near2.mp4"),
                pathsOf(lane.belongingTo(sessions, 1, 10 * MIN)));
        assertEquals(Arrays.asList("near1.mp4"), pathsOf(lane.belongingTo(sessions, 0, SEGMENT)));
        assertEquals(Arrays.asList("near2b.mp4", "near2.mp4"),
                pathsOf(lane.belongingTo(sessions, 1, SEGMENT)));
    }

    private static List<RecordingTimeline.Session> threeMinutesApart() {
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(Arrays.asList(
                new RecordingTimeline.Source("a.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("b.mp4", T0 + 4 * MIN, MIN, 10)));
        assertEquals(2, sessions.size());
        return sessions;
    }

    @Test
    public void equallyNearGoesToTheEarlierRecording() {
        List<RecordingTimeline.Session> sessions = threeMinutesApart();
        LaneTrack between = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("middle.mp4", T0 + 2 * MIN, MIN, 1)));
        assertEquals(1, between.belongingTo(sessions, 0, SEGMENT).size());
        assertTrue(between.belongingTo(sessions, 1, SEGMENT).isEmpty());

        List<RecordingTimeline.Session> split = RecordingTimeline.build(Arrays.asList(
                new RecordingTimeline.Source("a.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("b.mp4", T0 + MIN + 30 * SEC, MIN, 10)));
        assertEquals(2, split.size());
        LaneTrack across = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("even.mp4", T0 + 50 * SEC, 50 * SEC, 1),
                new RecordingTimeline.Source("more2.mp4", T0 + 55 * SEC, MIN, 1)));
        assertEquals(Arrays.asList("even.mp4"), pathsOf(across.belongingTo(split, 0, SEGMENT)));
        assertEquals(Arrays.asList("more2.mp4"), pathsOf(across.belongingTo(split, 1, SEGMENT)));
    }

    @Test
    public void aClipMoreThanOneSegmentAwayBelongsToNoRecording() {
        List<RecordingTimeline.Session> sessions = twoRecordings();
        long end = sessions.get(0).endEpochMs();
        LaneTrack justBefore = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("b.mp4", T0 - 2 * MIN, MIN, 1)));
        LaneTrack tooEarly = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("b.mp4", T0 - 2 * MIN - SEC, MIN, 1)));
        LaneTrack justAfter = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("a.mp4", end + SEGMENT, MIN, 1)));
        LaneTrack tooLate = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("a.mp4", end + SEGMENT + SEC, MIN, 1)));
        assertEquals(1, justBefore.belongingTo(sessions, 0, SEGMENT).size());
        assertEquals(1, justAfter.belongingTo(sessions, 0, SEGMENT).size());
        for (int i = 0; i < sessions.size(); i++) {
            assertTrue(tooEarly.belongingTo(sessions, i, SEGMENT).isEmpty());
            assertTrue(tooLate.belongingTo(sessions, i, SEGMENT).isEmpty());
        }
        assertEquals(-1, LaneTrack.recordingOf(tooLate.clip(0), sessions, SEGMENT));
    }

    @Test
    public void cabinFootageBeforeTheSurroundJoinedDoesNotStrayToTheDayBefore() {
        long day = 24 * 60 * MIN;
        List<RecordingTimeline.Session> sessions = RecordingTimeline.build(Arrays.asList(
                new RecordingTimeline.Source("yesterday.mp4", T0 - day, 30 * MIN, 10),
                new RecordingTimeline.Source("today1.mp4", T0, MIN, 10),
                new RecordingTimeline.Source("today2.mp4", T0 + MIN, MIN, 10)));
        assertEquals(2, sessions.size());
        LaneTrack rear = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("c1.mp4", T0 - 3 * MIN, MIN, 1),
                new RecordingTimeline.Source("c2.mp4", T0 - 2 * MIN, MIN, 1),
                new RecordingTimeline.Source("c3.mp4", T0 - MIN, MIN, 1),
                new RecordingTimeline.Source("c4.mp4", T0, MIN, 1)));
        assertTrue("前一天那条一个都不收", rear.belongingTo(sessions, 0, SEGMENT).isEmpty());
        assertEquals(Arrays.asList("c2.mp4", "c3.mp4", "c4.mp4"),
                pathsOf(rear.belongingTo(sessions, 1, SEGMENT)));
    }

    @Test
    public void aLaneThatLeftAndRejoinedHasNoFootageInBetween() {
        LaneTrack rear = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("cut.mp4", T0 + SEC, 70 * SEC, 1),
                new RecordingTimeline.Source("rejoined.mp4", T0 + 2 * MIN + 30 * SEC, 30 * SEC, 1)))
                .shownIn(surround());
        assertEquals(2, rear.size());
        assertNotNull(rear.at(T0 + MIN));
        assertNull("停着的那段：该路此时无录像", rear.at(T0 + 2 * MIN));
        LaneTrack.Hit hit = rear.at(T0 + 2 * MIN + 40 * SEC);
        assertNotNull(hit);
        assertEquals("rejoined.mp4", hit.clip.path);
        assertEquals(10 * SEC, hit.offsetMs);
    }

    @Test
    public void aRecordingWithoutFilesOfTheLaneShowsNoneOfIt() {
        LaneTrack rear = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("elsewhere.mp4", T0 + 20 * MIN, MIN, 1)));
        assertTrue(rear.shownIn(surround()).isEmpty());
    }

    @Test
    public void unreadableClipsAreSkipped() {
        LaneTrack track = LaneTrack.of(Arrays.asList(
                new RecordingTimeline.Source("broken.mp4", T0, 0L, 1),
                new RecordingTimeline.Source("ok.mp4", T0 + MIN, MIN, 1)));
        assertEquals(1, track.size());
        assertTrue(LaneTrack.EMPTY.isEmpty());
    }
}
