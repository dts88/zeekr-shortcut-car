/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.overlay;

import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.MainActivity;
import com.kooo.evcam.R;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.service.CameraRecordingService;

public final class QuickActions {

    private static final String TAG = "QuickActions";

    private QuickActions() {
    }

    public static void perform(Context context, FloatingAction action, CameraKeeper.Why why) {
        switch (action) {
            case TOGGLE_RECORDING:
                toggleRecording(context, why);
                return;
            case TAKE_PHOTO:
                takePhoto(context);
                return;
            case TAKE_SCREENSHOT:
                com.kooo.evcam.capture.ScreenCapture.take(context);
                return;
            case TOGGLE_MIRROR:
                toggleMirror(context);
                return;
            case LOCK_FOOTAGE:
                com.kooo.evcam.storage.AutoLock.get().lockNow(context);
                return;
            case TOGGLE_DRIVE_SOUND:
                toggleDriveSound(context, why);
                return;
            case PLAY_OUTSIDE_VOICE:
                com.kooo.evcam.sound.OutsideVoice.play(context);
                return;
            case OPEN_APP:
            default:
                openApp(context);
        }
    }

    private static void toggleDriveSound(Context context, CameraKeeper.Why why) {
        AppConfig config = new AppConfig(context);
        boolean on = !config.isDriveSoundEnabled();
        config.setDriveSoundEnabled(on);
        com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: " + (why == CameraKeeper.Why.BUTTON ? "灵动贴" : "悬浮按钮") + " → 模拟声浪" + (on ? "开" : "关"));
        com.kooo.evcam.sound.DriveSound.refresh(context);
        Toast.makeText(context, on ? R.string.msg_drive_sound_on : R.string.msg_drive_sound_off,
                Toast.LENGTH_SHORT).show();
    }

    private static void openApp(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        context.startActivity(intent);
    }

    private static void takePhoto(Context context) {
        CameraKeeper.get(context).takePhoto(new com.kooo.evcam.ui.PhotoFeedback(context));
    }

    private static void toggleMirror(Context context) {
        boolean on = new AppConfig(context).isRearViewEnabled();
        if (!OverlayCoordinator.setRearViewEnabled(context, !on)) {
            Toast.makeText(context, R.string.msg_need_overlay, Toast.LENGTH_SHORT).show();
        }
    }

    private static void toggleRecording(Context context, CameraKeeper.Why why) {
        AppState appState = appState(context);
        AppLog.d(TAG, "toggleRecording (" + why + "), app state: " + appState);
        switch (appState) {
            case FOREGROUND:
                if (MainActivity.toggleRecordingIfOpen()) {
                    return;
                }
            case BACKGROUND:
                try {
                    context.startService(new Intent(context, CameraRecordingService.class));
                } catch (RuntimeException e) {
                    AppLog.w(TAG, "startService(CameraRecordingService) failed: " + e);
                }
                CameraKeeper.get(context).toggleByUser(why);
                return;
            case NOT_RUNNING:
            default:
                if (CameraKeeper.get(context).toggleByUser(why)) {
                    Toast.makeText(context, R.string.msg_starting_recording, Toast.LENGTH_SHORT).show();
                }
        }
    }

    private enum AppState {
        FOREGROUND,
        BACKGROUND,
        NOT_RUNNING
    }

    private static AppState appState(Context context) {
        android.app.ActivityManager activityManager =
                (android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (activityManager != null) {
            java.util.List<android.app.ActivityManager.RunningTaskInfo> tasks = activityManager.getRunningTasks(10);
            if (tasks != null) {
                for (android.app.ActivityManager.RunningTaskInfo task : tasks) {
                    if (task.baseActivity != null && task.topActivity != null
                            && task.baseActivity.getPackageName().equals(context.getPackageName())) {
                        return MainActivity.class.getName().equals(task.topActivity.getClassName())
                                ? AppState.FOREGROUND : AppState.BACKGROUND;
                    }
                }
            }
        }
        return AppState.NOT_RUNNING;
    }
}
