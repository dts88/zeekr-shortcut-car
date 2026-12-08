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

import java.util.EnumMap;
import java.util.Map;

public class VehicleStateMapperTest {

    private static Readings readings(Object... pairs) {
        Map<Signal, Object> map = new EnumMap<>(Signal.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Signal) pairs[i], pairs[i + 1]);
        }
        return new Readings(map, 1);
    }

    private static VehicleState map(Readings r, boolean driverOnRight) {
        VehicleState.Builder b = VehicleState.empty().edit();
        new VehicleStateMapper().apply(b, r, 1000L, driverOnRight);
        return b.build();
    }

    @Test
    public void steadyIndicatorBeatsTheBlinkingLamps() {
        VehicleState s = map(readings(Signal.INDICATOR, 1, Signal.TURN_LEFT, false, Signal.TURN_RIGHT, false), true);
        assertEquals(Integer.valueOf(VehicleState.TURN_LEFT), s.turnSignal);
        assertEquals(Boolean.FALSE, s.hazard);
    }

    @Test
    public void withoutTheIndicatorTheLampHoldDecides() {
        VehicleState s = map(readings(Signal.TURN_RIGHT, true, Signal.TURN_LEFT, false), true);
        assertEquals(Integer.valueOf(VehicleState.TURN_RIGHT), s.turnSignal);
    }

    @Test
    public void indicatorThreeIsHazard() {
        VehicleState s = map(readings(Signal.INDICATOR, 3, Signal.TURN_LEFT, false, Signal.TURN_RIGHT, false), true);
        assertEquals(Boolean.TRUE, s.hazard);
        assertEquals(Integer.valueOf(VehicleState.TURN_NONE), s.turnSignal);
    }

    @Test
    public void driveModeCodeGoesIntoTheSnapshot() {
        assertEquals(Integer.valueOf(Signal.DRIVE_MODE_SPORT),
                map(readings(Signal.DRIVE_MODE, Signal.DRIVE_MODE_SPORT), false).driveMode);
        assertEquals(null, map(readings(), false).driveMode);
    }

    @Test
    public void bothLampsBlinkingIsHazard() {
        VehicleState s = map(readings(Signal.TURN_LEFT, true, Signal.TURN_RIGHT, true), true);
        assertEquals(Boolean.TRUE, s.hazard);
    }

    @Test
    public void driverDoorLandsOnTheDriverSide() {
        Readings r = readings(Signal.DOOR_DRIVER, true, Signal.DOOR_PASSENGER, false,
                Signal.DOOR_REAR_LEFT, false, Signal.DOOR_REAR_RIGHT, true);
        assertEquals(Integer.valueOf(VehicleState.FRONT_RIGHT | VehicleState.REAR_RIGHT), map(r, true).doorsOpen);
        assertEquals(Integer.valueOf(VehicleState.FRONT_LEFT | VehicleState.REAR_RIGHT), map(r, false).doorsOpen);
    }

    private static final int[] ALL_SEATS = {VehicleState.FRONT_LEFT, VehicleState.FRONT_RIGHT,
            VehicleState.REAR_LEFT, VehicleState.REAR_CENTER, VehicleState.REAR_RIGHT};

    @Test
    public void aSeatFollowsTheSensorAndTheBelt() {
        Boolean[] reads = {Boolean.TRUE, Boolean.FALSE, null};
        int[][] expected = {
                {VehicleState.SEAT_BELTED, VehicleState.SEAT_UNBELTED, VehicleState.SEAT_OCCUPIED},
                {VehicleState.SEAT_BELTED, VehicleState.SEAT_EMPTY, VehicleState.SEAT_EMPTY},
                {VehicleState.SEAT_BELTED, VehicleState.SEAT_UNKNOWN, VehicleState.SEAT_UNKNOWN},
        };
        for (int o = 0; o < reads.length; o++) {
            for (int b = 0; b < reads.length; b++) {
                assertEquals("occupied " + reads[o] + ", belted " + reads[b], expected[o][b],
                        VehicleStateMapper.seatState(reads[o], reads[b]));
            }
        }
    }

    @Test
    public void theDriverSeatLandsOnTheDriverSide() {
        Readings r = readings(Signal.SEAT_DRIVER, true, Signal.BELT_DRIVER, false,
                Signal.SEAT_PASSENGER, false);
        VehicleState rhd = map(r, true);
        assertEquals(VehicleState.SEAT_UNBELTED, rhd.seat(VehicleState.FRONT_RIGHT));
        assertEquals(VehicleState.SEAT_EMPTY, rhd.seat(VehicleState.FRONT_LEFT));
        VehicleState lhd = map(r, false);
        assertEquals(VehicleState.SEAT_UNBELTED, lhd.seat(VehicleState.FRONT_LEFT));
        assertEquals(VehicleState.SEAT_EMPTY, lhd.seat(VehicleState.FRONT_RIGHT));
    }

    @Test
    public void aFastenedBeltWinsOverAnEmptySeat() {
        Readings r = readings(Signal.SEAT_DRIVER, false, Signal.BELT_DRIVER, true);
        assertEquals(VehicleState.SEAT_BELTED, map(r, true).seat(VehicleState.FRONT_RIGHT));
        assertEquals(VehicleState.SEAT_BELTED, map(r, false).seat(VehicleState.FRONT_LEFT));
    }

    @Test
    public void thePassengerSeatHasTheSameRules() {
        assertEquals(VehicleState.SEAT_UNBELTED, map(readings(Signal.SEAT_PASSENGER, true,
                Signal.BELT_PASSENGER, false), true).seat(VehicleState.FRONT_LEFT));
        assertEquals(VehicleState.SEAT_BELTED, map(readings(Signal.SEAT_PASSENGER, true,
                Signal.BELT_PASSENGER, true), true).seat(VehicleState.FRONT_LEFT));
        assertEquals(VehicleState.SEAT_EMPTY, map(readings(Signal.SEAT_PASSENGER, false), true)
                .seat(VehicleState.FRONT_LEFT));
        assertEquals(VehicleState.SEAT_OCCUPIED, map(readings(Signal.SEAT_PASSENGER, true), true)
                .seat(VehicleState.FRONT_LEFT));
    }

    @Test
    public void rearSeatsFollowWhoIsSittingThereNotTheBelts() {
        Readings r = readings(Signal.SEAT_REAR_LEFT, true, Signal.SEAT_REAR_CENTER, false,
                Signal.BELT_REAR_LEFT, false, Signal.BELT_REAR_RIGHT, true);
        for (boolean driverOnRight : new boolean[]{true, false}) {
            VehicleState s = map(r, driverOnRight);
            assertEquals(VehicleState.SEAT_OCCUPIED, s.seat(VehicleState.REAR_LEFT));
            assertEquals(VehicleState.SEAT_EMPTY, s.seat(VehicleState.REAR_CENTER));
            assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(VehicleState.REAR_RIGHT));
        }
    }

    @Test
    public void rearSeatsSettleForASecond() {
        VehicleStateMapper mapper = new VehicleStateMapper();
        long settle = VehicleStateMapper.SEAT_SETTLE_MS;
        assertEquals(VehicleState.SEAT_EMPTY, rearLeft(mapper, 1000L, false));
        assertEquals(VehicleState.SEAT_EMPTY, rearLeft(mapper, 2000L, true));
        assertEquals(VehicleState.SEAT_EMPTY, rearLeft(mapper, 2120L, false));
        assertEquals(VehicleState.SEAT_EMPTY, rearLeft(mapper, 2250L, true));
        assertEquals(VehicleState.SEAT_EMPTY, rearLeft(mapper, 2250L + settle - 1, true));
        assertEquals(VehicleState.SEAT_OCCUPIED, rearLeft(mapper, 2250L + settle, true));
        assertEquals(VehicleState.SEAT_OCCUPIED, rearLeft(mapper, 5000L, false));
        assertEquals(VehicleState.SEAT_EMPTY, rearLeft(mapper, 5000L + settle, false));
        assertEquals(VehicleState.SEAT_UNKNOWN, rearLeft(mapper, 7000L, null));
        assertEquals(VehicleState.SEAT_OCCUPIED, rearLeft(mapper, 7010L, true));
        for (Signal s : new Signal[]{Signal.SEAT_REAR_LEFT, Signal.SEAT_REAR_CENTER, Signal.SEAT_REAR_RIGHT}) {
            assertEquals(s.name(), settle, VehicleStateMapper.republishAfterMs(s));
        }
        assertEquals("前排座位不等", 0L, VehicleStateMapper.republishAfterMs(Signal.SEAT_PASSENGER));
    }

    private static int rearLeft(VehicleStateMapper mapper, long at, Boolean occupied) {
        VehicleState.Builder b = VehicleState.empty().edit();
        mapper.apply(b, occupied == null ? readings() : readings(Signal.SEAT_REAR_LEFT, occupied), at, true);
        return b.build().seat(VehicleState.REAR_LEFT);
    }

    @Test
    public void autoHoldSwitchDoesNotLightTheCell() {
        assertNull(map(readings(Signal.AUTO_HOLD, true), true).autoHold);
    }

    @Test
    public void autoHoldFollowsTheHoldingState() {
        assertEquals(Boolean.TRUE, map(readings(Signal.AUTO_HOLD, true, Signal.AUTO_HOLD_ACTIVE, true), true).autoHold);
        assertEquals(Boolean.FALSE, map(readings(Signal.AUTO_HOLD, true, Signal.AUTO_HOLD_ACTIVE, false), true).autoHold);
    }

    @Test
    public void autoHoldNeedsTheCarToStandStill() {
        assertEquals(Boolean.FALSE, map(readings(Signal.AUTO_HOLD_ACTIVE, true, Signal.SPEED, 12f), true).autoHold);
        assertEquals(Boolean.TRUE, map(readings(Signal.AUTO_HOLD_ACTIVE, true, Signal.SPEED, 0f), true).autoHold);
        assertEquals(Boolean.TRUE, map(readings(Signal.AUTO_HOLD_ACTIVE, true), true).autoHold);
    }

    @Test
    public void unusableSignalsAreMaskedBeforeMapping() {
        Readings r = readings(Signal.SEAT_DRIVER, true, Signal.BELT_DRIVER, false,
                Signal.SEAT_PASSENGER, true, Signal.BELT_PASSENGER, false,
                Signal.BELT_REAR_LEFT, false, Signal.STEERING, -12f).usableOnly();
        assertEquals(Float.valueOf(-12f), map(r, true).steeringDegrees);
        assertNull(r.bool(Signal.BELT_PASSENGER));
        assertEquals(Boolean.FALSE, r.bool(Signal.BELT_DRIVER));
        VehicleState s = map(r, true);
        assertEquals(VehicleState.SEAT_UNBELTED, s.seat(VehicleState.FRONT_RIGHT));
        assertEquals(VehicleState.SEAT_OCCUPIED, s.seat(VehicleState.FRONT_LEFT));
        assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(VehicleState.REAR_LEFT));
    }

    @Test
    public void theLightBandCellFollowsWhatYouSee() {
        assertEquals(Boolean.TRUE, map(readings(Signal.DRL, true, Signal.FRONT_POSITION_LAMP, false), true).daytimeRunningLights);
        assertEquals(Boolean.TRUE, map(readings(Signal.DRL, false, Signal.FRONT_POSITION_LAMP, true), true).daytimeRunningLights);
        assertEquals(Boolean.FALSE, map(readings(Signal.DRL, false, Signal.FRONT_POSITION_LAMP, false), true).daytimeRunningLights);
        assertNull(map(readings(), true).daytimeRunningLights);
    }

    @Test
    public void flashingTheHighBeamsLightsTheCell() {
        assertEquals(Boolean.TRUE, map(readings(Signal.HIGH_BEAM, false, Signal.HIGH_BEAM_FLASH, true), true).highBeam);
        assertEquals(Boolean.TRUE, map(readings(Signal.HIGH_BEAM, true, Signal.HIGH_BEAM_FLASH, false), true).highBeam);
        assertEquals(Boolean.FALSE, map(readings(Signal.HIGH_BEAM, false, Signal.HIGH_BEAM_FLASH, false), true).highBeam);
    }

    @Test
    public void aShortFlashStaysVisibleForHalfASecond() {
        VehicleStateMapper mapper = new VehicleStateMapper();
        Boolean[] seen = new Boolean[3];
        long[] at = {1000L, 1100L, 1000L + VehicleStateMapper.FLASH_HOLD_MS + 10};
        Readings[] r = {readings(Signal.HIGH_BEAM, false, Signal.HIGH_BEAM_FLASH, true),
                readings(Signal.HIGH_BEAM, false, Signal.HIGH_BEAM_FLASH, false),
                readings(Signal.HIGH_BEAM, false, Signal.HIGH_BEAM_FLASH, false)};
        for (int i = 0; i < 3; i++) {
            VehicleState.Builder b = VehicleState.empty().edit();
            mapper.apply(b, r[i], at[i], true);
            seen[i] = b.build().highBeam;
        }
        assertEquals(Boolean.TRUE, seen[0]);
        assertEquals(Boolean.TRUE, seen[1]);
        assertEquals(Boolean.FALSE, seen[2]);
        assertEquals(VehicleStateMapper.FLASH_HOLD_MS, VehicleStateMapper.republishAfterMs(Signal.HIGH_BEAM_FLASH));
    }

    @Test
    public void rearLampsComeThroughAsSeen() {
        VehicleState s = map(readings(Signal.REAR_POSITION_LAMP, true, Signal.STOP_LAMP, false,
                Signal.REAR_FOG, true, Signal.REVERSE_LAMP, true), true);
        assertEquals(Boolean.TRUE, s.rearPositionLamps);
        assertEquals(Boolean.FALSE, s.stopLamps);
        assertEquals(Boolean.TRUE, s.fogLights);
        assertEquals(Boolean.TRUE, s.reverseLamps);
        assertNull(map(readings(), true).stopLamps);
    }

    @Test
    public void sentryComesThroughEvenWhenOnlyUsableSignalsAreKept() {
        assertEquals(Integer.valueOf(2), map(readings(Signal.SENTRY_MODE, 2).usableOnly(), true).sentry);
        assertEquals(Integer.valueOf(0), map(readings(Signal.SENTRY_MODE, 0), true).sentry);
    }

    @Test
    public void nothingKnownLeavesEverythingUnknown() {
        VehicleState s = map(readings(), true);
        assertNull(s.doorsOpen);
        for (int bit : ALL_SEATS) {
            assertEquals(VehicleState.SEAT_UNKNOWN, s.seat(bit));
        }
        assertNull(s.turnSignal);
        assertNull(s.gear);
    }

    @Test
    public void depthsBecomeFractionsAndFogIsTheRearLamp() {
        VehicleState s = map(readings(Signal.BRAKE_DEPTH, 15f, Signal.THROTTLE_DEPTH, 50f,
                Signal.FRONT_FOG, false, Signal.REAR_FOG, true, Signal.GEAR, "D"), true);
        assertEquals(0.15f, s.brake, 1e-6f);
        assertEquals(57f, map(readings(Signal.SPEED, 57f), true).speedKmh, 1e-3f);
        assertEquals(0.5f, s.throttle, 1e-6f);
        assertEquals(Boolean.TRUE, s.fogLights);
        assertEquals("D", s.gear);
        assertNull(map(readings(), true).fogLights);
        assertNull(map(readings(Signal.FRONT_FOG, true), true).fogLights);
    }
}
