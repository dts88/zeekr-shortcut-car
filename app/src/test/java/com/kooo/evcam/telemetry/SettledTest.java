/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** 稳住了才算：变了要持续那么久，中途跳回来的不算；第一个读数和读不到马上算。 */
public class SettledTest {

    @Test
    public void theFirstReadingCountsAtOnce() {
        Settled s = new Settled(1000);
        assertNull(s.update(0, null));
        assertEquals(Boolean.TRUE, s.update(10, true));
    }

    @Test
    public void aChangeCountsOnceItHolds() {
        Settled s = new Settled(1000);
        s.update(0, false);
        assertEquals(Boolean.FALSE, s.update(100, true));
        assertEquals(Boolean.FALSE, s.update(1099, true));
        assertEquals(Boolean.TRUE, s.update(1100, true));
    }

    @Test
    public void aBlipDoesNotCount() {
        Settled s = new Settled(1000);
        s.update(0, false);
        s.update(100, true);
        assertEquals(Boolean.FALSE, s.update(200, false));
        // 跳回来之后重新计时
        assertEquals(Boolean.FALSE, s.update(300, true));
        assertEquals(Boolean.FALSE, s.update(1299, true));
        assertEquals(Boolean.TRUE, s.update(1300, true));
    }

    @Test
    public void unreadableCountsAtOnce() {
        Settled s = new Settled(1000);
        s.update(0, true);
        assertNull(s.update(10, null));
        assertEquals(Boolean.FALSE, s.update(20, false));
    }
}
