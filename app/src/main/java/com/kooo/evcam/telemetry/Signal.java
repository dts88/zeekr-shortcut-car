/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import com.kooo.evcam.R;

public enum Signal {

    GEAR(Group.DRIVE, Kind.SENSOR_EVENT, 0x00200200, 0, R.string.vi_gear, Trust.CONFIRMED, Format.GEAR),
    DRIVE_MODE(Group.DRIVE, Kind.FUNCTION, 0x22010100, 0, R.string.vi_drive_mode, Trust.CONFIRMED, Format.DRIVE_MODE),
    POWER_FLOW(Group.DRIVE, Kind.FUNCTION, 0x24010100, 0, R.string.vi_power_flow, Trust.CONFIRMED, Format.POWER_FLOW),
    SPEED(Group.DRIVE, Kind.SENSOR_VALUE, 0x00100100, 0, R.string.vi_speed, Trust.CONFIRMED, Format.MPS),
    IGNITION(Group.DRIVE, Kind.FUNCTION, 0x20259000, 0, R.string.vi_ignition, Trust.CONFIRMED, Format.IGNITION),
    BRAKE_PEDAL(Group.DRIVE, Kind.FUNCTION, 0x20317A00, 0, R.string.vi_brake_pedal, Trust.CONFIRMED, Format.ON_OFF),
    BRAKE_DEPTH(Group.DRIVE, Kind.SENSOR_VALUE, 0x00101300, 0, R.string.vi_brake_depth, Trust.CONFIRMED, Format.BRAKE),
    THROTTLE_DEPTH(Group.DRIVE, Kind.SENSOR_VALUE, 0x00101400, 0, R.string.vi_throttle_depth, Trust.CONFIRMED, Format.PERCENT),
    STEERING(Group.DRIVE, Kind.SENSOR_VALUE, 0x00101000, 0, R.string.vi_steering, Trust.CONFIRMED, Format.DEGREES),
    AUTO_HOLD(Group.DRIVE, Kind.FUNCTION, 0x20060400, 0, R.string.vi_auto_hold, Trust.CONFIRMED, Format.ON_OFF),
    AUTO_HOLD_ACTIVE(Group.DRIVE, Kind.FUNCTION, 0x20320600, 0, R.string.vi_auto_hold_active, Trust.CONFIRMED, Format.ON_OFF),

    INDICATOR(Group.LAMPS, Kind.FUNCTION, 0x2A091500, 0, R.string.vi_indicator, Trust.CONFIRMED, Format.INDICATOR),
    INDICATOR_DISPLAY(Group.LAMPS, Kind.FUNCTION, 0x2A091400, 0, R.string.vi_indicator_display, Trust.CONFIRMED, Format.INDICATOR),
    TURN_LEFT(Group.LAMPS, Kind.FUNCTION, 0x21051100, 0, R.string.vi_turn_left, Trust.CONFIRMED, Format.ON_OFF),
    TURN_RIGHT(Group.LAMPS, Kind.FUNCTION, 0x21051200, 0, R.string.vi_turn_right, Trust.CONFIRMED, Format.ON_OFF),
    BLIND_SPOT_LEFT(Group.LAMPS, "ID_SETTING_FUNC_LCMA_INDCN_DATA", 0x1, R.string.vi_blind_spot_left),
    BLIND_SPOT_RIGHT(Group.LAMPS, "ID_SETTING_FUNC_LCMA_INDCN_DATA", 0x4, R.string.vi_blind_spot_right),
    DOOR_WARNING_LEFT(Group.LAMPS, "ID_ZEEKR_DOOROPENWARNLEINDCN_DATA", 0, R.string.vi_door_warning_left),
    DOOR_WARNING_RIGHT(Group.LAMPS, "ID_ZEEKR_DOOROPENWARNRIINDCN_DATA", 0, R.string.vi_door_warning_right),
    LOW_BEAM(Group.LAMPS, Kind.FUNCTION, 0x21050100, 0, R.string.vi_low_beam, Trust.CONFIRMED, Format.ON_OFF),
    HIGH_BEAM(Group.LAMPS, Kind.FUNCTION, 0x21050200, 0, R.string.vi_high_beam, Trust.CONFIRMED, Format.ON_OFF),
    HIGH_BEAM_FLASH(Group.LAMPS, Kind.FUNCTION, 0x2A091300, 0, R.string.vi_high_beam_flash, Trust.CONFIRMED, Format.ON_OFF),
    DRL(Group.LAMPS, Kind.FUNCTION, 0x21050900, 0, R.string.vi_drl, Trust.CONFIRMED, Format.ON_OFF),
    FRONT_FOG(Group.LAMPS, Kind.FUNCTION, 0x21050400, 0, R.string.vi_front_fog, Trust.UNVERIFIED, Format.ON_OFF),
    REAR_FOG(Group.LAMPS, Kind.FUNCTION, 0x21050500, 0, R.string.vi_rear_fog, Trust.CONFIRMED, Format.ON_OFF),
    FRONT_POSITION_LAMP(Group.LAMPS, Kind.FUNCTION, 0x21050800, 0, R.string.vi_front_position, Trust.CONFIRMED, Format.ON_OFF),
    REAR_POSITION_LAMP(Group.LAMPS, Kind.FUNCTION, 0x21050C00, 0, R.string.vi_rear_position, Trust.CONFIRMED, Format.ON_OFF),
    LIGHT_SWITCH(Group.LAMPS, Kind.FUNCTION, 0x20040E00, 0, R.string.vi_light_switch, Trust.CONFIRMED, Format.LIGHT_SWITCH),
    REVERSE_LAMP(Group.LAMPS, Kind.FUNCTION, 0x21050E00, 0, R.string.vi_reverse_lamp, Trust.CONFIRMED, Format.ON_OFF),
    STOP_LAMP(Group.LAMPS, Kind.FUNCTION, 0x21050D00, 0, R.string.vi_stop_lamp, Trust.CONFIRMED, Format.ON_OFF),

