/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

public final class ChannelFacts implements ChannelScheduler.Facts {

    private static final String TAG = "ChannelFacts";

    private static boolean installed;

    private final Context app;
    private ChannelScheduler scheduler;
    private volatile AppConfig config;
    private volatile boolean mirrorCabinNoted;
    private boolean knownWakeQueued;
    private final ChannelScheduler.ProcessJournal journal = new ChannelScheduler.ProcessJournal() {
        @Override
        public void sleep(String key, ChannelRules.Move move, long ms) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：车机要睡：相机都不要了"
                    + (key == null || move == null ? "，按次序关"
                    : "；手上 " + MultiCameraManager.roleName(key) + " " + MultiCameraManager.moveText(move)
                    + "（" + MultiCameraManager.seconds(ms) + "），最多再等 " + (ChannelRules.SLEEP_GRACE_MS / 1000) + " 秒")
                    + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void exit(String key, ChannelRules.Move move, long ms) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：退出：登记表作废，"
                    + (key == null || move == null ? "按次序关"
                    : "手上的 " + MultiCameraManager.roleName(key) + " " + MultiCameraManager.moveText(move)
                    + "（" + MultiCameraManager.seconds(ms) + "）做完后按次序关"));
        }

        @Override
        public void resumed() {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：退出以后主界面又打开了：不再只关，照常开");
        }

        @Override
        public void woke(long sleptMs) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：车机睡醒了（睡了 " + sleptMs / 1000
                    + " 秒）：它醒来会把相机重新初始化一遍，醒来满 " + (ChannelRules.WAKE_SETTLE_MS / 1000) + " 秒再开相机");
        }

        @Override
        public void listening(boolean on, boolean parked) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant(on
                    ? "相机服务的通知：挂上（" + (parked ? "停车着，有人要相机" : "人在车上") + "）"
                    : "相机服务的通知：摘掉（停车着，相机都关了、没人要）" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }
    };

    private ChannelFacts(Context app) {
        this.app = app;
    }

    public static synchronized void install(Context context) {
        if (installed) {
            return;
        }
        installed = true;
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        final Handler main = new Handler(Looper.getMainLooper());
        ChannelFacts facts = new ChannelFacts(app);
        ChannelScheduler scheduler = ChannelScheduler.install(SystemClock::uptimeMillis, new ChannelScheduler.Poster() {
            @Override
            public void post(Runnable task) {
                main.post(task);
            }

            @Override
            public void postDelayed(Runnable task, long delayMs) {
                main.postDelayed(task, delayMs);
            }

            @Override
            public void cancel(Runnable task) {
                main.removeCallbacks(task);
            }
        }, facts);
        if (Looper.myLooper() == Looper.getMainLooper()) {
            facts.attach(scheduler);
        } else {
            main.post(() -> facts.attach(scheduler));
        }
    }

    private void attach(ChannelScheduler scheduler) {
        this.scheduler = Objects.requireNonNull(scheduler);
        CameraNeeds.current().setListener(scheduler::onNeedsChanged);
        CameraAvailabilityWatch.setListener(new CameraAvailabilityWatch.Listener() {
            @Override
            public boolean ourStepInFlight(String cameraId) {
                return scheduler.ourStepInFlight(cameraId);
            }

            @Override
            public void onServiceChanged() {
                scheduler.wake();
            }

            @Override
            public void onAccessPrioritiesChanged() {
                scheduler.askNow();
            }
        });
        com.kooo.evcam.screen.ScreenState.addListener(new com.kooo.evcam.screen.ScreenState.Listener() {
            @Override
            public void onScreenOff() {
                scheduler.wake();
            }

            @Override
            public void onScreenOn() {
                scheduler.wake();
            }
        });
        com.kooo.evcam.telemetry.Telemetry.get().addListener(new com.kooo.evcam.telemetry.Telemetry.Listener() {
            private boolean seen;
            private Integer sentry;
            private boolean driving;

            @Override
            public void onReadingsChanged(com.kooo.evcam.telemetry.Readings readings) {
                Integer nowSentry = sentry();
                boolean nowDriving = driving();
                if (seen && Objects.equals(nowSentry, sentry) && nowDriving == driving) {
                    return;
                }
                seen = true;
                sentry = nowSentry;
                driving = nowDriving;
                scheduler.wake();
            }
        });
    }

    private AppConfig config() {
        AppConfig settings = config;
        if (settings == null) {
            settings = new AppConfig(app);
            config = settings;
        }
        return settings;
    }

    @Override
    public Set<CameraNeeds.Holder> holders() {
        Set<CameraNeeds.Holder> held = EnumSet.noneOf(CameraNeeds.Holder.class);
        CameraNeeds needs = CameraNeeds.current();
        for (CameraNeeds.Holder holder : CameraNeeds.Holder.values()) {
            if (needs.isHeld(holder)) {
                held.add(holder);
            }
        }
        return held;
    }

    @Override
    public boolean headUnitSleeps() {
        return ChannelRules.headUnitSleeps(androidOff(), driving());
    }

    @Override
    public boolean mirrorWantsCabinRear() {
        boolean wants = config().rearViewWantsCabinRear();
        if (wants != mirrorCabinNoted) {
            mirrorCabinNoted = wants;
            com.kooo.evcam.blackbox.BlackBox.note(wants
                    ? "超级镜子切换范围是「后视 + 后座舱」：登记着超级镜子时后座舱也有人要"
                    : "超级镜子切换范围不含后座舱：超级镜子只要环视");
        }
        return wants;
    }

    @Override
    public boolean screenOn() {
        return !com.kooo.evcam.screen.ScreenState.dark();
    }

    @Override
    public long darkForMs() {
        return MultiCameraManager.channelDarkForMs();
    }

    @Override
    public boolean androidOff() {
        return com.kooo.evcam.screen.ScreenState.androidOff();
    }

    @Override
    public boolean screenKnown() {
        if (com.kooo.evcam.screen.ScreenState.known()) {
            return true;
        }
        if (!knownWakeQueued) {
            knownWakeQueued = true;
            com.kooo.evcam.screen.ScreenState.whenKnown(() -> {
                knownWakeQueued = false;
                ChannelScheduler s = scheduler;
                if (s != null) {
                    s.wake();
                }
            });
        }
        return false;
    }

    @Override
    public Integer sentry() {
        com.kooo.evcam.telemetry.Telemetry t = com.kooo.evcam.telemetry.Telemetry.get();
        return t.carLinkConnected() ? com.kooo.evcam.telemetry.Sentry.forDecisions(t.latest().sentry) : null;
    }

    @Override
    public boolean keepRecordingWhenDark() {
        return config().isScreenOffKeepRecording();
    }

    @Override
    public boolean driving() {
        return drivingNow();
    }

    public static boolean drivingNow() {
        com.kooo.evcam.telemetry.Telemetry t = com.kooo.evcam.telemetry.Telemetry.get();
        if (!t.carLinkConnected()) {
            return false;
        }
        com.kooo.evcam.telemetry.VehicleState v = t.latest();
        return ChannelRules.driving(v.gear, v.speedKmh);
    }

    @Override
    public ChannelScheduler.Vehicle vehicle() {
        try {
            com.kooo.evcam.telemetry.Readings r = com.kooo.evcam.telemetry.Telemetry.get().readings();
            long now = SystemClock.elapsedRealtime();
            return new ChannelScheduler.Vehicle(com.kooo.evcam.telemetry.Sentry.forDecisions(
                    r.code(com.kooo.evcam.telemetry.Signal.SENTRY_MODE)),
                    r.code(com.kooo.evcam.telemetry.Signal.IGNITION),
                    com.kooo.evcam.telemetry.SignalAges.ageMs(com.kooo.evcam.telemetry.Signal.IGNITION, now),
                    com.kooo.evcam.telemetry.SignalAges.ageMs(com.kooo.evcam.telemetry.Signal.DOOR_DRIVER, now),
                    com.kooo.evcam.telemetry.SignalAges.ageMs(com.kooo.evcam.telemetry.Signal.SCREEN_POWER_EVENT, now),
                    StallWatch.importance());
        } catch (RuntimeException e) {
            AppLog.w(TAG, "vehicle facts unavailable: " + e);
            return ChannelScheduler.Vehicle.UNKNOWN;
        }
    }

    @Override
    public boolean foregroundService() {
        return com.kooo.evcam.CameraForegroundService.isRunning();
    }

    @Override
    public boolean mainForeground() {
        return StallWatch.isForeground();
    }

    @Override
    public boolean serviceStartedWhileVisible() {
        return com.kooo.evcam.CameraForegroundService.startedWhileVisible();
    }

    @Override
    public boolean heardAnything() {
        return CameraAvailabilityWatch.heardAnything();
    }

    @Override
    public long elapsedNow() {
        return SystemClock.elapsedRealtime();
    }

    @Override
    public long lastOthersChangeAt() {
        return CameraAvailabilityWatch.lastOthersChangeAt();
    }

    @Override
    public CameraAvailabilityWatch.Word word(String cameraId) {
        return CameraAvailabilityWatch.word(cameraId);
    }

    @Override
    public boolean parked() {
        return com.kooo.evcam.screen.Parked.is();
    }

    @Override
    public boolean listenToCameraService(boolean on) {
        return on ? CameraAvailabilityWatch.start(app) : CameraAvailabilityWatch.stop();
    }

    @Override
    public boolean cameraServiceSettling() {
        return CameraAvailabilityWatch.settling();
    }

    @Override
    public void headUnitWoke(List<String> cameraIds) {
        if (CameraAvailabilityWatch.listening()) {
            return;
        }
        for (String id : cameraIds) {
            StepLog.cameraReset(id, CameraHistory.Reset.WOKE);
        }
    }

    @Override
    public CameraHistory.Camera history(String cameraId) {
        return StepLog.history().camera(cameraId);
    }

    @Override
    public void ask(Consumer<CameraAvailabilityWatch.Asked> answered) {
        CameraAvailabilityWatch.ask(answered);
    }

    @Override
    public void othersTook(String cameraId, long atElapsed) {
        if (!CameraContention.othersHoldNow(cameraId)) {
            CameraContention.othersTookAt(cameraId, atElapsed);
        }
    }

    @Override
    public boolean frontCabinOneShot() {
        return FrontCabinOneShot.ACTIVE;
    }

    @Override
    public ChannelScheduler.ProcessJournal journal() {
        return journal;
    }
}
