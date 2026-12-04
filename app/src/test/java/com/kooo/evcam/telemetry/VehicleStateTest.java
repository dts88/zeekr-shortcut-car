/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import org.junit.Test;

public class VehicleStateTest {

    @Test
    public void anEmptySnapshotKnowsNothing() {
        VehicleState s = VehicleState.empty();
        assertNull(s.speedKmh);
        assertNull(s.doorsOpen);
        assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(VehicleState.FRONT_LEFT));
        assertNull(s.turnSignal);
    }

    @Test
    public void mirrorLampsAreNeverNullAndSurviveOtherEdits() {
        assertSame(MirrorLamps.UNKNOWN, VehicleState.empty().mirrorLamps);
        MirrorLamps lit = MirrorLamps.UNKNOWN.with(MirrorLamps.Lamp.BLIND_SPOT_LEFT, true);
        VehicleState withLamps = VehicleState.empty().edit().mirrorLamps(lit).build();
        VehicleState later = withLamps.edit().speedKmh(30f).turnSignal(VehicleState.TURN_LEFT).build();
        assertSame(lit, later.mirrorLamps);
        assertSame(MirrorLamps.UNKNOWN, later.edit().mirrorLamps(null).build().mirrorLamps);
    }

    @Test
    public void editingKeepsTheOtherFieldsAndBumpsTheVersion() {
        VehicleState first = VehicleState.empty().edit().speedKmh(42f).gear("D").build();
        VehicleState second = first.edit().turnSignal(VehicleState.TURN_LEFT).build();
        assertEquals(Float.valueOf(42f), second.speedKmh);
        assertEquals("D", second.gear);
        assertEquals(Integer.valueOf(VehicleState.TURN_LEFT), second.turnSignal);
        assertEquals(first.version + 1, second.version);
    }

    @Test
    public void doorsAndSeatsAreKeptPerPosition() {
        VehicleState s = VehicleState.empty().edit()
                .door(VehicleState.FRONT_LEFT, true)
                .door(VehicleState.REAR_RIGHT, true)
                .door(VehicleState.FRONT_LEFT, false)
                .seat(VehicleState.FRONT_RIGHT, VehicleState.SEAT_BELTED)
                .seat(VehicleState.REAR_CENTER, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.FRONT_RIGHT, VehicleState.SEAT_UNBELTED)
                .build();
        assertEquals(Integer.valueOf(VehicleState.REAR_RIGHT), s.doorsOpen);
        assertEquals(VehicleState.SEAT_UNBELTED, s.seat(VehicleState.FRONT_RIGHT));
        assertEquals(VehicleState.SEAT_EMPTY, s.seat(VehicleState.REAR_CENTER));
        assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(VehicleState.FRONT_LEFT));
        assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(VehicleState.REAR_LEFT));
        assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(VehicleState.REAR_RIGHT));

        VehicleState next = s.edit().speedKmh(10f).build();
        assertEquals(VehicleState.SEAT_UNBELTED, next.seat(VehicleState.FRONT_RIGHT));
        assertEquals(VehicleState.SEAT_EMPTY, next.seat(VehicleState.REAR_CENTER));
        assertEquals(Integer.valueOf(VehicleState.REAR_RIGHT), next.doorsOpen);
        VehicleState cleared = next.edit()
                .seat(VehicleState.FRONT_RIGHT, VehicleState.SEAT_UNKNOWN)
                .seat(VehicleState.REAR_CENTER, VehicleState.SEAT_UNKNOWN)
                .build();
        assertEquals(VehicleState.SEAT_UNKNOWN, cleared.seat(VehicleState.FRONT_RIGHT));
        assertEquals(VehicleState.SEAT_UNKNOWN, cleared.seat(VehicleState.REAR_CENTER));
        assertEquals(Integer.valueOf(VehicleState.REAR_RIGHT), cleared.doorsOpen);
        assertEquals(Float.valueOf(10f), cleared.speedKmh);
    }

    @Test
    public void aSeatTakesOneBitAndOneOfFiveStates() {
        VehicleState.Builder b = VehicleState.empty().edit();
        for (int bad : new int[]{0, VehicleState.FRONT_LEFT | VehicleState.FRONT_RIGHT, VehicleState.REAR_CENTER << 1}) {
            try {
                b.seat(bad, VehicleState.SEAT_EMPTY);
                fail("seat bit " + bad);
            } catch (IllegalArgumentException expected) {
            }
        }
        for (int bad : new int[]{VehicleState.SEAT_UNKNOWN - 1, VehicleState.SEAT_OCCUPIED + 1}) {
            try {
                b.seat(VehicleState.FRONT_LEFT, bad);
                fail("seat state " + bad);
            } catch (IllegalArgumentException expected) {
            }
        }
    }

    @Test
    public void everySeatKeepsEveryState() {
        int[] bits = {VehicleState.FRONT_LEFT, VehicleState.FRONT_RIGHT, VehicleState.REAR_LEFT,
                VehicleState.REAR_RIGHT, VehicleState.REAR_CENTER};
        for (int state = VehicleState.SEAT_UNKNOWN; state <= VehicleState.SEAT_OCCUPIED; state++) {
            for (int bit : bits) {
                VehicleState.Builder b = VehicleState.empty().edit();
                for (int other : bits) {
                    b.seat(other, VehicleState.SEAT_OCCUPIED);
                }
                VehicleState s = b.seat(bit, state).build();
                for (int other : bits) {
                    assertEquals(bit + " / " + other, other == bit ? state : VehicleState.SEAT_OCCUPIED, s.seat(other));
                }
            }
        }
    }

    @Test
    public void pedalsAreClampedToZeroOne() {
        VehicleState s = VehicleState.empty().edit().throttle(1.7f).brake(-0.2f).build();
        assertEquals(Float.valueOf(1f), s.throttle);
        assertEquals(Float.valueOf(0f), s.brake);
    }
}
