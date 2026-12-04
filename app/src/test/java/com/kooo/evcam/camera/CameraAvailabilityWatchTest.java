/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CameraAvailabilityWatchTest {

    @Test
    public void aDroppedNotificationForgetsWhatItHeard() {
        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        ledger.heard("2", true, true, false, false, 1_000);
        ledger.replayed(java.util.Collections.singletonMap("2", true), java.util.Arrays.asList("1", "2"), 1_001);
        org.junit.Assert.assertTrue("回放里没有 1：不在", ledger.word("1").absent);
        ledger.heard("2", false, false, false, false, 2_000);
        org.junit.Assert.assertEquals("别人引起的变化", 2_000, ledger.lastOthersChangeAt());

        ledger.reset();
        org.junit.Assert.assertEquals(0, ledger.lastOthersChangeAt());
        org.junit.Assert.assertSame(CameraAvailabilityWatch.Word.NONE, ledger.word("2"));
        org.junit.Assert.assertSame("还没收全过回放：判不出不在", CameraAvailabilityWatch.Word.NONE, ledger.word("1"));

        org.junit.Assert.assertEquals(CameraAvailabilityWatch.Cause.INITIAL,
                ledger.heard("2", true, true, false, false, 9_000));
        ledger.replayed(java.util.Collections.singletonMap("2", true), java.util.Arrays.asList("1", "2"), 9_001);
        org.junit.Assert.assertEquals(Boolean.TRUE, ledger.word("2").free);
        org.junit.Assert.assertTrue(ledger.word("1").absent);
        org.junit.Assert.assertEquals("重新挂上时才发现它不在：不挡安静", 0, ledger.lastOthersChangeAt());
    }

    private static final CameraAvailabilityWatch.Cause INITIAL = CameraAvailabilityWatch.Cause.INITIAL;
    private static final CameraAvailabilityWatch.Cause SAME = CameraAvailabilityWatch.Cause.SAME;
    private static final CameraAvailabilityWatch.Cause OURS = CameraAvailabilityWatch.Cause.OURS;
    private static final CameraAvailabilityWatch.Cause OTHERS = CameraAvailabilityWatch.Cause.OTHERS;

    private static final Boolean FREE = Boolean.TRUE;
    private static final Boolean BUSY = Boolean.FALSE;
    private static final List<String> SLOTS = Arrays.asList("2", "1", "0");

    @Test
    public void whetherWeHoldItInTheServiceComesFromTheLedgerSoAnotherPipelinesKickedCloseIsRead() {
        Object otherPipeline = new Object();
        CameraRound round = CameraRounds.process().issue("9", otherPipeline, CameraSlots.KEY_CABIN_REAR, 0);
        try {
            assertTrue("在开：我们的", CameraAvailabilityWatch.weHoldOrOpen("9"));
            CameraRound.Call call = round.beginCall(0);
            round.returned(call, 0);
            Object device = new Object();
            assertEquals(CameraRound.Action.ADOPT, round.opened(call, device, 10));
            assertTrue(CameraAvailabilityWatch.weHoldOrOpen("9"));
            assertFalse("设备在手上：不是我们在开或关", CameraAvailabilityWatch.ourStepInFlight("9"));
            assertEquals(CameraRound.Action.LOST, round.failed(call, device, true, 20));
            assertFalse("被踢之后那一次关：相机服务说的「被占用」是新的主人", CameraAvailabilityWatch.weHoldOrOpen("9"));
            assertTrue("那一次关在途：我们的", CameraAvailabilityWatch.ourStepInFlight("9"));
            round.closed(device, 30);
            assertTrue(round.takeEnd());
        } finally {
            CameraRounds.process().end(round, 40);
        }
        assertFalse("那一轮结束了：不是我们的", CameraAvailabilityWatch.weHoldOrOpen("9"));
        assertFalse(CameraAvailabilityWatch.ourStepInFlight("9"));
    }

    @Test
    public void onlyOneSchedulerIsAskedWhetherAStepIsOurs() {
        final List<String> asked = new ArrayList<>();
        try {
            CameraAvailabilityWatch.setListener(listener(asked, "old", false));
            CameraAvailabilityWatch.setListener(listener(asked, "new", true));
            assertTrue(CameraAvailabilityWatch.ourStepInFlight("8"));
            assertEquals(Collections.singletonList("new 8"), asked);
        } finally {
            CameraAvailabilityWatch.setListener(null);
        }
        assertFalse("没接上：照账本（这一台没有一轮）", CameraAvailabilityWatch.ourStepInFlight("8"));
    }

    private static CameraAvailabilityWatch.Listener listener(final List<String> asked, final String name,
                                                             final boolean answer) {
        return new CameraAvailabilityWatch.Listener() {
            @Override
            public boolean ourStepInFlight(String cameraId) {
                asked.add(name + " " + cameraId);
                return answer;
            }

            @Override
            public void onServiceChanged() {
            }
        };
    }

    @Test
    public void theRegistrationReplayIsNotAChange() {
        assertEquals(INITIAL, CameraAvailabilityWatch.classify(true, null, true, false));
        assertEquals(INITIAL, CameraAvailabilityWatch.classify(true, null, false, false));
        assertEquals(INITIAL, CameraAvailabilityWatch.classify(true, null, false, true));
        assertEquals("回放说的和记的不一样也只是现状", INITIAL,
                CameraAvailabilityWatch.classify(true, BUSY, true, false));
    }

    @Test
    public void aRepeatOfWhatWeRecordedIsNotAChange() {
        assertEquals(SAME, CameraAvailabilityWatch.classify(false, FREE, true, false));
        assertEquals(SAME, CameraAvailabilityWatch.classify(false, BUSY, false, false));
        assertEquals(SAME, CameraAvailabilityWatch.classify(false, BUSY, false, true));
    }

    @Test
    public void ourOwnOpenOrCloseDoesNotHoldUpQuiet() {
        assertEquals(OURS, CameraAvailabilityWatch.classify(false, FREE, false, true));
        assertEquals(OURS, CameraAvailabilityWatch.classify(false, BUSY, true, true));
    }

    @Test
    public void aFreeWhileWeHoldItSteadilyIsSomeoneElses() {
        assertEquals(OTHERS, CameraAvailabilityWatch.classify(false, BUSY, true, false));
    }

    @Test
    public void takesAndReleasesByOthersAreOthers() {
        assertEquals(OTHERS, CameraAvailabilityWatch.classify(false, FREE, false, false));
        assertEquals(OTHERS, CameraAvailabilityWatch.classify(false, BUSY, true, false));
    }

    @Test
    public void fieldD_aReleaseAndASpuriousFreeTogether() {
        assertEquals("1 放开", OTHERS, CameraAvailabilityWatch.classify(false, BUSY, true, false));
        assertEquals("2 乱报", OTHERS, CameraAvailabilityWatch.classify(false, BUSY, true, false));
    }

    @Test
    public void aCameraComingBackIsAChange() {
        assertEquals(OTHERS, CameraAvailabilityWatch.classify(false, null, true, false));
        assertEquals(OTHERS, CameraAvailabilityWatch.classify(false, null, false, false));
        assertEquals(OURS, CameraAvailabilityWatch.classify(false, null, false, true));
    }

    @Test
    public void anAgreeingSnapshotChangesNothing() {
        Map<String, Boolean> recorded = map("0", FREE, "1", BUSY, "2", FREE);
        assertTrue(CameraAvailabilityWatch.merge(recorded, set(), map("0", FREE, "1", BUSY, "2", FREE), SLOTS)
                .isEmpty());
    }

    @Test
    public void aMissedWordIsTakenFromTheSnapshot() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("0", FREE, "1", BUSY, "2", FREE), set(), map("0", FREE, "1", FREE, "2", FREE), SLOTS);
        assertEquals(1, fixes.size());
        CameraAvailabilityWatch.Correction fix = fixes.get(0);
        assertEquals("1", fix.cameraId);
        assertEquals(BUSY, fix.before);
        assertFalse(fix.wasAbsent);
        assertEquals(FREE, fix.after);
        assertFalse(fix.nowAbsent());
        assertTrue(fix.changed());
        assertEquals("1: busy -> free", fix.toString());
    }

    @Test
    public void aSlotMissingFromTheFirstReplayIsAbsent() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("0", FREE, "2", FREE), set(), map("0", FREE, "2", FREE), SLOTS);
        assertEquals(1, fixes.size());
        CameraAvailabilityWatch.Correction fix = fixes.get(0);
        assertEquals("1", fix.cameraId);
        assertNull(fix.before);
        assertTrue(fix.nowAbsent());
        assertFalse("从没记过它：只是补上", fix.changed());
    }

    @Test
    public void mergingTheWholeFirstReplayIsNotAChange() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                new HashMap<>(), set(), map("0", FREE, "2", BUSY), SLOTS);
        assertEquals(3, fixes.size());
        for (CameraAvailabilityWatch.Correction fix : fixes) {
            assertFalse(fix.toString(), fix.changed());
        }
        assertEquals("1", fixes.get(1).cameraId);
        assertTrue(fixes.get(1).nowAbsent());
        assertEquals(BUSY, fixes.get(2).after);
    }

    @Test
    public void aCameraThatDisappearsIsMarkedAbsent() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("0", FREE, "1", BUSY, "2", FREE), set(), map("0", FREE, "2", FREE), SLOTS);
        assertEquals(1, fixes.size());
        assertEquals("1", fixes.get(0).cameraId);
        assertTrue(fixes.get(0).nowAbsent());
        assertTrue(fixes.get(0).changed());
        assertEquals("1: busy -> absent", fixes.get(0).toString());
    }

    @Test
    public void stillAbsentChangesNothing() {
        assertTrue(CameraAvailabilityWatch.merge(map("0", FREE, "2", FREE), set("1"),
                map("0", FREE, "2", FREE), SLOTS).isEmpty());
    }

    @Test
    public void anAbsentCameraThatReappearsIsAChange() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("0", FREE, "2", FREE), set("1"), map("0", FREE, "1", FREE, "2", FREE), SLOTS);
        assertEquals(1, fixes.size());
        CameraAvailabilityWatch.Correction fix = fixes.get(0);
        assertEquals("1", fix.cameraId);
        assertTrue(fix.wasAbsent);
        assertNull(fix.before);
        assertEquals(FREE, fix.after);
        assertTrue(fix.changed());
        assertEquals("1: absent -> free", fix.toString());
    }

    @Test
    public void absentWinsOverAStaleRecord() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("1", FREE), set("1"), map("1", FREE), Collections.singletonList("1"));
        assertEquals(1, fixes.size());
        assertTrue(fixes.get(0).wasAbsent);
        assertNull(fixes.get(0).before);
    }

    @Test
    public void otherCamerasAndNullSlotsAreHandled() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("3", FREE), set(), map("0", FREE), Arrays.asList("0", null));
        assertEquals(2, fixes.size());
        assertEquals("0", fixes.get(0).cameraId);
        assertFalse(fixes.get(0).changed());
        assertEquals("3", fixes.get(1).cameraId);
        assertTrue(fixes.get(1).nowAbsent());
        assertTrue(fixes.get(1).changed());
    }

    @Test
    public void correctionsComeInCameraOrder() {
        List<CameraAvailabilityWatch.Correction> fixes = CameraAvailabilityWatch.merge(
                map("0", BUSY, "1", BUSY, "2", BUSY), set(), map("2", FREE, "0", FREE), SLOTS);
        assertEquals(3, fixes.size());
        assertEquals("0", fixes.get(0).cameraId);
        assertEquals("1", fixes.get(1).cameraId);
        assertEquals("2", fixes.get(2).cameraId);
    }

    @Test
    public void nothingIsAbsentBeforeAReplay() {
        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        CameraAvailabilityWatch.Word word = ledger.word("1");
        assertNull(word.free);
        assertFalse(word.absent);
        assertFalse(word.ours);
        assertEquals(0, word.at);
        assertEquals(0, ledger.lastOthersChangeAt());
    }

    @Test
    public void theRegistrationReplayIsRecordedButIsNotAChange() {
        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        assertEquals(INITIAL, ledger.heard("1", false, true, false, false, 100));
        assertEquals(INITIAL, ledger.heard("2", false, true, false, true, 100));
        assertEquals(INITIAL, ledger.heard("0", true, true, false, false, 100));
        assertEquals(BUSY, ledger.word("1").free);
        assertFalse("别的程序拿着", ledger.word("1").ours);
        assertTrue("那一刻是我们拿着", ledger.word("2").ours);
        assertEquals(FREE, ledger.word("0").free);
        assertEquals(100, ledger.word("0").at);
        assertEquals(0, ledger.lastOthersChangeAt());
    }

    @Test
    public void aSlotNeverHeardAfterTheReplayIsAbsent() {
        CameraAvailabilityWatch.Ledger early = coldStartWithoutCabinRear(new ArrayList<String>());
        assertTrue(early.word("1").absent);
        assertNull(early.word("1").free);
        assertEquals(120, early.word("1").at);
        assertFalse(early.word("0").absent);
        assertEquals(0, early.lastOthersChangeAt());

        CameraAvailabilityWatch.Ledger known = coldStartWithoutCabinRear(SLOTS);
        assertTrue(known.word("1").absent);
        assertEquals(120, known.word("1").at);
        assertEquals(0, known.lastOthersChangeAt());
    }

    @Test
    public void aWordForAnAbsentCameraClearsTheMark() {
        CameraAvailabilityWatch.Ledger ledger = coldStartWithoutCabinRear(new ArrayList<String>());
        assertEquals(OTHERS, ledger.heard("1", true, false, false, false, 5_000));
        CameraAvailabilityWatch.Word word = ledger.word("1");
        assertFalse(word.absent);
        assertEquals(FREE, word.free);
        assertFalse(word.ours);
        assertEquals(5_000, word.at);
        assertEquals(5_000, ledger.lastOthersChangeAt());
    }

    @Test
    public void ourOwnOpenAndCloseAreRecordedAsOurs() {
        CameraAvailabilityWatch.Ledger ledger = coldStartWithoutCabinRear(SLOTS);
        assertEquals(OURS, ledger.heard("2", false, false, true, true, 1_000));
        assertEquals(BUSY, ledger.word("2").free);
        assertTrue(ledger.word("2").ours);
        assertEquals(OURS, ledger.heard("2", true, false, true, false, 2_000));
        assertEquals(FREE, ledger.word("2").free);
        assertEquals(2_000, ledger.word("2").at);
        assertEquals(0, ledger.lastOthersChangeAt());
    }

    @Test
    public void aSpuriousFreeIsOthersAndStaysTheLastWord() {
        CameraAvailabilityWatch.Ledger ledger = coldStartWithoutCabinRear(SLOTS);
        ledger.heard("2", false, false, true, true, 1_000);
        assertEquals(OTHERS, ledger.heard("2", true, false, false, true, 3_000));
        assertEquals(3_000, ledger.lastOthersChangeAt());
        assertEquals(SAME, ledger.heard("2", true, false, false, true, 9_000));
        CameraAvailabilityWatch.Word word = ledger.word("2");
        assertEquals(FREE, word.free);
        assertFalse(word.ours);
        assertEquals("重复的那一声不改时刻", 3_000, word.at);
        assertEquals(3_000, ledger.lastOthersChangeAt());
    }

    @Test
    public void anAskThatAgreesChangesNothing() {
        CameraAvailabilityWatch.Ledger ledger = coldStartWithoutCabinRear(SLOTS);
        ledger.heard("2", false, false, true, true, 1_000);
        assertTrue(ledger.replayed(map("0", FREE, "2", BUSY), SLOTS, 31_000).isEmpty());
        assertEquals(1_000, ledger.word("2").at);
        assertTrue(ledger.word("1").absent);
        assertEquals(120, ledger.word("1").at);
        assertEquals(0, ledger.lastOthersChangeAt());
    }

    @Test
    public void aMissedWordFromAnAskIsAnOthersChange() {
        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        ledger.heard("0", true, true, false, false, 100);
        ledger.heard("1", false, true, false, false, 100);
        ledger.heard("2", true, true, false, false, 100);
        ledger.replayed(map("0", FREE, "1", BUSY, "2", FREE), SLOTS, 120);
        List<CameraAvailabilityWatch.Correction> fixes =
                ledger.replayed(map("0", FREE, "1", FREE, "2", FREE), SLOTS, 30_000);
        assertEquals(1, fixes.size());
        assertEquals("1: busy -> free", fixes.get(0).toString());
        CameraAvailabilityWatch.Word word = ledger.word("1");
        assertEquals(FREE, word.free);
        assertFalse(word.ours);
        assertEquals(30_000, word.at);
        assertEquals(30_000, ledger.lastOthersChangeAt());
    }

    @Test
    public void aCameraThatVanishesIsAbsentUntilItSpeaksAgain() {
        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        ledger.heard("0", true, true, false, false, 100);
        ledger.heard("1", true, true, false, false, 100);
        ledger.heard("2", true, true, false, false, 100);
        ledger.replayed(map("0", FREE, "1", FREE, "2", FREE), SLOTS, 120);
        ledger.heard("1", false, false, true, true, 1_000);

        List<CameraAvailabilityWatch.Correction> fixes = ledger.replayed(map("0", FREE, "2", FREE), SLOTS, 31_000);
        assertEquals(1, fixes.size());
        assertEquals("1: busy -> absent", fixes.get(0).toString());
        assertTrue(ledger.word("1").absent);
        assertNull(ledger.word("1").free);
        assertEquals(31_000, ledger.word("1").at);
        assertEquals(31_000, ledger.lastOthersChangeAt());

        assertTrue(ledger.replayed(map("0", FREE, "2", FREE), SLOTS, 61_000).isEmpty());
        assertEquals(31_000, ledger.word("1").at);
        assertEquals(31_000, ledger.lastOthersChangeAt());

        assertEquals(OTHERS, ledger.heard("1", true, false, false, false, 600_000));
        assertFalse(ledger.word("1").absent);
        assertEquals(FREE, ledger.word("1").free);
        assertEquals(600_000, ledger.lastOthersChangeAt());
    }

    @Test
    public void anAbsentCameraBackInAnAskIsAChange() {
        CameraAvailabilityWatch.Ledger known = coldStartWithoutCabinRear(SLOTS);
        List<CameraAvailabilityWatch.Correction> fixes =
                known.replayed(map("0", FREE, "1", FREE, "2", FREE), SLOTS, 40_000);
        assertEquals(1, fixes.size());
        assertEquals("1: absent -> free", fixes.get(0).toString());
        assertFalse(known.word("1").absent);
        assertEquals(FREE, known.word("1").free);
        assertEquals(40_000, known.lastOthersChangeAt());

        CameraAvailabilityWatch.Ledger early = coldStartWithoutCabinRear(new ArrayList<String>());
        fixes = early.replayed(map("0", FREE, "1", FREE, "2", FREE), SLOTS, 40_000);
        assertEquals(1, fixes.size());
        assertEquals("1: absent -> free", fixes.get(0).toString());
        assertTrue(fixes.get(0).changed());
        assertFalse(early.word("1").absent);
        assertEquals(40_000, early.lastOthersChangeAt());
    }

    @Test
    public void anEmptyReplayChangesNothing() {
        CameraAvailabilityWatch.Ledger fresh = new CameraAvailabilityWatch.Ledger();
        assertTrue(fresh.replayed(new HashMap<String, Boolean>(), SLOTS, 100).isEmpty());
        assertFalse("没收全过回放：还判不出不在", fresh.word("1").absent);

        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        ledger.heard("0", true, true, false, false, 100);
        ledger.heard("1", false, true, false, false, 100);
        ledger.heard("2", true, true, false, false, 100);
        ledger.replayed(map("0", FREE, "1", BUSY, "2", FREE), SLOTS, 120);
        assertTrue(ledger.replayed(new HashMap<String, Boolean>(), SLOTS, 30_000).isEmpty());
        assertEquals(BUSY, ledger.word("1").free);
        assertFalse(ledger.word("1").absent);
        assertEquals(FREE, ledger.word("0").free);
        assertEquals(0, ledger.lastOthersChangeAt());
    }

    private static CameraAvailabilityWatch.Ledger coldStartWithoutCabinRear(List<String> slots) {
        CameraAvailabilityWatch.Ledger ledger = new CameraAvailabilityWatch.Ledger();
        ledger.heard("0", true, true, false, false, 100);
        ledger.heard("2", true, true, false, false, 100);
        List<CameraAvailabilityWatch.Correction> fixes = ledger.replayed(map("0", FREE, "2", FREE), slots, 120);
        for (CameraAvailabilityWatch.Correction fix : fixes) {
            assertTrue(fix.toString(), fix.nowAbsent());
            assertFalse("第一次记，不算变化", fix.changed());
        }
        return ledger;
    }

    private static Map<String, Boolean> map(Object... pairs) {
        Map<String, Boolean> out = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put((String) pairs[i], (Boolean) pairs[i + 1]);
        }
        return out;
    }

    private static Set<String> set(String... ids) {
        return new HashSet<>(Arrays.asList(ids));
    }
}
