/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;

import org.junit.After;
import org.junit.Test;

public class SignalAgesTest {

    @After
    public void tearDown() {
        SignalAges.clear();
    }

    @Test
    public void onlyARealChangeBetweenTwoKnownValuesCounts() {
        assertEquals("没见它变过", -1, SignalAges.ageMs(Signal.IGNITION, 1_000));
        SignalAges.changed(Signal.IGNITION, null, Signal.IGNITION_ON, 1_000);
        assertEquals("起点不算", -1, SignalAges.ageMs(Signal.IGNITION, 2_000));
        SignalAges.changed(Signal.IGNITION, Signal.IGNITION_ON, null, 2_000);
        assertEquals("变成读不到不算", -1, SignalAges.ageMs(Signal.IGNITION, 3_000));
        SignalAges.changed(Signal.IGNITION, Signal.IGNITION_ON, Signal.IGNITION_ON, 3_000);
        assertEquals("没变不算", -1, SignalAges.ageMs(Signal.IGNITION, 3_000));
        SignalAges.changed(Signal.IGNITION, Signal.IGNITION_ACC, Signal.IGNITION_ON, 4_000);
        assertEquals(1_500, SignalAges.ageMs(Signal.IGNITION, 5_500));
        assertEquals("别的信号各算各的", -1, SignalAges.ageMs(Signal.DOOR_DRIVER, 5_500));
        SignalAges.changed(Signal.DOOR_DRIVER, Boolean.FALSE, Boolean.TRUE, 5_000);
        assertEquals(500, SignalAges.ageMs(Signal.DOOR_DRIVER, 5_500));
        assertEquals("钟往回走不出负数", 0, SignalAges.ageMs(Signal.DOOR_DRIVER, 4_000));
    }
}
