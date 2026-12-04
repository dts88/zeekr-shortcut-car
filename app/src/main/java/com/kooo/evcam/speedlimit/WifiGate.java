/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.speedlimit;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class WifiGate {

    public enum Kind { WIFI, MOBILE, UNCONFIRMED, UNKNOWN }

    static final String TRACE_URL = "https://zeekr.autos/cdn-cgi/trace";

    private static final String PREFS = "speed_limit_network";
    private static final String KEY_MOBILE = "mobile";
    private static final String KEY_WIFI = "wifi";

    public static final class Result {
        public final Kind kind;
        public final String prefix;

        Result(Kind kind, String prefix) {
            this.kind = kind;
            this.prefix = prefix;
        }
    }

    private final SharedPreferences prefs;

    public WifiGate(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public Result judge(String prefix) {
        return new Result(decide(prefix, mobile(), wifi()), prefix);
    }

    public void teach(String prefix, boolean isWifi) {
        if (prefix == null) {
            return;
        }
        Set<String> mobile = new HashSet<>(prefs.getStringSet(KEY_MOBILE, Collections.emptySet()));
        Set<String> wifi = new HashSet<>(prefs.getStringSet(KEY_WIFI, Collections.emptySet()));
        if (isWifi) {
            wifi.add(prefix);
            mobile.remove(prefix);
        } else {
            mobile.add(prefix);
            wifi.remove(prefix);
        }
        prefs.edit().putStringSet(KEY_MOBILE, mobile).putStringSet(KEY_WIFI, wifi).apply();
    }

    private Set<String> mobile() {
        return new HashSet<>(prefs.getStringSet(KEY_MOBILE, Collections.emptySet()));
    }

    private Set<String> wifi() {
        return new HashSet<>(prefs.getStringSet(KEY_WIFI, Collections.emptySet()));
    }

    static Kind decide(String prefix, Set<String> mobile, Set<String> wifi) {
        if (prefix == null) {
            return Kind.UNKNOWN;
        }
        if (wifi.contains(prefix)) {
            return Kind.WIFI;
        }
        return mobile.contains(prefix) ? Kind.MOBILE : Kind.UNCONFIRMED;
    }

    static String prefixOf(String trace) {
        if (trace == null) {
            return null;
        }
        for (String line : trace.split("\n")) {
            String l = line.trim();
            if (!l.startsWith("ip=")) {
                continue;
            }
            String ip = l.substring(3).trim().toLowerCase(Locale.ROOT);
            if (ip.matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")) {
                String[] parts = ip.split("\\.");
                for (String p : parts) {
                    if (Integer.parseInt(p) > 255) {
                        return null;
                    }
                }
                return parts[0] + "." + parts[1];
            }
            if (ip.matches("[0-9a-f:]+") && ip.indexOf(':') > 0) {
                String[] groups = ip.split(":", -1);
                if (groups.length >= 3 && !groups[0].isEmpty() && !groups[1].isEmpty()) {
                    return groups[0] + ":" + groups[1];
                }
            }
            return null;
        }
        return null;
    }
}
