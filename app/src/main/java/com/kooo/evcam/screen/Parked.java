/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.button.SmartButtons;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.ChannelFacts;
import com.kooo.evcam.camera.ChannelRules;
import com.kooo.evcam.overlay.OverlayCoordinator;
import com.kooo.evcam.telemetry.Telemetry;

public final class Parked {

    private static final String TAG = "Parked";

    enum Release {
        SCREENS("screens"), OVERLAYS("overlays"), BLUETOOTH("bluetooth"), TELEMETRY("telemetry"),
        FOREGROUND_SERVICE("foreground service");

        final String label;

        Release(String label) {
            this.label = label;
        }
    }
    static final long AFTER_CAMERAS_MS = 10_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context app;
    private static volatile boolean parked;
    private static volatile long parkedAtMs;
    private static volatile boolean overlaysOwed;
    private static volatile boolean slept;

    private Parked() {
    }

    public static synchronized void install(Context context) {
        if (app != null) {
            return;
        }
        app = context.getApplicationContext();
        Telemetry.get().addListener(readings -> {
            if (!parked && ScreenState.dark()) {
                check();
            }
        });
        if (!ScreenState.dark()) {
            return;
        }
        parked = true;
        slept = ScreenState.androidOff();
        step(Release.TELEMETRY.label, () -> Telemetry.get().setParked(true));
        BlackBox.noteImportant("进程起来时没有人在车上的证据：从停车起，相机以外的也不拿（悬浮窗、蓝牙；车辆信号只读判人回来的那几项）");
    }

    public static boolean is() {
        return parked;
    }

    public static long forMs() {
        long at = parkedAtMs;
        return parked && at > 0 ? SystemClock.elapsedRealtime() - at : -1;
    }

    public static boolean headUnitSlept() {
        return slept;
    }

    public static boolean overlaysOwed() {
        return overlaysOwed;
    }

    public static void oweOverlays() {
        overlaysOwed = true;
    }

    public static void overlaysRestored() {
        overlaysOwed = false;
    }

    static boolean due(boolean dark, long darkForMs, boolean androidOff, boolean driving) {
        return dark && !driving && (androidOff || darkForMs < 0 || darkForMs >= ChannelRules.HOLD_MS + AFTER_CAMERAS_MS);
    }

    static long untilDue(boolean dark, long darkForMs, boolean androidOff, boolean driving) {
        if (!dark || driving) {
            return -1;
        }
        return due(true, darkForMs, androidOff, false) ? 0 : ChannelRules.HOLD_MS + AFTER_CAMERAS_MS - darkForMs;
    }

    static boolean closesScreensWhenHeadUnitSleeps(boolean parked, ScreenTransitions.Edge edge) {
        return parked && edge == ScreenTransitions.Edge.HEAD_UNIT_SLEEPS;
    }

    static boolean closesHiddenScreensWhenMemoryIsTight(boolean parked) {
        return parked;
    }

    private static final Runnable CHECK = Parked::check;

    static void screenMoved(ScreenTransitions.State before, ScreenTransitions.State after, ScreenTransitions.Edge edge) {
        SmartButtons buttons = SmartButtons.get();
        if (buttons != null && before.androidOff && !after.androidOff) {
            buttons.headUnitWoke();
        }
        if (edge == ScreenTransitions.Edge.LIT) {
            leave();
            if (buttons != null) {
                buttons.screenLit();
            }
            if (overlaysOwed && app != null) {
                step(Release.OVERLAYS.label, () -> {
                    if (UserExit.isExited(app)) {
                        overlaysOwed = false;
                    } else {
                        OverlayCoordinator.restoreAfterParking(app);
                    }
                });
            }
            return;
        }
        if (after.dark()) {
            if (closesScreensWhenHeadUnitSleeps(parked, edge)) {
                step(Release.SCREENS.label, () -> OpenScreens.close(false, "head-unit-sleeps"));
            }
            if (after.androidOff && !slept) {
                slept = true;
                if (parked) {
                    step(Release.FOREGROUND_SERVICE.label, Parked::tellKeeper);
                }
            }
            check();
        }
    }

    private static void tellKeeper() {
        if (app != null) {
            CameraKeeper.get(app).parkingChanged();
        }
    }

    private static void check() {
        MAIN.removeCallbacks(CHECK);
        if (parked || app == null || !ScreenState.dark()) {
            return;
        }
        long wait = untilDue(true, ScreenState.darkForMs(), ScreenState.androidOff(), ChannelFacts.drivingNow());
        if (wait > 0) {
            MAIN.postDelayed(CHECK, wait);
        } else if (wait == 0) {
            enter();
        }
    }

    private static void enter() {
        parked = true;
        parkedAtMs = SystemClock.elapsedRealtime();
        BlackBox.noteImportant("停车：人不在车上" + (ScreenState.androidOff() ? "、车机要睡" : "")
                + "，相机以外的也放开（界面 → 悬浮窗 → 蓝牙 → 车辆信号只读判人回来的那几项 → 前台服务）"
                + BlackBox.afterScreenOff());
        for (Release what : Release.values()) {
            step(what.label, () -> release(what));
        }
    }

    private static void release(Release what) {
        switch (what) {
            case SCREENS:
                OpenScreens.close(false, "parked");
                break;
            case OVERLAYS:
                if (OverlayCoordinator.stopForParking(app)) {
                    overlaysOwed = true;
                }
                break;
            case BLUETOOTH:
                SmartButtons buttons = SmartButtons.get();
                if (buttons != null) {
                    buttons.park();
                }
                break;
            case TELEMETRY:
                Telemetry.get().setParked(true);
                break;
            case FOREGROUND_SERVICE:
                tellKeeper();
                break;
            default:
                throw new IllegalStateException("unhandled " + what);
        }
    }

    public static void memoryTight(int level) {
        if (!closesHiddenScreensWhenMemoryIsTight(parked)) {
            return;
        }
        step(Release.SCREENS.label, () -> OpenScreens.close(true, "trim-memory " + level));
    }

    static void leave() {
        MAIN.removeCallbacks(CHECK);
        slept = false;
        if (!parked) {
            return;
        }
        long ms = forMs();
        parked = false;
        parkedAtMs = 0;
        BlackBox.noteImportant("人回来了：停车结束" + (ms < 0 ? "" : "（停了 " + ms / 1000 + " 秒）")
                + "，车辆信号恢复、蓝牙接着听" + (overlaysOwed ? "、悬浮窗照设置起" : ""));
        step(Release.TELEMETRY.label, () -> Telemetry.get().setParked(false));
    }

    private static void step(String name, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            AppLog.e(TAG, "step " + name + " failed", e);
            BlackBox.noteImportant("停车：" + name + " 这一步出错（" + e + "），后面的照做");
        }
    }
}
