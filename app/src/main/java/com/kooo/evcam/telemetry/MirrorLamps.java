/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

public final class MirrorLamps {

    public enum Lamp {
        BLIND_SPOT_LEFT,
        BLIND_SPOT_RIGHT,
        DOOR_WARNING_LEFT,
        DOOR_WARNING_RIGHT
    }

    public static final MirrorLamps UNKNOWN = new MirrorLamps(null, null, null, null);

    public final Boolean blindSpotLeft;
    public final Boolean blindSpotRight;
    public final Boolean doorWarningLeft;
    public final Boolean doorWarningRight;

    MirrorLamps(Boolean blindSpotLeft, Boolean blindSpotRight, Boolean doorWarningLeft, Boolean doorWarningRight) {
        this.blindSpotLeft = blindSpotLeft;
        this.blindSpotRight = blindSpotRight;
        this.doorWarningLeft = doorWarningLeft;
        this.doorWarningRight = doorWarningRight;
    }

    static Boolean on(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return null;
    }

    public Boolean get(Lamp lamp) {
        switch (lamp) {
            case BLIND_SPOT_LEFT:
                return blindSpotLeft;
            case BLIND_SPOT_RIGHT:
                return blindSpotRight;
            case DOOR_WARNING_LEFT:
                return doorWarningLeft;
            default:
                return doorWarningRight;
        }
    }

    public Boolean get(Signal signal) {
        switch (signal) {
            case BLIND_SPOT_LEFT:
                return blindSpotLeft;
            case BLIND_SPOT_RIGHT:
                return blindSpotRight;
            case DOOR_WARNING_LEFT:
                return doorWarningLeft;
            case DOOR_WARNING_RIGHT:
                return doorWarningRight;
            default:
                return null;
        }
    }

    public int knownCount() {
        int known = 0;
        for (Lamp lamp : Lamp.values()) {
            if (get(lamp) != null) {
                known++;
            }
        }
        return known;
    }

    MirrorLamps with(Lamp lamp, Boolean value) {
        if (same(get(lamp), value)) {
            return this;
        }
        return new MirrorLamps(
                lamp == Lamp.BLIND_SPOT_LEFT ? value : blindSpotLeft,
                lamp == Lamp.BLIND_SPOT_RIGHT ? value : blindSpotRight,
                lamp == Lamp.DOOR_WARNING_LEFT ? value : doorWarningLeft,
                lamp == Lamp.DOOR_WARNING_RIGHT ? value : doorWarningRight);
    }

    boolean anyOn() {
        return Boolean.TRUE.equals(blindSpotLeft) || Boolean.TRUE.equals(blindSpotRight)
                || Boolean.TRUE.equals(doorWarningLeft) || Boolean.TRUE.equals(doorWarningRight);
    }

    private static boolean same(Boolean a, Boolean b) {
        return a == null ? b == null : a.equals(b);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MirrorLamps)) {
            return false;
        }
        MirrorLamps other = (MirrorLamps) o;
        return same(blindSpotLeft, other.blindSpotLeft) && same(blindSpotRight, other.blindSpotRight)
                && same(doorWarningLeft, other.doorWarningLeft) && same(doorWarningRight, other.doorWarningRight);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(blindSpotLeft, blindSpotRight, doorWarningLeft, doorWarningRight);
    }

    @Override
    public String toString() {
        return "blindSpot L" + mark(blindSpotLeft) + " R" + mark(blindSpotRight)
                + ", doorWarning L" + mark(doorWarningLeft) + " R" + mark(doorWarningRight);
    }

    private static String mark(Boolean on) {
        return on == null ? "?" : on ? "1" : "0";
    }
}
