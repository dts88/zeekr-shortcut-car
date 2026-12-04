/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.ntfy;

public final class NtfyRisk {

    public static final String WARNING_VERSION = "1";

    private NtfyRisk() {
    }

    public static String ackFor(String topic) {
        String value = topic == null ? "" : topic.trim();
        if (value.isEmpty()) {
            return "";
        }
        String tail = value.length() <= 8 ? value : value.substring(value.length() - 8);
        return WARNING_VERSION + "|" + tail;
    }

    public static boolean accepted(String topic, String stored) {
        String expected = ackFor(topic);
        return !expected.isEmpty() && expected.equals(stored == null ? "" : stored.trim());
    }
}
