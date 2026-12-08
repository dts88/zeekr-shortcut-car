/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class HudScreenTest {

    private static HudScreen.Candidate on(int id, int w, int h) {
        return new HudScreen.Candidate(id, w, h, true);
    }

    @Test
    public void theSevenXFindsTheHudBySize() {
        assertEquals(3, HudScreen.find(Arrays.asList(on(0, 3200, 2000), on(2, 2560, 536), on(3, 1440, 480))));
        assertEquals(3, HudScreen.findBySize(Arrays.asList(on(0, 3200, 2000), on(2, 2560, 536), on(3, 1440, 480))));
    }

    @Test
    public void theDefaultDisplayIsNeverTheHud() {
        assertEquals(HudScreen.NONE, HudScreen.find(Collections.singletonList(on(0, 1440, 480))));
    }

    @Test
    public void fallsBackToIdThreeButNeverToTheCluster() {
        assertEquals(3, HudScreen.find(Arrays.asList(on(0, 3200, 2000), on(3, 1920, 720))));
        assertEquals(HudScreen.NONE, HudScreen.findBySize(Arrays.asList(on(0, 3200, 2000), on(3, 1920, 720))));
        assertEquals(HudScreen.NONE, HudScreen.find(Arrays.asList(on(0, 3200, 2000), on(3, 2560, 536))));
        assertEquals(HudScreen.NONE, HudScreen.find(Arrays.asList(on(0, 3200, 2000), on(2, 1920, 720))));
    }

    @Test
    public void aDisplayThatIsOffIsNotTheHud() {
        HudScreen.Candidate off = new HudScreen.Candidate(3, 1440, 480, false);
        assertEquals(HudScreen.NONE, HudScreen.find(Arrays.asList(on(0, 3200, 2000), off)));
    }
}
