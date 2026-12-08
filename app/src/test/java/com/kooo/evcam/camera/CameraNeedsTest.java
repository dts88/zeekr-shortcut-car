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

public class CameraNeedsTest {

    private final CameraNeeds needs = new CameraNeeds();

    @Test
    public void nobodyWantsItToBeginWith() {
        assertFalse(needs.heldByAnyone());
        assertEquals("(none)", needs.describe());
    }

    @Test
    public void oneClaimIsEnoughToKeepItOpen() {
        needs.claim(CameraNeeds.Holder.MIRROR);
        assertTrue(needs.heldByAnyone());
        needs.release(CameraNeeds.Holder.MIRROR);
        assertFalse(needs.heldByAnyone());
    }

    @Test
    public void claimingTwiceStillReleasesOnce() {
        needs.claim(CameraNeeds.Holder.PREVIEW);
        needs.claim(CameraNeeds.Holder.PREVIEW);
        needs.release(CameraNeeds.Holder.PREVIEW);
        assertFalse(needs.heldByAnyone());
    }

    @Test
    public void releasingSomethingNeverClaimedIsHarmless() {
        needs.release(CameraNeeds.Holder.RECORDING);
        assertFalse(needs.heldByAnyone());
    }

    @Test
    public void backgroundingTheScreenLeavesTheMirrorHolding() {
        needs.claim(CameraNeeds.Holder.PREVIEW);
        needs.claim(CameraNeeds.Holder.MIRROR);

        assertTrue("后视镜还要用，不能关", needs.heldByAnyoneExcept(CameraNeeds.Holder.PREVIEW));

        needs.release(CameraNeeds.Holder.MIRROR);
        assertFalse("后视镜收起来了，这时候才该关",
                needs.heldByAnyoneExcept(CameraNeeds.Holder.PREVIEW));
    }

    @Test
    public void aPhotoAloneKeepsItOpenUntilItIsSaved() {
        needs.claim(CameraNeeds.Holder.PHOTO);
        assertTrue(needs.heldByAnyoneExcept(CameraNeeds.Holder.PREVIEW));
        needs.release(CameraNeeds.Holder.PHOTO);
        assertFalse(needs.heldByAnyone());
    }

    @Test
    public void recordingAloneKeepsItOpen() {
        needs.claim(CameraNeeds.Holder.RECORDING);
        assertTrue(needs.heldByAnyoneExcept(CameraNeeds.Holder.PREVIEW));
    }


    @Test
    public void describeListsEveryone() {
        needs.claim(CameraNeeds.Holder.PREVIEW);
        needs.claim(CameraNeeds.Holder.RECORDING);
        String text = needs.describe();
        assertTrue(text, text.contains("PREVIEW"));
        assertTrue(text, text.contains("RECORDING"));
    }
}
