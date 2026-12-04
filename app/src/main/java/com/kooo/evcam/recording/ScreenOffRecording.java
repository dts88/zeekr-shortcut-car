/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.recording;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.ChannelRules;
import com.kooo.evcam.camera.ChannelScheduler;

public final class ScreenOffRecording {

    private static final String TAG = "ScreenOffRecording";
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());

    private static final long CLOSE_WAIT_MAX_MS = ChannelRules.WAKE_HOLD_MAX_MS;

    private static Runnable timeout;
    private static long screenOffAtMs;
    private static long heldSinceMs;
    private static int heldForMinutes;
    private static long closeWaitSinceMs;
    private static String closeWaitWhy;

    private ScreenOffRecording() {
    }

    public static void onScreenOff(Context context) {
        screenOffAtMs = SystemClock.elapsedRealtime();
        ensure(context);
    }

    public static void onRecordingStarted(Context context) {
        if (!com.kooo.evcam.screen.ScreenState.dark()) {
            return;
        }
        if (screenOffAtMs == 0) {
            screenOffAtMs = SystemClock.elapsedRealtime();
        }
        ensure(context);
    }

    public static void onRecordingStopped(String why) {
        if (closeWaitSinceMs != 0) {
            return;
        }
        release(why);
    }

    static boolean pullsCarAwake() {
        return WakeUpHelper.isPersistentWakeLockHeld() && closeWaitSinceMs == 0;
    }

    public static void onScreenOn() {
        screenOffAtMs = 0;
        release("screen-on");
    }

    public static boolean holdsCarAwake(Context context) {
        AppConfig config = new AppConfig(context);
        return config.isScreenOffRecordingEnabled() && CameraKeeper.get(context).isRecording()
                && remainingMs(config) > 0;
    }

    private static long remainingMs(AppConfig config) {
        long limit = config.getScreenOffWakeMinutes() * 60_000L;
        return screenOffAtMs == 0 ? limit : limit - (SystemClock.elapsedRealtime() - screenOffAtMs);
    }

    private static void ensure(Context context) {
        AppConfig config = new AppConfig(context);
        if (!config.isScreenOffRecordingEnabled() || !CameraKeeper.get(context).isRecording()) {
            return;
        }
        int minutes = config.getScreenOffWakeMinutes();
        long remaining = remainingMs(config);
        final Context app = context.getApplicationContext();
        if (remaining <= 0) {
            timedOut(app);
            return;
        }
        cancelTimeout();
        timeout = () -> timedOut(app);
        HANDLER.postDelayed(timeout, remaining);
        if (!WakeUpHelper.isPersistentWakeLockHeld()) {
            WakeUpHelper.acquirePersistentWakeLock(context);
            heldSinceMs = SystemClock.elapsedRealtime();
            heldForMinutes = minutes;
            BlackBox.noteImportant("熄屏录制：在录像，拿住唤醒锁不让车机睡，还能拿 " + remaining / 60000
                    + " 分钟（上限 " + minutes + " 分钟，从熄屏起算）");
            AppLog.i(TAG, "wake lock held, " + remaining / 60000 + " min left of " + minutes);
        }
    }

    private static void timedOut(Context app) {
        cancelTimeout();
        HANDLER.post(() -> release("timeout"));
    }

    public static void holdUntilCamerasClosed(String why) {
        if (!WakeUpHelper.isPersistentWakeLockHeld()) {
            return;
        }
        closeWaitWhy = why;
        closeWaitSinceMs = SystemClock.elapsedRealtime();
        HANDLER.removeCallbacks(closeWaitCap);
        HANDLER.postDelayed(closeWaitCap, CLOSE_WAIT_MAX_MS);
        ChannelScheduler.cancelClosedWaiter(camerasClosed);
        ChannelScheduler.whenClosedEverywhere(camerasClosed);
    }

    private static final Runnable camerasClosed = new Runnable() {
        @Override
        public void run() {
            if (closeWaitSinceMs != 0) {
                release(closeWaitWhy + ", cameras closed after "
                        + (SystemClock.elapsedRealtime() - closeWaitSinceMs) + "ms");
            }
        }
    };

    private static final Runnable closeWaitCap = new Runnable() {
        @Override
        public void run() {
            if (closeWaitSinceMs != 0) {
                release(closeWaitWhy + ", cameras still closing after " + CLOSE_WAIT_MAX_MS / 1000 + "s");
            }
        }
    };

    public static void release(String why) {
        cancelTimeout();
        HANDLER.removeCallbacks(closeWaitCap);
        ChannelScheduler.cancelClosedWaiter(camerasClosed);
        closeWaitSinceMs = 0;
        if (!WakeUpHelper.isPersistentWakeLockHeld()) {
            return;
        }
        long heldSeconds = (SystemClock.elapsedRealtime() - heldSinceMs) / 1000;
        WakeUpHelper.releasePersistentWakeLock();
        BlackBox.noteImportant("熄屏录制：放开唤醒锁（" + why + "，拿了 " + heldSeconds + " 秒，上限 "
                + heldForMinutes + " 分钟" + BlackBox.afterScreenOff() + "）");
        AppLog.i(TAG, "wake lock released: " + why + " after " + heldSeconds + "s");
    }

    private static void cancelTimeout() {
        if (timeout != null) {
            HANDLER.removeCallbacks(timeout);
            timeout = null;
        }
    }

}
