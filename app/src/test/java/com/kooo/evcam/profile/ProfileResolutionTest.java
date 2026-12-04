/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ProfileResolutionTest {

    @Test
    public void autoFollowsTheProbedSize() {
        ProfileResolution.Size size = ProfileResolution.resolve(
                StreamSpec.RESOLUTION_AUTO, new int[]{1280, 5140}, new int[]{3840, 2160});

        assertTrue(size.specified());
        assertEquals(1280, size.width);
        assertEquals(5140, size.height);
    }

    @Test
    public void autoWithoutAProbeLeavesItUnspecified() {
        ProfileResolution.Size size = ProfileResolution.resolve(
                StreamSpec.RESOLUTION_AUTO, null, new int[]{3840, 2160});

        assertFalse("不指定，不能擅自替用户挑一个", size.specified());
    }

    @Test
    public void maxUsesTheDeclaredMaximum() {
        ProfileResolution.Size size = ProfileResolution.resolve(
                StreamSpec.RESOLUTION_MAX, new int[]{1280, 5140}, new int[]{3840, 2160});

        assertEquals(3840, size.width);
        assertEquals(2160, size.height);
    }

    @Test
    public void maxWithoutADeclaredMaximumLeavesItUnspecified() {
        ProfileResolution.Size size = ProfileResolution.resolve(
                StreamSpec.RESOLUTION_MAX, new int[]{1280, 5140}, null);

        assertFalse(size.specified());
    }

    @Test
    public void anExplicitSizeWins() {
        ProfileResolution.Size size = ProfileResolution.resolve(
                "3840x2160", new int[]{1280, 5140}, new int[]{1920, 1080});

        assertEquals(3840, size.width);
        assertEquals(2160, size.height);
    }

    @Test
    public void nonsenseFallsBackToUnspecified() {
        assertFalse(ProfileResolution.resolve("很大", null, null).specified());
        assertFalse(ProfileResolution.resolve("1280x", null, null).specified());
        assertFalse(ProfileResolution.resolve("x5140", null, null).specified());
        assertFalse(ProfileResolution.resolve("0x0", null, null).specified());
        assertFalse(ProfileResolution.resolve(null, null, null).specified());
        assertFalse(ProfileResolution.resolve("", null, null).specified());
    }

    @Test
    public void parseReadsTheUsualForm() {
        int[] parsed = ProfileResolution.parse("1280x5140");
        assertEquals(1280, parsed[0]);
        assertEquals(5140, parsed[1]);
        assertNull(ProfileResolution.parse("1280"));
        assertNull(ProfileResolution.parse(null));
    }
}
