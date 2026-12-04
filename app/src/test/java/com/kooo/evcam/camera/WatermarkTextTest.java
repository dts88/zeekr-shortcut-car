/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WatermarkTextTest {

    @Test
    public void withoutAPlateItIsJustNameAndVersion() {
        assertEquals("极氪即刻 v0.36.2", WatermarkText.brandLine("极氪即刻", "0.36.2", ""));
        assertEquals("极氪即刻 v0.36.2", WatermarkText.brandLine("极氪即刻", "0.36.2", null));
    }

    @Test
    public void aPlateIsAppended() {
        String line = WatermarkText.brandLine("极氪即刻", "0.36.2", "A12345");
        assertTrue("车牌号应当出现在这一行里：" + line, line.contains("A12345"));
        assertTrue("应用名不能被挤掉：" + line, line.startsWith("极氪即刻"));
    }

    @Test
    public void anUnknownVersionLeavesNoStrayV() {
        assertEquals("极氪即刻", WatermarkText.brandLine("极氪即刻", "", ""));
        assertEquals("极氪即刻", WatermarkText.brandLine("极氪即刻", null, ""));
    }

    @Test
    public void photoSpecIsSizeOnly() {
        assertEquals("2560x2560", WatermarkText.photoSpecLine(2560, 2560));
        assertEquals("", WatermarkText.photoSpecLine(0, 1080));
        assertEquals("", WatermarkText.photoSpecLine(-1, -1));
    }

    @Test
    public void withTheTimestampOffOnlyTheBrandLineRemains() {
        assertEquals(Collections.singletonList("极氪即刻 v2.1.1"),
                WatermarkText.photoLines("极氪即刻 v2.1.1", "2026-10-04 12:00:00",
                        2560, 2560, false));
    }

    @Test
    public void withTheTimestampOnItIsBrandTimeThenSize() {
        assertEquals(Arrays.asList("极氪即刻 v2.1.1", "2026-10-04 12:00:00", "2560x2560"),
                WatermarkText.photoLines("极氪即刻 v2.1.1", "2026-10-04 12:00:00",
                        2560, 2560, true));
    }

    @Test
    public void thePlateSurvivesWithTheTimestampOff() {
        List<String> lines = WatermarkText.photoLines(
                WatermarkText.brandLine("极氪即刻", "0.36.2", "A12345"),
                "2026-10-04 12:00:00", 2560, 2560, false);
        assertEquals(1, lines.size());
        assertTrue("车牌号应当还在：" + lines, lines.get(0).contains("A12345"));
    }

    @Test
    public void emptyPartsAreSkipped() {
        assertEquals(Arrays.asList("极氪即刻 v2.1.1", "2026-10-04 12:00:00"),
                WatermarkText.photoLines("极氪即刻 v2.1.1", "2026-10-04 12:00:00",
                        0, 1080, true));
        assertEquals(Arrays.asList("2026-10-04 12:00:00", "2560x2560"),
                WatermarkText.photoLines("", "2026-10-04 12:00:00", 2560, 2560, true));
        assertTrue(WatermarkText.photoLines(null, "2026-10-04 12:00:00",
                2560, 2560, false).isEmpty());
    }
}
