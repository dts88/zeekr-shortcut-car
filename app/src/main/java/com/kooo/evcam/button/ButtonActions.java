/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.content.Context;
import android.os.SystemClock;
import android.widget.Toast;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.overlay.QuickActions;
import com.kooo.evcam.sound.DriveSound;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;

public final class ButtonActions {

    private static final String TAG = "ButtonActions";

    static final long DRIVE_TARGET_MS = 2000L;
    static final int MAX_STEPS = 10;

    private static int driveTarget;
    private static long driveTargetAt;

    private ButtonActions() {
    }

    public static void perform(Context app, ButtonAction action, CameraKeeper.Why why) {
        perform(app, action, why, 1);
    }

    public static void perform(Context app, ButtonAction action, CameraKeeper.Why why, int steps) {
        com.kooo.evcam.screen.ScreenState.userActed(why == CameraKeeper.Why.FLOATING ? "floating" : "button");
        int n = action.stepwise() ? Math.max(1, Math.min(MAX_STEPS, steps)) : 1;
        if (action.floating != null) {
            try {
                QuickActions.perform(app, action.floating, why);
            } catch (RuntimeException e) {
                AppLog.w(TAG, "action " + action.key + " failed: " + e);
            }
        } else if (action.driveMode != 0) {
            writeDriveMode(app, action.driveMode, why);
        } else if (action.driveModeStep != 0) {
            stepDriveMode(app, action.driveModeStep * n, why);
        } else if (action.gearStep != 0) {
            for (int i = 0; i < n; i++) {
                DriveSound.shift(action.gearStep);
            }
        } else if (action.stepCar != null) {
            String label = action.label(app);
            CarMoves.run(app, why, action.key, action.stepCar.apply(n), result -> carResult(app, label, result));
        } else if (action.car != null) {
            String label = action.label(app);
            CarMoves.run(app, why, action.key, action.car, result -> carResult(app, label, result));
        } else if (action.media != null) {
            for (int i = 0; i < n; i++) {
                if (!action.media.perform(app)) {
                    Toast.makeText(app, app.getString(R.string.msg_car_action_unavailable, action.label(app)),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
            }
        }
    }

    private static void carResult(Context app, String label, CarMoves.Result result) {
        String text = CarMoves.failureText(app, label, result);
        if (text != null) {
            Toast.makeText(app, text, Toast.LENGTH_SHORT).show();
        }
    }

    private static void stepDriveMode(Context app, int step, CameraKeeper.Why why) {
        boolean recent = driveTarget != 0 && SystemClock.elapsedRealtime() - driveTargetAt < DRIVE_TARGET_MS;
        Integer from = recent ? Integer.valueOf(driveTarget) : Telemetry.get().readings().code(Signal.DRIVE_MODE);
        int to = ButtonAction.nextDriveMode(from, step);
        if (to == 0) {
            Toast.makeText(app, R.string.msg_drive_mode_failed, Toast.LENGTH_SHORT).show();
        } else if (to != from) {
            writeDriveMode(app, to, why);
        }
    }

    private static void writeDriveMode(Context app, int mode, CameraKeeper.Why why) {
        driveTarget = mode;
        driveTargetAt = SystemClock.elapsedRealtime();
        CarMoves.run(app, why, "drive_mode", CarMoves.driveMode(mode), result -> {
            if (result != CarMoves.Result.DONE) {
                driveTarget = 0;
                Toast.makeText(app, R.string.msg_drive_mode_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
