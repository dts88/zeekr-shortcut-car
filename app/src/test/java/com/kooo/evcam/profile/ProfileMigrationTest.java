/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;

public class ProfileMigrationTest {

    private static ProfileMigration.Snapshot snapshot() {
        ProfileMigration.Snapshot snapshot = new ProfileMigration.Snapshot();
        snapshot.carModel = "zeekr_7x";
        return snapshot;
    }

    @Test
    public void theCompositePresetCarriesAllThreeWithOnlySurroundOn() {
        Profile profile = ProfileMigration.migrate(snapshot());

        assertEquals(Profile.PRESET_COMPOSITE, profile.id);
        assertEquals(3, profile.cameras.size());
        assertTrue(profile.camera(CameraProfile.ROLE_COMPOSITE).enabled);
        assertFalse("单路配置里座舱默认关着",
                profile.camera(CameraProfile.ROLE_CABIN_1).enabled);
        assertFalse(profile.camera(CameraProfile.ROLE_CABIN_2).enabled);
    }

    @Test
    public void theCompositeGridIsExtractedAsFourEqualCells() {
        CameraProfile composite =
                ProfileMigration.migrate(snapshot()).camera(CameraProfile.ROLE_COMPOSITE);

        assertEquals(4, composite.lanes.size());
        for (int i = 0; i < 4; i++) {
            LaneLayout lane = composite.lanes.get(i);
            assertEquals("lane 序号要按顺序，前后左右靠它对应", i, lane.laneIndex);
            assertEquals(0.5f, lane.width, 1e-4f);
            assertEquals(0.5f, lane.height, 1e-4f);
        }
        assertEquals(0f, composite.lanes.get(0).x, 1e-4f);
        assertEquals(0f, composite.lanes.get(0).y, 1e-4f);
        assertEquals(0.5f, composite.lanes.get(1).x, 1e-4f);
        assertEquals(0f, composite.lanes.get(1).y, 1e-4f);
        assertEquals(0f, composite.lanes.get(2).x, 1e-4f);
        assertEquals(0.5f, composite.lanes.get(2).y, 1e-4f);
        assertEquals(0.5f, composite.lanes.get(3).x, 1e-4f);
        assertEquals(0.5f, composite.lanes.get(3).y, 1e-4f);
    }

    @Test
    public void theCompositeSizeStartsAsAuto() {
        CameraProfile composite =
                ProfileMigration.migrate(snapshot()).camera(CameraProfile.ROLE_COMPOSITE);

        assertEquals(StreamSpec.RESOLUTION_AUTO, composite.record.resolution);
        assertEquals(StreamSpec.RESOLUTION_AUTO, composite.preview.resolution);
    }

    @Test
    public void theMultiPresetHasThreeCameras() {
        ProfileMigration.Snapshot snapshot = snapshot();
        snapshot.carModel = "zeekr_7x_multi";

        Profile profile = ProfileMigration.migrate(snapshot);

        assertEquals(Profile.PRESET_COMPOSITE_MULTI, profile.id);
        assertEquals(3, profile.cameras.size());
        assertNotNull(profile.camera(CameraProfile.ROLE_CABIN_1));
        assertNotNull(profile.camera(CameraProfile.ROLE_CABIN_2));
    }

    @Test
    public void theCabinSizesStartAsAuto() {
        ProfileMigration.Snapshot snapshot = snapshot();
        snapshot.carModel = "zeekr_7x_multi";

        Profile profile = ProfileMigration.migrate(snapshot);

        assertEquals(StreamSpec.RESOLUTION_AUTO,
                profile.camera(CameraProfile.ROLE_CABIN_1).record.resolution);
        assertEquals(StreamSpec.RESOLUTION_AUTO,
                profile.camera(CameraProfile.ROLE_CABIN_2).preview.resolution);
    }

    @Test
    public void theSurroundAndRearCabinStartEnabledAndTheFrontCabinOff() {
        ProfileMigration.Snapshot snapshot = snapshot();
        snapshot.carModel = "zeekr_7x_multi";

        Profile profile = ProfileMigration.migrate(snapshot);

        assertTrue(profile.camera(CameraProfile.ROLE_COMPOSITE).enabled);
        assertTrue("后座舱", profile.camera(
                ProfileSizes.roleForCameraKey(com.kooo.evcam.camera.CameraSlots.KEY_CABIN_REAR)).enabled);
        assertFalse("前座舱", profile.camera(
                ProfileSizes.roleForCameraKey(com.kooo.evcam.camera.CameraSlots.KEY_CABIN_FRONT)).enabled);
    }


    @Test
    public void cabinsStartMirroredInBothZeekrPresets() {
        for (String model : new String[]{"zeekr_7x", "zeekr_7x_multi"}) {
            ProfileMigration.Snapshot snapshot = snapshot();
            snapshot.carModel = model;

            Profile profile = ProfileMigration.migrate(snapshot);

            assertTrue(model, profile.camera(CameraProfile.ROLE_CABIN_1).lanes.get(0).mirrored);
            assertTrue(model, profile.camera(CameraProfile.ROLE_CABIN_2).lanes.get(0).mirrored);
            for (LaneLayout lane : profile.camera(CameraProfile.ROLE_COMPOSITE).lanes) {
                assertFalse(model, lane.mirrored);
            }
        }
    }


