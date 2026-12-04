/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.blackbox.BlackBox;

import java.util.ArrayList;
import java.util.List;

public final class Telemetry {

    private static final String TAG = "Telemetry";
    private static final Telemetry INSTANCE = new Telemetry();

    public static final long RECONCILE_MS = EcarxSource.RECONCILE_MS;
    public static final long RETRY_MS = 5 * 60_000L;

    public interface Edit {
        void apply(VehicleState.Builder builder);
    }

    public interface Listener {
        void onReadingsChanged(Readings readings);
    }

    private final Object lock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TelemetryUsers users = new TelemetryUsers();
    private final FastReads fastReads = new FastReads();
    private final List<Listener> listeners = new ArrayList<>();
    private volatile VehicleState state = VehicleState.empty();
    private volatile Readings readings = Readings.empty();
    private volatile FastReadings fastReadings = FastReadings.empty();
    private volatile PushedValue pushedSpeed = PushedValue.empty();
    private volatile PushedValue pushedThrottle = PushedValue.empty();
    private volatile PushedValue pushedThrottleMain = PushedValue.empty();
    private volatile PushedValue pushedThrottleDr = PushedValue.empty();
    private volatile PushedValue pushedBrake = PushedValue.empty();
    private volatile java.util.Set<Signal> pushWanted = java.util.Collections.emptySet();
    private volatile boolean carSpeedSeen;
    private Context app;
    private EcarxSource car;
    private LocationSource location;
    private String linkNoted;
    private final java.util.Set<String> lampUsers = new java.util.LinkedHashSet<>();
    private MirrorLampSource lampSource;
    private volatile MirrorLamps lamps = MirrorLamps.UNKNOWN;
    private final List<LampListener> lampListeners = new ArrayList<>();
    private String lampsNoted;
    private final Runnable retry = this::retryLinkIfFailed;

    private Telemetry() {
    }

    public static Telemetry get() {
        return INSTANCE;
    }

    public void selectionChanged() {
        EcarxSource c;
        synchronized (lock) {
            c = car;
        }
        if (c != null) {
            c.republish();
        }
    }

    public void keepCore(Context context) {
        synchronized (lock) {
            app = context.getApplicationContext();
            if (users.keepCore() != TelemetryUsers.Change.START_CORE) {
                return;
            }
            startCar(false);
        }
        AppLog.i(TAG, "车辆信号开始收集（核心：只读离散信号）");
    }

    public void setParked(boolean on) {
        EcarxSource c;
        LocationSource stoppedLocation = null;
        MirrorLampSource stoppedLamps = null;
        MirrorLampSource startedLamps = null;
        synchronized (lock) {
            TelemetryUsers.Change change = on ? users.park() : users.unpark();
            c = car;
            if (c != null) {
                c.parked(on);
            }
            if (change == TelemetryUsers.Change.FLOATS_OFF) {
                if (c != null) {
                    c.floats(false);
                }
                stoppedLocation = location;
                location = null;
            } else if (change == TelemetryUsers.Change.FLOATS_ON && c != null && app != null) {
                c.floats(true);
                location = new LocationSource(this);
                location.start(app);
            }
            if (on) {
                stoppedLamps = lampSource;
                lampSource = null;
                if (stoppedLamps != null) {
                    putLamps(MirrorLamps.UNKNOWN);
                    lampsNoted = null;
                }
            } else if (lampSource == null && !lampUsers.isEmpty() && app != null) {
                startedLamps = new MirrorLampSource(this, app);
                lampSource = startedLamps;
                lampsNoted = null;
            }
        }
        if (stoppedLocation != null) {
            stoppedLocation.stop();
        }
        if (stoppedLamps != null) {
            stoppedLamps.stop();
            notifyLampListeners(MirrorLamps.UNKNOWN);
        }
        if (startedLamps != null) {
            startedLamps.start();
        }
        AppLog.i(TAG, on ? "车辆信号：停车，只读判人回来的那几项，浮点传感器、定位、后视镜灯停了"
                : "车辆信号：人回来了，照登记的恢复");
        if (!on && c != null) {
            c.reconcileNow(false, NOTHING);
        }
    }

    private static final Runnable NOTHING = () -> {
    };

    public void acquire(Context context, String who) {
        synchronized (lock) {
            app = context.getApplicationContext();
            TelemetryUsers.Change change = users.acquire(who);
            if (change == TelemetryUsers.Change.START_FULL) {
                startCar(true);
            } else if (change == TelemetryUsers.Change.FLOATS_ON) {
                car.floats(true);
            } else {
                return;
            }
            location = new LocationSource(this);
            location.start(app);
        }
        AppLog.i(TAG, "车辆信号完整收集开始（" + who + "）：加上浮点传感器、定位");
    }

