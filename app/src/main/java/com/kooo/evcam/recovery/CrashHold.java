/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.recovery;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;

public final class CrashHold {

    private static final String TAG = "CrashHold";
    static final int MAX = 2;

    private static final String PREFS = "crash_hold";
    private static final String KEY_COUNT = "crashes_in_a_row";
    private static final String KEY_LAST_RUN_CRASHED = "last_run_crashed";

    private static volatile boolean noted;

    private CrashHold() {
    }

    static boolean holds(int crashesInARow) {
        return crashesInARow >= MAX;
    }

    static int inARow(boolean lastRunCrashed, int stored) {
        return lastRunCrashed ? Math.max(stored, 0) : 0;
    }

    public static void noteCrash(Context context) {
        if (context == null || noted) {
            return;
        }
        noted = true;
        try {
            SharedPreferences p = prefs(context);
            p.edit().putInt(KEY_COUNT, p.getInt(KEY_COUNT, 0) + 1).putBoolean(KEY_LAST_RUN_CRASHED, true).commit();
        } catch (RuntimeException ignored) {
        }
    }

    public static boolean atProcessStart(Context context) {
        final Context app = context.getApplicationContext();
        int n;
        try {
            SharedPreferences p = prefs(app);
            n = inARow(p.getBoolean(KEY_LAST_RUN_CRASHED, false), p.getInt(KEY_COUNT, 0));
            p.edit().putInt(KEY_COUNT, n).putBoolean(KEY_LAST_RUN_CRASHED, false).apply();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "crash count unreadable: " + e);
            return false;
        }
        if (holds(n)) {
            if (!UserExit.isExited(app)) {
                UserExit.markHeldAfterCrashes(app, n);
            }
            return true;
        }
        if (n > 0) {
            BlackBox.noteImportant("上一次运行是崩溃结束的（连着 " + n + " 次）：这一次再崩，就不再自动回来");
        }
        return false;
    }

    public static void reset(Context context) {
        try {
            SharedPreferences p = prefs(context);
            if (p.getInt(KEY_COUNT, 0) != 0 || p.getBoolean(KEY_LAST_RUN_CRASHED, false)) {
                p.edit().remove(KEY_COUNT).remove(KEY_LAST_RUN_CRASHED).apply();
                AppLog.i(TAG, "crash count cleared");
            }
        } catch (RuntimeException e) {
            AppLog.w(TAG, "reset failed: " + e);
        }
    }

    public static int count(Context context) {
        try {
            return prefs(context).getInt(KEY_COUNT, 0);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
