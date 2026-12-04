/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.camera.CameraSlots;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;

public class RecordSpecsTest {

    private static final int HARDWARE_MAX = 30;

    @Test
    public void unlimitedMeansNoCap() {
        assertEquals(RecordSpecs.FPS_UNLIMITED,
                RecordSpecs.cap(StreamSpec.FPS_UNLIMITED, HARDWARE_MAX));
        assertEquals(RecordSpecs.FPS_UNLIMITED, RecordSpecs.cap(null, HARDWARE_MAX));
    }

    @Test
    public void unlimitedStillHasANominalRate() {
        assertEquals(HARDWARE_MAX, RecordSpecs.nominal(StreamSpec.FPS_UNLIMITED, HARDWARE_MAX));
        assertEquals(5, RecordSpecs.nominal(StreamSpec.FPS_UNLIMITED, 0));
    }

    @Test
    public void anExplicitRateIsBothCapAndNominal() {
        assertEquals(15, RecordSpecs.cap("15", HARDWARE_MAX));
        assertEquals(15, RecordSpecs.nominal("15", HARDWARE_MAX));
    }

    @Test
    public void anExplicitRateIsClampedToTheHardware() {
        assertEquals(25, RecordSpecs.cap("60", 25));
        assertEquals(5, RecordSpecs.cap("1", 25));
    }

    @Test
    public void anUnparsableRateFallsBackToTheHardware() {
        assertEquals(HARDWARE_MAX, RecordSpecs.nominal("每秒很多帧", HARDWARE_MAX));
        assertEquals(HARDWARE_MAX, RecordSpecs.cap("每秒很多帧", HARDWARE_MAX));
    }

    @Test
    public void bitrateLevelsKeepTheirQualityStep() {
        assertEquals(0, RecordSpecs.qualityLevel(StreamSpec.BITRATE_VERY_LOW));
        assertEquals(1, RecordSpecs.qualityLevel(StreamSpec.BITRATE_LOW));
        assertEquals(2, RecordSpecs.qualityLevel(StreamSpec.BITRATE_MEDIUM));
        assertEquals(3, RecordSpecs.qualityLevel(StreamSpec.BITRATE_HIGH));
        assertEquals("auto 与 medium 同档", 2, RecordSpecs.qualityLevel(StreamSpec.BITRATE_AUTO));
        assertEquals("认不出来的值也得给一档", 2, RecordSpecs.qualityLevel("moderate"));
    }

    @Test
    public void onlyH264IsForced() {
        assertTrue(RecordSpecs.forceH264("h264"));
        assertFalse(RecordSpecs.forceH264("auto"));
        assertFalse(RecordSpecs.forceH264("hevc"));
        assertFalse(RecordSpecs.forceH264(null));
    }

    @Test
    public void segmentZeroFallsBackInsteadOfNeverClosingTheFile() {
        assertEquals(3 * 60_000L, RecordSpecs.segmentMs(3));
        assertEquals(RecordSpecs.DEFAULT_SEGMENT_MINUTES * 60_000L, RecordSpecs.segmentMs(0));
        assertEquals(RecordSpecs.DEFAULT_SEGMENT_MINUTES * 60_000L, RecordSpecs.segmentMs(-5));
    }

    @Test
    public void theFallbackSpecIsUsable() {
        StreamSpec spec = RecordSpecs.defaults();
        assertEquals(StreamSpec.FPS_UNLIMITED, spec.fps);
        assertEquals(2, RecordSpecs.qualityLevel(spec.bitrate));
        assertTrue(spec.segmentMinutes > 0);
    }

    @Test
    public void enabledKeysFollowTheSwitchesOnly() {
        ProfileMigration.Snapshot snapshot = new ProfileMigration.Snapshot();
        snapshot.carModel = "zeekr_7x";
        Profile profile = ProfileMigration.migrate(snapshot);
        assertEquals(Collections.singleton(CameraSlots.KEY_SURROUND), RecordSpecs.enabledCameraKeys(profile));

        profile.camera(CameraProfile.ROLE_COMPOSITE).enabled = false;
        profile.camera(CameraProfile.ROLE_CABIN_2).enabled = true;
        assertEquals(Collections.singleton(CameraSlots.KEY_CABIN_REAR), RecordSpecs.enabledCameraKeys(profile));

        profile.camera(CameraProfile.ROLE_CABIN_1).enabled = true;
        assertEquals(new LinkedHashSet<>(Arrays.asList(CameraSlots.KEY_CABIN_FRONT, CameraSlots.KEY_CABIN_REAR)),
                RecordSpecs.enabledCameraKeys(profile));
    }

    @Test
    public void darkFpsNeverRaisesTheProfileRate() {
        assertEquals(25, RecordSpecs.limitedFps(25, 0));
        assertEquals(10, RecordSpecs.limitedFps(25, 10));
        assertEquals(3, RecordSpecs.limitedFps(20, 3));
        assertEquals(5, RecordSpecs.limitedFps(5, 10));

        assertEquals(RecordSpecs.FPS_UNLIMITED, RecordSpecs.limitedCap(RecordSpecs.FPS_UNLIMITED, 0));
        assertEquals(20, RecordSpecs.limitedCap(20, 0));
        assertEquals(3, RecordSpecs.limitedCap(RecordSpecs.FPS_UNLIMITED, 3));
        assertEquals(10, RecordSpecs.limitedCap(20, 10));
        assertEquals(5, RecordSpecs.limitedCap(5, 10));
    }
}
