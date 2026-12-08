/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.camera.ChannelRules;

import org.junit.Test;

public class ParkedTest {

    private static final long AT = ChannelRules.HOLD_MS + Parked.AFTER_CAMERAS_MS;

    @Test
    public void screensAreReleasedFirstAndTheForegroundServiceLast() {
        assertArrayEquals(new Parked.Release[] {Parked.Release.SCREENS, Parked.Release.OVERLAYS,
                Parked.Release.BLUETOOTH, Parked.Release.TELEMETRY, Parked.Release.FOREGROUND_SERVICE},
                Parked.Release.values());
    }

    @Test
    public void screensAreClosedAgainOnlyWhileParked() {
        assertTrue(Parked.closesScreensWhenHeadUnitSleeps(true, ScreenTransitions.Edge.HEAD_UNIT_SLEEPS));
        assertFalse("没停车（在开车）", Parked.closesScreensWhenHeadUnitSleeps(false, ScreenTransitions.Edge.HEAD_UNIT_SLEEPS));
        assertFalse("车机自己醒来", Parked.closesScreensWhenHeadUnitSleeps(true, ScreenTransitions.Edge.WOKE_WHILE_DARK));
        assertFalse(Parked.closesScreensWhenHeadUnitSleeps(true, ScreenTransitions.Edge.DARK));
        assertFalse(Parked.closesScreensWhenHeadUnitSleeps(true, ScreenTransitions.Edge.LIT));
        assertFalse("没跨边", Parked.closesScreensWhenHeadUnitSleeps(true, null));
        assertTrue(Parked.closesHiddenScreensWhenMemoryIsTight(true));
        assertFalse("人在车上时系统催内存：不动", Parked.closesHiddenScreensWhenMemoryIsTight(false));
    }

    @Test
    public void notWhileSomeoneIsInTheCar() {
        assertFalse(Parked.due(false, -1, false, false));
        assertFalse(Parked.due(false, 10 * 60_000L, false, false));
        assertEquals(-1, Parked.untilDue(false, -1, false, false));
    }

    @Test
    public void afterTheCamerasHaveHadTheirTurn() {
        assertTrue("相机以外的排在相机后面", AT > ChannelRules.HOLD_MS);
        assertFalse(Parked.due(true, 0, false, false));
        assertFalse("相机刚开始放", Parked.due(true, ChannelRules.HOLD_MS, false, false));
        assertFalse(Parked.due(true, AT - 1, false, false));
        assertTrue(Parked.due(true, AT, false, false));
        assertTrue(Parked.due(true, 8 * 3_600_000L, false, false));
        assertEquals(AT, Parked.untilDue(true, 0, false, false));
        assertEquals(1, Parked.untilDue(true, AT - 1, false, false));
        assertEquals(0, Parked.untilDue(true, AT, false, false));
    }

    @Test
    public void atOnceWhenTheHeadUnitGoesToSleep() {
        assertTrue(Parked.due(true, 0, true, false));
        assertTrue(Parked.due(true, 5_000, true, false));
        assertEquals(0, Parked.untilDue(true, 5_000, true, false));
    }

    @Test
    public void atOnceWhenTheStartOfTheDarkIsUnknown() {
        assertTrue(Parked.due(true, -1, false, false));
        assertEquals(0, Parked.untilDue(true, -1, false, false));
    }

    @Test
    public void notWhileDriving() {
        assertFalse(Parked.due(true, AT, false, true));
        assertFalse("行驶中安卓熄屏也不停车", Parked.due(true, 5_000, true, true));
        assertFalse(Parked.due(true, -1, false, true));
        assertEquals("不用等：不开了那一下再看", -1, Parked.untilDue(true, 0, false, true));
        assertEquals(-1, Parked.untilDue(true, AT, true, true));
        assertTrue("挂回 P 还黑着", Parked.due(true, AT, false, false));
        assertEquals(10_000, Parked.untilDue(true, AT - 10_000, false, false));
    }
}
