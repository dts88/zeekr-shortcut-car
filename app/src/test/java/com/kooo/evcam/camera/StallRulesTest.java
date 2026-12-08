/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StallRulesTest {

    private static final long T = StallRules.MIRROR_STALL_MS;

    @Test
    public void notStalledWhileFramesKeepComing() {
        StallRules.State state = new StallRules.State();
        assertEquals(StallRules.Transition.NONE, StallRules.step(state, true, 40L, T, 10_000L));
        assertEquals(StallRules.Transition.NONE, StallRules.step(state, true, T, T, 10_500L));
        assertFalse(state.isStalled());
    }

    @Test
    public void restsOnlyWhenDarkLongEnoughAndIdle() {
        long full = StallRules.REST_AFTER_DARK_MS;
        assertEquals(30_000L, full);
        assertFalse(StallRules.rests(false, -1L, false));
        assertFalse(StallRules.rests(true, full - 1, false));
        assertTrue(StallRules.rests(true, full, false));
        assertTrue(StallRules.rests(true, -1L, false));
        assertFalse(StallRules.rests(true, full * 10, true));
    }

    @Test
    public void reportsOnceThenRecoversOnce() {
        StallRules.State state = new StallRules.State();
        assertEquals(StallRules.Transition.STALLED, StallRules.step(state, true, T + 20, T, 20_000L));
        assertEquals(20_000L - T - 20, state.stalledSinceMs());
        assertEquals(StallRules.Transition.NONE, StallRules.step(state, true, T + 520, T, 20_500L));
        assertEquals(StallRules.Transition.RECOVERED, StallRules.step(state, true, 30L, T, 21_000L));
        assertFalse(state.isStalled());
    }

    @Test
    public void unwatchedNeverStalls() {
        StallRules.State state = new StallRules.State();
        assertEquals(StallRules.Transition.NONE, StallRules.step(state, false, 60_000L, T, 70_000L));
        assertFalse(state.isStalled());
    }

    @Test
    public void stoppingToWatchEndsAStall() {
        StallRules.State state = new StallRules.State();
        StallRules.step(state, true, T + 1, T, 5_000L);
        assertEquals(StallRules.Transition.RECOVERED, StallRules.step(state, false, T + 900, T, 5_900L));
        assertFalse(state.isStalled());
    }

    @Test
    public void graceDelaysTheFirstStall() {
        Heartbeat beat = new Heartbeat();
        beat.arm(1_000L, StallRules.ARM_GRACE_MS);
        StallRules.State state = new StallRules.State();
        long lastOk = 1_000L + StallRules.ARM_GRACE_MS + T;
        assertEquals(StallRules.Transition.NONE,
                StallRules.step(state, true, beat.ageMs(lastOk), T, lastOk));
        assertEquals(StallRules.Transition.STALLED,
                StallRules.step(state, true, beat.ageMs(lastOk + 1), T, lastOk + 1));
    }

    @Test
    public void budgetAllowsSixReportsAnHour() {
        StallRules.Budget budget = new StallRules.Budget();
        for (int i = 0; i < StallRules.MAX_REPORTS_PER_HOUR; i++) {
            assertTrue(budget.tryTake(1_000L + i * 60_000L));
        }
        assertFalse(budget.tryTake(1_000L + 10 * 60_000L));
        assertTrue(budget.tryTake(1_000L + StallRules.HOUR_MS));
        assertFalse(budget.tryTake(1_000L + StallRules.HOUR_MS + 1));
    }
}
