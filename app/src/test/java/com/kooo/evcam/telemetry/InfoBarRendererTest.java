/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class InfoBarRendererTest {

    private static final int RED = 0xFFF0555A;
    private static final int YELLOW = 0xFFFFD54F;

    @Test
    public void doorWarningRedBeatsBlindSpotYellow() {
        assertEquals(0, InfoBarRenderer.lampBorder(null, null));
        assertEquals(0, InfoBarRenderer.lampBorder(false, false));
        assertEquals(YELLOW, InfoBarRenderer.lampBorder(true, null));
        assertEquals(YELLOW, InfoBarRenderer.lampBorder(true, false));
        assertEquals(RED, InfoBarRenderer.lampBorder(null, true));
        assertEquals("同一侧都亮：红", RED, InfoBarRenderer.lampBorder(true, true));
    }
}
