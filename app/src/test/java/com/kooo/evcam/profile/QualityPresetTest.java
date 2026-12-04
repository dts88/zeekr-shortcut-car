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

import org.junit.Test;

import java.util.Map;

public class QualityPresetTest {

    private static Profile profileWith(String... fpsAndBitratePairs) {
        Profile profile = new Profile();
        for (int i = 0; i < fpsAndBitratePairs.length; i += 2) {
            CameraProfile camera = new CameraProfile("cam" + i);
            camera.record = StreamSpec.record(StreamSpec.RESOLUTION_AUTO,
                    fpsAndBitratePairs[i], fpsAndBitratePairs[i + 1], "auto", 1);
            profile.cameras.add(camera);
        }
        return profile;
    }

    @Test
    public void theStoredKeysAreFixed() {
        assertEquals("space", QualityPreset.SAVE_SPACE.key);
        assertEquals("balanced", QualityPreset.BALANCED.key);
        assertEquals("sharp", QualityPreset.SHARPEST.key);
    }

    @Test
    public void unknownKeysFallBackToBalanced() {
        assertEquals(QualityPreset.BALANCED, QualityPreset.fromKey(null));
        assertEquals(QualityPreset.BALANCED, QualityPreset.fromKey("whatever"));
        for (QualityPreset preset : QualityPreset.values()) {
            assertEquals(preset, QualityPreset.fromKey(preset.key));
        }
    }

    @Test
    public void theThreeStepsDiffer() {
        assertFalse(QualityPreset.SAVE_SPACE.bitrate.equals(QualityPreset.BALANCED.bitrate));
        assertFalse(QualityPreset.BALANCED.bitrate.equals(QualityPreset.SHARPEST.bitrate));
        assertFalse(QualityPreset.SAVE_SPACE.fps.equals(QualityPreset.BALANCED.fps));
        assertFalse(QualityPreset.BALANCED.fps.equals(QualityPreset.SHARPEST.fps));
    }

    @Test
    public void theFrameRatesAreFixed() {
        assertEquals("10", QualityPreset.SAVE_SPACE.fps);
        assertEquals("20", QualityPreset.BALANCED.fps);
        assertEquals(StreamSpec.FPS_UNLIMITED, QualityPreset.SHARPEST.fps);
    }

    @Test
    public void thePickSurvivesTuningAndTheRoundTrip() {
        Profile profile = profileWith(
                QualityPreset.BALANCED.fps, StreamSpec.BITRATE_MEDIUM,
                QualityPreset.BALANCED.fps, StreamSpec.BITRATE_MEDIUM);
        QualityPreset.SHARPEST.applyTo(profile);
        profile.cameras.get(1).record.bitrate = StreamSpec.BITRATE_LOW;

        Profile after = Profile.fromMap(profile.toMap());

        assertEquals(QualityPreset.SHARPEST, after.quality);
        assertTrue(after.quality.matches(after.cameras.get(0).record));
        assertFalse("改过的那一路要标出来", after.quality.matches(after.cameras.get(1).record));
    }

    @Test
    public void anOldProfileInfersTheStepMostCamerasStillMatch() {
        Profile profile = profileWith(
                QualityPreset.SHARPEST.fps, StreamSpec.BITRATE_HIGH,
                QualityPreset.SHARPEST.fps, StreamSpec.BITRATE_HIGH,
                "24", StreamSpec.BITRATE_LOW);
        Map<String, String> flat = profile.toMap();
        flat.remove("quality");

        assertEquals("单独改过一路，其余几路还是当初选的那一档",
                QualityPreset.SHARPEST, Profile.fromMap(flat).quality);
    }

    @Test
    public void camerasThatAreOffDoNotCount() {
        Profile profile = profileWith(
                QualityPreset.SHARPEST.fps, StreamSpec.BITRATE_HIGH,
                QualityPreset.BALANCED.fps, StreamSpec.BITRATE_MEDIUM,
                QualityPreset.BALANCED.fps, StreamSpec.BITRATE_MEDIUM);
        profile.cameras.get(1).enabled = false;
        profile.cameras.get(2).enabled = false;

        assertEquals(QualityPreset.SHARPEST, QualityPreset.inferredFrom(profile));
    }

    @Test
    public void nothingToGoOnMeansBalanced() {
        assertEquals(QualityPreset.BALANCED, QualityPreset.inferredFrom(new Profile()));
        assertEquals(QualityPreset.BALANCED, QualityPreset.inferredFrom(
                profileWith("24", StreamSpec.BITRATE_VERY_LOW)));
    }

    @Test
    public void applyingWritesEveryCameraAndLeavesTheRest() {
        Profile profile = profileWith("10", StreamSpec.BITRATE_VERY_LOW,
                "30", StreamSpec.BITRATE_HIGH);
        profile.cameras.get(0).record.segmentMinutes = 5;
        profile.cameras.get(0).record.codec = "h264";

        QualityPreset.SHARPEST.applyTo(profile);

        assertEquals(QualityPreset.SHARPEST, profile.quality);
        for (CameraProfile camera : profile.cameras) {
            assertTrue(QualityPreset.SHARPEST.matches(camera.record));
        }
        assertEquals("分段不该被档位动", 5, profile.cameras.get(0).record.segmentMinutes);
        assertEquals("编码不该被档位动", "h264", profile.cameras.get(0).record.codec);
        assertEquals("分辨率不该被档位动",
                StreamSpec.RESOLUTION_AUTO, profile.cameras.get(0).record.resolution);
    }

    @Test
    public void oneCameraKnowsWhetherItMatches() {
        StreamSpec record = StreamSpec.record(StreamSpec.RESOLUTION_AUTO,
                QualityPreset.BALANCED.fps, StreamSpec.BITRATE_MEDIUM, "auto", 1);
        assertTrue(QualityPreset.BALANCED.matches(record));
        assertFalse(QualityPreset.SHARPEST.matches(record));
        assertFalse(QualityPreset.BALANCED.matches(null));
    }
}
