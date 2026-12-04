/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RearViewTouchModelTest {

    private static final float EPS = 1e-5f;

    @Test
    public void middleThirdAdjustsCropAndTheSidesMoveTheWindow() {
        int w = 300;

        assertEquals(RearViewTouchModel.Zone.MOVE_WINDOW,
                RearViewTouchModel.zoneFor(0, w));
        assertEquals(RearViewTouchModel.Zone.MOVE_WINDOW,
                RearViewTouchModel.zoneFor(99, w));
        assertEquals(RearViewTouchModel.Zone.ADJUST_CROP,
                RearViewTouchModel.zoneFor(100, w));
        assertEquals(RearViewTouchModel.Zone.ADJUST_CROP,
                RearViewTouchModel.zoneFor(199, w));
        assertEquals(RearViewTouchModel.Zone.MOVE_WINDOW,
                RearViewTouchModel.zoneFor(200, w));
        assertEquals(RearViewTouchModel.Zone.MOVE_WINDOW,
                RearViewTouchModel.zoneFor(299, w));
    }

    @Test
    public void zoneSurvivesNonsenseWidth() {
        assertEquals(RearViewTouchModel.Zone.MOVE_WINDOW,
                RearViewTouchModel.zoneFor(10, 0));
        assertEquals(RearViewTouchModel.Zone.MOVE_WINDOW,
                RearViewTouchModel.zoneFor(10, -5));
    }

    @Test
    public void dragMovesTheViewOneToOneWithTheFinger() {
        assertEquals(-1f, RearViewTouchModel.panShiftForDrag(400, 400, 0.75f), EPS);
        assertEquals(-0.5f, RearViewTouchModel.panShiftForDrag(200, 400, 0.75f), EPS);
    }

    @Test
    public void dragDownRevealsWhatIsAbove() {
        assertTrue("往下拖，取景应当上移",
                RearViewTouchModel.panShiftForDrag(50, 400, 0.75f) < 0);
        assertTrue("往上拖，取景应当下移",
                RearViewTouchModel.panShiftForDrag(-50, 400, 0.75f) > 0);
    }

    @Test
    public void dragIsInertWhenThereIsNothingLeftToPan() {
        assertEquals(0f, RearViewTouchModel.panShiftForDrag(300, 400, 0f), EPS);
        assertEquals(0f, RearViewTouchModel.panShiftForDrag(-300, 400, 0f), EPS);
    }

    @Test
    public void dragIsInertWithoutAHeight() {
        assertEquals(0f, RearViewTouchModel.panShiftForDrag(100, 0, 0.75f), EPS);
    }

    @Test
    public void draggingCannotPushTheViewportOutOfTheFrame() {
        RearViewGeometry.Viewport base = RearViewGeometry.Viewport.forWindow(1600, 400, 0.5f);
        for (int dy = -2000; dy <= 2000; dy += 137) {
            float shift = RearViewTouchModel.panShiftForDrag(dy, 400, base.verticalHeadroom());
            float pan = RearViewGeometry.clampPan(0.5f + shift);
            RearViewGeometry.Viewport moved =
                    RearViewGeometry.Viewport.forWindow(1600, 400, pan);
            assertTrue("上边越界: " + moved, moved.y >= -EPS);
            assertTrue("下边越界: " + moved, moved.y + moved.height <= 1f + EPS);
        }
    }

    @Test
    public void theDominantAxisDecidesWhatTheDragMeans() {
        assertTrue("横多于竖 -> 横向", RearViewTouchModel.isHorizontalIntent(50, 10));
        assertFalse("竖多于横 -> 纵向", RearViewTouchModel.isHorizontalIntent(10, 50));
        assertFalse("相等时按纵向处理，取景是更常用的那个",
                RearViewTouchModel.isHorizontalIntent(30, 30));
    }

    @Test
    public void aLongEnoughSwipeCountsWithoutSpeed() {
        assertTrue(RearViewTouchModel.isDeliberateSwipe(90, 0f, 90, MIN_FLING));
        assertTrue(RearViewTouchModel.isDeliberateSwipe(-90, 0f, 90, MIN_FLING));
        assertTrue(RearViewTouchModel.isDeliberateSwipe(500, 0f, 90, MIN_FLING));
    }

    @Test
    public void aFastEnoughFlickCountsWithoutDistance() {
        assertTrue(RearViewTouchModel.isDeliberateSwipe(30, MIN_FLING, 90, MIN_FLING));
        assertTrue(RearViewTouchModel.isDeliberateSwipe(-30, -MIN_FLING, 90, MIN_FLING));
    }

    @Test
    public void aShortSlowNudgeDoesNotSwitchLanes() {
        assertFalse(RearViewTouchModel.isDeliberateSwipe(30, 0f, 90, MIN_FLING));
        assertFalse(RearViewTouchModel.isDeliberateSwipe(30, MIN_FLING - 1, 90, MIN_FLING));
        assertFalse(RearViewTouchModel.isDeliberateSwipe(0, 0f, 90, MIN_FLING));
    }

    @Test
    public void flickingBackTheOtherWayDoesNotCount() {
        assertFalse(RearViewTouchModel.isDeliberateSwipe(30, -MIN_FLING * 3, 90, MIN_FLING));
        assertFalse(RearViewTouchModel.isDeliberateSwipe(-30, MIN_FLING * 3, 90, MIN_FLING));
    }

    private static final int SCREEN = 3200;
    private static final int WIDTH = 480;
    private static final float MIN_FLING = 400f;

    private RearViewTouchModel.Dock dockAt(int x, float velocity) {
        return RearViewTouchModel.deliberateDock(x, WIDTH, SCREEN, velocity, MIN_FLING);
    }

    @Test
    public void aFullyVisibleWindowNeverDocks() {
        int[] positions = {0, 1, 40, 1000, SCREEN - WIDTH - 1, SCREEN - WIDTH};
        for (int x : positions) {
            assertEquals("x=" + x + " 时窗口仍完整可见，不该贴边",
                    RearViewTouchModel.Dock.NONE, dockAt(x, 0f));
            assertEquals("x=" + x + " 快速甩动也不该贴边",
                    RearViewTouchModel.Dock.NONE, dockAt(x, -5000f));
            assertEquals("x=" + x + " 快速甩动也不该贴边",
                    RearViewTouchModel.Dock.NONE, dockAt(x, 5000f));
        }
    }

    @Test
    public void pushingMostOfItOffScreenDocksWithoutAFling() {
        assertEquals(RearViewTouchModel.Dock.LEFT, dockAt(-WIDTH / 2, 0f));
        assertEquals(RearViewTouchModel.Dock.RIGHT, dockAt(SCREEN - WIDTH / 2, 0f));
    }

    @Test
    public void nudgingItSlightlyOffScreenIsNotEnough() {
        assertEquals(RearViewTouchModel.Dock.NONE, dockAt(-10, 0f));
        assertEquals(RearViewTouchModel.Dock.NONE, dockAt(SCREEN - WIDTH + 10, 0f));
    }

    @Test
    public void aFlingTowardsTheEdgeDocksOnceItHasStartedLeaving() {
        assertEquals(RearViewTouchModel.Dock.LEFT, dockAt(-10, -MIN_FLING));
        assertEquals(RearViewTouchModel.Dock.RIGHT, dockAt(SCREEN - WIDTH + 10, MIN_FLING));
    }

    @Test
    public void aFlingAwayFromTheEdgeDoesNotDock() {
        assertEquals(RearViewTouchModel.Dock.NONE, dockAt(-10, MIN_FLING * 4));
        assertEquals(RearViewTouchModel.Dock.NONE,
                dockAt(SCREEN - WIDTH + 10, -MIN_FLING * 4));
    }

    @Test
    public void aSlowDragBelowTheFlingThresholdDoesNotDock() {
        assertEquals(RearViewTouchModel.Dock.NONE, dockAt(-10, -MIN_FLING + 1));
        assertEquals(RearViewTouchModel.Dock.NONE,
                dockAt(SCREEN - WIDTH + 10, MIN_FLING - 1));
    }

    @Test
    public void theDockConditionIsActuallyReachableWhileDragging() {
        int peek = 72;
        int smallest = 240;

        for (int width : new int[]{smallest, 480, 720, 1600}) {
            int furthestLeft = RearViewTouchModel.clampX(
                    -100000, width, SCREEN, peek);
            int furthestRight = RearViewTouchModel.clampX(
                    100000, width, SCREEN, peek);

            assertEquals("宽 " + width + " 时应当能一路推到左边贴住",
                    RearViewTouchModel.Dock.LEFT,
                    RearViewTouchModel.deliberateDock(
                            furthestLeft, width, SCREEN, 0f, MIN_FLING));
            assertEquals("宽 " + width + " 时应当能一路推到右边贴住",
                    RearViewTouchModel.Dock.RIGHT,
                    RearViewTouchModel.deliberateDock(
                            furthestRight, width, SCREEN, 0f, MIN_FLING));
        }
    }

    @Test
    public void nonsenseGeometryIsSurvivable() {
        assertEquals(RearViewTouchModel.Dock.NONE,
                RearViewTouchModel.deliberateDock(0, 0, SCREEN, 0f, MIN_FLING));
        assertEquals(RearViewTouchModel.Dock.NONE,
                RearViewTouchModel.deliberateDock(0, WIDTH, 0, 0f, MIN_FLING));
    }

    @Test
    public void dockedWindowStillPeeksOutSoItCanBeRecovered() {
        int screen = 3200;
        int width = 480;
        int peek = 60;

        int left = RearViewTouchModel.dockedX(
                RearViewTouchModel.Dock.LEFT, 10, width, screen, peek);
        assertEquals(peek - width, left);
        assertEquals("左侧应当仍露出 peek 宽度", peek, left + width);

        int right = RearViewTouchModel.dockedX(
                RearViewTouchModel.Dock.RIGHT, 2000, width, screen, peek);
        assertEquals(screen - peek, right);
        assertTrue("右侧应当仍露出 peek 宽度", screen - right == peek);
    }

    @Test
    public void noDockLeavesThePositionAlone() {
        assertEquals(1234, RearViewTouchModel.dockedX(
                RearViewTouchModel.Dock.NONE, 1234, 480, 3200, 60));
    }

    @Test
    public void aWindowHangingOffAnEdgeCountsAsDocked() {
        assertEquals(RearViewTouchModel.Dock.RIGHT,
                RearViewTouchModel.dockedAt(SCREEN - 72, WIDTH, SCREEN));
        assertEquals(RearViewTouchModel.Dock.LEFT,
                RearViewTouchModel.dockedAt(72 - WIDTH, WIDTH, SCREEN));
    }

    @Test
    public void aFullyVisibleWindowIsNotDocked() {
        assertEquals(RearViewTouchModel.Dock.NONE,
                RearViewTouchModel.dockedAt(0, WIDTH, SCREEN));
        assertEquals(RearViewTouchModel.Dock.NONE,
                RearViewTouchModel.dockedAt(SCREEN - WIDTH, WIDTH, SCREEN));
        assertEquals(RearViewTouchModel.Dock.NONE,
                RearViewTouchModel.dockedAt(1000, WIDTH, SCREEN));
    }

    @Test
    public void restoringLandsFlushAgainstTheEdgeItHidBehind() {
        assertEquals(0, RearViewTouchModel.flushX(
                RearViewTouchModel.Dock.LEFT, WIDTH, SCREEN));
        assertEquals(SCREEN - WIDTH, RearViewTouchModel.flushX(
                RearViewTouchModel.Dock.RIGHT, WIDTH, SCREEN));

        for (RearViewTouchModel.Dock dock : new RearViewTouchModel.Dock[]{
                RearViewTouchModel.Dock.LEFT, RearViewTouchModel.Dock.RIGHT}) {
            int x = RearViewTouchModel.flushX(dock, WIDTH, SCREEN);
            assertEquals(RearViewTouchModel.Dock.NONE,
                    RearViewTouchModel.dockedAt(x, WIDTH, SCREEN));
        }
    }

    @Test
    public void pullingBackIsFarEasierThanPushingAway() {
        assertTrue("往回拉 60px 就该放回来",
                RearViewTouchModel.shouldUndock(
                        RearViewTouchModel.Dock.RIGHT, -60, 0f, 60, MIN_FLING));
        assertTrue(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.LEFT, 60, 0f, 60, MIN_FLING));

        assertEquals(RearViewTouchModel.Dock.NONE,
                RearViewTouchModel.deliberateDock(60, WIDTH, SCREEN, 0f, MIN_FLING));
    }

    @Test
    public void theUndockThresholdIsIndependentOfWindowSize() {
        for (int width : new int[]{240, 900, 2000, 3000}) {
            assertTrue("宽 " + width + " 时也该拉得回来",
                    RearViewTouchModel.shouldUndock(
                            RearViewTouchModel.Dock.RIGHT, -60, 0f, 60, MIN_FLING));
        }
    }

    @Test
    public void anInwardFlickAlsoRestoresIt() {
        assertTrue(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.RIGHT, -10, -MIN_FLING, 60, MIN_FLING));
        assertTrue(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.LEFT, 10, MIN_FLING, 60, MIN_FLING));
    }

    @Test
    public void pushingFurtherOutDoesNotRestoreIt() {
        assertFalse(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.RIGHT, 200, MIN_FLING * 3, 60, MIN_FLING));
        assertFalse(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.LEFT, -200, -MIN_FLING * 3, 60, MIN_FLING));
        assertFalse(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.RIGHT, -10, 0f, 60, MIN_FLING));
    }

    @Test
    public void anUndockedWindowHasNothingToRestore() {
        assertFalse(RearViewTouchModel.shouldUndock(
                RearViewTouchModel.Dock.NONE, -500, -MIN_FLING * 5, 60, MIN_FLING));
    }

    @Test
    public void aFasterFlickGlidesBackSooner() {
        long slow = RearViewTouchModel.glideDurationMs(800, 1000f, 120, 380);
        long fast = RearViewTouchModel.glideDurationMs(800, 6000f, 120, 380);
        assertTrue("甩得快应当更快到位，slow=" + slow + " fast=" + fast, fast < slow);
    }

    @Test
    public void glideDurationStaysWithinAUsableRange() {
        for (int distance : new int[]{0, 1, 60, 500, 3000}) {
            for (float velocity : new float[]{0f, 500f, 4000f, 40000f}) {
                long duration = RearViewTouchModel.glideDurationMs(distance, velocity, 120, 380);
                assertTrue("太短: " + duration, duration >= 120);
                assertTrue("太长: " + duration, duration <= 380);
            }
        }
    }

    @Test
    public void aTapRestoreStillGlidesAtASensibleSpeed() {
        long duration = RearViewTouchModel.glideDurationMs(600, 0f, 120, 380);
        assertTrue(duration >= 120 && duration <= 380);
    }

    @Test
    public void glideDurationIgnoresDirection() {
        assertEquals(RearViewTouchModel.glideDurationMs(700, 3000f, 120, 380),
                RearViewTouchModel.glideDurationMs(-700, -3000f, 120, 380));
    }

    private static final int SCREEN_W = 3200;
    private static final int SCREEN_H = 1800;
    private static final int MIN_SIZE = 120;

    private RearViewTouchModel.PinchResult pinch(int x, int y, int w, int h,
                                                 float rx, float ry,
                                                 float focusX, float focusY, float factor) {
        return RearViewTouchModel.pinch(x, y, w, h, rx, ry, focusX, focusY, factor,
                MIN_SIZE, SCREEN_W, SCREEN_H);
    }

    @Test
    public void theGrabbedPointStaysUnderTheFingers() {
        int x = 500, y = 300, w = 800, h = 400;
        float rx = 0.5f, ry = 0.5f;
        float focusX = x + rx * w, focusY = y + ry * h;

        for (float factor : new float[]{0.5f, 1f, 1.5f, 2f}) {
            RearViewTouchModel.PinchResult r = pinch(x, y, w, h, rx, ry, focusX, focusY, factor);
            assertEquals("锚点横向应当不动", focusX, r.x + rx * r.width, 1f);
            assertEquals("锚点纵向应当不动", focusY, r.y + ry * r.height, 1f);
        }
    }

    @Test
    public void anOffCentreGrabIsAlsoHonoured() {
        int x = 500, y = 300, w = 800, h = 400;
        float rx = 0.2f, ry = 0.8f;
        float focusX = x + rx * w, focusY = y + ry * h;

        RearViewTouchModel.PinchResult r = pinch(x, y, w, h, rx, ry, focusX, focusY, 1.75f);
        assertEquals(focusX, r.x + rx * r.width, 1f);
        assertEquals(focusY, r.y + ry * r.height, 1f);
    }

    @Test
    public void movingBothFingersWithoutSpreadingJustMovesTheWindow() {
        int x = 500, y = 300, w = 800, h = 400;
        float rx = 0.5f, ry = 0.5f;
        float startFocusX = x + rx * w, startFocusY = y + ry * h;

        RearViewTouchModel.PinchResult r = pinch(
                x, y, w, h, rx, ry, startFocusX + 120f, startFocusY - 60f, 1f);

        assertEquals("尺寸不该变", w, r.width);
        assertEquals(h, r.height);
        assertEquals("应当跟着中点平移", x + 120, r.x, 1);
        assertEquals(y - 60, r.y, 1);
    }

    @Test
    public void theAspectRatioSurvivesEveryLimit() {
        int w = 900, h = 300;
        float aspect = (float) w / h;
        for (float factor : new float[]{0.001f, 0.5f, 1f, 3f, 100f}) {
            RearViewTouchModel.PinchResult r = pinch(0, 0, w, h, 0.5f, 0.5f, 0f, 0f, factor);
            assertEquals("倍数 " + factor + " 时比例变了",
                    aspect, (float) r.width / r.height, 0.02f);
        }
    }

    @Test
    public void sizeStaysWithinTheAllowedRange() {
        for (float factor : new float[]{0.001f, 0.5f, 1f, 3f, 100f}) {
            RearViewTouchModel.PinchResult r =
                    pinch(0, 0, 900, 300, 0.5f, 0.5f, 0f, 0f, factor);
            assertTrue("宽太小: " + r.width, r.width >= MIN_SIZE);
            assertTrue("高太小: " + r.height, r.height >= MIN_SIZE);
            assertTrue("宽超屏: " + r.width, r.width <= SCREEN_W);
            assertTrue("高超屏: " + r.height, r.height <= SCREEN_H);
        }
    }

    @Test
    public void nonsenseStartSizesAreSurvivable() {
        RearViewTouchModel.PinchResult r = pinch(10, 20, 0, 0, 0.5f, 0.5f, 100f, 100f, 2f);
        assertEquals(10, r.x);
        assertEquals(20, r.y);
    }

    @Test
    public void clampAllowsPeekingOffTheEdgeButNoFurther() {
        int screen = 3200;
        int width = 480;
        int peek = 60;

        assertEquals(peek - width, RearViewTouchModel.clampX(-9999, width, screen, peek));
        assertEquals(screen - peek, RearViewTouchModel.clampX(9999, width, screen, peek));
        assertEquals(1000, RearViewTouchModel.clampX(1000, width, screen, peek));
    }

    @Test
    public void verticalClampKeepsItFullyOnScreen() {
        assertEquals(0, RearViewTouchModel.clampY(-100, 320, 2000));
        assertEquals(2000 - 320, RearViewTouchModel.clampY(9999, 320, 2000));
        assertEquals(500, RearViewTouchModel.clampY(500, 320, 2000));
    }

    @Test
    public void clampSurvivesAWindowBiggerThanTheScreen() {
        assertEquals(0, RearViewTouchModel.clampY(50, 3000, 2000));
        assertTrue(RearViewTouchModel.clampX(50, 4000, 3200, 60) <= 0);
    }
}
