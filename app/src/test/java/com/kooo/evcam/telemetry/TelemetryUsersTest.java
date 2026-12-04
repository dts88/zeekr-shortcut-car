/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class TelemetryUsersTest {

    @Test
    public void theCoreAloneReadsDiscreteSignalsOnly() {
        TelemetryUsers u = new TelemetryUsers();
        assertFalse(u.core() || u.full());
        assertEquals(TelemetryUsers.Change.START_CORE, u.keepCore());
        assertTrue(u.core());
        assertFalse("核心不读浮点、不开定位", u.full());
        assertEquals("核心只登记一次", TelemetryUsers.Change.NONE, u.keepCore());
    }

    @Test
    public void fullUsersAddAndDropFloatsOnTopOfTheCore() {
        TelemetryUsers u = new TelemetryUsers();
        u.keepCore();
        assertEquals(TelemetryUsers.Change.FLOATS_ON, u.acquire("recording"));
        assertTrue(u.full());
        assertEquals(TelemetryUsers.Change.NONE, u.acquire("vehicle-info"));
        assertEquals("重复登记无害", TelemetryUsers.Change.NONE, u.acquire("recording"));
        assertEquals(Arrays.asList("recording", "vehicle-info"), u.names());
        assertEquals(TelemetryUsers.Change.NONE, u.release("recording"));
        assertTrue("还有人要浮点", u.full());
        assertEquals(TelemetryUsers.Change.FLOATS_OFF, u.release("vehicle-info"));
        assertFalse(u.full());
        assertTrue("核心还在：离散信号照读", u.core());
        assertEquals(Collections.emptyList(), u.names());
    }

    @Test
    public void releasingSomeoneWhoNeverAcquiredIsHarmless() {
        TelemetryUsers u = new TelemetryUsers();
        u.keepCore();
        assertEquals(TelemetryUsers.Change.NONE, u.release("nobody"));
        u.acquire("recording");
        assertEquals(TelemetryUsers.Change.NONE, u.release("nobody"));
        assertTrue(u.full());
    }

    @Test
    public void withoutTheCoreTheLastUserStopsEverything() {
        TelemetryUsers u = new TelemetryUsers();
        assertEquals(TelemetryUsers.Change.START_FULL, u.acquire("vehicle-info"));
        assertTrue(u.full());
        assertEquals(TelemetryUsers.Change.STOP, u.release("vehicle-info"));
        assertFalse(u.full());
        assertFalse(u.core());
    }

    @Test
    public void aLateCoreJoinsARunningSource() {
        TelemetryUsers u = new TelemetryUsers();
        u.acquire("recording");
        assertEquals(TelemetryUsers.Change.NONE, u.keepCore());
        assertTrue(u.core());
        assertEquals(TelemetryUsers.Change.FLOATS_OFF, u.release("recording"));
        assertFalse(u.full());
        assertTrue("核心还在：来源照跑", u.core());
    }

    @Test
    public void parkingStopsFloatsAndComingBackResumesThem() {
        TelemetryUsers u = new TelemetryUsers();
        u.keepCore();
        u.acquire("recording");
        assertEquals(TelemetryUsers.Change.FLOATS_OFF, u.park());
        assertTrue(u.parked());
        assertFalse("停车着：不读浮点、不开定位", u.full());
        assertEquals("还登记着", Arrays.asList("recording"), u.names());
        assertEquals("重复叫无害", TelemetryUsers.Change.NONE, u.park());
        assertEquals(TelemetryUsers.Change.FLOATS_ON, u.unpark());
        assertFalse(u.parked());
        assertTrue(u.full());
        assertEquals(TelemetryUsers.Change.NONE, u.unpark());
    }

    @Test
    public void parkingWithNoFullUsersChangesNothing() {
        TelemetryUsers u = new TelemetryUsers();
        u.keepCore();
        assertEquals(TelemetryUsers.Change.NONE, u.park());
        assertEquals(TelemetryUsers.Change.NONE, u.unpark());
        assertFalse(u.full());
    }

    @Test
    public void usersComingAndGoingWhileParkedOnlyAreNoted() {
        TelemetryUsers u = new TelemetryUsers();
        u.keepCore();
        u.park();
        assertEquals("停车着登记：先记着", TelemetryUsers.Change.NONE, u.acquire("recording"));
        assertFalse(u.full());
        assertEquals(Arrays.asList("recording"), u.names());
        assertEquals("停车着注销：浮点本来就停着", TelemetryUsers.Change.NONE, u.release("recording"));
        assertEquals("都走了：回来不用开", TelemetryUsers.Change.NONE, u.unpark());

        u.park();
        u.acquire("recording");
        u.acquire("auto-lock");
        u.release("recording");
        assertEquals("还有一个登记着：回来开", TelemetryUsers.Change.FLOATS_ON, u.unpark());
        assertTrue(u.full());
    }

    @Test
    public void aProcessThatStartsParkedKeepsFloatsOffUntilSomeoneIsBack() {
        TelemetryUsers u = new TelemetryUsers();
        assertEquals(TelemetryUsers.Change.START_CORE, u.keepCore());
        assertEquals(TelemetryUsers.Change.NONE, u.park());
        assertEquals(TelemetryUsers.Change.NONE, u.acquire("vehicle-info"));
        assertFalse(u.full());
        assertEquals(TelemetryUsers.Change.FLOATS_ON, u.unpark());
    }

    @Test
    public void withoutTheCoreParkingChangesNothing() {
        TelemetryUsers u = new TelemetryUsers();
        assertEquals(TelemetryUsers.Change.NONE, u.park());
        assertEquals(TelemetryUsers.Change.START_FULL, u.acquire("vehicle-info"));
        assertTrue(u.full());
        assertEquals(TelemetryUsers.Change.STOP, u.release("vehicle-info"));
        assertEquals(TelemetryUsers.Change.NONE, u.unpark());
    }
}
