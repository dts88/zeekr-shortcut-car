/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

public final class VehicleStateMapper {

    static final long FLASH_HOLD_MS = 500L;

    static final long SEAT_SETTLE_MS = 1000L;

    private final TurnSignalHold hold = new TurnSignalHold();
    private final MinimumOn flash = new MinimumOn(FLASH_HOLD_MS);
    private final Settled rearLeft = new Settled(SEAT_SETTLE_MS);
    private final Settled rearCenter = new Settled(SEAT_SETTLE_MS);
    private final Settled rearRight = new Settled(SEAT_SETTLE_MS);

    static long republishAfterMs(Signal s) {
        switch (s) {
            case TURN_LEFT:
            case TURN_RIGHT:
                return TurnSignalHold.HOLD_MS;
            case HIGH_BEAM_FLASH:
                return FLASH_HOLD_MS;
            case SEAT_REAR_LEFT:
            case SEAT_REAR_CENTER:
            case SEAT_REAR_RIGHT:
                return SEAT_SETTLE_MS;
            default:
                return 0L;
        }
    }

    public void apply(VehicleState.Builder b, Readings r, long nowMs, boolean driverOnRight) {
        b.readings(r);
        TurnSignalHold.Result blink = hold.update(nowMs, r.bool(Signal.TURN_LEFT), r.bool(Signal.TURN_RIGHT));
        Integer indicator = r.code(Signal.INDICATOR);
        if (indicator != null) {
            b.turnSignal(indicator == 1 ? VehicleState.TURN_LEFT : indicator == 2 ? VehicleState.TURN_RIGHT : VehicleState.TURN_NONE);
            b.hazard(indicator == 3);
        } else {
            b.turnSignal(blink.turn);
            b.hazard(blink.hazard);
        }

        b.steeringDegrees(r.number(Signal.STEERING));
        b.gear(r.text(Signal.GEAR));
        b.driveMode(r.code(Signal.DRIVE_MODE));
        b.brake(percent(r.number(Signal.BRAKE_DEPTH)));
        b.throttle(percent(r.number(Signal.THROTTLE_DEPTH)));
        b.speedKmh(r.number(Signal.SPEED));
        b.autoHold(holding(r.bool(Signal.AUTO_HOLD_ACTIVE), r.number(Signal.SPEED)));
        b.stockSurroundShown(r.bool(Signal.STOCK_360));
        b.lowBeam(r.bool(Signal.LOW_BEAM));
        Boolean flashing = flash.update(nowMs, r.bool(Signal.HIGH_BEAM_FLASH));
        b.highBeam(anyOn(r.bool(Signal.HIGH_BEAM), flashing));
        b.fogLights(r.bool(Signal.REAR_FOG));
        b.rearPositionLamps(r.bool(Signal.REAR_POSITION_LAMP));
        b.stopLamps(r.bool(Signal.STOP_LAMP));
        b.reverseLamps(r.bool(Signal.REVERSE_LAMP));
        b.sentry(r.code(Signal.SENTRY_MODE));
        b.daytimeRunningLights(anyOn(r.bool(Signal.DRL), r.bool(Signal.FRONT_POSITION_LAMP)));
        b.odometerKm(r.number(Signal.ODOMETER));
        b.aeb(r.bool(Signal.AEB));
        b.forwardCollisionWarning(r.bool(Signal.FCW));
        b.laneDepartureWarning(r.bool(Signal.LDW));
        b.laneKeepingAid(r.bool(Signal.LKA));
        b.blindSpotAssist(r.bool(Signal.LANE_CHANGE_ASSIST));
        b.rearCollisionWarning(r.bool(Signal.RCW));

        int driverBit = driverOnRight ? VehicleState.FRONT_RIGHT : VehicleState.FRONT_LEFT;
        int passengerBit = driverOnRight ? VehicleState.FRONT_LEFT : VehicleState.FRONT_RIGHT;
        b.doorsOpen(mask(
                new Boolean[]{r.bool(Signal.DOOR_DRIVER), r.bool(Signal.DOOR_PASSENGER),
                        r.bool(Signal.DOOR_REAR_LEFT), r.bool(Signal.DOOR_REAR_RIGHT)},
                new int[]{driverBit, passengerBit, VehicleState.REAR_LEFT, VehicleState.REAR_RIGHT}));
        b.seat(driverBit, seatState(r.bool(Signal.SEAT_DRIVER), r.bool(Signal.BELT_DRIVER)));
        b.seat(passengerBit, seatState(r.bool(Signal.SEAT_PASSENGER), r.bool(Signal.BELT_PASSENGER)));
        b.seat(VehicleState.REAR_LEFT, seatState(rearLeft.update(nowMs, r.bool(Signal.SEAT_REAR_LEFT)), null));
        b.seat(VehicleState.REAR_CENTER, seatState(rearCenter.update(nowMs, r.bool(Signal.SEAT_REAR_CENTER)), null));
        b.seat(VehicleState.REAR_RIGHT, seatState(rearRight.update(nowMs, r.bool(Signal.SEAT_REAR_RIGHT)), null));
    }

    static int seatState(Boolean occupied, Boolean belted) {
        if (Boolean.TRUE.equals(belted)) {
            return VehicleState.SEAT_BELTED;
        }
        if (Boolean.TRUE.equals(occupied)) {
            return Boolean.FALSE.equals(belted) ? VehicleState.SEAT_UNBELTED : VehicleState.SEAT_OCCUPIED;
        }
        if (Boolean.FALSE.equals(occupied)) {
            return VehicleState.SEAT_EMPTY;
        }
        return VehicleState.SEAT_UNKNOWN;
    }

    static final float STANDSTILL_KMH = 0.36f;

    static Boolean holding(Boolean active, Float kmh) {
        if (Boolean.TRUE.equals(active) && kmh != null && kmh >= STANDSTILL_KMH) {
            return Boolean.FALSE;
        }
        return active;
    }

    static Float percent(Float v) {
        return v == null ? null : v / 100f;
    }

    static Boolean anyOn(Boolean a, Boolean b) {
        if (a == null && b == null) {
            return null;
        }
        return Boolean.TRUE.equals(a) || Boolean.TRUE.equals(b);
    }

    static Integer mask(Boolean[] flags, int[] bits) {
        int mask = 0;
        boolean any = false;
        for (int i = 0; i < flags.length; i++) {
            if (flags[i] == null) {
                continue;
            }
            any = true;
            if (flags[i]) {
                mask |= bits[i];
            }
        }
        return any ? mask : null;
    }
}
