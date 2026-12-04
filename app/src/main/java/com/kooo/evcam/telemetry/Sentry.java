/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

public final class Sentry {

    public static final int OFF = 0;
    public static final int ON = 1;
    public static final int ARMED = 2;
    public static final int ALERT = 3;
    public static final int ALARM = 4;

    private Sentry() {
    }

    public static Integer forDecisions(Integer reading) {
        return reading != null && reading > ARMED ? null : reading;
    }

    public static boolean triggered(Integer reading) {
        return reading != null && (reading == ALERT || reading == ALARM);
    }

    public static String token(Integer reading) {
        if (reading == null) {
            return "?";
        }
        switch (reading) {
            case OFF:
                return "off";
            case ON:
                return "on";
            case ARMED:
                return "armed";
            case ALERT:
                return "alert";
            case ALARM:
                return "alarm";
            default:
                return String.valueOf(reading);
        }
    }
}
