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

import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.LaneLayout;
import com.kooo.evcam.profile.Profile;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;

public class CameraManagerHolderShapeTest {

    private static final String SUR = CameraSlots.KEY_SURROUND;
    private static final String REAR = CameraSlots.KEY_CABIN_REAR;
    private static final String FRONT = CameraSlots.KEY_CABIN_FRONT;

    private static CameraManagerHolder.Shape shape(String... enabled) {
        return shape(null, false, enabled);
    }

    private static CameraManagerHolder.Shape mirrorCabin(String... enabled) {
        return shape(null, true, enabled);
    }

    private static CameraManagerHolder.Shape shape(Profile profile, boolean mirrorCabin, String... enabled) {
        return new CameraManagerHolder.Shape("zeekr_7x", profile, new LinkedHashSet<>(Arrays.asList(enabled)),
                mirrorCabin, null, null, null);
    }

    private static Profile profile() {
        Profile profile = new Profile();
        profile.id = Profile.PRESET_COMPOSITE_MULTI;
        profile.name = "三路";
        CameraProfile composite = new CameraProfile(CameraProfile.ROLE_COMPOSITE);
        composite.lanes.add(new LaneLayout());
        CameraProfile cabin1 = new CameraProfile(CameraProfile.ROLE_CABIN_1);
        cabin1.enabled = false;
        CameraProfile cabin2 = new CameraProfile(CameraProfile.ROLE_CABIN_2);
        cabin2.enabled = false;
        profile.cameras.addAll(Arrays.asList(composite, cabin1, cabin2));
        return profile;
    }

    @Test
    public void oneCabinBuildsThatCabinAndTheSurround() {
        CameraManagerHolder.Shape rearOnly = shape(REAR);
        assertTrue(rearOnly.cabinRear);
        assertFalse(rearOnly.cabinFront);
        assertEquals(2, rearOnly.count);

        CameraManagerHolder.Shape frontOnly = shape(FRONT);
        assertTrue(frontOnly.cabinFront);
        assertFalse(frontOnly.cabinRear);
        assertEquals(2, frontOnly.count);
    }

    @Test
    public void twoCabinsBuildAllThree() {
        CameraManagerHolder.Shape cabins = shape(FRONT, REAR);
        assertTrue(cabins.cabinFront);
        assertTrue(cabins.cabinRear);
        assertEquals(3, cabins.count);
    }

    @Test
    public void surroundProfilesBuildAsBefore() {
        assertEquals(1, shape(SUR).count);
        assertEquals(2, shape(SUR, FRONT).count);
        assertEquals(2, shape(SUR, REAR).count);
        assertEquals(3, shape(SUR, REAR, FRONT).count);
    }

    @Test
    public void nothingEnabledBuildsTheSurroundOnly() {
        CameraManagerHolder.Shape none = shape();
        assertFalse(none.cabinFront);
        assertFalse(none.cabinRear);
        assertEquals(1, none.count);
        assertEquals("zeekr_7x/-", none.key());
    }

    @Test
    public void theKeyNamesTheEnabledLanesInOpenOrder() {
        assertEquals("zeekr_7x/front+left+back", shape(FRONT, SUR, REAR).key());
        assertEquals("zeekr_7x/left+back", shape(FRONT, REAR).key());
        assertEquals(shape(REAR, FRONT).key(), shape(FRONT, REAR).key());
    }

    @Test
    public void theMirrorBuildsTheRearCabinWithoutEnablingIt() {
        CameraManagerHolder.Shape surround = mirrorCabin(SUR);
        assertTrue(surround.cabinRear);
        assertFalse(surround.enabled.contains(REAR));
        assertEquals(2, surround.count);
        assertEquals(3, mirrorCabin(SUR, FRONT).count);
    }

    @Test
    public void anEnabledRearCabinIsBuiltOnce() {
        assertEquals(shape(SUR, REAR).count, mirrorCabin(SUR, REAR).count);
        assertEquals(shape(SUR, REAR).key(), mirrorCabin(SUR, REAR).key());
    }

    @Test
    public void theMirrorCabinChangesTheKeyButNotTheLanes() {
        assertEquals("zeekr_7x/front/mirror:left", mirrorCabin(SUR).key());
        assertEquals(shape(SUR).lanesKey(), mirrorCabin(SUR).lanesKey());
        assertEquals(shape(SUR).configKey(), mirrorCabin(SUR).configKey());
        assertFalse(shape(SUR).key().equals(mirrorCabin(SUR).key()));
        assertFalse(shape(SUR).pipelineKey().equals(mirrorCabin(SUR).pipelineKey()));
    }

