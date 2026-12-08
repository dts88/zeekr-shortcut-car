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

public class EncodeSizeTest {

    private static final String COMPOSITE = "2";

    @org.junit.Before
    public void registerCompositeCamera() {
        com.kooo.evcam.zeekr.StreamLayoutTable.setCompositeCameraId(COMPOSITE);
    }

    @org.junit.After
    public void clearCompositeCamera() {
        com.kooo.evcam.zeekr.StreamLayoutTable.reset();
    }

    @Test
    public void compositeStripBecomesASquareGrid() {
        EncodeSize size = EncodeSize.forSource(COMPOSITE, 1280, 5140, true);
        assertTrue("应当走四宫格重排", size.grid);
        assertEquals(2560, size.width);
        assertEquals(2560, size.height);
    }

    @Test
    public void rawStripIsScaledDownToTheEncoderCeiling() {
        EncodeSize size = EncodeSize.forSource(COMPOSITE, 1280, 5140, false);
        assertFalse(size.grid);
        assertTrue("高度不能超过编码器上限，实际 " + size.height, size.height <= EncodeSize.MAX_SIDE);
        assertEquals(0, size.width % 2);
        assertEquals(0, size.height % 2);
    }

    @Test
    public void ordinarySizePassesThrough() {
        EncodeSize size = EncodeSize.forSource("0", 1920, 1080, true);
        assertFalse("座舱不该拼四宫格", size.grid);
        assertEquals(1920, size.width);
        assertEquals(1080, size.height);
    }

    @Test
    public void theSameSizeSplitsOnTheCompositeCamera() {
        EncodeSize size = EncodeSize.forSource(COMPOSITE, 1920, 1080, true);
        assertTrue(size.grid);
        assertEquals(3840, size.width);
        assertEquals(540, size.height);
    }

    @Test
    public void theFourKGridIsWideAndGetsScaledDown() {
        EncodeSize size = EncodeSize.forSource(COMPOSITE, 3840, 2160, true);
        assertTrue("应当走四宫格重排", size.grid);
        assertTrue("宽不能超过编码器上限，实际 " + size.width, size.width <= EncodeSize.MAX_SIDE);
        assertEquals("2x2 的宽高比应等于单格宽高比 3840:540 = 7.11",
                7.11f, size.width / (float) size.height, 0.1f);
    }

    @Test
    public void fourKOnACabinCameraPassesThrough() {
        EncodeSize size = EncodeSize.forSource("0", 3840, 2160, true);
        assertFalse(size.grid);
        assertEquals(3840, size.width);
        assertEquals(2160, size.height);
    }

    @Test
    public void invalidSourceYieldsZero() {
        assertEquals(0, EncodeSize.forSource(0, 0, true).width);
        assertEquals(0, EncodeSize.forSource(-1, 100, false).width);
    }

    @Test
    public void anInfoBarAddsItsHeightBelowThePicture() {
        EncodeSize size = EncodeSize.forSource(COMPOSITE, 1280, 5140, true).withInfoBar(100);
        assertTrue(size.grid);
        assertEquals(2560, size.width);
        assertEquals(2660, size.height);
        assertEquals(100, size.infoBar);
        assertEquals(2560, size.contentHeight());

        EncodeSize tall = EncodeSize.forSource("0", 2000, 4096, false).withInfoBar(100);
        assertTrue(tall.height <= EncodeSize.MAX_SIDE);
        assertEquals(100, tall.infoBar);
        assertEquals(tall.height - 100, tall.contentHeight());

        assertEquals(0, EncodeSize.forSource("0", 1920, 1080, false).infoBar);
        assertEquals(1080, EncodeSize.forSource("0", 1920, 1080, false).withInfoBar(0).height);
    }
}
