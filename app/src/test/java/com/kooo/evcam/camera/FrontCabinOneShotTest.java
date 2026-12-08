/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileSizes;

import org.junit.Test;

import java.util.Arrays;

public class FrontCabinOneShotTest {

    private static final String REAR = CameraSlots.KEY_CABIN_REAR;
    private static final String FRONT = CameraSlots.KEY_CABIN_FRONT;

    @Test
    public void theRuleIsAboutTheFrontCabinRole() {
        assertTrue(ProfileSizes.roleForCameraKey(FRONT).equals(FrontCabinOneShot.ROLE));
        assertFalse(ProfileSizes.roleForCameraKey(REAR).equals(FrontCabinOneShot.ROLE));
    }

    @Test
    public void frontCabinOffTouchesOnlyTheFrontCabinSwitch() {
        Profile profile = new Profile();
        CameraProfile composite = new CameraProfile(CameraProfile.ROLE_COMPOSITE);
        composite.enabled = true;
        CameraProfile rear = new CameraProfile(ProfileSizes.roleForCameraKey(REAR));
        rear.enabled = true;
        CameraProfile front = new CameraProfile(FrontCabinOneShot.ROLE);
        front.enabled = true;
        profile.cameras.addAll(Arrays.asList(composite, rear, front));

        assertTrue(FrontCabinOneShot.frontCabinOff(profile));
        assertFalse(front.enabled);
        assertTrue("环视不动", composite.enabled);
        assertTrue("后座舱不动", rear.enabled);
        assertFalse("再来一次：没有可改的", FrontCabinOneShot.frontCabinOff(profile));
    }

    @Test
    public void aFrontCabinOnlyProfileEndsUpWithNothingOn() {
        Profile profile = new Profile();
        CameraProfile composite = new CameraProfile(CameraProfile.ROLE_COMPOSITE);
        composite.enabled = false;
        CameraProfile front = new CameraProfile(FrontCabinOneShot.ROLE);
        front.enabled = true;
        profile.cameras.addAll(Arrays.asList(composite, front));

        assertTrue(FrontCabinOneShot.frontCabinOff(profile));
        assertFalse(composite.enabled);
        assertFalse(front.enabled);
    }

    @Test
    public void aProfileWithoutTheFrontCabinIsLeftAlone() {
        Profile profile = new Profile();
        CameraProfile composite = new CameraProfile(CameraProfile.ROLE_COMPOSITE);
        composite.enabled = true;
        profile.cameras.add(composite);

        assertFalse(FrontCabinOneShot.frontCabinOff(profile));
        assertTrue(composite.enabled);
    }
}
