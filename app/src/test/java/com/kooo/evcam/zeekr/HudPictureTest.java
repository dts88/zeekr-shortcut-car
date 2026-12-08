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

import com.kooo.evcam.AppConfig;

import org.junit.Test;

public class HudPictureTest {

    @Test
    public void theDefaultsOnTheSevenXHud() {
        HudPicture.Rect left = HudPicture.place(1440, 480, AppConfig.HUD_DEFAULT_HEIGHT, AppConfig.HUD_DEFAULT_SHAPE,
                AppConfig.HUD_DEFAULT_EDGE, AppConfig.HUD_DEFAULT_VERTICAL, false);
        assertEquals(235, left.height);
        assertEquals(456, left.width);
        assertEquals(108, left.left);
        assertEquals(51, left.top);
        HudPicture.Rect right = HudPicture.place(1440, 480, AppConfig.HUD_DEFAULT_HEIGHT, AppConfig.HUD_DEFAULT_SHAPE,
                AppConfig.HUD_DEFAULT_EDGE, AppConfig.HUD_DEFAULT_VERTICAL, true);
        assertEquals("右灯从右边量", 1440 - 456 - 108, right.left);
        assertEquals(left.top, right.top);
    }

    @Test
    public void edgeAndVerticalAreSharesOfTheRemainingSpace() {
        assertEquals(0, HudPicture.place(1440, 480, 50, 200, 0, 0, false).left);
        assertEquals((1440 - 480) / 2, HudPicture.place(1440, 480, 50, 200, 50, 0, false).left);
        assertEquals(1440 - 480, HudPicture.place(1440, 480, 50, 200, 100, 0, false).left);
        assertEquals(0, HudPicture.place(1440, 480, 50, 200, 100, 0, true).left);
        assertEquals(0, HudPicture.place(1440, 480, 50, 200, 0, 0, false).top);
        assertEquals(240, HudPicture.place(1440, 480, 50, 200, 0, 100, false).top);
    }

    @Test
    public void theSizeStaysOnTheHud() {
        HudPicture.Rect wide = HudPicture.place(1440, 480, 100, 300, 50, 50, false);
        assertEquals(480, wide.height);
        assertEquals(1440, wide.width);
        assertEquals(0, wide.left);
        HudPicture.Rect tiny = HudPicture.place(1440, 480, 1, 100, 0, 0, false);
        assertEquals(HudPicture.MIN_SIZE_PX, tiny.height);
        assertEquals(HudPicture.MIN_SIZE_PX, tiny.width);
    }

    @Test
    public void contrastPushesTheGreysDownAroundThePivot() {
        assertTrue(HudPicture.toneIsIdentity(100));
        assertFalse(HudPicture.toneIsIdentity(AppConfig.HUD_DEFAULT_CONTRAST));
        assertEquals(102f, HudPicture.tone(100, 102f), 0.01f);
        assertEquals(HudPicture.TONE_PIVOT, HudPicture.tone(220, HudPicture.TONE_PIVOT), 0.01f);
        assertEquals(40.8f, HudPicture.tone(220, 102f), 0.01f);
        assertEquals(255f, HudPicture.tone(220, 255f), 0.01f);
        assertEquals(0f, HudPicture.tone(220, 0f), 0.01f);
        float[] m = HudPicture.toneMatrix(220);
        assertEquals(2.2f, m[0], 1e-6f);
        assertEquals(-1.2f * HudPicture.TONE_PIVOT, m[4], 1e-3f);
        assertEquals("透明度不动", 1f, m[18], 0f);
        assertEquals(0f, m[19], 0f);
    }

    @Test
    public void nightDimsOnlyAtNight() {
        assertEquals(0.8f, HudPicture.opacity(80, 50, false), 1e-6f);
        assertEquals(0.4f, HudPicture.opacity(80, 50, true), 1e-6f);
        assertEquals(1f, HudPicture.opacity(100, 100, true), 1e-6f);
    }

    @Test
    public void theFadeFollowsTheShorterSide() {
        assertEquals(0f, HudPicture.fadePx(0, 456, 235), 0f);
        assertEquals(235 * 0.06f, HudPicture.fadePx(AppConfig.HUD_DEFAULT_FADE, 456, 235), 1e-3f);
        assertEquals(117.5f, HudPicture.fadePx(80, 456, 235), 1e-3f);
        assertEquals(0f, HudPicture.fadePx(10, 0, 235), 0f);
    }
}
