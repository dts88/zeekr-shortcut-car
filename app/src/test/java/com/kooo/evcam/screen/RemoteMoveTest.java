/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RemoteMoveTest {

    private static final Boolean LOW = Boolean.TRUE;
    private static final Boolean POWERED = Boolean.FALSE;

    @Test
    public void aRemoteMoveIsCountedAndEndsOnceItHasStoodStill() {
        RemoteMove m = new RemoteMove();
        assertEquals(RemoteMove.Change.NONE, m.readings(true, false, "P", false, POWERED, 0, 0));
        assertEquals(RemoteMove.Change.STARTED, m.readings(true, false, "D", false, POWERED, 0, 16_000));
        assertTrue(m.active());
        assertEquals("D", m.gear());
        m.readings(true, false, "P", false, POWERED, 0, 24_000);
        m.readings(true, false, "P", false, LOW, 0, 33_000);
        m.readings(true, false, "P", false, POWERED, 0, 36_000);
        m.readings(true, false, "D", false, POWERED, 0, 50_000);
        m.readings(true, false, "R", false, POWERED, 0, 60_000);
        m.readings(true, false, "P", false, POWERED, 0, 70_000);
        assertEquals("停在 P、点火还通着：没停稳", RemoteMove.Change.NONE,
                m.readings(true, false, "P", false, LOW, 0, 80_000));
        assertEquals(RemoteMove.Change.NONE, m.readings(true, false, "P", false, LOW, 0, 80_000 + RemoteMove.QUIET_MS - 1));
        assertEquals(RemoteMove.Change.ENDED, m.readings(true, false, "P", false, LOW, 0, 80_000 + RemoteMove.QUIET_MS));
        assertFalse(m.active());
        assertEquals(RemoteMove.End.QUIET, m.end());
        assertEquals("算到停稳的那一刻", 80_000 - 16_000, m.durationMs(200_000));
        assertEquals(2, m.drive());
        assertEquals(1, m.reverse());
        assertEquals(0, m.neutral());
        assertEquals(2, m.powerOff());
        assertEquals(1, m.powerOn());
    }

    @Test
    public void itOnlyStartsWhenDarkInGearWithTheDriverSeatEmpty() {
        RemoteMove m = new RemoteMove();
        assertEquals(RemoteMove.Change.NONE, m.readings(true, false, "D", true, POWERED, 0, 0));
        assertEquals(RemoteMove.Change.NONE, m.readings(true, false, "D", null, POWERED, 0, 0));
        assertEquals(RemoteMove.Change.NONE, m.readings(false, false, "D", false, POWERED, 0, 0));
        assertEquals(RemoteMove.Change.NONE, m.readings(true, true, "D", false, POWERED, 0, 0));
        assertEquals(RemoteMove.Change.NONE, m.readings(true, false, null, false, POWERED, 0, 0));
        assertFalse(m.active());
    }

    @Test
    public void aPersonOrTheHeadUnitSleepingEndsIt() {
        RemoteMove m = new RemoteMove();
        m.readings(true, false, "D", false, POWERED, 2, 0);
        m.readings(true, false, "P", false, POWERED, 0, 20_000);
        assertEquals(RemoteMove.Change.ENDED, m.readings(false, false, "P", true, POWERED, 0, 30_000));
        assertEquals(RemoteMove.End.PERSON, m.end());
        assertEquals(30_000, m.durationMs(99_000));
        assertEquals("armed", m.sentryAtStart());
        assertEquals("off", m.sentryNow());

        m.readings(true, false, "R", false, POWERED, null, 100_000);
        assertEquals(RemoteMove.Change.ENDED, m.headUnitSleeps(110_000));
        assertEquals(RemoteMove.End.SLEEP, m.end());
        assertEquals(RemoteMove.Change.NONE, m.headUnitSleeps(120_000));
        assertEquals("?", m.sentryAtStart());
    }

    @Test
    public void aLateCallStillEndsItWhereItStoodStill() {
        RemoteMove m = new RemoteMove();
        m.readings(true, false, "D", false, POWERED, 0, 0);
        m.readings(true, false, "P", false, LOW, 0, 10_000);
        assertEquals(RemoteMove.Change.ENDED, m.readings(false, false, "P", true, POWERED, 0, 500_000));
        assertEquals(RemoteMove.End.QUIET, m.end());
        assertEquals(10_000, m.durationMs(500_000));
        assertEquals(490_000, m.quietLagMs(500_000));
    }
}
