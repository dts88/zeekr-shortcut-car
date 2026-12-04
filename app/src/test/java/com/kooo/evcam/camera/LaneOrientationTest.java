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

public class LaneOrientationTest {

    private static final float EPS = 0.0001f;

    @Test
    public void withoutRotationNothingMoves() {
        LaneOrientation o = LaneOrientation.sourceSpace(0,
                0.1f, 0.2f, 0.3f, 0.4f, 2f, 3f, 0.5f, 0.6f);
        assertEquals(0.1f, o.cropTop, EPS);
        assertEquals(0.2f, o.cropBottom, EPS);
        assertEquals(0.3f, o.cropLeft, EPS);
        assertEquals(0.4f, o.cropRight, EPS);
        assertEquals(2f, o.scaleX, EPS);
        assertEquals(3f, o.scaleY, EPS);
        assertEquals(0.5f, o.translateX, EPS);
        assertEquals(0.6f, o.translateY, EPS);
    }

    @Test
    public void ninetyMovesTheTopCropOntoTheSourceLeft() {
        LaneOrientation o = LaneOrientation.sourceSpace(90,
                0.1f, 0f, 0f, 0f, 1f, 1f, 0f, 0f);
        assertEquals("裁上边应当落在源画面的左边", 0.1f, o.cropLeft, EPS);
        assertEquals(0f, o.cropTop, EPS);
        assertEquals(0f, o.cropBottom, EPS);
        assertEquals(0f, o.cropRight, EPS);
    }

    @Test
    public void ninetyMovesTheRightCropOntoTheSourceTop() {
        LaneOrientation o = LaneOrientation.sourceSpace(90,
                0f, 0f, 0f, 0.25f, 1f, 1f, 0f, 0f);
        assertEquals(0.25f, o.cropTop, EPS);
        assertEquals(0f, o.cropLeft, EPS);
    }

    @Test
    public void twoSeventyMovesTheBottomCropOntoTheSourceLeft() {
        LaneOrientation o = LaneOrientation.sourceSpace(270,
                0f, 0.1f, 0f, 0f, 1f, 1f, 0f, 0f);
        assertEquals(0.1f, o.cropLeft, EPS);
        assertEquals(0f, o.cropBottom, EPS);
    }

    @Test
    public void oneEightyFlipsBothAxes() {
        LaneOrientation o = LaneOrientation.sourceSpace(180,
                0.1f, 0.2f, 0.3f, 0.4f, 1f, 1f, 0.5f, 0.6f);
        assertEquals(0.2f, o.cropTop, EPS);
        assertEquals(0.1f, o.cropBottom, EPS);
        assertEquals(0.4f, o.cropLeft, EPS);
        assertEquals(0.3f, o.cropRight, EPS);
        assertEquals(-0.5f, o.translateX, EPS);
        assertEquals(-0.6f, o.translateY, EPS);
    }

    @Test
    public void quarterTurnsSwapTheScaleAxes() {
        LaneOrientation ninety = LaneOrientation.sourceSpace(90,
                0f, 0f, 0f, 0f, 2f, 3f, 0f, 0f);
        assertEquals(3f, ninety.scaleX, EPS);
        assertEquals(2f, ninety.scaleY, EPS);

        LaneOrientation oneEighty = LaneOrientation.sourceSpace(180,
                0f, 0f, 0f, 0f, 2f, 3f, 0f, 0f);
        assertEquals("转半圈横纵不对调", 2f, oneEighty.scaleX, EPS);
        assertEquals(3f, oneEighty.scaleY, EPS);
    }

    @Test
    public void quarterTurnsRerouteThePan() {
        LaneOrientation o = LaneOrientation.sourceSpace(90,
                0f, 0f, 0f, 0f, 1f, 1f, 0.2f, 0f);
        assertEquals(0f, o.translateX, EPS);
        assertEquals(-0.2f, o.translateY, EPS);
    }

    @Test
    public void fullTurnIsNoTurn() {
        LaneOrientation o = LaneOrientation.sourceSpace(360,
                0.1f, 0.2f, 0.3f, 0.4f, 1f, 1f, 0f, 0f);
        assertEquals(0.1f, o.cropTop, EPS);
        assertEquals(0.3f, o.cropLeft, EPS);
    }

    @Test
    public void oddAnglesSnapToTheFourSteps() {
        assertEquals(270, LaneOrientation.normalise(-90));
        assertEquals(90, LaneOrientation.normalise(450));
        assertEquals(90, LaneOrientation.normalise(80));
        assertEquals(0, LaneOrientation.normalise(0));
        assertEquals(0, LaneOrientation.normalise(370));
        assertTrue(LaneOrientation.quarterTurn(90));
        assertTrue(LaneOrientation.quarterTurn(-90));
        assertFalse(LaneOrientation.quarterTurn(180));
        assertFalse(LaneOrientation.quarterTurn(0));
    }
}
