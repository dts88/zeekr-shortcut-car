/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CameraContentionTest {

    @Test
    public void takenAndVanishedAreListedSeparatelyInCameraOrder() {
        List<String> took = Arrays.asList("2", "1", "0");
        Set<String> vanished = new HashSet<>(Collections.singletonList("1"));
        assertEquals("[0, 2]", CameraContention.ids(took, vanished, false));
        assertEquals("[1]", CameraContention.ids(took, vanished, true));
    }

    @Test
    public void anEmptyGroupIsBlank() {
        Set<String> onlyOne = new HashSet<>(Collections.singletonList("1"));
        assertEquals("", CameraContention.ids(Collections.singletonList("1"), onlyOne, false));
        assertEquals("", CameraContention.ids(Collections.<String>emptyList(), new HashSet<String>(), true));
    }

    @Test
    public void beforeListeningACameraCountsAsListed() {
        assertTrue(CameraAvailabilityWatch.listed("1"));
        assertTrue(CameraAvailabilityWatch.listed(null));
    }
}
