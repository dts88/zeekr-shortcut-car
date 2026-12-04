/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

public final class VehicleState {

    public static final int TURN_NONE = 0;
    public static final int TURN_LEFT = 1;
    public static final int TURN_RIGHT = 2;

    public static final int FRONT_LEFT = 1;
    public static final int FRONT_RIGHT = 1 << 1;
    public static final int REAR_LEFT = 1 << 2;
    public static final int REAR_RIGHT = 1 << 3;
    public static final int REAR_CENTER = 1 << 4;

    public static final int SEAT_UNKNOWN = 0;
    public static final int SEAT_EMPTY = 1;
    public static final int SEAT_BELTED = 2;
    public static final int SEAT_UNBELTED = 3;
    public static final int SEAT_OCCUPIED = 4;

    public final long version;

    public final Integer turnSignal;
    public final Boolean hazard;
    public final Float steeringDegrees;
    public final String gear;
    public final Integer driveMode;
    public final Float throttle;
    public final Float brake;
    public final Float speedKmh;
    public final Boolean autoHold;
    public final Boolean stockSurroundShown;
    public final Boolean aeb;
    public final Boolean forwardCollisionWarning;
    public final Boolean laneDepartureWarning;
    public final Boolean laneKeepingAid;
    public final Boolean blindSpotAssist;
    public final Boolean rearCollisionWarning;
    public final Integer doorsOpen;
    private final int seats;
    public final Boolean daytimeRunningLights;
    public final Boolean lowBeam;
    public final Boolean highBeam;
    public final Boolean fogLights;
    public final Boolean rearPositionLamps;
    public final Boolean stopLamps;
    public final Boolean reverseLamps;
    public final Boolean horn;
    public final Integer sentry;
    public final MirrorLamps mirrorLamps;
    public final Float odometerKm;
    public final Double latitude;
    public final Double longitude;
    public final Float positionAccuracy;
    public final Long positionAt;
    public final Float positionBearing;
    public final Readings readings;

    private VehicleState(Builder b) {
        this.version = b.version;
        this.turnSignal = b.turnSignal;
        this.hazard = b.hazard;
        this.steeringDegrees = b.steeringDegrees;
        this.gear = b.gear;
        this.driveMode = b.driveMode;
        this.throttle = b.throttle;
        this.brake = b.brake;
        this.speedKmh = b.speedKmh;
        this.autoHold = b.autoHold;
        this.stockSurroundShown = b.stockSurroundShown;
        this.aeb = b.aeb;
        this.forwardCollisionWarning = b.forwardCollisionWarning;
        this.laneDepartureWarning = b.laneDepartureWarning;
        this.laneKeepingAid = b.laneKeepingAid;
        this.blindSpotAssist = b.blindSpotAssist;
        this.rearCollisionWarning = b.rearCollisionWarning;
        this.doorsOpen = b.doorsOpen;
        this.seats = b.seats;
        this.daytimeRunningLights = b.daytimeRunningLights;
        this.lowBeam = b.lowBeam;
        this.highBeam = b.highBeam;
        this.fogLights = b.fogLights;
        this.rearPositionLamps = b.rearPositionLamps;
        this.stopLamps = b.stopLamps;
        this.reverseLamps = b.reverseLamps;
        this.horn = b.horn;
        this.sentry = b.sentry;
        this.mirrorLamps = b.mirrorLamps;
        this.odometerKm = b.odometerKm;
        this.latitude = b.latitude;
        this.longitude = b.longitude;
        this.positionAccuracy = b.positionAccuracy;
        this.positionAt = b.positionAt;
        this.positionBearing = b.positionBearing;
        this.readings = b.readings;
    }

    public static VehicleState empty() {
        return new Builder().build();
    }

    public Builder edit() {
        return new Builder(this);
    }

    public int seat(int bit) {
        return (seats >>> seatShift(bit)) & 7;
    }

    static int seatShift(int bit) {
        if (bit <= 0 || bit > REAR_CENTER || Integer.bitCount(bit) != 1) {
            throw new IllegalArgumentException("seat bit " + bit);
        }
        return 3 * Integer.numberOfTrailingZeros(bit);
    }

    public static final class Builder {
        private long version;
        private Integer turnSignal;
        private Boolean hazard;
        private Float steeringDegrees;
        private String gear;
        private Integer driveMode;
        private Float throttle;
        private Float brake;
        private Float speedKmh;
        private Boolean autoHold;
        private Boolean stockSurroundShown;
        private Boolean aeb;
        private Boolean forwardCollisionWarning;
        private Boolean laneDepartureWarning;
        private Boolean laneKeepingAid;
        private Boolean blindSpotAssist;
        private Boolean rearCollisionWarning;
        private Integer doorsOpen;
        private int seats;
        private Boolean daytimeRunningLights;
        private Boolean lowBeam;
        private Boolean highBeam;
        private Boolean fogLights;
        private Boolean rearPositionLamps;
        private Boolean stopLamps;
        private Boolean reverseLamps;
        private Boolean horn;
        private Integer sentry;
        private MirrorLamps mirrorLamps = MirrorLamps.UNKNOWN;
        private Float odometerKm;
        private Double latitude;
        private Double longitude;
        private Float positionAccuracy;
        private Long positionAt;
        private Float positionBearing;
        private Readings readings;

