/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ScreenTransitionsTest {

    private static final Integer ACC = Signal.IGNITION_ACC;
    private static final Integer ON = Signal.IGNITION_ON;
    private static final Integer AFTER_ACC = 0x00200102;
    private static final String DARK = "DARK";
    private static final String SLEEPS = "HEAD_UNIT_SLEEPS";
    private static final String WOKE = "WOKE_WHILE_DARK";
    private static final String LIT = "LIT";
    private static final Telemetry.CarLink CONNECTED = Telemetry.CarLink.CONNECTED;
    private static final long FRESH = ScreenTransitions.EVIDENCE_FRESH_MS;
    private static final long LOST = ScreenTransitions.LOST_MAX_MS;

    private static final class Run {
        ScreenTransitions.State s;
        final List<String> edges = new ArrayList<>();
        final PersonEvidence evidence = new PersonEvidence();
        boolean doorOpen;
        boolean seat;

        Run(boolean androidOff) {
            s = ScreenTransitions.initial(androidOff);
        }

        static Run lit() {
            Run r = new Run(false).door(false, ON, 1);
            r.edges.clear();
            return r;
        }

        Run car(Boolean event, Integer ignition, long now) {
            return doors(false, now).judge(CONNECTED, event, ignition, now);
        }

        Run door(Boolean event, Integer ignition, long now) {
            return doors(true, now).judge(CONNECTED, event, ignition, now);
        }

        Run touch(Telemetry.CarLink link, Boolean event, Integer ignition, long now) {
            evidence.touched(now);
            return judge(link, event, ignition, now);
        }

        Run unreadable(long now) {
            return doors(false, now).judge(CONNECTED, null, null, now);
        }

        Run seated(boolean taken) {
            seat = taken;
            return this;
        }

        Run doors(boolean open, long now) {
            doorOpen = open;
            evidence.doors(open ? "door_driver" : null, now);
            return this;
        }

        Run linkDown(long now) {
            return judge(Telemetry.CarLink.FAILED, null, null, now);
        }

        Run noInterface(long now) {
            return judge(Telemetry.CarLink.UNAVAILABLE, null, null, now);
        }

        Run androidOff() {
            return to(ScreenTransitions.androidOff(s));
        }

        Run androidOn(Boolean event, Integer ignition, long now) {
            return to(ScreenTransitions.verdict(ScreenTransitions.androidOn(s), CONNECTED, event, ignition,
                    evidence.door(now), evidence.touch(now), seat, evidence.touchAtMs(), now));
        }

        Run androidOnNoInterface(long now) {
            return to(ScreenTransitions.verdict(ScreenTransitions.androidOn(s), Telemetry.CarLink.UNAVAILABLE, null, null,
                    false, false, false, 0, now));
        }

        private Run judge(Telemetry.CarLink link, Boolean event, Integer ignition, long now) {
            if (link != CONNECTED) {
                doorOpen = false;
            }
            return to(ScreenTransitions.verdict(s, link, event, ignition, evidence.door(now), evidence.touch(now),
                    seat, evidence.touchAtMs(), now));
        }

        private Run to(ScreenTransitions.State next) {
            ScreenTransitions.Edge edge = ScreenTransitions.edge(s, next);
            if (edge != null) {
                edges.add(edge.name());
            }
            if (edge == ScreenTransitions.Edge.DARK) {
                evidence.wentDark(doorOpen);
            }
            s = next;
            return this;
        }
    }

    @Test
    public void sentryOffLeaveAndMorningReturn() {
        Run r = new Run(false)
                .door(false, ON, 1_000)
                .car(true, ACC, 10_998)
                .door(true, ON, 15_221)
                .car(false, ON, 15_325)
                .car(true, ACC, 46_709)
                .car(true, AFTER_ACC, 365_976)
                .androidOff()
                .androidOn(true, AFTER_ACC, 40_000_000)
                .door(true, ON, 40_014_000)
                .car(false, ON, 40_014_100);
        assertEquals(Arrays.asList(LIT, DARK, LIT, DARK, SLEEPS, WOKE, LIT), r.edges);
        assertFalse(r.s.dark());
    }

    @Test
    public void sentryOnParkTwentyMinutes() {
        Run r = Run.lit()
                .car(true, ACC, 1_000)
                .door(true, ON, 1_000 + 1_226_140)
                .car(false, ON, 1_000 + 1_226_177);
        assertEquals(Arrays.asList(DARK, LIT), r.edges);
    }

    @Test
    public void theCarPoweringOnByItselfStaysDark() {
        Run r = Run.lit().car(true, ACC, 1_000);
        r.edges.clear();
        r.car(true, ON, 500_000).car(false, ON, 500_100).car(false, Signal.IGNITION_DRIVING, 560_000);
        assertTrue("车通电了、屏幕也亮了，没有人的证据：黑", r.s.dark());
        assertTrue(r.edges.isEmpty());
        r.door(false, ON, 600_000);
        assertEquals(Arrays.asList(LIT), r.edges);
    }

    @Test
    public void anOpenDoorNeedsThePowerSoonAfter() {
        Run soon = Run.lit().car(true, ACC, 1_000);
        soon.edges.clear();
        soon.door(true, ACC, 100_000);
        assertTrue("车门开了、车没通电：黑", soon.s.dark());
        soon.car(true, ON, 100_000 + FRESH);
        assertEquals(Arrays.asList(LIT), soon.edges);

        Run late = Run.lit().car(true, ACC, 1_000);
        late.edges.clear();
        late.door(true, ACC, 100_000).car(true, ON, 100_000 + FRESH + 1);
        assertTrue("车门是一分多钟以前开的：不算", late.s.dark());
        assertTrue(late.edges.isEmpty());
    }

    @Test
    public void theDoorOpenedToLeaveDoesNotCountForTheReturn() {
        Run r = Run.lit().door(false, ON, 5_000).car(true, ACC, 8_000);
        assertEquals(Arrays.asList(DARK), r.edges);
        r.car(true, ON, 20_000);
        assertTrue("下车 12 秒后车自己通电：黑", r.s.dark());
        assertEquals(Arrays.asList(DARK), r.edges);
    }

    @Test
    public void aDoorStillOpenWhenItWentDarkDoesNotCount() {
        Run r = Run.lit().door(true, ACC, 8_000);
        assertEquals(Arrays.asList(DARK), r.edges);
        r.door(true, ON, 20_000);
        assertTrue("熄屏那一下就开着的车门：不算", r.s.dark());
        r.car(true, ACC, 30_000).door(true, ON, 40_000);
        assertEquals("关上再拉开：算", Arrays.asList(DARK, LIT), r.edges);
    }

    @Test
    public void aTouchDoesNotCountWhileTheCarSaysTheScreenIsOff() {
        Run off = Run.lit().car(true, ACC, 0);
        off.edges.clear();
        off.touch(CONNECTED, true, null, 100_000);
        assertTrue(off.s.dark());
        off.touch(CONNECTED, true, 0x00200106, 101_000);
        assertTrue("没见过的码当读不到，事件说熄着：不算", off.edges.isEmpty());

        Run on = Run.lit().car(true, ACC, 0);
        on.edges.clear();
        on.touch(CONNECTED, false, null, 100_000);
        assertEquals(Arrays.asList(LIT), on.edges);
        on.car(false, null, 101_000);
        assertEquals("亮了以后不来回", Arrays.asList(LIT), on.edges);
    }

    @Test
    public void someoneInTheDriversSeatIsEvidence() {
        Run restart = new Run(false).seated(true);
        assertTrue("进程起来从黑起", restart.s.dark());
        restart.car(false, Signal.IGNITION_DRIVING, 1_100);
        assertEquals("行驶中进程重启：不用碰应用", Arrays.asList(LIT), restart.edges);

        Run resting = Run.lit().seated(true).car(true, ACC, 1_000);
        assertEquals("人坐着、车下电：照熄屏算", Arrays.asList(DARK), resting.edges);
        resting.car(true, ACC, 600_000);
        assertTrue("坐着、车没通电：还是黑", resting.s.dark());
        resting.car(true, ON, 900_000);
        assertEquals("车通电了：亮，不用开车门", Arrays.asList(DARK, LIT), resting.edges);
    }

    @Test
    public void anEmptySeatOrAnUnreadableOneIsNotEvidence() {
        Run empty = Run.lit().car(true, ACC, 1_000);
        empty.edges.clear();
        empty.seated(false).car(false, ON, 500_000);
        assertTrue(empty.s.dark());

        Run down = new Run(false).seated(true).linkDown(1_000);
        assertTrue("接口没连着：座椅读不到", down.s.dark());
        assertTrue(down.edges.isEmpty());
    }

    @Test
    public void nightWakeStaysDark() {
        Run r = Run.lit().car(true, ACC, 0).androidOff();
        r.edges.clear();
        r.androidOn(true, AFTER_ACC, 7_500_000);
        assertEquals(Arrays.asList(WOKE), r.edges);
        assertTrue("还算熄屏", r.s.dark());
        assertFalse(r.s.androidOff);
        r.androidOff();
        assertEquals(Arrays.asList(WOKE, SLEEPS), r.edges);
    }

    @Test
    public void anUnreadableWakeReadStaysDark() {
        Run r = Run.lit().car(true, ACC, 0).androidOff();
        r.edges.clear();
        r.androidOn(null, null, 7_500_000);
        assertEquals(Arrays.asList(WOKE), r.edges);
        assertTrue(r.s.dark());
        assertEquals(Boolean.TRUE, r.s.vehicle);
    }

    @Test
    public void aWakeNeedsTheSameEvidence() {
        Run alone = Run.lit().car(true, ACC, 0).androidOff();
        alone.edges.clear();
        alone.androidOn(false, ON, 7_500_000);
        assertEquals(Arrays.asList(WOKE), alone.edges);

        Run person = Run.lit().car(true, ACC, 0).androidOff();
        person.edges.clear();
        person.doors(true, 7_499_000);
        person.androidOn(false, ON, 7_500_000);
        assertEquals(Arrays.asList(LIT), person.edges);
    }

    @Test
    public void aLostLinkWhileDarkStaysDark() {
        Run awake = Run.lit().car(true, ACC, 0);
        awake.edges.clear();
        awake.linkDown(1_000).unreadable(10_000).linkDown(10_000_000);
        assertTrue(awake.s.dark());
        assertTrue(awake.edges.isEmpty());
        assertEquals(0, awake.s.unknownSinceMs);
    }

    @Test
    public void unreadableWhileLitIsKeptThenCountsAsGone() {
        Run r = Run.lit();
        r.unreadable(1_000);
        assertEquals(1_000, r.s.unknownSinceMs);
        r.linkDown(1_000 + LOST - 1);
        assertFalse("时限之内照亮着算", r.s.dark());
        r.car(false, ON, 1_000 + LOST);
        assertEquals("读回来了：时限作废", 0, r.s.unknownSinceMs);
        r.linkDown(2_000_000).linkDown(2_000_000 + LOST);
        assertEquals("满了时限：按人不在算", Arrays.asList(DARK), r.edges);
        assertEquals(Boolean.TRUE, r.s.vehicle);
    }

    @Test
    public void aTouchRestartsTheUnreadableLimit() {
        Run r = Run.lit();
        r.linkDown(1_000);
        r.touch(Telemetry.CarLink.FAILED, null, null, 1_000 + LOST - 10);
        r.linkDown(1_000 + LOST + 5);
        assertFalse(r.s.dark());
        r.linkDown(1_000 + LOST - 10 + LOST);
        assertEquals(Arrays.asList(DARK), r.edges);
    }

    @Test
    public void aTouchIsEvidenceUnlessTheCarIsUnpowered() {
        Run powered = Run.lit().car(true, ACC, 0);
        powered.edges.clear();
        powered.car(false, ON, 100_000).touch(CONNECTED, false, ON, 130_000);
        assertEquals(Arrays.asList(LIT), powered.edges);
        assertEquals(0, powered.s.unknownSinceMs);

        Run broken = new Run(false).linkDown(1_000);
        assertTrue(broken.s.dark());
        broken.touch(Telemetry.CarLink.FAILED, null, null, 5_000);
        assertEquals(Arrays.asList(LIT), broken.edges);
        assertEquals("车辆读不到：从亮的那一刻起算时限", 5_000, broken.s.unknownSinceMs);
        broken.linkDown(5_000 + LOST);
        assertEquals(Arrays.asList(LIT, DARK), broken.edges);

        Run unpowered = Run.lit().car(true, ACC, 0);
        unpowered.edges.clear();
        unpowered.touch(CONNECTED, false, ACC, 100_000);
        assertTrue(unpowered.s.dark());
        assertTrue(unpowered.edges.isEmpty());
    }

    @Test
    public void aTouchGoesStaleToo() {
        Run r = Run.lit().car(true, ACC, 0);
        r.edges.clear();
        r.touch(CONNECTED, true, ACC, 100_000).car(true, ON, 100_000 + FRESH + 1);
        assertTrue(r.s.dark());
    }

    @Test
    public void edgesSplitAcrossTwoPublishesGiveOneTransition() {
        Run eventFirst = Run.lit().car(true, ON, 10).car(true, ACC, 20);
        assertEquals(Arrays.asList(DARK), eventFirst.edges);
        Run ignitionFirst = Run.lit().car(false, ACC, 10).car(true, ACC, 20);
        assertEquals(Arrays.asList(DARK), ignitionFirst.edges);
        Run lit = Run.lit().car(true, ACC, 0).door(true, ON, 100).car(false, ON, 140);
        assertEquals(Arrays.asList(DARK, LIT), lit.edges);
    }

    @Test
    public void aProcessAlwaysStartsDark() {
        Run on = new Run(false);
        assertTrue(on.s.dark());
        assertEquals(Boolean.TRUE, on.s.vehicle);
        on.car(false, ON, 1_100).car(false, Signal.IGNITION_DRIVING, 5_000).car(false, ACC, 9_000);
        assertTrue(on.edges.isEmpty());
        assertTrue(on.s.dark());
        on.touch(CONNECTED, false, ON, 12_000);
        assertEquals(Arrays.asList(LIT), on.edges);

        Run asleep = new Run(true);
        assertTrue(asleep.s.dark());
        asleep.car(true, AFTER_ACC, 500).androidOn(true, AFTER_ACC, 600);
        assertEquals(Arrays.asList(WOKE), asleep.edges);
    }

    @Test
    public void onlyAndroidChangesMoveWithinTheDark() {
        Run r = new Run(true).door(false, ON, 0).car(true, ACC, 10).door(false, ON, 20);
        assertTrue(r.edges.isEmpty());
        Run v = Run.lit().car(true, ACC, 0).androidOff().androidOff();
        assertEquals(Arrays.asList(DARK, SLEEPS), v.edges);
    }

    @Test
    public void androidOffEndsTheLitState() {
        Run r = Run.lit().androidOff();
        assertEquals(Arrays.asList(DARK), r.edges);
        assertTrue(r.s.androidOff);
        r.androidOn(false, ON, 9_000_000);
        assertEquals("睡之前亮着、醒来车通电着，没人拉车门：黑", Arrays.asList(DARK, WOKE), r.edges);
        assertTrue(r.s.dark());
    }

    @Test
    public void aLitScreenWithTheCarNotPoweredStaysDark() {
        Run r = Run.lit().car(true, ACC, 1_000);
        r.edges.clear();
        r.car(false, ACC, 100_000);
        assertTrue("事件说亮、车没通电：还是黑", r.s.dark());
        assertEquals(Boolean.TRUE, r.s.vehicle);
        r.car(false, ACC, 130_000).car(true, ACC, 160_000);
        assertTrue(r.edges.isEmpty());
        assertTrue(r.s.dark());
    }

    @Test
    public void aLitStateAtAccStaysLit() {
        Run r = Run.lit().car(false, ACC, 1_000);
        assertTrue(r.edges.isEmpty());
        assertEquals(Boolean.FALSE, r.s.vehicle);
        r.car(true, ACC, 2_000);
        assertEquals(Arrays.asList(DARK), r.edges);
    }

    @Test
    public void withoutTheCarInterfaceItIsAndroidOnly() {
        Run r = new Run(false).noInterface(100);
        assertEquals(Arrays.asList(LIT), r.edges);
        assertNull(r.s.vehicle);
        r.androidOff();
        assertEquals(Arrays.asList(LIT, DARK), r.edges);
        assertNull(r.s.vehicle);
        r.androidOnNoInterface(5_000);
        assertEquals(Arrays.asList(LIT, DARK, LIT), r.edges);
        assertFalse(ScreenTransitions.litNeedsEvidence(r.s));
    }

    @Test
    public void litNeedsEvidenceWhileDarkWithACarInterface() {
        assertTrue(ScreenTransitions.litNeedsEvidence(new Run(false).s));
        assertTrue(ScreenTransitions.litNeedsEvidence(new Run(true).s));
        assertFalse(ScreenTransitions.litNeedsEvidence(Run.lit().s));
        assertEquals(Collections.emptyList(), Run.lit().edges);
    }

    @Test
    public void waitingForTheLinkEndsOnTheFirstReadingOrAResult() {
        assertTrue(ScreenTransitions.linkSettled(Telemetry.CarLink.CONNECTED, true, 2));
        assertTrue(ScreenTransitions.linkSettled(Telemetry.CarLink.CONNECTED, false, 1));
        assertFalse("在连", ScreenTransitions.linkSettled(Telemetry.CarLink.CONNECTING, null, 0));
        assertFalse("核心还没登记", ScreenTransitions.linkSettled(null, null, 0));
        assertTrue("连不上：有结果了", ScreenTransitions.linkSettled(Telemetry.CarLink.FAILED, null, 0));
        assertTrue("这台车机没有：有结果了", ScreenTransitions.linkSettled(Telemetry.CarLink.UNAVAILABLE, null, 0));
        assertFalse("连上的通知先到、读数还是空的", ScreenTransitions.linkSettled(Telemetry.CarLink.CONNECTED, null, 0));
        assertTrue("有值的读数到了，两项都读不到", ScreenTransitions.linkSettled(Telemetry.CarLink.CONNECTED, null, 3));
    }
}
