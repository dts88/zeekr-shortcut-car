/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.blackbox.BlackBox;

public final class UserExit {

    private static final String PREFS = "user_exit";
    private static final String KEY_EXITED_AT = "exited_at";
    private static final String KEY_EXITED_BOOT_AT = "exited_boot_at";
    private static final long SAME_BOOT_TOLERANCE_MS = 60_000L;

    private UserExit() {
    }

    public static void markExited(Context context) {
        prefs(context).edit().putLong(KEY_EXITED_AT, System.currentTimeMillis())
                .putLong(KEY_EXITED_BOOT_AT, bootAt()).commit();
        KeepAliveManager.stopKeepAliveWork(context);
        BlackBox.noteImportant("用户退出：暂停自启动，已取消保活任务，直到真正开机或手动打开");
    }

    public static void markHeldAfterCrashes(Context context, int crashes) {
        prefs(context).edit().putLong(KEY_EXITED_AT, System.currentTimeMillis())
                .putLong(KEY_EXITED_BOOT_AT, bootAt()).commit();
        KeepAliveManager.stopKeepAliveWork(context);
        BlackBox.noteImportant("连着崩溃 " + crashes + " 次：不再自动回来，已取消周期任务，直到人自己点开或者真正开机");
    }

    public static boolean isExited(Context context) {
        return context != null && prefs(context).getLong(KEY_EXITED_AT, 0L) != 0L;
    }

    public static void clear(Context context, String why) {
        if (!isExited(context)) {
            return;
        }
        prefs(context).edit().remove(KEY_EXITED_AT).apply();
        BlackBox.noteImportant("恢复自启动：" + why);
        com.kooo.evcam.recovery.CrashHold.reset(context);
        com.kooo.evcam.camera.CameraKeeper.exitCleared();
        com.kooo.evcam.button.SmartButtons buttons = com.kooo.evcam.button.SmartButtons.get();
        if (buttons != null) {
            buttons.resumeAfterExit();
        }
        com.kooo.evcam.alarm.SentryAlerts.settingsChanged(context);
        com.kooo.evcam.automation.Automations.resumeAfterExit();
    }

    public static boolean blocks(Context context, String who) {
        if (!isExited(context)) {
            return false;
        }
        if (rebootedSinceExit(context)) {
            clear(context, "reboot (" + who + ")");
            return false;
        }
        return true;
    }

    private static boolean rebootedSinceExit(Context context) {
        long exitedBootAt = prefs(context).getLong(KEY_EXITED_BOOT_AT, 0L);
        return exitedBootAt == 0L || Math.abs(bootAt() - exitedBootAt) > SAME_BOOT_TOLERANCE_MS;
    }

    private static long bootAt() {
        return System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
