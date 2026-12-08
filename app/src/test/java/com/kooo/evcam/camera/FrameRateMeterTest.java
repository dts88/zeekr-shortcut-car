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

public class FrameRateMeterTest {

    private static float measure(FrameRateMeter meter, int intervalMs, int frames) {
        long t = 1000L;
        for (int i = 0; i < frames; i++) {
            meter.onFrame(t);
            t += intervalMs;
        }
        return meter.fps();
    }

    @Test
    public void countsTwentyFiveFramesPerSecond() {
        FrameRateMeter meter = new FrameRateMeter(1000L);
        float fps = measure(meter, 40, 60);
        assertEquals(25f, fps, 1.5f);
    }

    @Test
    public void countsFifteenFramesPerSecond() {
        FrameRateMeter meter = new FrameRateMeter(1000L);
        float fps = measure(meter, 66, 40);
        assertEquals(15f, fps, 1.5f);
    }

    @Test
    public void noReadingBeforeTheFirstWindowCloses() {
        FrameRateMeter meter = new FrameRateMeter(2000L);
        meter.onFrame(1000L);
        meter.onFrame(1100L);
        assertFalse(meter.hasReading());
        assertEquals(0f, meter.fps(), 0.001f);
        assertEquals(2, meter.totalFrames());
    }

    @Test
    public void windowClosesOnceEnoughTimeHasPassed() {
        FrameRateMeter meter = new FrameRateMeter(1000L);
        assertFalse(meter.onFrame(1000L));
        assertFalse(meter.onFrame(1500L));
        assertTrue(meter.onFrame(2100L));
        assertTrue(meter.hasReading());
    }

    @Test
    public void totalKeepsCountingAcrossWindows() {
        FrameRateMeter meter = new FrameRateMeter(1000L);
        measure(meter, 40, 100);
        assertEquals(100, meter.totalFrames());
    }

    @Test
    public void resetClearsEverything() {
        FrameRateMeter meter = new FrameRateMeter(1000L);
        measure(meter, 40, 60);
        meter.reset();
        assertFalse(meter.hasReading());
        assertEquals(0, meter.totalFrames());
    }
}