        public Builder() {
        }

        private Builder(VehicleState s) {
            version = s.version + 1;
            turnSignal = s.turnSignal;
            hazard = s.hazard;
            steeringDegrees = s.steeringDegrees;
            gear = s.gear;
            driveMode = s.driveMode;
            throttle = s.throttle;
            brake = s.brake;
            speedKmh = s.speedKmh;
            autoHold = s.autoHold;
            stockSurroundShown = s.stockSurroundShown;
            aeb = s.aeb;
            forwardCollisionWarning = s.forwardCollisionWarning;
            laneDepartureWarning = s.laneDepartureWarning;
            laneKeepingAid = s.laneKeepingAid;
            blindSpotAssist = s.blindSpotAssist;
            rearCollisionWarning = s.rearCollisionWarning;
            doorsOpen = s.doorsOpen;
            seats = s.seats;
            daytimeRunningLights = s.daytimeRunningLights;
            lowBeam = s.lowBeam;
            highBeam = s.highBeam;
            fogLights = s.fogLights;
            rearPositionLamps = s.rearPositionLamps;
            stopLamps = s.stopLamps;
            reverseLamps = s.reverseLamps;
            horn = s.horn;
            sentry = s.sentry;
            mirrorLamps = s.mirrorLamps;
            odometerKm = s.odometerKm;
            latitude = s.latitude;
            longitude = s.longitude;
            positionAccuracy = s.positionAccuracy;
            positionAt = s.positionAt;
            positionBearing = s.positionBearing;
            readings = s.readings;
        }

        public Builder turnSignal(Integer v) { turnSignal = v; return this; }
        public Builder hazard(Boolean v) { hazard = v; return this; }
        public Builder steeringDegrees(Float v) { steeringDegrees = v; return this; }
        public Builder gear(String v) { gear = v; return this; }
        public Builder driveMode(Integer v) { driveMode = v; return this; }
        public Builder throttle(Float v) { throttle = clamp01(v); return this; }
        public Builder brake(Float v) { brake = clamp01(v); return this; }
        public Builder speedKmh(Float v) { speedKmh = v; return this; }
        public Builder autoHold(Boolean v) { autoHold = v; return this; }
        public Builder stockSurroundShown(Boolean v) { stockSurroundShown = v; return this; }
        public Builder aeb(Boolean v) { aeb = v; return this; }
        public Builder forwardCollisionWarning(Boolean v) { forwardCollisionWarning = v; return this; }
        public Builder laneDepartureWarning(Boolean v) { laneDepartureWarning = v; return this; }
        public Builder laneKeepingAid(Boolean v) { laneKeepingAid = v; return this; }
        public Builder blindSpotAssist(Boolean v) { blindSpotAssist = v; return this; }
        public Builder rearCollisionWarning(Boolean v) { rearCollisionWarning = v; return this; }
        public Builder doorsOpen(Integer v) { doorsOpen = v; return this; }
        public Builder daytimeRunningLights(Boolean v) { daytimeRunningLights = v; return this; }
        public Builder lowBeam(Boolean v) { lowBeam = v; return this; }
        public Builder highBeam(Boolean v) { highBeam = v; return this; }
        public Builder fogLights(Boolean v) { fogLights = v; return this; }
        public Builder rearPositionLamps(Boolean v) { rearPositionLamps = v; return this; }
        public Builder stopLamps(Boolean v) { stopLamps = v; return this; }
        public Builder reverseLamps(Boolean v) { reverseLamps = v; return this; }
        public Builder horn(Boolean v) { horn = v; return this; }
        public Builder readings(Readings v) { readings = v; return this; }
        public Builder sentry(Integer v) { sentry = v; return this; }
        public Builder mirrorLamps(MirrorLamps v) { mirrorLamps = v == null ? MirrorLamps.UNKNOWN : v; return this; }
        public Builder odometerKm(Float v) { odometerKm = v; return this; }
        public Builder position(Double lat, Double lon) { return position(lat, lon, null, null); }

        public Builder position(Double lat, Double lon, Float accuracy, Long at) {
            return position(lat, lon, accuracy, at, null);
        }

        public Builder position(Double lat, Double lon, Float accuracy, Long at, Float bearing) {
            latitude = lat;
            longitude = lon;
            positionAccuracy = lat == null ? null : accuracy;
            positionAt = lat == null ? null : at;
            positionBearing = lat == null ? null : bearing;
            return this;
        }

        public Builder door(int bit, boolean open) {
            int mask = doorsOpen == null ? 0 : doorsOpen;
            doorsOpen = open ? (mask | bit) : (mask & ~bit);
            return this;
        }

        public Builder seat(int bit, int state) {
            if (state < SEAT_UNKNOWN || state > SEAT_OCCUPIED) {
                throw new IllegalArgumentException("seat state " + state);
            }
            int shift = seatShift(bit);
            seats = (seats & ~(7 << shift)) | (state << shift);
            return this;
        }

        public VehicleState build() {
            return new VehicleState(this);
        }

        private static Float clamp01(Float v) {
            if (v == null) {
                return null;
            }
            return Math.max(0f, Math.min(1f, v));
        }
    }
}
