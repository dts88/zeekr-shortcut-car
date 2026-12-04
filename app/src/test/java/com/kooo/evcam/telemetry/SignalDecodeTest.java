/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class SignalDecodeTest {

    @Test
    public void onlyAFewSignalsAreReadWhileParked() {
        java.util.Set<Signal> read = java.util.EnumSet.noneOf(Signal.class);
        for (Signal s : Signal.values()) {
            if (s.readWhileParked()) {
                read.add(s);
                assertTrue(s + " 要能对账读到", s.viaCarInterface() && !s.isFloat());
            }
        }
        assertEquals(java.util.EnumSet.of(Signal.SCREEN_POWER_EVENT, Signal.IGNITION, Signal.DOOR_DRIVER,
                Signal.DOOR_PASSENGER, Signal.DOOR_REAR_LEFT, Signal.DOOR_REAR_RIGHT, Signal.SEAT_DRIVER, Signal.SENTRY_MODE,
                Signal.GEAR), read);
    }

    @Test
    public void integerPlaceholdersAreUnknown() {
        assertNull(Signal.intOrNull(255));
        assertNull(Signal.intOrNull(254));
        assertNull(Signal.intOrNull(253));
        assertNull(Signal.intOrNull(-1));
        assertNull(Signal.intOrNull(-65535));
        assertEquals(Integer.valueOf(0), Signal.intOrNull(0));
        assertEquals(Integer.valueOf(1), Signal.intOrNull(1));
        assertEquals(Integer.valueOf(0x00200230), Signal.intOrNull(0x00200230));
    }

    @Test
    public void floatPlaceholdersAreUnknownButZeroIsZero() {
        assertNull(Signal.floatOrNull(255f));
        assertNull(Signal.floatOrNull(-65535f));
        assertNull(Signal.floatOrNull(1e-9f));
        assertNull(Signal.floatOrNull(Float.NaN));
        assertEquals(Float.valueOf(0f), Signal.floatOrNull(0f));
        assertEquals(Float.valueOf(11053f), Signal.floatOrNull(11053f));
        assertEquals(Float.valueOf(-0.011f), Signal.floatOrNull(-0.011f));
    }

    @Test
    public void onOffOnlyAcceptsZeroAndOne() {
        assertEquals(Boolean.FALSE, Signal.LOW_BEAM.decode(0));
        assertEquals(Boolean.TRUE, Signal.LOW_BEAM.decode(1));
        assertNull(Signal.LOW_BEAM.decode(2));
        assertNull(Signal.LOW_BEAM.decode(255));
        assertNull(Signal.LOW_BEAM.decode(null));
    }

    @Test
    public void doorTransientIsUnknown() {
        assertEquals(Boolean.TRUE, Signal.DOOR_DRIVER.decode(1));
        assertEquals(Boolean.FALSE, Signal.DOOR_DRIVER.decode(0));
        assertNull(Signal.DOOR_DRIVER.decode(0x21020101));
    }

    @Test
    public void seatUsesTheLowByte() {
        assertEquals(Boolean.FALSE, Signal.SEAT_DRIVER.decode(0x00203301));
        assertEquals(Boolean.TRUE, Signal.SEAT_DRIVER.decode(0x00203302));
        assertNull(Signal.SEAT_DRIVER.decode(0x00203300));
    }

    @Test
    public void rearSeatsReadOneFunctionByZone() {
        assertEquals(Boolean.FALSE, Signal.SEAT_REAR_LEFT.decode(1));
        assertEquals(Boolean.TRUE, Signal.SEAT_REAR_CENTER.decode(2));
        assertNull(Signal.SEAT_REAR_RIGHT.decode(255));
        assertEquals(Signal.Kind.FUNCTION_ZONE, Signal.SEAT_REAR_LEFT.kind);
        assertEquals(Signal.SEAT_REAR_LEFT.id, Signal.SEAT_REAR_CENTER.id);
        assertEquals(Signal.SEAT_REAR_LEFT.id, Signal.SEAT_REAR_RIGHT.id);
        assertEquals(Signal.DOOR_REAR_LEFT.zone, Signal.SEAT_REAR_LEFT.zone);
        assertEquals(Signal.DOOR_REAR_RIGHT.zone, Signal.SEAT_REAR_RIGHT.zone);
        assertEquals(0x80, Signal.SEAT_REAR_CENTER.zone);
        assertTrue("先用着：谁都能用", Signal.SEAT_REAR_LEFT.usable());
    }

    @Test
    public void stock360ShownIsOneHiddenIsTwo() {
        assertEquals(Boolean.TRUE, Signal.STOCK_360.decode(1));
        assertEquals(Boolean.FALSE, Signal.STOCK_360.decode(2));
        assertEquals(Boolean.FALSE, Signal.STOCK_360.decode(0));
        assertNull(Signal.STOCK_360.decode(3));
    }

    @Test
    public void mirrorDipAndDayNightKeepTheirCodes() {
        assertEquals(Integer.valueOf(Signal.MIRROR_TILTING), Signal.MIRROR_DIP_DRIVER.decode(4));
        assertEquals(Integer.valueOf(Signal.MIRROR_NORMAL), Signal.MIRROR_DIP_PASSENGER.decode(1));
        assertNull(Signal.MIRROR_DIP_DRIVER.decode(5));
        assertEquals(Integer.valueOf(Signal.NIGHT), Signal.DAY_NIGHT.decode(0x00201002));
        assertNull(Signal.DAY_NIGHT.decode(0x00201003));
        assertEquals(Boolean.TRUE, Signal.STOCK_POPUP.decode(1));
        assertEquals(Boolean.FALSE, Signal.STOCK_POPUP.decode(0));
    }

    @Test
    public void screenPowerEventIsZeroLitOneDark() {
        Signal s = Signal.SCREEN_POWER_EVENT;
        assertEquals(Boolean.FALSE, s.decode(0));
        assertEquals(Boolean.TRUE, s.decode(1));
        assertNull(s.decode(255));
        assertNull(s.decode(2));
        assertNull(s.decode(null));
        assertEquals(Signal.Format.SCREEN, s.format);
        assertEquals(Signal.Kind.FUNCTION, s.kind);
        assertEquals(0x20290300, s.id);
        assertTrue(s.usable());
        assertFalse("不按节拍读：熄屏判断那一层（只读离散信号）也要它", s.isFloat());
    }

    @Test
    public void indicatorIsZeroToThree() {
        assertEquals(Integer.valueOf(0), Signal.INDICATOR.decode(0));
        assertEquals(Integer.valueOf(1), Signal.INDICATOR.decode(1));
        assertEquals(Integer.valueOf(2), Signal.INDICATOR.decode(2));
        assertEquals(Integer.valueOf(3), Signal.INDICATOR.decode(3));
        assertNull(Signal.INDICATOR.decode(4));
    }

    @Test
    public void ignitionKeepsTheCode() {
        assertEquals(Integer.valueOf(Signal.IGNITION_DRIVING), Signal.IGNITION.decode(0x00200107));
        assertEquals(Integer.valueOf(Signal.IGNITION_ACC), Signal.IGNITION.decode(0x00200104));
    }

    @Test
    public void gearLettersComeFromSensorEvents() {
        assertEquals("P", Signal.GEAR.decode(0x00200230));
        assertEquals("R", Signal.GEAR.decode(0x00200240));
        assertEquals("N", Signal.GEAR.decode(0x00200210));
        assertEquals("D", Signal.GEAR.decode(0x00200220));
        assertNull(Signal.GEAR.decode(0x00200250));
    }

    @Test
    public void floatFormatsPassNumbersThrough() {
        assertEquals(Float.valueOf(11053f), Signal.ODOMETER.decode(11053f));
        assertEquals(Float.valueOf(0f), Signal.SPEED.decode(0f));
        assertNull(Signal.SPEED.decode(255f));
        assertEquals(-503.6f, (Float) Signal.STEERING.decode(8.789f), 0.1f);
        assertEquals(501.1f, (Float) Signal.STEERING.decode(-8.746f), 0.1f);
        assertEquals(100f, (Float) Signal.BRAKE_DEPTH.decode(44f), 0.01f);
        assertEquals(50f, (Float) Signal.BRAKE_DEPTH.decode(22f), 0.01f);
        assertEquals(Integer.valueOf(2), Signal.SENTRY_MODE.decode(2));
        assertEquals(Integer.valueOf(3), Signal.SENTRY_MODE.decode(3));
        assertEquals(Integer.valueOf(4), Signal.SENTRY_MODE.decode(4));
        assertNull(Signal.SENTRY_MODE.decode(5));
    }

    @Test
    public void speedIsMetresPerSecondTurnedIntoKmh() {
        assertEquals(57f, (Float) Signal.SPEED.decode(15.833f), 0.01f);
        assertEquals(1f, (Float) Signal.SPEED.decode(0.2778f), 0.001f);
        assertEquals(Float.valueOf(0f), Signal.SPEED.decode(0f));
    }

    @Test
    public void aLevelIsOnUnlessZero() {
        assertEquals(Boolean.FALSE, Signal.FCW.decode(0));
        assertEquals(Boolean.TRUE, Signal.FCW.decode(0x200E0202));
        assertNull(Signal.FCW.decode(255));
    }

    @Test
    public void driveModeKeepsTheCode() {
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_COMFORT), Signal.DRIVE_MODE.decode(0x22010101));
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_STANDARD), Signal.DRIVE_MODE.decode(0x22010102));
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_SPORT), Signal.DRIVE_MODE.decode(0x22010103));
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_SNOW), Signal.DRIVE_MODE.decode(0x22010109));
        assertEquals(Integer.valueOf(0x22010140), Signal.DRIVE_MODE.decode(0x22010140));
        assertNull(Signal.DRIVE_MODE.decode(255));
    }

    @Test
    public void powerFlowKeepsTheCode() {
        assertEquals(Integer.valueOf(Signal.POWER_FLOW_DRIVE), Signal.POWER_FLOW.decode(604045587));
        assertEquals(Integer.valueOf(Signal.POWER_FLOW_IDLE), Signal.POWER_FLOW.decode(604045588));
        assertEquals(Integer.valueOf(Signal.POWER_FLOW_REGEN), Signal.POWER_FLOW.decode(604045589));
        assertEquals("0 是没就绪，不是没数据", Integer.valueOf(Signal.POWER_FLOW_NOT_READY), Signal.POWER_FLOW.decode(0));
        assertNull(Signal.POWER_FLOW.decode(255));
    }

    @Test
    public void lightSwitchKeepsTheCode() {
        assertEquals(Integer.valueOf(0), Signal.LIGHT_SWITCH.decode(0));
        assertEquals(Integer.valueOf(Signal.LIGHT_SWITCH_AUTO), Signal.LIGHT_SWITCH.decode(0x20040E03));
    }

    @Test
    public void everyAddressIsUnique() {
        Set<String> seen = new HashSet<>();
        for (Signal s : Signal.values()) {
            assertTrue(s.name(), seen.add(s.kind + "/" + s.id + "/" + s.property + "/" + s.zone));
        }
    }
}
