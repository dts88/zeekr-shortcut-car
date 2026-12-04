/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import com.kooo.evcam.telemetry.Signal;

import java.util.Locale;

public final class VehicleScreen {

    static final int IGNITION_LOW_MIN = 0x00200100;

    private VehicleScreen() {
    }

    static Boolean ignitionLow(Integer ignition) {
        if (ignition == null) {
            return null;
        }
        int code = ignition;
        if (code >= IGNITION_LOW_MIN && code <= Signal.IGNITION_ACC) {
            return Boolean.TRUE;
        }
        if (code == Signal.IGNITION_ON || code == Signal.IGNITION_DRIVING) {
            return Boolean.FALSE;
        }
        return null;
    }

    public static Boolean whileLit(Boolean screenPowerEvent, Integer ignition) {
        Boolean low = ignitionLow(ignition);
        if (screenPowerEvent != null && low != null) {
            return screenPowerEvent && low;
        }
        if (screenPowerEvent != null) {
            return screenPowerEvent;
        }
        return low;
    }

    public static boolean becomesLit(Boolean screenPowerEvent, Integer ignition, boolean door, boolean touch,
                                     boolean seat) {
        Boolean low = ignitionLow(ignition);
        if (Boolean.FALSE.equals(low)) {
            return door || touch || seat;
        }
        return low == null && touch && !Boolean.TRUE.equals(screenPowerEvent);
    }

    static boolean unpoweredLit(Boolean screenPowerEvent, Integer ignition) {
        return Boolean.FALSE.equals(screenPowerEvent) && Boolean.TRUE.equals(ignitionLow(ignition));
    }

    public static String eventText(Boolean event) {
        return event == null ? "?" : event ? "1" : "0";
    }

    public static String ignitionText(Integer ignition) {
        if (ignition == null) {
            return "?";
        }
        int code = ignition;
        if (code == Signal.IGNITION_ACC) {
            return "ACC";
        }
        if (code == Signal.IGNITION_ON) {
            return "ON";
        }
        if (code == Signal.IGNITION_DRIVING) {
            return "DRIVING";
        }
        if (code >= -0xFFFF && code <= 0xFFFF) {
            return String.valueOf(code);
        }
        return String.format(Locale.US, "0x%08X", code);
    }

    static String change(String before, String after) {
        return before.equals(after) ? "=" + after : " " + before + " → " + after;
    }
}