    DOOR_DRIVER(Group.BODY, Kind.FUNCTION_ZONE, 0x21020100, 0x1, R.string.vi_door_driver, Trust.CONFIRMED, Format.DOOR),
    DOOR_PASSENGER(Group.BODY, Kind.FUNCTION_ZONE, 0x21020100, 0x4, R.string.vi_door_passenger, Trust.CONFIRMED, Format.DOOR),
    DOOR_REAR_LEFT(Group.BODY, Kind.FUNCTION_ZONE, 0x21020100, 0x10, R.string.vi_door_rear_left, Trust.CONFIRMED, Format.DOOR),
    DOOR_REAR_RIGHT(Group.BODY, Kind.FUNCTION_ZONE, 0x21020100, 0x40, R.string.vi_door_rear_right, Trust.CONFIRMED, Format.DOOR),
    DOOR_FRUNK(Group.BODY, Kind.FUNCTION_ZONE, 0x21020100, 0x10000000, R.string.vi_door_frunk, Trust.CONFIRMED, Format.DOOR),
    DOOR_TRUNK(Group.BODY, Kind.FUNCTION_ZONE, 0x21020100, 0x20000000, R.string.vi_door_trunk, Trust.CONFIRMED, Format.DOOR),
    CHARGE_PORT(Group.BODY, Kind.FUNCTION, 0x21020500, 0, R.string.vi_charge_port, Trust.CONFIRMED, Format.DOOR),
    SUNROOF_SHADE(Group.BODY, Kind.FUNCTION_ZONE, 0x20080100, 0x8, R.string.vi_sunroof_shade, Trust.CONFIRMED, Format.RAW),
    BELT_DRIVER(Group.BODY, Kind.SENSOR_EVENT, 0x00201200, 0, R.string.vi_belt_driver, Trust.CONFIRMED, Format.BELT),
    BELT_PASSENGER(Group.BODY, Kind.SENSOR_EVENT, 0x00201300, 0, R.string.vi_belt_passenger, Trust.UNVERIFIED, Format.BELT),
    BELT_REAR_LEFT(Group.BODY, Kind.SENSOR_EVENT, 0x00201800, 0, R.string.vi_belt_rear_left, Trust.UNVERIFIED, Format.BELT),
    BELT_REAR_CENTER(Group.BODY, Kind.SENSOR_EVENT, 0x00201A00, 0, R.string.vi_belt_rear_center, Trust.UNVERIFIED, Format.BELT),
    BELT_REAR_RIGHT(Group.BODY, Kind.SENSOR_EVENT, 0x00201900, 0, R.string.vi_belt_rear_right, Trust.UNVERIFIED, Format.BELT),
    SEAT_DRIVER(Group.BODY, Kind.SENSOR_EVENT, 0x00203300, 0, R.string.vi_seat_driver, Trust.CONFIRMED, Format.SEAT),
    SEAT_PASSENGER(Group.BODY, Kind.SENSOR_EVENT, 0x00203400, 0, R.string.vi_seat_passenger, Trust.CONFIRMED, Format.SEAT),
    SEAT_REAR_LEFT(Group.BODY, Kind.FUNCTION_ZONE, 0x2D492100, 0x10, R.string.vi_seat_rear_left, Trust.PROVISIONAL,
            Format.SEAT),
    SEAT_REAR_CENTER(Group.BODY, Kind.FUNCTION_ZONE, 0x2D492100, 0x80, R.string.vi_seat_rear_center, Trust.PROVISIONAL,
            Format.SEAT),
    SEAT_REAR_RIGHT(Group.BODY, Kind.FUNCTION_ZONE, 0x2D492100, 0x40, R.string.vi_seat_rear_right, Trust.PROVISIONAL,
            Format.SEAT),
    MIRROR_DIP_DRIVER(Group.BODY, Kind.FUNCTION_ZONE, 0x2031EF00, 0x1, R.string.vi_mirror_dip_driver, Trust.CONFIRMED, Format.MIRROR_DIP),
    MIRROR_DIP_PASSENGER(Group.BODY, Kind.FUNCTION_ZONE, 0x2031EF00, 0x4, R.string.vi_mirror_dip_passenger, Trust.CONFIRMED, Format.MIRROR_DIP),

