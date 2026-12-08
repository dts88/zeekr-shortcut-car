/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import java.util.Locale;

final class DarkScreenProbes {

    static final int MAX_LINES_PER_WINDOW = 8;
    static final long WINDOW_MS = 5 * 60_000L;

    static final int[] IDS = {
            0x20316800,
            0x20316900,
            0x2032A800,
            0x21100100,
            0x20240B00,
            0x20240A00
    };

    static final String[] NAMES = {
            "screen_dis_power_event",
            "screen_hud_power_event",
            "power_mode_state",
            "bcm_power_onoff",
            "dcdc_actvd",
            "hv_sys_rly_sts"
    };

    static final Signal[] WATCHED = {
            Signal.SCREEN_POWER_EVENT,
            Signal.IGNITION,
            Signal.GEAR,
            Signal.SENTRY_MODE,
            Signal.DOOR_DRIVER,
            Signal.DOOR_PASSENGER,
            Signal.DOOR_REAR_LEFT,
            Signal.DOOR_REAR_RIGHT,
            Signal.DOOR_TRUNK,
            Signal.DOOR_FRUNK,
            Signal.SEAT_DRIVER,
            Signal.BELT_DRIVER
    };

    static final Signal[] RAW_WATCHED = {
            Signal.STOCK_360,
            Signal.STOCK_POPUP,
            Signal.PARK_ASSIST
    };

    private DarkScreenProbes() {
    }

    static boolean watchesRaw(Signal s) {
        for (Signal w : RAW_WATCHED) {
            if (w == s) {
                return true;
            }
        }
        return false;
    }

    static final String STATUS = ".status";

    static String name(int index, int zone) {
        return zone == 0 ? NAMES[index] : NAMES[index] + "@0x" + Integer.toHexString(zone);
    }

    static String status(Object value) {
        return value == null ? "?" : String.valueOf(value);
    }

    static int indexOf(int id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i] == id) {
                return i;
            }
        }
        return -1;
    }

    static boolean watches(Signal s) {
        for (Signal w : WATCHED) {
            if (w == s) {
                return true;
            }
        }
        return false;
    }

    static String key(Signal s) {
        return s.name().toLowerCase(Locale.US);
    }

    static String raw(Object value) {
        if (!(value instanceof Number)) {
            return "?";
        }
        int v = ((Number) value).intValue();
        if (v >= -0xFFFF && v <= 0xFFFF) {
            return String.valueOf(v);
        }
        return String.format(Locale.US, "0x%08X", v);
    }

    static String text(Signal s, Object decoded) {
        if (decoded == null) {
            return "?";
        }
        switch (s.format) {
            case SCREEN:
                return Boolean.TRUE.equals(decoded) ? "1" : "0";
            case GEAR:
                return String.valueOf(decoded);
            case IGNITION: {
                int code = decoded instanceof Integer ? (Integer) decoded : 0;
                if (code == Signal.IGNITION_ACC) {
                    return "ACC";
                }
                if (code == Signal.IGNITION_ON) {
                    return "ON";
                }
                if (code == Signal.IGNITION_DRIVING) {
                    return "DRIVING";
                }
                return raw(decoded);
            }
            case SENTRY:
                return decoded instanceof Integer ? Sentry.token((Integer) decoded) : String.valueOf(decoded);
            case DOOR:
                return Boolean.TRUE.equals(decoded) ? "open" : "closed";
            case SEAT:
                return Boolean.TRUE.equals(decoded) ? "occupied" : "empty";
            case BELT:
                return Boolean.TRUE.equals(decoded) ? "buckled" : "unbuckled";
            default:
                return String.valueOf(decoded);
        }
    }
}
