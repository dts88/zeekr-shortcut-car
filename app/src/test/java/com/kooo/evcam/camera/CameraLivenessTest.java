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

public class CameraLivenessTest {

    private final CameraLiveness.State state = new CameraLiveness.State();

    @Test
    public void quietWhileFramesKeepComing() {
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, 0, 1000));
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS - 1, 2000));
        assertEquals(0, state.attempts());
    }

    @Test
    public void quietWhenNobodyWantsFrames() {
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, false, 10 * CameraLiveness.STUCK_MS, 1000));
        assertEquals(0, state.attempts());
    }

    @Test
    public void resetsOnceTheFramesHaveBeenGoneLongEnough() {
        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, 10_000));
        assertEquals(1, state.attempts());
    }

    @Test
    public void waitsBetweenAttempts() {
        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, 10_000);
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, 11_000));
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true,
                        CameraLiveness.STUCK_MS, 10_000 + CameraLiveness.RETRY_GAP_MS - 1));
        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true,
                        CameraLiveness.STUCK_MS, 10_000 + CameraLiveness.RETRY_GAP_MS));
        assertEquals(2, state.attempts());
    }

    @Test
    public void givesUpAfterThreeTriesThenTriesAgainLater() {
        long now = 10_000;
        for (int i = 1; i <= CameraLiveness.MAX_ATTEMPTS; i++) {
            assertEquals("第 " + i + " 次该重开", CameraLiveness.Action.RESET,
                    CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, now));
            now += CameraLiveness.RETRY_GAP_MS;
        }
        assertEquals(CameraLiveness.Action.GIVE_UP,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, now));
        assertTrue(state.gaveUp());

        long gaveUpAt = now;
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, gaveUpAt + 1000));
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS,
                        gaveUpAt + CameraLiveness.COOL_OFF_MS - 1));

        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS,
                        gaveUpAt + CameraLiveness.COOL_OFF_MS));
        assertFalse(state.gaveUp());
        assertEquals(1, state.attempts());
    }

    @Test
    public void forgetsEverythingOnceFramesComeBack() {
        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, 10_000);
        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS,
                10_000 + CameraLiveness.RETRY_GAP_MS);
        assertEquals(2, state.attempts());

        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, 0, 40_000));
        assertEquals(0, state.attempts());

        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, 50_000));
        assertEquals(1, state.attempts());
    }

    @Test
    public void stopsForGoodAfterAFewRounds() {
        long now = 10_000;
        for (int cycle = 1; cycle <= CameraLiveness.MAX_CYCLES; cycle++) {
            for (int i = 0; i < CameraLiveness.MAX_ATTEMPTS; i++) {
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, now);
                now += CameraLiveness.RETRY_GAP_MS;
            }
            CameraLiveness.Action action =
                    CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, now);
            if (cycle < CameraLiveness.MAX_CYCLES) {
                assertEquals("第 " + cycle + " 轮该只是歇一会儿",
                        CameraLiveness.Action.GIVE_UP, action);
                now += CameraLiveness.COOL_OFF_MS;
            } else {
                assertEquals("最后一轮该彻底停手", CameraLiveness.Action.STOP, action);
            }
        }
        assertTrue(state.stopped());

        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS,
                        now + 10 * CameraLiveness.COOL_OFF_MS));

        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, 0, now + 11 * CameraLiveness.COOL_OFF_MS));
        assertFalse(state.stopped());
        assertEquals(0, state.cycles());
        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS,
                        now + 12 * CameraLiveness.COOL_OFF_MS));
    }

    @Test
    public void thresholdLeavesRoomForASessionRebuild() {
        assertTrue("兜底门槛要留出会话重建的时间", CameraLiveness.STUCK_MS >= 6000L);
        assertTrue("两次重开之间要比门槛还长", CameraLiveness.RETRY_GAP_MS > CameraLiveness.STUCK_MS);
    }

    @Test
    public void aLostDeviceIsResetAtTheNextCheck() {
        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, Long.MAX_VALUE, 1000));
        assertEquals(1, state.attempts());
    }

    @Test
    public void aReleasedCameraStartsAFreshRound() {
        long now = driveToStop(state, 10_000);
        assertTrue("先按普通失败试到彻底停手", state.stopped());
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, Long.MAX_VALUE, now));

        state.released();
        assertFalse(state.stopped());
        assertEquals(0, state.cycles());
        assertEquals("放开了当场就重开，不等间隔", CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, Long.MAX_VALUE, now + 1000));
        assertEquals(1, state.attempts());
    }

    @Test
    public void theLadderNumbersAreUnchanged() {
        assertEquals(8_000L, CameraLiveness.STUCK_MS);
        assertEquals(12_000L, CameraLiveness.RETRY_GAP_MS);
        assertEquals(3, CameraLiveness.MAX_ATTEMPTS);
        assertEquals(60_000L, CameraLiveness.COOL_OFF_MS);
        assertEquals(3, CameraLiveness.MAX_CYCLES);

        assertEquals("8 秒之内不算卡住", CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS - 1, 10_000));
        long t = 10_000;
        for (int cycle = 1; cycle <= CameraLiveness.MAX_CYCLES; cycle++) {
            for (int i = 1; i <= CameraLiveness.MAX_ATTEMPTS; i++) {
                assertEquals("第 " + cycle + " 轮第 " + i + " 次", CameraLiveness.Action.RESET,
                        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, t));
                assertEquals("12 秒之内不再救", CameraLiveness.Action.NONE,
                        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, t + CameraLiveness.RETRY_GAP_MS - 1));
                t += CameraLiveness.RETRY_GAP_MS;
            }
            if (cycle < CameraLiveness.MAX_CYCLES) {
                assertEquals(CameraLiveness.Action.GIVE_UP,
                        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, t));
                assertEquals("歇满 60 秒", CameraLiveness.Action.NONE,
                        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, t + CameraLiveness.COOL_OFF_MS - 1));
                t += CameraLiveness.COOL_OFF_MS;
            } else {
                assertEquals(CameraLiveness.Action.STOP,
                        CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, t));
            }
        }
        assertTrue(state.stopped());
        assertEquals("停手之后等多久都不再试", CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, CameraLiveness.STUCK_MS, t + 100 * CameraLiveness.COOL_OFF_MS));
    }

    @Test
    public void registerChangeLiftsStop() {
        long now = driveToStop(state, 10_000);
        assertTrue(state.stopped());
        assertEquals("停手之后就是安静", CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, Long.MAX_VALUE, now + 10 * CameraLiveness.COOL_OFF_MS));

        assertTrue("原来停着手，这一下解除了", state.registerChanged());
        assertFalse(state.stopped());
        assertFalse(state.gaveUp());
        assertEquals(0, state.cycles());
        assertEquals(0, state.attempts());
        long at = now + 10 * CameraLiveness.COOL_OFF_MS + 1;
        assertEquals("当场就救，不等间隔", CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, Long.MAX_VALUE, at));
        assertEquals(1, state.attempts());
        long end = driveToStop(state, at + CameraLiveness.RETRY_GAP_MS);
        assertTrue(state.stopped());
        assertEquals(CameraLiveness.MAX_CYCLES, state.cycles());
        assertEquals(CameraLiveness.Action.NONE, CameraLiveness.step(state, true, Long.MAX_VALUE, end));
    }

    @Test
    public void aFreeWordOrScreenOnLiftsStopToo() {
        long now = driveToStop(state, 10_000);
        assertTrue(state.liftStop());
        assertFalse(state.stopped());
        assertEquals(CameraLiveness.Action.RESET, CameraLiveness.step(state, true, Long.MAX_VALUE, now));
        assertEquals(1, state.attempts());
    }

    @Test
    public void liftingTheStopLeavesTheLadderAlone() {
        assertEquals(CameraLiveness.Action.RESET,
                CameraLiveness.step(state, true, Long.MAX_VALUE, 10_000));
        assertFalse("没停手：什么都不动", state.registerChanged());
        assertFalse(state.liftStop());
        assertEquals("12 秒的间隔照旧", CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, Long.MAX_VALUE, 11_000));
        assertEquals(1, state.attempts());

        long now = 10_000 + CameraLiveness.RETRY_GAP_MS;
        for (int i = 1; i < CameraLiveness.MAX_ATTEMPTS; i++) {
            assertEquals(CameraLiveness.Action.RESET, CameraLiveness.step(state, true, Long.MAX_VALUE, now));
            now += CameraLiveness.RETRY_GAP_MS;
        }
        assertEquals(CameraLiveness.Action.GIVE_UP, CameraLiveness.step(state, true, Long.MAX_VALUE, now));
        assertFalse("歇着不是停手", state.liftStop());
        assertTrue(state.gaveUp());
        assertEquals("那一分钟照歇", CameraLiveness.Action.NONE,
                CameraLiveness.step(state, true, Long.MAX_VALUE, now + 1000));
    }

    @Test
    public void aLaneOnlyKeptWarmIsNotRescued() {
        CameraLiveness.step(state, true, Long.MAX_VALUE, 10_000);
        assertEquals(1, state.attempts());
        assertEquals(CameraLiveness.Action.NONE,
                CameraLiveness.step(state, false, Long.MAX_VALUE, 10_000 + CameraLiveness.RETRY_GAP_MS));
        assertEquals(0, state.attempts());
    }

    private static long driveToStop(CameraLiveness.State state, long now) {
        for (int cycle = 1; cycle <= CameraLiveness.MAX_CYCLES; cycle++) {
            for (int i = 0; i <= CameraLiveness.MAX_ATTEMPTS; i++) {
                CameraLiveness.step(state, true, Long.MAX_VALUE, now);
                now += CameraLiveness.RETRY_GAP_MS;
            }
            now += CameraLiveness.COOL_OFF_MS;
        }
        return now;
    }
}
