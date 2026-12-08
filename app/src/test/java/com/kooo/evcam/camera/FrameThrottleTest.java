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

public class FrameThrottleTest {

    private static float run(int targetFps, float sourceFps, int seconds) {
        FrameThrottle throttle = new FrameThrottle(1_000_000_000L / targetFps);
        long stepNs = (long) (1_000_000_000L / sourceFps);
        int frames = (int) (sourceFps * seconds);
        int rendered = 0;
        long now = 0;
        for (int i = 0; i < frames; i++) {
            if (throttle.shouldRender(now)) {
                rendered++;
            }
            now += stepNs;
        }
        return rendered / (float) seconds;
    }

    @Test
    public void source29TargetTwentyFiveMustNotHalve() {
        float actual = run(25, 29f, 10);
        assertTrue("29fps 的源、目标 25，结果不该掉到一半，实际 " + actual, actual > 20f);
    }

    @Test
    public void matchingRatesRenderEveryFrame() {
        assertEquals(30f, run(30, 30f, 10), 0.6f);
    }

    @Test
    public void targetAboveSourceRendersEverything() {
        assertEquals(29f, run(30, 29f, 10), 0.6f);
    }

    @Test
    public void halfRateActuallyHalves() {
        assertEquals(15f, run(15, 30f, 10), 1.0f);
    }

    @Test
    public void muchLowerTargetThrottlesProportionally() {
        float actual = run(10, 30f, 10);
        assertTrue("目标 10、源 30，应当在 10 附近，实际 " + actual,
                actual > 8f && actual < 12f);
    }

    @Test
    public void zeroIntervalMeansNoThrottling() {
        FrameThrottle throttle = new FrameThrottle(0);
        for (int i = 0; i < 100; i++) {
            assertTrue(throttle.shouldRender(i * 1_000_000L));
        }
    }

    @Test
    public void firstFrameAlwaysPasses() {
        assertTrue(new FrameThrottle(1_000_000_000L).shouldRender(0L));
    }
}