    public void release(String who) {
        EcarxSource stopped = null;
        LocationSource l;
        synchronized (lock) {
            TelemetryUsers.Change change = users.release(who);
            if (change != TelemetryUsers.Change.FLOATS_OFF && change != TelemetryUsers.Change.STOP) {
                return;
            }
            l = location;
            location = null;
            if (change == TelemetryUsers.Change.STOP) {
                stopped = car;
                car = null;
                linkNoted = null;
                carSpeedSeen = false;
                state = VehicleState.empty().edit().mirrorLamps(lamps).build();
                readings = Readings.empty();
                fastReadings = FastReadings.empty();
                clearPushed();
            } else {
                car.floats(false);
            }
        }
        if (l != null) {
            l.stop();
        }
        if (stopped != null) {
            main.removeCallbacks(retry);
            stopped.stop();
            AppLog.i(TAG, "车辆信号停止收集（" + who + " 是最后一个）");
            notifyListeners(Readings.empty());
        } else {
            AppLog.i(TAG, "车辆信号回到核心（" + who + " 是最后一个完整用户）：浮点传感器、定位停了");
        }
    }

    public void acquireFast(String who, java.util.Set<Signal> signals, long intervalMs) {
        EcarxSource c;
        FastReads.Plan plan;
        synchronized (lock) {
            plan = fastReads.acquire(who, signals, intervalMs);
            updatePushWanted(plan);
            c = car;
        }
        if (c != null) {
            c.fast(plan);
        }
        AppLog.i(TAG, "快读登记（" + who + "）：" + plan);
    }

    public void releaseFast(String who) {
        EcarxSource c;
        FastReads.Plan plan;
        synchronized (lock) {
            plan = fastReads.release(who);
            c = car;
            updatePushWanted(plan);
            if (plan == null) {
                fastReadings = FastReadings.empty();
                clearPushed();
            }
        }
        if (c != null) {
            c.fast(plan);
        }
        AppLog.i(TAG, "快读注销（" + who + "）：" + (plan == null ? "没人快读了" : plan));
    }

    public FastReadings fast() {
        return fastReadings;
    }

    public PushedValue pushed(Signal signal) {
        switch (signal) {
            case SPEED:
                return pushedSpeed;
            case THROTTLE_DEPTH:
                return pushedThrottle;
            case BRAKE_DEPTH:
                return pushedBrake;
            default:
                return PushedValue.empty();
        }
    }

    public PushedValue throttleListener(boolean dr) {
        return dr ? pushedThrottleDr : pushedThrottleMain;
    }

    public String pushStatus() {
        EcarxSource c;
        synchronized (lock) {
            c = car;
        }
        return c == null ? "" : c.pushStatus();
    }

    void publishPush(EcarxSource source, Signal signal, float value, long atMs) {
        if (!pushWanted.contains(signal)) {
            return;
        }
        synchronized (lock) {
            if (source != car) {
                return;
            }
            switch (signal) {
                case SPEED:
                    pushedSpeed = pushedSpeed.next(value, atMs);
                    break;
                case THROTTLE_DEPTH:
                    pushedThrottleMain = pushedThrottleMain.next(value, atMs);
                    pushedThrottle = pushedThrottle.next(value, atMs);
                    break;
                case BRAKE_DEPTH:
                    pushedBrake = pushedBrake.next(value, atMs);
                    break;
                default:
                    break;
            }
        }
    }

    void publishThrottleDrPush(EcarxSource source, float value, long atMs) {
        if (!pushWanted.contains(Signal.THROTTLE_DEPTH)) {
            return;
        }
        synchronized (lock) {
            if (source != car) {
                return;
            }
            pushedThrottleDr = pushedThrottleDr.next(value, atMs);
            pushedThrottle = pushedThrottle.next(value, atMs);
        }
    }

    private void clearPushed() {
        pushedSpeed = PushedValue.empty();
        pushedThrottle = PushedValue.empty();
        pushedThrottleMain = PushedValue.empty();
        pushedThrottleDr = PushedValue.empty();
        pushedBrake = PushedValue.empty();
    }

    private void updatePushWanted(FastReads.Plan plan) {
        java.util.EnumSet<Signal> wanted = java.util.EnumSet.noneOf(Signal.class);
        if (plan != null) {
            for (Signal s : plan.signals) {
                if (EcarxSource.pushes(s)) {
                    wanted.add(s);
                }
            }
        }
        pushWanted = java.util.Collections.unmodifiableSet(wanted);
    }

