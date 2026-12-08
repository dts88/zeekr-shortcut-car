/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RearViewGeometryTest {

    private static final float EPS = 1e-5f;

    private static CompositeStreamGeometry.Plan zeekrPlan() {
        StreamLayoutTable.setCompositeCameraId("2");
        return CompositeStreamGeometry.analyse("2", 1280, 5140);
    }

    @Test
    public void theViewportAlwaysMatchesTheWindowShape() {
        int[][] windows = {
                {900, 340}, {1600, 200}, {400, 400}, {300, 900}, {3200, 480}, {120, 2000},
        };
        for (int[] window : windows) {
            RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(
                    window[0], window[1], 0.5f);
            float windowAspect = (float) window[0] / window[1];
            float viewportAspect = v.width / v.height;
            assertEquals("窗口 " + window[0] + "x" + window[1] + " 的取景比例应当与之一致",
                    windowAspect, viewportAspect, 1e-3f);
        }
    }

    @Test
    public void theViewportFillsTheWindowWithoutLeavingTheFrame() {
        int[][] windows = {{900, 340}, {400, 400}, {300, 900}, {3200, 480}};
        for (int[] window : windows) {
            RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(
                    window[0], window[1], 0.5f);
            assertTrue("左边越界", v.x >= -EPS);
            assertTrue("上边越界", v.y >= -EPS);
            assertTrue("右边越界", v.x + v.width <= 1f + EPS);
            assertTrue("下边越界", v.y + v.height <= 1f + EPS);
            assertTrue("必须有一边占满，否则就是留了黑边",
                    Math.abs(v.width - 1f) < EPS || Math.abs(v.height - 1f) < EPS);
        }
    }

    @Test
    public void aWideWindowSeesAHorizontalStrip() {
        RearViewGeometry.Viewport wide = RearViewGeometry.Viewport.forWindow(1600, 400, 0.5f);
        assertEquals("横向应当占满", 1f, wide.width, EPS);
        assertEquals("纵向应当只有四分之一", 0.25f, wide.height, EPS);

        RearViewGeometry.Viewport square = RearViewGeometry.Viewport.forWindow(500, 500, 0.5f);
        assertEquals(1f, square.width, EPS);
        assertEquals(1f, square.height, EPS);
    }

    @Test
    public void aTallWindowSeesAVerticalStrip() {
        RearViewGeometry.Viewport tall = RearViewGeometry.Viewport.forWindow(400, 1600, 0.5f);
        assertEquals(1f, tall.height, EPS);
        assertEquals(0.25f, tall.width, EPS);
    }

    @Test
    public void theFieldOfViewNarrowsTheViewportWhenCorrectionIsOff() {
        RearViewGeometry.Viewport wide = RearViewGeometry.Viewport.forWindow(
                1600, 400, 0.5f, RearViewGeometry.visibleFractionForFov(140));
        RearViewGeometry.Viewport narrow = RearViewGeometry.Viewport.forWindow(
                1600, 400, 0.5f, RearViewGeometry.visibleFractionForFov(90));
        assertTrue("角度小应当看得更少（等于放大）", narrow.width < wide.width);
        assertTrue(narrow.height < wide.height);
    }

    @Test
    public void narrowingTheViewKeepsTheAspectRatio() {
        for (float fov : new float[]{90f, 110f, 140f}) {
            RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(
                    1600, 400, 0.5f, RearViewGeometry.visibleFractionForFov(fov));
            assertEquals("fov=" + fov + " 时比例变了", 4f, v.width / v.height, 0.01f);
        }
    }

    @Test
    public void theFractionMatchesTheAngle() {
        assertEquals(0.5f, RearViewGeometry.visibleFractionForFov(90), EPS);
        assertEquals(140f / 180f, RearViewGeometry.visibleFractionForFov(140), EPS);
        assertEquals(0.5f, RearViewGeometry.visibleFractionForFov(10), EPS);
        assertEquals(1f, RearViewGeometry.visibleFractionForFov(180), EPS);
        assertEquals(1f, RearViewGeometry.visibleFractionForFov(999), EPS);
    }

    @Test
    public void aNarrowedViewportStillFitsInsideTheLane() {
        for (float fov : new float[]{90f, 110f, 140f}) {
            for (float pan : new float[]{0f, 0.5f, 1f}) {
                RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(
                        1600, 400, pan, RearViewGeometry.visibleFractionForFov(fov));
                assertTrue(v.x >= -EPS && v.x + v.width <= 1f + EPS);
                assertTrue(v.y >= -EPS && v.y + v.height <= 1f + EPS);
            }
        }
    }

    @Test
    public void panMovesTheStripUpAndDown() {
        RearViewGeometry.Viewport top = RearViewGeometry.Viewport.forWindow(1600, 400, 0f);
        RearViewGeometry.Viewport middle = RearViewGeometry.Viewport.forWindow(1600, 400, 0.5f);
        RearViewGeometry.Viewport bottom = RearViewGeometry.Viewport.forWindow(1600, 400, 1f);

        assertEquals("pan=0 应当贴着顶部", 0f, top.y, EPS);
        assertEquals("pan=1 应当贴着底部", 1f, bottom.y + bottom.height, EPS);
        assertTrue(top.y < middle.y && middle.y < bottom.y);
        assertEquals("平移不该改变看到多大一块", top.height, bottom.height, EPS);
    }

    @Test
    public void panNeverMovesHorizontally() {
        RearViewGeometry.Viewport top = RearViewGeometry.Viewport.forWindow(1600, 400, 0f);
        RearViewGeometry.Viewport bottom = RearViewGeometry.Viewport.forWindow(1600, 400, 1f);
        assertEquals(top.x, bottom.x, EPS);
        assertEquals(top.width, bottom.width, EPS);
    }

    @Test
    public void panIsClampedIntoRange() {
        assertEquals(0f, RearViewGeometry.clampPan(-5f), EPS);
        assertEquals(1f, RearViewGeometry.clampPan(5f), EPS);
        assertEquals(0.3f, RearViewGeometry.clampPan(0.3f), EPS);

        RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(1600, 400, -3f);
        assertEquals(0f, v.y, EPS);
    }

    @Test
    public void aSquareWindowHasNothingLeftToPan() {
        RearViewGeometry.Viewport square = RearViewGeometry.Viewport.forWindow(500, 500, 0.5f);
        assertEquals(0f, square.verticalHeadroom(), EPS);

        RearViewGeometry.Viewport wide = RearViewGeometry.Viewport.forWindow(1600, 400, 0.5f);
        assertEquals(0.75f, wide.verticalHeadroom(), EPS);
        assertTrue("越扁的框可挪的越多",
                wide.verticalHeadroom() > square.verticalHeadroom());
    }

    @Test
    public void nonsenseWindowSizesFallBackToTheWholeFrame() {
        for (int[] bad : new int[][]{{0, 100}, {100, 0}, {-5, -5}}) {
            RearViewGeometry.Viewport v =
                    RearViewGeometry.Viewport.forWindow(bad[0], bad[1], 0.5f);
            assertEquals(1f, v.width, EPS);
            assertEquals(1f, v.height, EPS);
        }
    }

    @Test
    public void rearIsTheTopRightCell() {
        assertEquals(1, RearViewGeometry.REAR_CELL);
    }

    @Test
    public void mapsTheRearLaneOfTheRealCompositeStream() {
        CompositeStreamGeometry.Plan plan = zeekrPlan();
        assertTrue("1280x5140 应当被识别为合成流", plan.isComposite());

        RearViewGeometry.ShaderRects r =
                RearViewGeometry.toShaderRects(plan, 1, RearViewGeometry.Viewport.full());

        CompositeStreamGeometry.Lane lane = plan.lane(1);
        assertEquals(lane.u0, r.laneOffsetX, EPS);
        assertEquals(lane.v0, r.laneOffsetY, EPS);
        assertEquals(lane.u1 - lane.u0, r.laneScaleX, EPS);
        assertEquals(lane.v1 - lane.v0, r.laneScaleY, EPS);

        assertEquals(1f, r.laneScaleX, 0.01f);
        assertTrue("纵向应当约为四分之一，实际 " + r.laneScaleY,
                r.laneScaleY > 0.2f && r.laneScaleY < 0.26f);
    }

    @Test
    public void theViewportPassesThroughUntouched() {
        RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(1600, 400, 0.25f);
        RearViewGeometry.ShaderRects r = RearViewGeometry.toShaderRects(zeekrPlan(), 1, v);

        assertEquals(v.x, r.viewOffsetX, EPS);
        assertEquals(v.y, r.viewOffsetY, EPS);
        assertEquals(v.width, r.viewScaleX, EPS);
        assertEquals(v.height, r.viewScaleY, EPS);
    }

    @Test
    public void fallsBackToTheWholeFrameWhenNotComposite() {
        CompositeStreamGeometry.Plan ordinary =
                CompositeStreamGeometry.analyse("2", 1280, 720);
        RearViewGeometry.ShaderRects r = RearViewGeometry.toShaderRects(
                ordinary, 1, RearViewGeometry.Viewport.full());

        assertEquals(0f, r.laneOffsetX, EPS);
        assertEquals(0f, r.laneOffsetY, EPS);
        assertEquals(1f, r.laneScaleX, EPS);
        assertEquals(1f, r.laneScaleY, EPS);
    }

    @Test
    public void handlesNullPlanAndOutOfRangeLane() {
        RearViewGeometry.ShaderRects nullPlan =
                RearViewGeometry.toShaderRects(null, 1, null);
        assertEquals(1f, nullPlan.laneScaleX, EPS);
        assertEquals(1f, nullPlan.viewScaleX, EPS);

        RearViewGeometry.ShaderRects badLane = RearViewGeometry.toShaderRects(
                zeekrPlan(), 99, RearViewGeometry.Viewport.full());
        assertEquals(1f, badLane.laneScaleY, EPS);
    }

    @Test
    public void combinedRectNestsTheViewportInsideTheLane() {
        CompositeStreamGeometry.Plan plan = zeekrPlan();
        CompositeStreamGeometry.Lane lane = plan.lane(1);

        RearViewGeometry.Viewport v = RearViewGeometry.Viewport.forWindow(1600, 800, 1f);
        float[] rect = RearViewGeometry.combinedSourceRect(plan, 1, v);

        float laneW = lane.u1 - lane.u0;
        float laneH = lane.v1 - lane.v0;

        assertEquals(lane.u0 + v.x * laneW, rect[0], EPS);
        assertEquals(lane.v0 + v.y * laneH, rect[1], EPS);
        assertEquals(v.width * laneW, rect[2], EPS);
        assertEquals(v.height * laneH, rect[3], EPS);
    }

    @Test
    public void combinedRectWithTheFullViewportIsExactlyTheLane() {
        CompositeStreamGeometry.Plan plan = zeekrPlan();
        CompositeStreamGeometry.Lane lane = plan.lane(1);
        float[] rect = RearViewGeometry.combinedSourceRect(
                plan, 1, RearViewGeometry.Viewport.full());

        assertEquals(lane.u0, rect[0], EPS);
        assertEquals(lane.v0, rect[1], EPS);
        assertEquals(lane.u1 - lane.u0, rect[2], EPS);
        assertEquals(lane.v1 - lane.v0, rect[3], EPS);
    }

    @Test
    public void combinedRectAlwaysStaysInsideTheLane() {
        CompositeStreamGeometry.Plan plan = zeekrPlan();
        int[][] windows = {{900, 340}, {400, 400}, {300, 900}, {3200, 480}, {120, 2000}};
        for (int[] window : windows) {
            for (float pan : new float[]{0f, 0.5f, 1f, -3f, 7f}) {
                RearViewGeometry.Viewport v =
                        RearViewGeometry.Viewport.forWindow(window[0], window[1], pan);
                float[] r = RearViewGeometry.combinedSourceRect(
                        plan, RearViewGeometry.REAR_CELL, v);
                assertTrue("x 越界: " + r[0], r[0] >= -EPS);
                assertTrue("y 越界: " + r[1], r[1] >= -EPS);
                assertTrue("右边越界", r[0] + r[2] <= 1f + EPS);
                assertTrue("下边越界", r[1] + r[3] <= 1f + EPS);
                assertTrue("宽度必须为正", r[2] > 0f);
                assertTrue("高度必须为正", r[3] > 0f);
            }
        }
    }
    @org.junit.After
    public void clearCompositeCamera() {
        StreamLayoutTable.reset();
    }

}
