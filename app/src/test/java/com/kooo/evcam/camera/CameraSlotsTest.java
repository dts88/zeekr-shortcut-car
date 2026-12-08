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

public class CameraSlotsTest {

    @Test
    public void internalKeysBecomeTheOutwardNames() {
        assertEquals(CameraSlots.SURROUND, CameraSlots.suffixFor(CameraSlots.KEY_SURROUND));
        assertEquals(CameraSlots.CABIN_FRONT, CameraSlots.suffixFor(CameraSlots.KEY_CABIN_FRONT));
        assertEquals(CameraSlots.CABIN_REAR, CameraSlots.suffixFor(CameraSlots.KEY_CABIN_REAR));
    }

    @Test
    public void outwardNamesMapBack() {
        assertEquals(CameraSlots.KEY_SURROUND, CameraSlots.keyForSuffix(CameraSlots.SURROUND));
        assertEquals(CameraSlots.KEY_CABIN_FRONT, CameraSlots.keyForSuffix(CameraSlots.CABIN_FRONT));
        assertEquals(CameraSlots.KEY_CABIN_REAR, CameraSlots.keyForSuffix(CameraSlots.CABIN_REAR));
    }

    @Test
    public void surroundComesFirstWhenOpeningAndWhenClosing() {
        java.util.List<String> keys = java.util.Arrays.asList(
                CameraSlots.KEY_CABIN_FRONT, CameraSlots.KEY_SURROUND, "custom", CameraSlots.KEY_CABIN_REAR);
        assertEquals(java.util.Arrays.asList(CameraSlots.KEY_SURROUND, CameraSlots.KEY_CABIN_REAR,
                CameraSlots.KEY_CABIN_FRONT, "custom"), CameraSlots.openOrder(keys));
        assertEquals(CameraSlots.openOrder(keys), CameraSlots.closeOrder(keys));
        assertEquals(java.util.Collections.singletonList(CameraSlots.KEY_SURROUND),
                CameraSlots.openOrder(java.util.Collections.singletonList(CameraSlots.KEY_SURROUND)));
    }

    @Test
    public void oldFilesStillResolve() {
        assertEquals(CameraSlots.KEY_SURROUND, CameraSlots.keyForSuffix("front"));
        assertEquals(CameraSlots.KEY_CABIN_FRONT, CameraSlots.keyForSuffix("back"));
        assertEquals(CameraSlots.KEY_CABIN_REAR, CameraSlots.keyForSuffix("left"));
    }

    @Test
    public void oldAndNewNamesLandInTheSameBucket() {
        assertEquals(CameraSlots.SURROUND, CameraSlots.canonical("front"));
        assertEquals(CameraSlots.SURROUND, CameraSlots.canonical(CameraSlots.SURROUND));
        assertEquals(CameraSlots.CABIN_FRONT, CameraSlots.canonical("back"));
        assertEquals(CameraSlots.CABIN_REAR, CameraSlots.canonical("left"));
    }

    @Test
    public void namesHaveNoUnderscore() {
        for (String name : new String[]{CameraSlots.SURROUND,
                CameraSlots.CABIN_FRONT, CameraSlots.CABIN_REAR}) {
            assertFalse(name + " 里不能有下划线", name.contains("_"));
            assertTrue(name + " 只能是小写字母数字", name.matches("[a-z0-9]+"));
        }
    }

    @Test
    public void unknownKeysArePassedThrough() {
        assertEquals("right", CameraSlots.suffixFor("right"));
        assertEquals("right", CameraSlots.keyForSuffix("right"));
        assertEquals("cam5", CameraSlots.canonical("cam5"));
    }

    @Test
    public void tellsWhichSpellingAFileUses() {
        assertTrue(CameraSlots.isLegacySuffix("front"));
        assertTrue(CameraSlots.isLegacySuffix("left"));
        assertFalse(CameraSlots.isLegacySuffix(CameraSlots.SURROUND));
        assertFalse(CameraSlots.isLegacySuffix("cam5"));
    }
}