    public List<String> fastUsers() {
        synchronized (lock) {
            return fastReads.names();
        }
    }

    void publishFast(EcarxSource source, FastReadings snapshot) {
        synchronized (lock) {
            if (source != car) {
                return;
            }
            fastReadings = snapshot;
        }
    }

    public void acquireLamps(Context context, String who) {
        MirrorLampSource started;
        synchronized (lock) {
            if (!lampUsers.add(who) || lampUsers.size() > 1) {
                return;
            }
            if (users.parked()) {
                app = context.getApplicationContext();
                return;
            }
            started = new MirrorLampSource(this, context);
            lampSource = started;
            putLamps(MirrorLamps.UNKNOWN);
            lampsNoted = null;
        }
        started.start();
        AppLog.i(TAG, "后视镜灯开始读（" + who + "）");
    }

    public void releaseLamps(String who) {
        MirrorLampSource stopped;
        synchronized (lock) {
            if (!lampUsers.remove(who) || !lampUsers.isEmpty()) {
                return;
            }
            stopped = lampSource;
            lampSource = null;
            putLamps(MirrorLamps.UNKNOWN);
            lampsNoted = null;
        }
        if (stopped != null) {
            stopped.stop();
        }
        AppLog.i(TAG, "后视镜灯停止读（" + who + " 是最后一个）");
        notifyLampListeners(MirrorLamps.UNKNOWN);
    }

    public MirrorLamps lamps() {
        return lamps;
    }

    public interface LampListener {
        void onLampsChanged(MirrorLamps lamps);
    }

    public void addLampListener(LampListener listener) {
        synchronized (lampListeners) {
            if (!lampListeners.contains(listener)) {
                lampListeners.add(listener);
            }
        }
    }

    public void removeLampListener(LampListener listener) {
        synchronized (lampListeners) {
            lampListeners.remove(listener);
        }
    }

    void publishLamps(MirrorLampSource source, MirrorLamps snapshot) {
        synchronized (lock) {
            if (source != lampSource) {
                return;
            }
            putLamps(snapshot);
        }
        notifyLampListeners(snapshot);
    }

    private void putLamps(MirrorLamps snapshot) {
        lamps = snapshot;
        if (!state.mirrorLamps.equals(snapshot)) {
            state = state.edit().mirrorLamps(snapshot).build();
        }
    }

    void lampsReported(MirrorLampSource source, MirrorLampSource.Link link, String detail) {
        String key = link + " " + (link == MirrorLampSource.Link.CONNECTED ? "" : detail);
        String before;
        synchronized (lock) {
            if (source != lampSource) {
                return;
            }
            before = lampsNoted;
            lampsNoted = key;
        }
        AppLog.i(TAG, "mirror lamps " + link + ": " + detail);
        if (!key.equals(before)) {
            BlackBox.noteImportant("后视镜灯连接：" + (link == MirrorLampSource.Link.CONNECTED ? "接上了（" + detail + "）"
                    : link == MirrorLampSource.Link.UNAVAILABLE ? "这台车机没有这条路（" + detail + "），盲区画面只看转向灯、"
                    + "信息条不画后视镜灯"
                    : "没接上（" + detail + "），盲区画面先只看转向灯、信息条先不画后视镜灯"));
        }
    }

    private void notifyLampListeners(MirrorLamps snapshot) {
        List<LampListener> copy;
        synchronized (lampListeners) {
            if (lampListeners.isEmpty()) {
                return;
            }
            copy = new ArrayList<>(lampListeners);
        }
        main.post(() -> {
            for (LampListener l : copy) {
                try {
                    l.onLampsChanged(snapshot);
                } catch (RuntimeException e) {
                    AppLog.w(TAG, "lamp listener failed: " + e);
                }
            }
        });
    }

    private void startCar(boolean floats) {
        carSpeedSeen = false;
        state = VehicleState.empty().edit().mirrorLamps(lamps).build();
        readings = Readings.empty();
        fastReadings = FastReadings.empty();
        clearPushed();
        car = new EcarxSource(this, floats);
        car.parked(users.parked());
        car.fast(fastReads.plan());
        car.start(app);
    }

    public void retryLinkIfFailed() {
        String last;
        synchronized (lock) {
            EcarxSource old = car;
            if (old == null || old.link() != CarLink.FAILED || app == null) {
                return;
            }
            last = old.status();
            main.removeCallbacks(retry);
            old.stop();
            fastReadings = FastReadings.empty();
            clearPushed();
            car = new EcarxSource(this, users.full());
            car.parked(users.parked());
            car.fast(fastReads.plan());
            car.start(app);
        }
        AppLog.i(TAG, "车辆接口再连一次（上次：" + last + "）");
    }

