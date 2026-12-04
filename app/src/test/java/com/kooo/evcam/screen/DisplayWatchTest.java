/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DisplayWatchTest {

    @Test
    public void stateNames() {
        assertEquals("UNKNOWN", DisplayWatch.stateName(0));
        assertEquals("OFF", DisplayWatch.stateName(1));
        assertEquals("ON", DisplayWatch.stateName(2));
        assertEquals("DOZE", DisplayWatch.stateName(3));
        assertEquals("DOZE_SUSPEND", DisplayWatch.stateName(4));
        assertEquals("VR", DisplayWatch.stateName(5));
        assertEquals("ON_SUSPEND", DisplayWatch.stateName(6));
        assertEquals("没见过的照写数字", "STATE_42", DisplayWatch.stateName(42));
    }
}
