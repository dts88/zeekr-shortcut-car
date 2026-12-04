/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LaneTapZonesTest {

    private static final int WIDTH = 800;
    private static final int HEIGHT = 400;

    private static int at(float x, float y) {
        return LaneTapZones.laneAt(x, y, WIDTH, HEIGHT, MirrorViews.FOUR);
    }

    @Test
    public void eachEdgeMidpointBelongsToItsDirection() {
        assertEquals(LaneCycle.FRONT, at(400, 20));
        assertEquals(LaneCycle.REAR, at(400, 380));
        assertEquals(LaneCycle.LEFT, at(20, 200));
        assertEquals(LaneCycle.RIGHT, at(780, 200));
    }

    @Test
    public void diagonalsFollowTheWindowShape() {
        assertEquals(LaneCycle.FRONT, at(200, 90));
        assertEquals(LaneCycle.LEFT, at(200, 110));
        assertEquals(LaneCycle.RIGHT, at(600, 110));
        assertEquals(LaneCycle.REAR, at(600, 310));
    }

    @Test
    public void frontRearSplitsTopAndBottom() {
        MirrorViews views = MirrorViews.FRONT_REAR;
        assertEquals(LaneCycle.FRONT, LaneTapZones.laneAt(20, 150, WIDTH, HEIGHT, views));
        assertEquals(LaneCycle.FRONT, LaneTapZones.laneAt(780, 199, WIDTH, HEIGHT, views));
        assertEquals(LaneCycle.REAR, LaneTapZones.laneAt(20, 250, WIDTH, HEIGHT, views));
        assertEquals(LaneCycle.REAR, LaneTapZones.laneAt(780, 201, WIDTH, HEIGHT, views));
    }

    @Test
    public void rearCabinPutsTheCabinOnTopAndTheRearBelow() {
        MirrorViews views = MirrorViews.REAR_CABIN;
        assertEquals(LaneCycle.CABIN_REAR, LaneTapZones.laneAt(20, 150, WIDTH, HEIGHT, views));
        assertEquals(LaneCycle.CABIN_REAR, LaneTapZones.laneAt(780, 199, WIDTH, HEIGHT, views));
        assertEquals(LaneCycle.REAR, LaneTapZones.laneAt(20, 250, WIDTH, HEIGHT, views));
        assertEquals(LaneCycle.REAR, LaneTapZones.laneAt(780, 201, WIDTH, HEIGHT, views));
    }

    @Test
    public void noSizeMeansNoZone() {
        assertEquals(-1, LaneTapZones.laneAt(1, 1, 0, 400, MirrorViews.FOUR));
        assertEquals(-1, LaneTapZones.laneAt(1, 1, 800, 0, MirrorViews.FRONT_REAR));
        assertEquals(-1, LaneTapZones.laneAt(1, 1, 800, 0, MirrorViews.REAR_CABIN));
    }

    @Test
    public void outlineCentreHitsItsOwnLane() {
        int[] lanes = {LaneCycle.FRONT, LaneCycle.REAR, LaneCycle.LEFT, LaneCycle.RIGHT};
        for (int lane : lanes) {
            assertEquals(lane, laneAtCentreOf(LaneTapZones.outline(lane, WIDTH, HEIGHT, MirrorViews.FOUR),
                    MirrorViews.FOUR));
        }
        for (int lane : new int[]{LaneCycle.FRONT, LaneCycle.REAR}) {
            assertEquals(lane, laneAtCentreOf(LaneTapZones.outline(lane, WIDTH, HEIGHT, MirrorViews.FRONT_REAR),
                    MirrorViews.FRONT_REAR));
        }
        for (int lane : new int[]{LaneCycle.CABIN_REAR, LaneCycle.REAR}) {
            assertEquals(lane, laneAtCentreOf(LaneTapZones.outline(lane, WIDTH, HEIGHT, MirrorViews.REAR_CABIN),
                    MirrorViews.REAR_CABIN));
        }
    }

    private static int laneAtCentreOf(float[] points, MirrorViews views) {
        float x = 0f;
        float y = 0f;
        int n = points.length / 2;
        for (int i = 0; i < n; i++) {
            x += points[2 * i];
            y += points[2 * i + 1];
        }
        return LaneTapZones.laneAt(x / n, y / n, WIDTH, HEIGHT, views);
    }
}
