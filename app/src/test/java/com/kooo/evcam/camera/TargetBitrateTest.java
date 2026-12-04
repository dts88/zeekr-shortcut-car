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

public class TargetBitrateTest {

    @Test
    public void zeroFrameRateFallsBackToTheFloor() {
        assertEquals(TargetBitrate.MIN_H264,
                TargetBitrate.compute(2, 1920, 1080, 0, false));
        assertEquals(TargetBitrate.MIN_HEVC,
                TargetBitrate.compute(2, 1920, 1080, 0, true));
    }

    @Test
    public void higherQualityMeansHigherBitrate() {
        int low = TargetBitrate.compute(0, 1280, 720, 30, false);
        int medium = TargetBitrate.compute(2, 1280, 720, 30, false);
        assertTrue("高画质应当高于低画质，实际 " + low + " / " + medium, medium > low);
    }

    @Test
    public void hevcNeedsLessThanH264() {
        int h264 = TargetBitrate.compute(2, 1280, 720, 30, false);
        int hevc = TargetBitrate.compute(2, 1280, 720, 30, true);
        assertTrue("HEVC 应当低于 H.264，实际 " + hevc + " / " + h264, hevc < h264);
    }

    @Test
    public void neverExceedsTheCeiling() {
        assertEquals(TargetBitrate.MAX,
                TargetBitrate.compute(3, 3840, 2160, 30, false));
        assertEquals(TargetBitrate.MAX,
                TargetBitrate.compute(3, 7680, 4320, 30, true));
    }

    @Test
    public void theFourTiersLandOnTheirTargets() {
        int width = 2560;
        int height = 2570;
        assertEquals(2_700_000, TargetBitrate.compute(0, width, height, 25, true));
        assertEquals(5_400_000, TargetBitrate.compute(1, width, height, 25, true));
        assertEquals(10_000_000, TargetBitrate.compute(2, width, height, 25, true));
        assertEquals(20_000_000, TargetBitrate.compute(3, width, height, 25, true));
    }

    @Test
    public void everyTierIsAStepUp() {
        int previous = 0;
        for (int level = 0; level <= 3; level++) {
            int bitrate = TargetBitrate.compute(level, 2560, 2570, 25, true);
            assertTrue("第 " + level + " 档 " + bitrate + " 没有高于上一档 " + previous,
                    bitrate > previous);
            previous = bitrate;
        }
    }

    @Test
    public void roundedToHundredKbps() {
        assertEquals(0, TargetBitrate.compute(2, 1280, 720, 30, false) % 100_000);
    }

    @Test
    public void formatPicksAReadableUnit() {
        assertEquals("8.0 Mbps", TargetBitrate.format(8_000_000));
        assertEquals("800 Kbps", TargetBitrate.format(800_000));
    }
}
