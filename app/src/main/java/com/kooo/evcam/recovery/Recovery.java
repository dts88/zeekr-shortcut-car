/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.recovery;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.MainActivity;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.overlay.OverlayCoordinator;

public final class Recovery {

    private static final String TAG = "Recovery";
    public static final String EXTRA_SILENT = "from_service_restart";
    public static final String EXTRA_RETURNS = "returns_to_background";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static String lastSummary = "";

    private Recovery() {
    }

    public static void restore(Context context, String why) {
        MAIN.post(() -> com.kooo.evcam.screen.ScreenState.whenKnown(() -> {
            try {
                restoreNow(context, why);
            } catch (Throwable t) {
                AppLog.w(TAG, "restore failed (" + why + "): " + t);
            }
        }));
    }

    public static void bringBackUiAfterScreenOn(Context context) {
        try {
            AppConfig config = new AppConfig(context);
            if (!config.didUiLeaveForScreenOff() || UserExit.isExited(context)) {
                return;
            }
            config.setUiLeftForScreenOff(false);
            if (com.kooo.evcam.camera.StallWatch.isForeground()) {
                return;
            }
            boolean alive = mainScreenAlive();
            Intent intent = new Intent(context, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                    | (alive ? Intent.FLAG_ACTIVITY_SINGLE_TOP : 0));
            if (!alive) {
                intent.putExtra("restored_by_app", true);
            }
            context.startActivity(intent);
            broughtUpAtMs = SystemClock.elapsedRealtime();
            BlackBox.noteImportant("亮屏：把因熄屏退下去的主界面接回前台（" + (alive ? "界面还在" : "重新起一个") + "）");
        } catch (Exception e) {
            AppLog.w(TAG, "bringBackUiAfterScreenOn failed: " + e);
        }
    }

    private static long broughtUpAtMs;
    private static final long BRING_UP_DEDUPE_MS = 5_000L;

    public static void bringUpMainForRecording(Context context, String where) {
        if (UserExit.isExited(context)) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (broughtUpAtMs != 0 && now - broughtUpAtMs < BRING_UP_DEDUPE_MS) {
            return;
        }
        broughtUpAtMs = now;
        try {
            if (new AppConfig(context).didUiLeaveForScreenOff()) {
                bringBackUiAfterScreenOn(context);
            } else {
                launchMainBriefly(context);
            }
        } catch (RuntimeException e) {
            AppLog.w(TAG, "bringUpMainForRecording failed: " + e);
            return;
        }
        BlackBox.noteImportant("要用相机（" + where + "）：现在用不了（主界面不在前、前台服务是后台起的），"
                + "先拉起主界面，等它起来再开相机");
    }

    private static void launchMainBriefly(Context context) {
        boolean alive = mainScreenAlive();
        Intent main = new Intent(context, MainActivity.class);
        main.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                | (alive ? Intent.FLAG_ACTIVITY_SINGLE_TOP : 0));
        main.putExtra(EXTRA_RETURNS, true);
        main.putExtra(EXTRA_SILENT, true);
        context.startActivity(main);
    }

    private static boolean mainScreenAlive() {
        MainActivity main = MainActivity.getInstance();
        return main != null && !main.isFinishing();
    }

    private static void restoreNow(Context context, String why) {
        if (UserExit.isExited(context)) {
            return;
        }
        if (com.kooo.evcam.screen.ScreenState.dark()) {
            BlackBox.count("restore-skipped-dark");
            return;
        }
        bringBackUiAfterScreenOn(context);
        AppConfig config = new AppConfig(context);
        if (!config.isAutoStartOnBoot()) {
            BlackBox.count("restore-skipped-switch-off");
            return;
        }
        CameraKeeper keeper = CameraKeeper.get(context);
        keeper.ensureForegroundService("restore " + why);
        StringBuilder did = new StringBuilder();
        if (OverlayCoordinator.canShowOverlay(context)) {
            OverlayCoordinator.restoreOnLaunch(context);
            did.append("overlays");
        }

        keeper.appRestored(why);

        String summary = did.length() == 0 ? "nothing" : did.toString();
        if (!summary.equals(lastSummary)) {
            lastSummary = summary;
            BlackBox.noteImportant("恢复（" + why + "）：" + summary + "；录像 " + keeper.describe()
                    + " 主界面在=" + (MainActivity.getInstance() != null));
        }
    }
}
