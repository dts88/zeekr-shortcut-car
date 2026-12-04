/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.content.SharedPreferences;

public final class DeveloperMode {

    private static final String PASSWORD = "6651";
    private static final String PREFS = "developer_mode";
    private static final String KEY_UNLOCKED = "unlocked";

    private static volatile boolean unlocked;
    private static volatile boolean loaded;

    private DeveloperMode() {
    }

    public static void init(Context context) {
        if (loaded || context == null) {
            return;
        }
        unlocked = prefs(context).getBoolean(KEY_UNLOCKED, false);
        loaded = true;
    }

    public static boolean isUnlocked() {
        return unlocked;
    }

    public static boolean unlock(Context context, String password) {
        if (!isPassword(password)) {
            return false;
        }
        set(context, true);
        return true;
    }

    static boolean isPassword(String password) {
        return PASSWORD.equals(password);
    }

    public static void lock(Context context) {
        set(context, false);
    }

    private static void set(Context context, boolean value) {
        unlocked = value;
        loaded = true;
        prefs(context).edit().putBoolean(KEY_UNLOCKED, value).apply();
        com.kooo.evcam.blackbox.BlackBox.noteImportant(value ? "开发者模式：打开" : "开发者模式：关闭");
        com.kooo.evcam.telemetry.Telemetry.get().selectionChanged();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
