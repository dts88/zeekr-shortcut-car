/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;

public final class SpeedLimitNotice {

    private static final String TAG = "SpeedLimitNotice";
    static final String FILE = "notices";
    static final String KEY = "speed_limit";

    private SpeedLimitNotice() {
    }

    public static boolean due(Context context, AppConfig config) {
        return !shown(context) && !config.needsSetup() && !config.isSpeedLimitOnButton();
    }

    static boolean shown(Context context) {
        return prefs(context).getBoolean(KEY, false);
    }

    private static void markShown(Context context) {
        prefs(context).edit().putBoolean(KEY, true).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static AlertDialog show(Activity activity, Runnable openSettings) {
        Context app = activity.getApplicationContext();
        AppLog.d(TAG, "弹出限速的提示");
        return CamDialogs.show(new MaterialAlertDialogBuilder(activity, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.set_speed_limit_title)
                .setMessage(R.string.notice_speed_limit_msg)
                .setPositiveButton(R.string.action_open_settings, (dialog, which) -> {
                    markShown(app);
                    AppLog.d(TAG, "限速的提示：打开设置");
                    openSettings.run();
                })
                .setNegativeButton(R.string.action_got_it, (dialog, which) -> {
                    markShown(app);
                    AppLog.d(TAG, "限速的提示：知道了");
                })
                .setOnCancelListener(dialog -> {
                    markShown(app);
                    AppLog.d(TAG, "限速的提示：返回键");
                }));
    }
}
