/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

public final class LicensePlate {

    public static final int MAX_LENGTH = 10;

    public static final int INFO_BAR_DIGITS = 4;

    private LicensePlate() {
    }

    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < MAX_LENGTH; i++) {
            char c = Character.toUpperCase(raw.charAt(i));
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static boolean isUsable(String raw) {
        return !sanitize(raw).isEmpty();
    }

    public static String infoBarDigits(String plate) {
        if (plate == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < plate.length(); i++) {
            char c = plate.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(c);
            }
        }
        return sb.length() > INFO_BAR_DIGITS ? sb.substring(sb.length() - INFO_BAR_DIGITS) : sb.toString();
    }
}
