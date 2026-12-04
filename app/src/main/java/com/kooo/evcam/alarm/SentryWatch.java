/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm;

public final class SentryWatch {

    public static final int SENTRY_ARMED = 2;
    public static final int SENTRY_ALERT = 3;
    public static final int SENTRY_ALARM = 4;

    public enum Trigger {
        ALERT,
        ALARM
    }

    private Integer sentry;

    public void reset() {
        sentry = null;
    }

    public Trigger update(Integer sentryReading) {
        if (sentryReading == null || sentryReading.equals(sentry)) {
            return null;
        }
        sentry = sentryReading;
        if (sentryReading == SENTRY_ALERT) {
            return Trigger.ALERT;
        }
        return sentryReading == SENTRY_ALARM ? Trigger.ALARM : null;
    }

    public Integer reading() {
        return sentry;
    }

    public boolean armed() {
        return sentry != null && (sentry == SENTRY_ARMED || sentry == SENTRY_ALERT || sentry == SENTRY_ALARM);
    }
}
