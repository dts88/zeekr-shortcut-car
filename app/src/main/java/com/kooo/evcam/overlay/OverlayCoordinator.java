/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.overlay;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.screen.Parked;
import com.kooo.evcam.screen.ScreenState;
import com.kooo.evcam.service.CameraRecordingService;
import com.kooo.evcam.service.RecordingFloatingService;
import com.kooo.evcam.zeekr.RearViewMirrorService;
import com.kooo.evcam.zeekr.SideViewService;

public final class OverlayCoordinator {

    private static final String TAG = "OverlayCoordinator";

    private static final long REAR_VIEW_DELAY_MS = 2000;

    private OverlayCoordinator() {
    }

    public static boolean canShowOverlay(Context context) {
        return WakeUpHelper.hasOverlayPermission(context);
    }


    public static void restoreOnLaunch(Context context) {
        if (ScreenState.dark()) {
            Parked.oweOverlays();
            return;
        }
        start(context, REAR_VIEW_DELAY_MS);
    }

    public static void restoreAfterParking(Context context) {
        start(context, 0);
    }

    private static void start(Context context, long rearViewDelayMs) {
        Parked.overlaysRestored();
        AppConfig config = new AppConfig(context);
        boolean allowed = canShowOverlay(context);

        if (config.isRearViewEnabled() && allowed) {
            if (rearViewDelayMs <= 0) {
                startOrOwe(() -> RearViewMirrorService.start(context), "mirror");
            } else {
                main().postDelayed(() -> {
                    if (ScreenState.dark()) {
                        Parked.oweOverlays();
                        return;
                    }
                    startOrOwe(() -> RearViewMirrorService.start(context), "mirror");
                }, rearViewDelayMs);
            }
        }

        if (config.isSideViewEnabled() && allowed) {
            startOrOwe(() -> SideViewService.start(context), "side view");
        }

        if (config.isRecordingFloatingEnabled() && allowed) {
            startOrOwe(() -> sendToRecordingFloating(context, RecordingFloatingService.ACTION_SHOW), "floating button");
        }
    }

    private static void startOrOwe(Runnable start, String what) {
        try {
            start.run();
            AppLog.d(TAG, "overlay started by settings: " + what);
        } catch (RuntimeException e) {
            Parked.oweOverlays();
            AppLog.w(TAG, "overlay not started (" + what + "), still owed: " + e);
        }
    }

    public static boolean stopForParking(Context context) {
        boolean any = RearViewMirrorService.isRunning() || SideViewService.isRunning()
                || RecordingFloatingService.isRunning();
        stop(context, RearViewMirrorService.class);
        stop(context, SideViewService.class);
        stop(context, RecordingFloatingService.class);
        stop(context, CameraRecordingService.class);
        AppLog.d(TAG, "stopped for parking, any running=" + any);
        return any;
    }

    private static void stop(Context context, Class<?> service) {
        try {
            context.stopService(new Intent(context, service));
        } catch (RuntimeException e) {
            AppLog.w(TAG, "stopService(" + service.getSimpleName() + ") failed: " + e);
        }
    }

    public static boolean setRecordButtonEnabled(Context context, boolean enabled) {
        if (enabled && !canShowOverlay(context)) {
            return false;
        }
        new AppConfig(context).setRecordingFloatingEnabled(enabled);
        sendToRecordingFloating(context, enabled
                ? RecordingFloatingService.ACTION_SHOW
                : RecordingFloatingService.ACTION_HIDE);
        return true;
    }

    public static boolean setRearViewEnabled(Context context, boolean enabled) {
        if (enabled && !canShowOverlay(context)) {
            return false;
        }
        new AppConfig(context).setRearViewEnabled(enabled);
        if (enabled) {
            RearViewMirrorService.start(context);
        } else {
            RearViewMirrorService.stop(context);
        }
        return true;
    }

    public static boolean setSideViewEnabled(Context context, boolean enabled) {
        if (enabled && !canShowOverlay(context)) {
            return false;
        }
        new AppConfig(context).setSideViewEnabled(enabled);
        if (enabled) {
            SideViewService.start(context);
        } else {
            SideViewService.stop(context);
        }
        return true;
    }


    public static void onMainScreenInFront(Context context, boolean inFront) {
        boolean changed = RecordingFloatingService.setMainScreenInFront(inFront);
        if (inFront && Parked.overlaysOwed() && !ScreenState.dark()) {
            restoreAfterParking(context);
            return;
        }
        if (!changed) {
            return;
        }
        if (!new AppConfig(context).isRecordingFloatingEnabled() || !canShowOverlay(context)) {
            return;
        }
        if (ScreenState.dark()) {
            Parked.oweOverlays();
            return;
        }
        sendToRecordingFloating(context, RecordingFloatingService.ACTION_SHOW);
    }

    public static void onActivityDestroyed(Context context) {
    }

    private static void sendToRecordingFloating(Context context, String action) {
        Intent intent = new Intent(context, RecordingFloatingService.class);
        intent.setAction(action);
        context.startService(intent);
    }

    private static Handler main() {
        return new Handler(Looper.getMainLooper());
    }
}
