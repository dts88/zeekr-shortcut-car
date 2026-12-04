/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.recovery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CrashHoldTest {

    @Test
    public void twoCrashesInARowHold() {
        assertEquals(2, CrashHold.MAX);
        assertFalse(CrashHold.holds(0));
        assertFalse("偶尔崩一次：照样回来", CrashHold.holds(1));
        assertTrue(CrashHold.holds(2));
        assertTrue(CrashHold.holds(5));
    }

    @Test
    public void aRunThatDidNotCrashBreaksTheRow() {
        assertEquals(1, CrashHold.inARow(true, 1));
        assertEquals(2, CrashHold.inARow(true, 2));
        assertEquals("上一次运行没崩：从头数", 0, CrashHold.inARow(false, 1));
        assertEquals(0, CrashHold.inARow(false, 7));
        assertEquals(0, CrashHold.inARow(false, 0));
    }

    @Test
    public void walkThrough() {
        int stored = 0;
        stored = CrashHold.inARow(false, stored) + 1;
        assertFalse(CrashHold.holds(CrashHold.inARow(true, stored)));
        stored = CrashHold.inARow(true, stored) + 1;
        assertTrue("连着两次：这一次起来按住", CrashHold.holds(CrashHold.inARow(true, stored)));

        int other = CrashHold.inARow(false, 0) + 1;
        other = CrashHold.inARow(true, other);
        assertEquals(1, other);
        other = CrashHold.inARow(false, other) + 1;
        assertFalse("中间隔了一次没崩的：不算连着", CrashHold.holds(CrashHold.inARow(true, other)));
    }
}