    @Test
    public void aNewProfileIsExactlyTheBalancedStep() {
        Profile profile = ProfileMigration.migrate(snapshot());

        assertEquals(QualityPreset.BALANCED, profile.quality);
        for (CameraProfile camera : profile.cameras) {
            assertTrue(camera.role, profile.quality.matches(camera.record));
        }
    }

    @Test
    public void photoDefaultsToTheMaxModeNotASize() {
        CameraProfile composite =
                ProfileMigration.migrate(snapshot()).camera(CameraProfile.ROLE_COMPOSITE);

        assertEquals(StreamSpec.RESOLUTION_MAX, composite.photo.resolution);
    }

    @Test
    public void theRecordDefaultsAreReadyToUse() {
        CameraProfile composite =
                ProfileMigration.migrate(snapshot()).camera(CameraProfile.ROLE_COMPOSITE);

        assertEquals("auto", composite.record.codec);
        assertEquals("medium", composite.record.bitrate);
        assertEquals(RecordSpecs.DEFAULT_SEGMENT_MINUTES, composite.record.segmentMinutes);
    }

    @Test
    public void aProfileSurvivesTheRoundTrip() {
        ProfileMigration.Snapshot snapshot = snapshot();
        snapshot.carModel = "zeekr_7x_multi";

        Profile before = ProfileMigration.migrate(snapshot);
        CameraProfile edited = before.camera(CameraProfile.ROLE_CABIN_1);
        edited.lanes.get(0).rotation = 90;
        edited.enabled = false;
        edited.record.resolution = "1920x1080";
        edited.record.fps = "24";
        edited.record.bitrate = "high";
        edited.record.codec = "h264";
        edited.record.segmentMinutes = 10;
        before.quality = QualityPreset.SAVE_SPACE;
        Map<String, String> flat = before.toMap();
        Profile after = Profile.fromMap(flat);

        assertEquals(before.id, after.id);
        assertEquals(before.quality, after.quality);
        assertEquals(before.cameras.size(), after.cameras.size());
        for (CameraProfile camera : before.cameras) {
            CameraProfile copy = after.camera(camera.role);
            assertNotNull("角色 " + camera.role + " 丢了", copy);
            assertEquals(camera.enabled, copy.enabled);
            assertEquals(camera.preview.resolution, copy.preview.resolution);
            assertEquals(camera.record.resolution, copy.record.resolution);
            assertEquals(camera.record.fps, copy.record.fps);
            assertEquals(camera.record.bitrate, copy.record.bitrate);
            assertEquals(camera.record.codec, copy.record.codec);
            assertEquals(camera.record.segmentMinutes, copy.record.segmentMinutes);
            assertEquals(camera.photo.resolution, copy.photo.resolution);
            assertEquals(camera.lanes.size(), copy.lanes.size());
            for (int i = 0; i < camera.lanes.size(); i++) {
                LaneLayout a = camera.lanes.get(i);
                LaneLayout b = copy.lanes.get(i);
                assertEquals(a.laneIndex, b.laneIndex);
                assertEquals(a.x, b.x, 1e-4f);
                assertEquals(a.y, b.y, 1e-4f);
                assertEquals(a.width, b.width, 1e-4f);
                assertEquals(a.height, b.height, 1e-4f);
                assertEquals(a.rotation, b.rotation);
                assertEquals(a.mirrored, b.mirrored);
            }
        }
    }


    @Test
    public void correctionSurvivesTheRoundTrip() {
        LaneLayout before = LaneLayout.cell(2, 0f, 0.5f, 0.5f, 0.5f);
        before.scaleX = 1.25f;
        before.scaleY = 0.8f;
        before.translateX = -0.1f;
        before.cropTop = 0.02f;

        LaneLayout after = LaneLayout.fromMap(before.toMap());

        assertEquals(1.25f, after.scaleX, 1e-4f);
        assertEquals(0.8f, after.scaleY, 1e-4f);
        assertEquals(-0.1f, after.translateX, 1e-4f);
        assertEquals(0.02f, after.cropTop, 1e-4f);
    }

    @Test
    public void anUntouchedLaneHasNeutralCorrection() {
        LaneLayout lane = LaneLayout.fromMap(new java.util.LinkedHashMap<>());

        assertEquals(1f, lane.scaleX, 1e-4f);
        assertEquals(1f, lane.scaleY, 1e-4f);
        assertEquals(0f, lane.translateX, 1e-4f);
    }

    @Test
    public void anEmptyStoreYieldsAnEmptyProfile() {
        Profile profile = Profile.fromMap(new java.util.LinkedHashMap<>());
        assertTrue(profile.cameras.isEmpty());
    }
}