    STOCK_360(Group.STOCK, Kind.FUNCTION, 0x2031FE00, 0, R.string.vi_stock_360, Trust.CONFIRMED, Format.SHOWN),
    STOCK_POPUP(Group.STOCK, Kind.FUNCTION, 0x2031B200, 0, R.string.vi_stock_popup, Trust.CONFIRMED, Format.POPUP),
    PARK_ASSIST(Group.STOCK, Kind.FUNCTION, 0x23030100, 0, R.string.vi_park_assist, Trust.CONFIRMED, Format.ON_OFF),

    ODOMETER(Group.VEHICLE, Kind.SENSOR_VALUE, 0x00100700, 0, R.string.vi_odometer, Trust.CONFIRMED, Format.KM),
    BATTERY(Group.VEHICLE, Kind.SENSOR_VALUE, 0x00404000, 0, R.string.vi_battery, Trust.CONFIRMED, Format.PERCENT_RAW),
    RANGE(Group.VEHICLE, Kind.SENSOR_VALUE, 0x00100800, 0, R.string.vi_range, Trust.CONFIRMED, Format.KM),
    TEMP_OUTSIDE(Group.VEHICLE, Kind.SENSOR_VALUE, 0x00100B00, 0, R.string.vi_temp_outside, Trust.CONFIRMED, Format.CELSIUS),
    TEMP_INSIDE(Group.VEHICLE, Kind.SENSOR_VALUE, 0x00100C00, 0, R.string.vi_temp_inside, Trust.CONFIRMED, Format.CELSIUS),
    BATTERY_TEMP(Group.VEHICLE, Kind.SENSOR_VALUE, 0x00102A00, 0, R.string.vi_battery_temp, Trust.CONFIRMED, Format.CELSIUS),
    DAY_NIGHT(Group.VEHICLE, Kind.SENSOR_EVENT, 0x00201000, 0, R.string.vi_day_night, Trust.CONFIRMED, Format.DAY_NIGHT),
    SENTRY_MODE(Group.VEHICLE, Kind.FUNCTION, 0x20240100, 0, R.string.vi_sentry_mode, Trust.PROVISIONAL, Format.SENTRY),
    SCREEN_POWER_EVENT(Group.VEHICLE, Kind.FUNCTION, 0x20290300, 0, R.string.vi_screen_power_event, Trust.PROVISIONAL,
            Format.SCREEN),

