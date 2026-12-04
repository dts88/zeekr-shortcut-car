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

public class FootageAudioMathTest {

    private static final long SEC = 1_000_000_000L;

    @Test
    public void framesAfterTheAnchorAreLaterBySampleRate() {
        assertEquals(101 * SEC, FootageAudioMath.captureNs(100 * SEC, 48_000, 96_000, 48_000));
        assertEquals(99 * SEC + SEC / 2, FootageAudioMath.captureNs(100 * SEC, 48_000, 24_000, 48_000));
        assertEquals(100 * SEC, FootageAudioMath.captureNs(100 * SEC, 48_000, 48_000, 48_000));
    }

    @Test
    public void tellsWhichClockTheCameraUses() {
        long boot = 1000 * SEC;
        long mono = 400 * SEC;
        assertTrue(FootageAudioMath.cameraUsesMonotonic(mono - SEC / 30, boot, mono));
        assertFalse(FootageAudioMath.cameraUsesMonotonic(boot - SEC / 30, boot, mono));
    }

    @Test
    public void boottimeMovesOntoTheCameraClock() {
        long boot = 1000 * SEC;
        long mono = 400 * SEC;
        assertEquals(399 * SEC, FootageAudioMath.toCameraClock(999 * SEC, true, boot, mono));
        assertEquals(999 * SEC, FootageAudioMath.toCameraClock(999 * SEC, false, boot, mono));
    }

    @Test
    public void levelsAreInDecibelsBelowFullScale() {
        assertEquals(FootageAudioMath.SILENT_DB, FootageAudioMath.dbfs(0, 1024));
        assertEquals(FootageAudioMath.SILENT_DB, FootageAudioMath.dbfs(5, 0));
        assertEquals(0, FootageAudioMath.dbfs(32768.0 * 32768.0 * 10, 10));
        assertEquals(-6, FootageAudioMath.dbfs(16384.0 * 16384.0 * 10, 10));
    }

    @Test
    public void readsLittleEndianSixteenBitSamples() {
        byte[] pcm = {(byte) 0xFF, 0x7F, 0x00, (byte) 0x80, (byte) 0xFF, (byte) 0xFF};
        assertEquals(32767, FootageAudioMath.sample16(pcm, 0));
        assertEquals(-32768, FootageAudioMath.sample16(pcm, 2));
        assertEquals(-1, FootageAudioMath.sample16(pcm, 4));
    }
}
