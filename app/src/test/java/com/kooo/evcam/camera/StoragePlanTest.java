/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class StoragePlanTest {

    private static final long MB = 1024L * 1024L;
    private static final long GB = 1024L * MB;

    private static List<StoragePlan.Clip> group(String stamp, long bytesEach) {
        return Arrays.asList(
                new StoragePlan.Clip(stamp + "_front.mp4", bytesEach),
                new StoragePlan.Clip(stamp + "_back.mp4", bytesEach));
    }

    private static List<StoragePlan.Clip> minutes(int count, long bytesEach) {
        List<StoragePlan.Clip> clips = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            clips.addAll(group(String.format("20260917_10%02d00", i), bytesEach));
        }
        return clips;
    }

    @Test
    public void onlyTheAppsOwnFilesCount() {
        assertTrue(StoragePlan.isOwnClip("20260917_101500_front.mp4"));
        assertTrue(StoragePlan.isOwnClip("20260917_101500_left.mp4"));
        assertFalse("用户自己的视频不能动", StoragePlan.isOwnClip("holiday.mp4"));
        assertFalse(StoragePlan.isOwnClip("20260917_101500_front.mp4.tmp"));
        assertFalse(StoragePlan.isOwnClip("20260917_101500_front.jpg"));
        assertFalse(StoragePlan.isOwnClip("backup_20260917_101500_front.mp4"));
        assertTrue(StoragePlan.isOwnPhoto("20260917_101500_front.jpg"));
        assertFalse(StoragePlan.isOwnPhoto("IMG_0001.jpg"));
    }

    @Test
    public void oldNamesWithOtherDigitsSortByTheirTime() {
        String old1 = arabicDigits("20261117_083000");
        String old2 = arabicDigits("20261117_084000");
        assertTrue("以前起的名字也是自己的", StoragePlan.isOwnClip(old1 + "_front.mp4"));
        assertTrue(StoragePlan.isOwnPhoto(old1 + "_front.jpg"));
        assertEquals("20261117_083000", StoragePlan.groupOf(old1 + "_front.mp4"));

        List<StoragePlan.Clip> clips = new ArrayList<>();
        clips.addAll(group(old1, GB));
        clips.addAll(group(old2, GB));
        clips.addAll(group("20261118_090000", GB));
        clips.addAll(group("20261118_091000", GB));
        assertEquals("每一路最新的是新起的名字",
                new HashSet<>(Arrays.asList("20261118_091000_front.mp4", "20261118_091000_back.mp4")),
                StoragePlan.newestOfEachSlot(clips));

        StoragePlan.Decision decision = StoragePlan.decide(clips, 8 * GB, 50 * GB, 2 * GB);
        assertEquals(StoragePlan.Verdict.DELETE, decision.verdict);
        assertEquals("先删最旧的那一组（以前的名字），新录的不动",
                Arrays.asList(old1 + "_front.mp4", old1 + "_back.mp4"), decision.toDelete);
    }

    private static String arabicDigits(String ascii) {
        StringBuilder out = new StringBuilder(ascii);
        for (int i = 0; i < out.length(); i++) {
            char c = out.charAt(i);
            if (c >= '0' && c <= '9') {
                out.setCharAt(i, (char) ('\u0660' + (c - '0')));
            }
        }
        return out.toString();
    }

    @Test
    public void withoutACapNothingIsEverDeleted() {
        StoragePlan.Decision plenty = StoragePlan.decide(minutes(60, 500 * MB), 0, 50 * GB, GB);
        assertEquals(StoragePlan.Verdict.OK, plenty.verdict);
        assertTrue(plenty.toDelete.isEmpty());
    }

    @Test
    public void withoutACapAFullDriveStopsRecording() {
        StoragePlan.Decision full = StoragePlan.decide(minutes(60, 500 * MB), 0, 300 * MB, GB);
        assertEquals(StoragePlan.Verdict.FULL, full.verdict);
        assertTrue(full.capless);
        assertTrue(full.toDelete.isEmpty());
    }

    @Test
    public void underTheCapNothingHappens() {
        StoragePlan.Decision decision = StoragePlan.decide(minutes(10, 100 * MB), 10 * GB, 50 * GB,
                200 * MB);
        assertEquals(StoragePlan.Verdict.OK, decision.verdict);
    }

    @Test
    public void overTheCapTheOldestGroupsGoFirst() {
        List<StoragePlan.Clip> clips = minutes(30, 100 * MB);
        StoragePlan.Decision decision = StoragePlan.decide(clips, 5 * GB, 50 * GB, 200 * MB);
        assertEquals(StoragePlan.Verdict.DELETE, decision.verdict);
        assertTrue(decision.toDelete.contains("20260917_100000_front.mp4"));
        assertTrue(decision.toDelete.contains("20260917_100000_back.mp4"));
        assertFalse("较新的不该动", decision.toDelete.contains("20260917_102900_front.mp4"));
        long used = 30 * 2 * 100 * MB;
        assertTrue(used - decision.deleteBytes + 200 * MB <= 5 * GB);
    }

    @Test
    public void groupsAreDeletedWhole() {
        StoragePlan.Decision decision = StoragePlan.decide(minutes(30, 100 * MB), 5 * GB, 50 * GB,
                200 * MB);
        for (String name : decision.toDelete) {
            String stamp = StoragePlan.groupOf(name);
            assertTrue("半组: " + stamp, decision.toDelete.contains(stamp + "_front.mp4"));
            assertTrue("半组: " + stamp, decision.toDelete.contains(stamp + "_back.mp4"));
        }
    }

    @Test
    public void theGroupBeingWrittenIsNeverDeleted() {
        List<StoragePlan.Clip> clips = minutes(3, GB);
        StoragePlan.Decision decision = StoragePlan.decide(clips, GB, 50 * GB, 2 * GB);
        assertFalse(decision.toDelete.contains("20260917_100200_front.mp4"));
        assertFalse(decision.toDelete.contains("20260917_100200_back.mp4"));

        StoragePlan.Decision onlyCurrent = StoragePlan.decide(group("20260917_100000", GB), GB,
                50 * GB, 2 * GB);
        assertEquals(StoragePlan.Verdict.OK, onlyCurrent.verdict);
    }

    @Test
    public void aDriveSmallerThanTheCapStillKeepsItsMargin() {
        StoragePlan.Decision decision = StoragePlan.decide(minutes(15, 100 * MB), 100 * GB,
                200 * MB, 200 * MB);
        assertEquals(StoragePlan.Verdict.DELETE, decision.verdict);
        assertTrue(decision.deleteBytes >= 512 * MB - 200 * MB);
    }

    @Test
    public void doesNotDeleteWhenDeletingEverythingWouldNotHelp() {
        StoragePlan.Decision decision = StoragePlan.decide(minutes(2, 10 * MB), 100 * GB,
                100 * MB, 200 * MB);
        assertEquals(StoragePlan.Verdict.FULL, decision.verdict);
        assertFalse(decision.capless);
        assertTrue("白删录像没有意义", decision.toDelete.isEmpty());
    }

    @Test
    public void theMarginIsTwoSegmentsButNeverTiny() {
        assertEquals(4 * GB, StoragePlan.margin(2 * GB));
        assertEquals(StoragePlan.MIN_MARGIN_BYTES, StoragePlan.margin(10 * MB));
    }

    @Test
    public void theSegmentEstimateSkipsTheGroupBeingWritten() {
        List<StoragePlan.Clip> clips = new ArrayList<>(minutes(5, 300 * MB));
        clips.addAll(group("20260917_110000", MB));
        assertEquals(600 * MB, StoragePlan.estimateSegmentBytes(clips));
        assertEquals(StoragePlan.DEFAULT_SEGMENT_BYTES,
                StoragePlan.estimateSegmentBytes(group("20260917_110000", MB)));
    }

    private static List<StoragePlan.Clip> threeLanes(String stamp, long bytesEach) {
        return Arrays.asList(
                new StoragePlan.Clip(stamp + "_surround.mp4", bytesEach),
                new StoragePlan.Clip(stamp + "_cabinfront.mp4", bytesEach),
                new StoragePlan.Clip(stamp + "_cabinrear.mp4", bytesEach));
    }

    private static List<StoragePlan.Clip> rearRejoinedOffCycle() {
        List<StoragePlan.Clip> clips = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            clips.addAll(threeLanes(String.format("20261010_09%02d00", i), 300 * MB));
        }
        clips.add(new StoragePlan.Clip("20261010_090500_surround.mp4", 100 * MB));
        clips.add(new StoragePlan.Clip("20261010_090500_cabinfront.mp4", 100 * MB));
        clips.add(new StoragePlan.Clip("20261010_090523_cabinrear.mp4", MB));
        return clips;
    }

    @Test
    public void everyLanesNewestFileIsKeptWhenARejoinedLaneStartsOffCycle() {
        StoragePlan.Decision d = StoragePlan.decide(rearRejoinedOffCycle(), GB, 100 * GB, 900 * MB);
        assertEquals(StoragePlan.Verdict.DELETE, d.verdict);
        assertFalse("环视正在写", d.toDelete.contains("20261010_090500_surround.mp4"));
        assertFalse("前座舱正在写", d.toDelete.contains("20261010_090500_cabinfront.mp4"));
        assertFalse("后座舱接回之后正在写", d.toDelete.contains("20261010_090523_cabinrear.mp4"));
        assertTrue("旧的照删", d.toDelete.contains("20261010_090000_surround.mp4"));
        assertTrue(d.toDelete.contains("20261010_090400_cabinrear.mp4"));
    }

    @Test
    public void theSegmentEstimateSumsEachLanesLastFinishedFile() {
        assertEquals(900 * MB, StoragePlan.estimateSegmentBytes(rearRejoinedOffCycle()));
    }

    @Test
    public void aLaneThatLeftKeepsItsLastGroupWhole() {
        List<StoragePlan.Clip> clips = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            clips.addAll(threeLanes(String.format("20261010_09%02d00", i), 300 * MB));
        }
        for (int i = 3; i < 6; i++) {
            String stamp = String.format("20261010_09%02d00", i);
            clips.add(new StoragePlan.Clip(stamp + "_surround.mp4", 300 * MB));
            clips.add(new StoragePlan.Clip(stamp + "_cabinfront.mp4", 300 * MB));
        }
        StoragePlan.Decision d = StoragePlan.decide(clips, GB, 100 * GB, 600 * MB);
        assertEquals(StoragePlan.Verdict.DELETE, d.verdict);
        assertTrue(d.toDelete.contains("20261010_090000_cabinrear.mp4"));
        assertFalse("后座舱最后那个", d.toDelete.contains("20261010_090200_cabinrear.mp4"));
        assertFalse("它那一组整组留着，不留半组", d.toDelete.contains("20261010_090200_surround.mp4"));
        assertTrue(d.toDelete.contains("20261010_090300_surround.mp4"));
        assertTrue(d.toDelete.contains("20261010_090300_cabinfront.mp4"));
        assertFalse("环视、前座舱正在写", d.toDelete.contains("20261010_090500_surround.mp4"));
    }

    @Test
    public void theRenamedSurroundIsOneLane() {
        List<StoragePlan.Clip> clips = Arrays.asList(
                new StoragePlan.Clip("20260917_100000_front.mp4", GB),
                new StoragePlan.Clip("20260917_100100_front.mp4", GB),
                new StoragePlan.Clip("20260917_100200_surround.mp4", GB));
        StoragePlan.Decision d = StoragePlan.decide(clips, GB, 50 * GB, GB);
        assertTrue(d.toDelete.contains("20260917_100100_front.mp4"));
        assertFalse(d.toDelete.contains("20260917_100200_surround.mp4"));
    }

    @Test
    public void lockedClipsAreNeverDeleted() {
        List<StoragePlan.Clip> clips = minutes(10, 500 * MB);
        Set<String> locked = new HashSet<>(Arrays.asList(
                "20260917_100000_front.mp4", "20260917_100000_back.mp4"));
        StoragePlan.Decision d = StoragePlan.decide(clips, locked, 8 * GB, 100 * GB, GB);
        assertEquals(StoragePlan.Verdict.DELETE, d.verdict);
        assertFalse(d.toDelete.contains("20260917_100000_front.mp4"));
        assertFalse(d.toDelete.contains("20260917_100000_back.mp4"));
        assertTrue(d.toDelete.contains("20260917_100100_front.mp4"));
        assertTrue("锁着的那组不能删，就多删后面一组", d.toDelete.contains("20260917_100300_back.mp4"));
        assertFalse(d.lockedFull);
    }

    @Test
    public void lockedFootageThatFillsTheCapStopsRecording() {
        List<StoragePlan.Clip> clips = minutes(10, 500 * MB);
        Set<String> locked = new HashSet<>();
        for (StoragePlan.Clip clip : clips.subList(0, 16)) {
            locked.add(clip.name);
        }
        StoragePlan.Decision d = StoragePlan.decide(clips, locked, 8 * GB, 100 * GB, GB);
        assertEquals(StoragePlan.Verdict.FULL, d.verdict);
        assertTrue(d.lockedFull);
        assertFalse(d.capless);
        assertTrue(d.toDelete.isEmpty());
    }

    @Test
    public void lockedFootageThatFillsTheDiskStopsRecording() {
        List<StoragePlan.Clip> clips = minutes(4, 500 * MB);
        Set<String> locked = new HashSet<>();
        for (StoragePlan.Clip clip : clips.subList(0, 4)) {
            locked.add(clip.name);
        }
        StoragePlan.Decision d = StoragePlan.decide(clips, locked, 100 * GB, 0, GB);
        assertEquals(StoragePlan.Verdict.FULL, d.verdict);
        assertTrue(d.lockedFull);
    }

    @Test
    public void nothingLockedBehavesAsBefore() {
        List<StoragePlan.Clip> clips = minutes(10, 500 * MB);
        StoragePlan.Decision before = StoragePlan.decide(clips, 8 * GB, 100 * GB, GB);
        StoragePlan.Decision now = StoragePlan.decide(clips, new HashSet<String>(), 8 * GB, 100 * GB, GB);
        assertEquals(before.verdict, now.verdict);
        assertEquals(before.toDelete, now.toDelete);
    }
}