    @Test
    public void theMirrorRebuildsOnlyForAMissingRearCabin() {
        CameraManagerHolder.Shape surround = shape(SUR);
        CameraManagerHolder.Shape withMirror = mirrorCabin(SUR);
        assertEquals(CameraManagerHolder.Rebuild.MIRROR_CABIN,
                CameraManagerHolder.rebuildFor(mirrorCabin(SUR), surround, false));
        assertEquals("主界面接上时：建的变了，一样当场重建", CameraManagerHolder.Rebuild.CONFIG,
                CameraManagerHolder.rebuildFor(mirrorCabin(SUR), surround, true));
        assertEquals("这一份里已经有后座舱", CameraManagerHolder.Rebuild.NO,
                CameraManagerHolder.rebuildFor(mirrorCabin(SUR), withMirror, false));
        assertEquals("换出这一档：多出来的后座舱不算", CameraManagerHolder.Rebuild.NO,
                CameraManagerHolder.rebuildFor(shape(SUR), withMirror, false));
        assertEquals("主界面接上时去掉没人要的后座舱", CameraManagerHolder.Rebuild.CONFIG,
                CameraManagerHolder.rebuildFor(shape(SUR), withMirror, true));
        assertEquals("配置里启用了后座舱：不是只为超级镜子建的", CameraManagerHolder.Rebuild.NO,
                CameraManagerHolder.rebuildFor(shape(SUR, REAR), mirrorCabin(SUR, REAR), true));
        assertEquals("后台的调用方：开的几路照生效的，照样当场补后座舱", CameraManagerHolder.Rebuild.MIRROR_CABIN,
                CameraManagerHolder.rebuildFor(mirrorCabin(SUR, FRONT), shape(SUR, FRONT), false));
    }

    @Test
    public void configChangesRebuildOnlyWhenTheMainScreenAttaches() {
        CameraManagerHolder.Shape effective = shape(profile(), false, SUR);

        CameraManagerHolder.Shape lanes = shape(profile(), false, SUR, FRONT);
        assertEquals(CameraManagerHolder.Rebuild.CONFIG, CameraManagerHolder.rebuildFor(lanes, effective, true));
        assertEquals(CameraManagerHolder.Rebuild.NO, CameraManagerHolder.rebuildFor(lanes, effective, false));

        CameraManagerHolder.Shape carModel = new CameraManagerHolder.Shape("zeekr_7x_multi", profile(),
                new LinkedHashSet<>(Arrays.asList(SUR)), false, null, null, null);
        assertEquals("换了车型", CameraManagerHolder.Rebuild.CONFIG, CameraManagerHolder.rebuildFor(carModel, effective, true));
        assertEquals("后台的调用方不因为换了车型重建", CameraManagerHolder.Rebuild.NO,
                CameraManagerHolder.rebuildFor(carModel, effective, false));

        Profile bitrate = profile();
        bitrate.camera(CameraProfile.ROLE_COMPOSITE).record.bitrate = "high";
        assertEquals("各路参数", CameraManagerHolder.Rebuild.CONFIG,
                CameraManagerHolder.rebuildFor(shape(bitrate, false, SUR), effective, true));

        Profile other = profile();
        other.id = Profile.PRESET_COMPOSITE;
        assertEquals("选了另一份配置", CameraManagerHolder.Rebuild.CONFIG,
                CameraManagerHolder.rebuildFor(shape(other, false, SUR), effective, true));

        CameraManagerHolder.Shape mapping = new CameraManagerHolder.Shape("zeekr_7x", profile(),
                new LinkedHashSet<>(Arrays.asList(SUR)), false, "2", null, null);
        assertEquals("摄像头映射", CameraManagerHolder.Rebuild.CONFIG,
                CameraManagerHolder.rebuildFor(mapping, effective, true));
        assertEquals(CameraManagerHolder.Rebuild.NO, CameraManagerHolder.rebuildFor(mapping, effective, false));

        assertEquals("一样的配置不重建", CameraManagerHolder.Rebuild.NO,
                CameraManagerHolder.rebuildFor(shape(profile(), false, SUR), effective, true));
    }

    @Test
    public void nameAndCellChangesKeepThePipeline() {
        CameraManagerHolder.Shape effective = shape(profile(), false, SUR);

        Profile rotated = profile();
        rotated.camera(CameraProfile.ROLE_COMPOSITE).lanes.get(0).rotation = 90;
        CameraManagerHolder.Shape cells = shape(rotated, false, SUR);
        assertEquals(effective.pipelineKey(), cells.pipelineKey());
        assertFalse(effective.configKey().equals(cells.configKey()));
        assertEquals(CameraManagerHolder.Rebuild.NO, CameraManagerHolder.rebuildFor(cells, effective, true));

        Profile renamed = profile();
        renamed.name = "改了名字";
        CameraManagerHolder.Shape name = shape(renamed, false, SUR);
        assertEquals(effective.pipelineKey(), name.pipelineKey());
        assertFalse(effective.configKey().equals(name.configKey()));
    }

    @Test
    public void retiringTheFrontCabinMatchesTheStoredConfig() {
        Profile inUse = profile();
        inUse.camera(CameraProfile.ROLE_CABIN_1).enabled = true;
        CameraManagerHolder.Shape effective = shape(inUse, false, SUR, FRONT);

        Profile stored = profile();
        CameraManagerHolder.Shape retired = effective.withoutFrontCabin(FRONT, stored);
        assertFalse(retired.cabinFront);
        assertEquals(shape(stored, false, SUR).pipelineKey(), retired.pipelineKey());
        assertEquals(shape(stored, false, SUR).configKey(), retired.configKey());
        assertEquals(CameraManagerHolder.Rebuild.NO,
                CameraManagerHolder.rebuildFor(shape(stored, false, SUR), retired, true));
    }
}
