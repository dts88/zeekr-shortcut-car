/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.camera.CodecVideoRecorder;
import com.kooo.evcam.zeekr.RecordingTimeline;

import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class LockWindowTest {

    private static final long SEC = 1_000L;
    private static final long MIN = 60_000L;

    private static final long T0 = RecordingTimeline.parseStartEpochMs("20261004_120000_surround.mp4");

    private static final String SURROUND = "surround";
    private static final String CABIN_FRONT = "cabinfront";
    private static final String CABIN_REAR = "cabinrear";

    private static String clip(long offsetMs, String slot) {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date(T0 + offsetMs))
                + "_" + slot + ".mp4";
    }

    private static List<String> clips(String slot, long segmentMs, int count) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            names.add(clip(i * segmentMs, slot));
        }
        return names;
    }

    private static Map<String, Long> lengths(Object... slotAndMs) {
        Map<String, Long> map = new HashMap<>();
        for (int i = 0; i < slotAndMs.length; i += 2) {
            map.put((String) slotAndMs[i], (Long) slotAndMs[i + 1]);
        }
        return map;
    }

    private static Map<String, Long> allOneMinute() {
        return lengths(SURROUND, MIN, CABIN_FRONT, MIN, CABIN_REAR, MIN);
    }

    private static Set<String> lockedFor(long flashOffsetMs, List<String> names, Map<String, Long> lengths) {
        return LockWindow.around(T0 + flashOffsetMs).overlapping(names, lengths, MIN);
    }

    private static Set<String> setOf(String... names) {
        return new TreeSet<>(Arrays.asList(names));
    }

    private static List<String> threeCameras(int segments) {
        List<String> names = new ArrayList<>();
        names.addAll(clips(SURROUND, MIN, segments));
        names.addAll(clips(CABIN_FRONT, MIN, segments));
        names.addAll(clips(CABIN_REAR, MIN, segments));
        return names;
    }

    @Test
    public void ownersExampleLocksTheMinuteBeforeAndTheMinuteAfterOnEveryCamera() {
        Set<String> locked = lockedFor(MIN + 5 * SEC, threeCameras(3), allOneMinute());
        assertEquals(setOf(
                clip(0, SURROUND), clip(MIN, SURROUND),
                clip(0, CABIN_FRONT), clip(MIN, CABIN_FRONT),
                clip(0, CABIN_REAR), clip(MIN, CABIN_REAR)), locked);
    }

    @Test
    public void theWindowIsTenSecondsEachSide() {
        LockWindow window = LockWindow.around(T0 + MIN);
        assertEquals(T0 + MIN - 10 * SEC, window.startMs);
        assertEquals(T0 + MIN + 10 * SEC, window.endMs);
    }

    @Test
    public void theHazardWindowRunsFromAMinuteBeforeTheLightsCameOnUntilTheyWentOff() {
        LockWindow window = LockWindow.hazard(T0 + 5 * MIN + 30 * SEC, T0 + 7 * MIN + 10 * SEC);
        assertEquals(T0 + 4 * MIN + 30 * SEC, window.startMs);
        assertEquals(T0 + 7 * MIN + 10 * SEC, window.endMs);
        LockWindow justOn = LockWindow.hazard(T0 + 5 * MIN, T0 + 5 * MIN);
        assertEquals(T0 + 4 * MIN, justOn.startMs);
        assertEquals(T0 + 5 * MIN, justOn.endMs);
    }

    @Test
    public void hazardLightsLockEverySegmentFromTheMinuteBeforeUntilTheyGoOff() {
        Set<String> locked = LockWindow.hazard(T0 + 5 * MIN + 30 * SEC, T0 + 7 * MIN + 10 * SEC)
                .overlapping(threeCameras(10), allOneMinute(), MIN);
        Set<String> expected = new TreeSet<>();
        for (String slot : Arrays.asList(SURROUND, CABIN_FRONT, CABIN_REAR)) {
            for (long minute = 4; minute <= 7; minute++) {
                expected.add(clip(minute * MIN, slot));
            }
        }
        assertEquals(expected, locked);
    }

    @Test
    public void aSegmentThatStartsAfterTheFlashIsLockedOnceItExists() {
        long flash = 55 * SEC;
        Set<String> firstPass = lockedFor(flash, threeCameras(1), allOneMinute());
        assertEquals(setOf(clip(0, SURROUND), clip(0, CABIN_FRONT), clip(0, CABIN_REAR)), firstPass);

        Set<String> secondPass = lockedFor(flash, threeCameras(2), allOneMinute());
        assertEquals(setOf(
                clip(0, SURROUND), clip(MIN, SURROUND),
                clip(0, CABIN_FRONT), clip(MIN, CABIN_FRONT),
                clip(0, CABIN_REAR), clip(MIN, CABIN_REAR)), secondPass);
    }

    @Test
    public void theSecondPassWaitsUntilTheLatestFileIsOnDisk() {
        assertEquals(11 * SEC, LockWindow.SLACK_MS);
        assertEquals(6 * SEC, CodecVideoRecorder.MAX_FILE_LAG_MS);
        assertEquals(LockWindow.SLACK_MS + CodecVideoRecorder.MAX_FILE_LAG_MS + SEC, LockWindow.SECOND_PASS_DELAY_MS);
        assertEquals(18 * SEC, LockWindow.SECOND_PASS_DELAY_MS);
    }

    @Test
    public void camerasWithDifferentSegmentLengthsAreJudgedOnTheirOwnFiles() {
        List<String> names = new ArrayList<>();
        names.addAll(clips(SURROUND, MIN, 5));
        names.addAll(clips(CABIN_FRONT, 3 * MIN, 2));
        Map<String, Long> lengths = lengths(SURROUND, MIN, CABIN_FRONT, 3 * MIN);

        assertEquals(setOf(clip(2 * MIN, SURROUND), clip(0, CABIN_FRONT)),
                lockedFor(2 * MIN + 30 * SEC, names, lengths));

        assertEquals(setOf(clip(3 * MIN, SURROUND), clip(3 * MIN, CABIN_FRONT)),
                lockedFor(3 * MIN + 25 * SEC, names, lengths));
    }

    @Test
    public void theLongSegmentStillBeingWrittenIsLocked() {
        List<String> names = new ArrayList<>();
        names.addAll(clips(SURROUND, MIN, 3));
        names.add(clip(0, CABIN_FRONT));
        Set<String> locked = lockedFor(2 * MIN + 30 * SEC, names, lengths(SURROUND, MIN, CABIN_FRONT, 3 * MIN));
        assertTrue(locked.contains(clip(0, CABIN_FRONT)));
        assertEquals(setOf(clip(2 * MIN, SURROUND), clip(0, CABIN_FRONT)), locked);
    }

    @Test
    public void lengthsKeyedByTheInternalCameraKeyCountForThatSlot() {
        List<String> names = Collections.singletonList(clip(0, SURROUND));
        Set<String> locked = LockWindow.around(T0 + 2 * MIN + 30 * SEC)
                .overlapping(names, lengths("front", 3 * MIN), MIN);
        assertEquals(setOf(clip(0, SURROUND)), locked);
    }

    @Test
    public void aCameraMissingFromTheTableUsesTheFallbackLength() {
        List<String> names = Collections.singletonList(clip(0, "right"));
        LockWindow window = LockWindow.around(T0 + 4 * MIN);
        assertEquals(setOf(clip(0, "right")), window.overlapping(names, allOneMinute(), 5 * MIN));
        assertTrue(window.overlapping(names, allOneMinute(), MIN).isEmpty());
    }

    @Test
    public void theEarlierSegmentStaysLockedUntilTheWindowStartsPastItsEndPlusTheSlack() {
        List<String> names = clips(SURROUND, MIN, 4);
        assertEquals(setOf(clip(0, SURROUND), clip(MIN, SURROUND)),
                lockedFor(MIN + 13 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(0, SURROUND), clip(MIN, SURROUND)),
                lockedFor(MIN + 21 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(MIN, SURROUND)),
                lockedFor(MIN + 22 * SEC, names, allOneMinute()));
    }

    @Test
    public void aWindowEndingRightAtTheSegmentSwitchLocksTheNextSegment() {
        List<String> names = clips(SURROUND, MIN, 4);
        assertEquals(setOf(clip(MIN, SURROUND), clip(2 * MIN, SURROUND)),
                lockedFor(MIN + 50 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(MIN, SURROUND)),
                lockedFor(MIN + 49 * SEC, names, allOneMinute()));
    }

    @Test
    public void aLateFirstWriteEndsTheSegmentWhereTheNextFileStarts() {
        List<String> names = Arrays.asList(clip(0, SURROUND), clip(MIN + 8 * SEC, SURROUND));
        assertEquals(setOf(clip(0, SURROUND), clip(MIN + 8 * SEC, SURROUND)),
                lockedFor(MIN + 13 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(0, SURROUND), clip(MIN + 8 * SEC, SURROUND)),
                lockedFor(MIN + 29 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(MIN + 8 * SEC, SURROUND)),
                lockedFor(MIN + 30 * SEC, names, allOneMinute()));
    }

    @Test
    public void aCameraSwitchingLateUnderASharedNameKeepsItsEarlierSegment() {
        Set<String> locked = lockedFor(MIN + 20 * SEC, threeCameras(3), allOneMinute());
        assertTrue(locked.contains(clip(0, CABIN_REAR)));
        assertEquals(setOf(
                clip(0, SURROUND), clip(MIN, SURROUND),
                clip(0, CABIN_FRONT), clip(MIN, CABIN_FRONT),
                clip(0, CABIN_REAR), clip(MIN, CABIN_REAR)), locked);
    }

    @Test
    public void aRecordingResumedLongAfterwardsDoesNotStretchTheEarlierFile() {
        List<String> names = Arrays.asList(clip(0, SURROUND), clip(MIN + 40 * SEC, SURROUND));
        assertEquals(setOf(clip(MIN + 40 * SEC, SURROUND)),
                lockedFor(MIN + 35 * SEC, names, allOneMinute()));
    }

    @Test
    public void aWindowBeforeTheFirstFileLocksNothing() {
        List<String> names = clips(SURROUND, MIN, 2);
        assertTrue(lockedFor(-30 * SEC, names, allOneMinute()).isEmpty());
        assertTrue(LockWindow.around(T0).overlapping(Collections.<String>emptyList(), allOneMinute(), MIN)
                .isEmpty());
    }

    @Test
    public void aRecordingThatStartsInsideTheWindowIsLocked() {
        List<String> names = clips(SURROUND, MIN, 2);
        assertEquals(setOf(clip(0, SURROUND)), lockedFor(-5 * SEC, names, allOneMinute()));
    }

    @Test
    public void anOlderRecordingThatEndedLongAgoIsNotLocked() {
        List<String> names = new ArrayList<>(clips(SURROUND, MIN, 2));
        names.add(clip(-10 * MIN, SURROUND));
        assertEquals(setOf(clip(0, SURROUND)), lockedFor(30 * SEC, names, allOneMinute()));
    }

    @Test
    public void aRestartEndsTheEarlierFileWhereTheNextOneStarts() {
        List<String> names = Arrays.asList(clip(0, SURROUND), clip(20 * SEC, SURROUND));
        assertEquals(setOf(clip(20 * SEC, SURROUND)), lockedFor(45 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(0, SURROUND), clip(20 * SEC, SURROUND)),
                lockedFor(25 * SEC, names, allOneMinute()));
    }

    @Test
    public void onlyTheAppsOwnRecordingsCountAndDuplicatesAreHarmless() {
        List<String> names = new ArrayList<>(clips(SURROUND, MIN, 2));
        names.add(clip(0, SURROUND));
        names.add("holiday.mp4");
        names.add("locked.txt");
        names.add(clip(0, SURROUND).replace(".mp4", ".jpg"));
        names.add(null);
        assertEquals(setOf(clip(0, SURROUND), clip(MIN, SURROUND)),
                lockedFor(MIN + 5 * SEC, names, allOneMinute()));
    }

    @Test
    public void legacyFrontFilesAreTheSameCameraAsSurround() {
        List<String> names = Arrays.asList(clip(0, "front"), clip(MIN, SURROUND));
        assertEquals(setOf(clip(MIN, SURROUND)), lockedFor(MIN + 30 * SEC, names, allOneMinute()));
        assertEquals(setOf(clip(0, "front"), clip(MIN, SURROUND)),
                lockedFor(MIN + 5 * SEC, names, allOneMinute()));
    }
}
