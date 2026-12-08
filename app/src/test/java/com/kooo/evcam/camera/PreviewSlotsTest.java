/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class PreviewSlotsTest {

    private static Set<String> enabled(String... keys) {
        return new LinkedHashSet<>(Arrays.asList(keys));
    }

    @Test
    public void singleLayoutOnlyWhenTheSurroundIsTheOnlyLane() {
        assertTrue(PreviewSlots.singleLayout(enabled("front")));
        assertFalse(PreviewSlots.singleLayout(enabled("front", "back", "left")));
        assertFalse(PreviewSlots.singleLayout(enabled("front", "left")));
        assertFalse(PreviewSlots.singleLayout(Collections.emptySet()));
    }

    @Test
    public void aSingleCabinGetsTheMultiLayoutAndItsOwnCanvas() {
        assertFalse(PreviewSlots.singleLayout(enabled("back")));
        assertFalse(PreviewSlots.singleLayout(enabled("left")));
        assertFalse(PreviewSlots.canStartCamera(0, enabled("left")));
        assertTrue(PreviewSlots.canStartCamera(1, enabled("left")));
    }

    @Test
    public void twoCabinsWaitForBothCabinCanvases() {
        assertFalse(PreviewSlots.singleLayout(enabled("back", "left")));
        assertFalse(PreviewSlots.canStartCamera(1, enabled("back", "left")));
        assertTrue(PreviewSlots.canStartCamera(2, enabled("back", "left")));
    }

    @Test
    public void cameraStartsOnlyWhenEveryEnabledLaneIsReady() {
        assertFalse(PreviewSlots.canStartCamera(2, enabled("front", "back", "left")));
        assertTrue(PreviewSlots.canStartCamera(3, enabled("front", "back", "left")));
        assertTrue(PreviewSlots.canStartCamera(1, enabled("front")));
    }

    @Test
    public void nothingEnabledWaitsForNoCanvas() {
        assertTrue(PreviewSlots.canStartCamera(0, Collections.emptySet()));
    }
}