    AEB(Group.ASSIST, Kind.FUNCTION, 0x20070E00, 0, R.string.vi_aeb, Trust.CONFIRMED, Format.ON_OFF),
    FCW(Group.ASSIST, Kind.FUNCTION, 0x200E0200, 0, R.string.vi_fcw, Trust.CONFIRMED, Format.LEVEL),
    LDW(Group.ASSIST, Kind.FUNCTION, 0x28084100, 0, R.string.vi_ldw, Trust.UNVERIFIED, Format.ON_OFF),
    LKA(Group.ASSIST, Kind.FUNCTION, 0x20070100, 0, R.string.vi_lka, Trust.CONFIRMED, Format.ON_OFF),
    RCW(Group.ASSIST, Kind.FUNCTION, 0x20071000, 0, R.string.vi_rcw, Trust.CONFIRMED, Format.ON_OFF),
    LANE_CHANGE_ASSIST(Group.ASSIST, Kind.FUNCTION, 0x20070300, 0, R.string.vi_lane_change_assist, Trust.CONFIRMED, Format.ON_OFF),
    AUTO_LANE_CHANGE(Group.ASSIST, Kind.FUNCTION, 0x28040100, 0, R.string.vi_auto_lane_change, Trust.CONFIRMED, Format.ON_OFF),
    DOOR_OPEN_WARNING(Group.ASSIST, Kind.FUNCTION, 0x20120100, 0, R.string.vi_door_open_warning, Trust.CONFIRMED, Format.ON_OFF),
    LCC(Group.ASSIST, Kind.FUNCTION, 0x28085B00, 0, R.string.vi_lcc, Trust.UNVERIFIED, Format.ON_OFF);

    public enum Trust {
        CONFIRMED,
        PROVISIONAL,
        UNVERIFIED
    }

    public enum Kind {
        FUNCTION,
        FUNCTION_ZONE,
        SENSOR_EVENT,
        SENSOR_VALUE,
        SETTING
    }

    public enum Group {
        DRIVE(R.string.vi_group_drive),
        LAMPS(R.string.vi_group_lamps),
        BODY(R.string.vi_group_body),
        STOCK(R.string.vi_group_stock),
        VEHICLE(R.string.vi_group_vehicle),
        ASSIST(R.string.vi_group_assist);

        public final int labelRes;

        Group(int labelRes) {
            this.labelRes = labelRes;
        }
    }

    public enum Format {
        ON_OFF,
        LEVEL,
        LIGHT_SWITCH,
        DOOR,
        BELT,
        SEAT,
        SHOWN,
        POPUP,
        MIRROR_DIP,
        DAY_NIGHT,
        SENTRY,
        SCREEN,
        INDICATOR,
        IGNITION,
        GEAR,
        DRIVE_MODE,
        POWER_FLOW,
        RAW,
        MPS,
        KMH, KM, PERCENT, PERCENT_RAW, DEGREES, CELSIUS,
        BRAKE
    }

    public static final float STEERING_DEGREES_PER_UNIT = (float) (-180.0 / Math.PI);

    public static final float BRAKE_FULL = 44f;

    public static final int LIGHT_SWITCH_POSITION = 0x20040E01;
    public static final int LIGHT_SWITCH_LOW_BEAM = 0x20040E02;
    public static final int LIGHT_SWITCH_AUTO = 0x20040E03;

    public static final int MIRROR_NORMAL = 1;
    public static final int MIRROR_DOWN = 2;
    public static final int MIRROR_RETURNING = 3;
    public static final int MIRROR_TILTING = 4;

    public static final int DAY = 0x00201001;
    public static final int NIGHT = 0x00201002;

    public static final int DRIVE_MODE_COMFORT = 0x22010101;
    public static final int DRIVE_MODE_STANDARD = 0x22010102;
    public static final int DRIVE_MODE_SPORT = 0x22010103;
    public static final int DRIVE_MODE_SNOW = 0x22010109;

    public static final int POWER_FLOW_DRIVE = 0x24010113;
    public static final int POWER_FLOW_IDLE = 0x24010114;
    public static final int POWER_FLOW_REGEN = 0x24010115;
    public static final int POWER_FLOW_NOT_READY = 0;

    public static final int IGNITION_ACC = 0x00200104;
    public static final int IGNITION_ON = 0x00200105;
    public static final int IGNITION_DRIVING = 0x00200107;

    public final Group group;
    public final Kind kind;
    public final int id;
    public final int zone;
    public final int labelRes;
    public final Trust trust;
    public final Format format;
    public final String property;

    Signal(Group group, Kind kind, int id, int zone, int labelRes, Trust trust, Format format) {
        this(group, kind, id, zone, labelRes, trust, format, null);
    }

    Signal(Group group, String property, int zone, int labelRes) {
        this(group, Kind.SETTING, 0, zone, labelRes, Trust.PROVISIONAL, Format.ON_OFF, property);
    }