    public void reconcileNow(boolean afterWake, Runnable onDone) {
        EcarxSource c;
        synchronized (lock) {
            c = car;
        }
        if (c == null || c.link() != CarLink.CONNECTED || !c.reconcileNow(afterWake, onDone)) {
            main.post(onDone);
        }
    }

    public VehicleState latest() {
        return state;
    }

    public Readings readings() {
        return readings;
    }

    public boolean coreKept() {
        synchronized (lock) {
            return users.core();
        }
    }

    public List<String> fullUsers() {
        synchronized (lock) {
            return users.names();
        }
    }

    void edit(Object source, Edit edit) {
        synchronized (lock) {
            if (source != car && source != location) {
                return;
            }
            VehicleState.Builder b = state.edit();
            edit.apply(b);
            state = b.build();
        }
    }

    void publishReadings(EcarxSource source, Readings snapshot) {
        synchronized (lock) {
            if (source != car) {
                return;
            }
            readings = snapshot;
        }
        notifyListeners(snapshot);
    }

    void floatsCleared(EcarxSource source) {
        synchronized (lock) {
            if (source != car) {
                return;
            }
            carSpeedSeen = false;
            state = state.edit().position(null, null).speedKmh(null).build();
        }
    }

    void toMain(Runnable r) {
        main.post(r);
    }

    public void addListener(Listener listener) {
        synchronized (listeners) {
            if (!listeners.contains(listener)) {
                listeners.add(listener);
            }
        }
    }

    public void removeListener(Listener listener) {
        synchronized (listeners) {
            listeners.remove(listener);
        }
    }

    private void notifyListeners(Readings snapshot) {
        List<Listener> copy;
        synchronized (listeners) {
            if (listeners.isEmpty()) {
                return;
            }
            copy = new ArrayList<>(listeners);
        }
        main.post(() -> {
            for (Listener l : copy) {
                try {
                    l.onReadingsChanged(snapshot);
                } catch (RuntimeException e) {
                    AppLog.w(TAG, "listener failed: " + e);
                }
            }
        });
    }


    void noteCarSpeed() {
        carSpeedSeen = true;
    }

    boolean hasCarSpeed() {
        return carSpeedSeen;
    }

    void carReported(EcarxSource source, CarLink link, String detail) {
        String key = link == CarLink.CONNECTED ? link.name() : link.name() + " " + detail;
        String before;
        synchronized (lock) {
            if (source != car) {
                return;
            }
            before = linkNoted;
            linkNoted = key;
        }
        AppLog.i(TAG, "ecarx " + link + ": " + detail);
        main.removeCallbacks(retry);
        if (link == CarLink.FAILED) {
            main.postDelayed(retry, RETRY_MS);
        }
        if (!key.equals(before)) {
            BlackBox.noteImportant("车辆信号连接：" + (link == CarLink.CONNECTED ? "接上了（" + detail + "）"
                    : link == CarLink.UNAVAILABLE ? "这台车机没有这套接口（" + detail + "），熄屏只看安卓"
                    : (CarLink.CONNECTED.name().equals(before) ? "断了（" : "连不上（") + detail + "），熄屏只看安卓；"
                    + (RETRY_MS / 60_000L) + " 分钟后、安卓亮屏时再试"));
        }
        notifyListeners(readings);
    }

    void locationReported(LocationSource source, String status) {
        synchronized (lock) {
            if (source != location) {
                return;
            }
        }
        AppLog.i(TAG, "location: " + status);
        BlackBox.note("行驶信息来源 location: " + status);
        notifyListeners(readings);
    }

    public enum CarLink {
        CONNECTING,
        CONNECTED,
        UNAVAILABLE,
        FAILED
    }

    public enum LocationLink {
        ON,
        NO_PERMISSION,
        OFF
    }

    public CarLink carLink() {
        EcarxSource c;
        synchronized (lock) {
            c = car;
        }
        return c == null ? null : c.link();
    }

    public boolean carLinkConnected() {
        return carLink() == CarLink.CONNECTED;
    }

    public CarAccess carAccess() {
        EcarxSource c;
        synchronized (lock) {
            c = car;
        }
        return c == null ? null : c.access();
    }

    public String carDetail() {
        EcarxSource c;
        synchronized (lock) {
            c = car;
        }
        return c == null ? null : c.status();
    }

    public LocationLink locationLink() {
        LocationSource l;
        synchronized (lock) {
            l = location;
        }
        return l == null ? null : l.link();
    }
}
