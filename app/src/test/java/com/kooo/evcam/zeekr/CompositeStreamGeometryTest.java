/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class CompositeStreamGeometryTest {

    private static final String COMPOSITE = "2";

    private static final String CABIN = "0";

    @Before
    public void registerCompositeCamera() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);
    }

    private static final float EPS = 1e-6f;

    @Test
    public void verticalCompositeSplitsIntoFourSquareLanes() {
        CompositeStreamGeometry.Plan plan = CompositeStreamGeometry.analyse(COMPOSITE, 1280, 5140);

        assertEquals(CompositeStreamGeometry.Stacking.VERTICAL, plan.stacking);
        assertTrue("应识别出分隔带", plan.bandsDetected);
        assertEquals("5140 - 4*1280 = 20，均分给 5 条带", 4, plan.bandPx);
        assertEquals(1280, plan.laneSizePx);
        assertEquals(4, plan.laneCount());

        int[] expectedTop = {4, 1288, 2572, 3856};
        for (int i = 0; i < 4; i++) {
            CompositeStreamGeometry.Lane lane = plan.lane(i);
            assertEquals("lane " + i + " x", 0, lane.x);
            assertEquals("lane " + i + " y", expectedTop[i], lane.y);
            assertEquals("lane " + i + " width", 1280, lane.width);
            assertEquals("lane " + i + " height", 1280, lane.height);
            assertEquals("lane " + i + " 应为正方形", 1.0f, lane.aspect(), EPS);
        }

        CompositeStreamGeometry.Lane last = plan.lane(3);
        assertEquals(5140 - plan.bandPx, last.y + last.height);
    }

    @Test
    public void verticalLaneUvCoordinatesAreNormalised() {
        CompositeStreamGeometry.Plan plan = CompositeStreamGeometry.analyse(COMPOSITE, 1280, 5140);
        CompositeStreamGeometry.Lane first = plan.lane(0);

        assertEquals(0f, first.u0, EPS);
        assertEquals(1f, first.u1, EPS);
        assertEquals(4f / 5140f, first.v0, EPS);
        assertEquals(1284f / 5140f, first.v1, EPS);
    }



    @Test
    public void ordinaryFrameIsNotTreatedAsComposite() {
        CompositeStreamGeometry.Plan plan = CompositeStreamGeometry.analyse(CABIN, 1920, 1080);

        assertEquals(CompositeStreamGeometry.Stacking.NOT_COMPOSITE, plan.stacking);
        assertFalse(plan.isComposite());
        assertEquals("非合成流只产出整帧一个 lane", 1, plan.laneCount());
        assertEquals(1920, plan.lane(0).width);
        assertEquals(1080, plan.lane(0).height);
    }

    @Test
    public void looksLikeCompositeMatchesKnownStreamSizes() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        assertTrue(CompositeStreamGeometry.looksLikeComposite(COMPOSITE, 1280, 5140));
        assertTrue(CompositeStreamGeometry.looksLikeComposite(COMPOSITE, 3840, 2160));
        assertTrue(CompositeStreamGeometry.looksLikeComposite(COMPOSITE, 1920, 1080));
        assertTrue(CompositeStreamGeometry.looksLikeComposite(COMPOSITE, 1280, 720));

        assertFalse(CompositeStreamGeometry.looksLikeComposite(COMPOSITE, 0, 0));

        assertFalse(CompositeStreamGeometry.looksLikeComposite(CABIN, 1280, 5140));
        assertFalse(CompositeStreamGeometry.looksLikeComposite(CABIN, 3840, 2160));
        assertFalse("还没认出哪一路是合成流时，宁可不拆",
                CompositeStreamGeometry.looksLikeComposite(null, 1280, 5140));
    }

    @Test
    public void lanesNeverEscapeTheSourceFrame() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);
        int[][] sizes = {
                {1280, 5140}, {1280, 5120}, {5120, 1280}, {3840, 2160},
                {1280, 6000}, {1280, 4800}, {640, 2570}, {1920, 1080},
        };
        for (int[] size : sizes) {
            CompositeStreamGeometry.Plan plan =
                    CompositeStreamGeometry.analyse(COMPOSITE, size[0], size[1]);
            for (int i = 0; i < plan.laneCount(); i++) {
                CompositeStreamGeometry.Lane lane = plan.lane(i);
                String where = size[0] + "x" + size[1] + " lane " + i;
                assertTrue(where + " x", lane.x >= 0);
                assertTrue(where + " y", lane.y >= 0);
                assertTrue(where + " right", lane.x + lane.width <= size[0]);
                assertTrue(where + " bottom", lane.y + lane.height <= size[1]);
                assertTrue(where + " u0", lane.u0 >= 0f && lane.u0 <= 1f);
                assertTrue(where + " v1", lane.v1 >= 0f && lane.v1 <= 1f);
                assertTrue(where + " u0<u1", lane.u0 < lane.u1);
                assertTrue(where + " v0<v1", lane.v0 < lane.v1);
            }
        }
    }

    @Test
    public void lanesDoNotOverlapAlongTheStackingAxis() {
        CompositeStreamGeometry.Plan plan = CompositeStreamGeometry.analyse(COMPOSITE, 1280, 5140);
        for (int i = 1; i < plan.laneCount(); i++) {
            CompositeStreamGeometry.Lane previous = plan.lane(i - 1);
            CompositeStreamGeometry.Lane current = plan.lane(i);
            assertTrue("lane " + i + " 不应与前一个重叠",
                    current.y >= previous.y + previous.height);
        }
    }

    @Test
    public void rejectsNonPositiveDimensions() {
        for (int[] bad : new int[][]{{0, 100}, {100, 0}, {-1, 100}, {100, -1}}) {
            try {
                CompositeStreamGeometry.analyse(COMPOSITE, bad[0], bad[1]);
                fail("应拒绝 " + bad[0] + "x" + bad[1]);
            } catch (IllegalArgumentException expected) {
                assertNotNull(expected.getMessage());
            }
        }
    }

    @Test
    public void theSixteenByNineSizeSplitsOnlyOnTheCompositeCamera() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        assertTrue(CompositeStreamGeometry.looksLikeComposite(COMPOSITE, 3840, 2160));
        assertFalse("座舱那两路不能被切成四块",
                CompositeStreamGeometry.looksLikeComposite(CABIN, 3840, 2160));
        assertFalse("不知道是哪一路时不拆",
                CompositeStreamGeometry.looksLikeComposite(null, 3840, 2160));
    }

    @Test
    public void theSixteenByNineSizeSplitsIntoFourEqualLanes() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        CompositeStreamGeometry.Plan plan =
                CompositeStreamGeometry.analyse(COMPOSITE, 3840, 2160);
        assertTrue(plan.isComposite());
        assertEquals(CompositeStreamGeometry.LANE_COUNT, plan.lanes.length);
        assertEquals(3840, plan.lanes[0].width);
        assertEquals(540, plan.lanes[0].height);
        assertEquals(0, plan.lanes[0].y);
        assertEquals(540, plan.lanes[1].y);
        assertEquals(1080, plan.lanes[2].y);
        assertEquals(1620, plan.lanes[3].y);
    }

    @Test
    public void otherCamerasAreNeverSplit() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        for (int[] size : new int[][]{{1280, 5140}, {3840, 2160}, {1600, 900}}) {
            assertFalse(size[0] + "x" + size[1] + " 在座舱上不该拆",
                    CompositeStreamGeometry.looksLikeComposite(CABIN, size[0], size[1]));
        }
        assertFalse("还没认出哪一路是合成流时，宁可不拆",
                CompositeStreamGeometry.looksLikeComposite(null, 1280, 5140));
    }

    @Test
    public void theCompositeCameraSplitsAtEverySize() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        for (int[] size : new int[][]{{1280, 5140}, {3840, 2160}, {1600, 900},
                {1920, 1080}, {1280, 720}, {640, 480}}) {
            assertTrue(size[0] + "x" + size[1] + " 应当拆",
                    CompositeStreamGeometry.looksLikeComposite(COMPOSITE, size[0], size[1]));
        }
    }

    @Test
    public void aScaledCompositeSplitsIntoFourEqualLanes() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        CompositeStreamGeometry.Plan plan =
                CompositeStreamGeometry.analyse(COMPOSITE, 1600, 900);

        assertEquals(4, plan.lanes.length);
        assertEquals(1600, plan.lanes[0].width);
        assertEquals(225, plan.lanes[0].height);
        assertEquals(675, plan.lanes[3].y);
    }

    @Test
    public void normalisedWindowsMatchAcrossScales() {
        StreamLayoutTable.setCompositeCameraId(COMPOSITE);

        CompositeStreamGeometry.Plan strip =
                CompositeStreamGeometry.analyse(COMPOSITE, 1280, 5120);
        CompositeStreamGeometry.Plan scaled =
                CompositeStreamGeometry.analyse(COMPOSITE, 1600, 900);

        for (int i = 0; i < 4; i++) {
            assertEquals("lane " + i + " v0",
                    strip.lane(i).v0, scaled.lane(i).v0, 1e-3f);
            assertEquals("lane " + i + " v1",
                    strip.lane(i).v1, scaled.lane(i).v1, 1e-3f);
        }
    }

    @After
    public void clearCompositeCamera() {
        StreamLayoutTable.reset();
    }

}