    Signal(Group group, Kind kind, int id, int zone, int labelRes, Trust trust, Format format, String property) {
        this.group = group;
        this.kind = kind;
        this.id = id;
        this.zone = zone;
        this.labelRes = labelRes;
        this.trust = trust;
        this.format = format;
        this.property = property;
    }

    public boolean usable() {
        return trust != Trust.UNVERIFIED;
    }

    public boolean viaCarInterface() {
        return kind != Kind.SETTING;
    }

    public boolean isSensor() {
        return kind == Kind.SENSOR_EVENT || kind == Kind.SENSOR_VALUE;
    }

    public boolean isFloat() {
        return kind == Kind.SENSOR_VALUE;
    }

    public boolean readWhileParked() {
        switch (this) {
            case SCREEN_POWER_EVENT:
            case IGNITION:
            case DOOR_DRIVER:
            case DOOR_PASSENGER:
            case DOOR_REAR_LEFT:
            case DOOR_REAR_RIGHT:
            case SEAT_DRIVER:
            case SENTRY_MODE:
            case GEAR:
                return true;
            default:
                return false;
        }
    }

    public Object decode(Object raw) {
        if (raw == null) {
            return null;
        }
        if (format == Format.BRAKE) {
            Float depth = raw instanceof Number ? floatOrNull(((Number) raw).floatValue()) : null;
            return depth == null ? null : depth / BRAKE_FULL * 100f;
        }
        if (format == Format.DEGREES) {
            Float units = raw instanceof Number ? floatOrNull(((Number) raw).floatValue()) : null;
            return units == null ? null : units * STEERING_DEGREES_PER_UNIT;
        }
        if (format == Format.MPS) {
            Float mps = raw instanceof Number ? floatOrNull(((Number) raw).floatValue()) : null;
            return mps == null ? null : mps * 3.6f;
        }
        if (format == Format.KMH || format == Format.KM || format == Format.PERCENT
                || format == Format.PERCENT_RAW || format == Format.DEGREES || format == Format.CELSIUS) {
            return raw instanceof Number ? floatOrNull(((Number) raw).floatValue()) : null;
        }
        if (!(raw instanceof Number)) {
            return null;
        }
        Integer v = intOrNull(((Number) raw).intValue());
        if (v == null) {
            return null;
        }
        switch (format) {
            case ON_OFF:
            case DOOR:
                return onOff(v);
            case BELT:
                return onOff(v);
            case SEAT:
                switch (v & 0xFF) {
                    case 1: return Boolean.FALSE;
                    case 2: return Boolean.TRUE;
                    default: return null;
                }
            case SHOWN:
                return v == 1 ? Boolean.TRUE : (v == 2 || v == 0 ? Boolean.FALSE : null);
            case POPUP:
            case SCREEN:
                return onOff(v);
            case MIRROR_DIP:
                return v >= MIRROR_NORMAL && v <= MIRROR_TILTING ? v : null;
            case DAY_NIGHT:
                return v == DAY || v == NIGHT ? v : null;
            case SENTRY:
                return v >= Sentry.OFF && v <= Sentry.ALARM ? v : null;
            case INDICATOR:
                return v >= 0 && v <= 3 ? v : null;
            case LEVEL:
                return v != 0;
            case IGNITION:
            case LIGHT_SWITCH:
            case DRIVE_MODE:
            case POWER_FLOW:
            case RAW:
                return v;
            case GEAR:
                return gearLetter(v);
            default:
                return null;
        }
    }

    static Integer intOrNull(int v) {
        if (v == 255 || v == 254 || v == 253 || v == -1 || v == -65535) {
            return null;
        }
        return v;
    }

    static Float floatOrNull(float v) {
        if (Float.isNaN(v) || v == 255f || v == -65535f) {
            return null;
        }
        if (v != 0f && Math.abs(v) < 1e-6f) {
            return null;
        }
        return v;
    }

    static Boolean onOff(Integer v) {
        if (v == null) {
            return null;
        }
        if (v == 0) {
            return Boolean.FALSE;
        }
        if (v == 1) {
            return Boolean.TRUE;
        }
        return null;
    }

    static String gearLetter(int event) {
        switch (event) {
            case 0x00200230: return "P";
            case 0x00200240: return "R";
            case 0x00200210: return "N";
            case 0x00200220: return "D";
            default: return null;
        }
    }
}
