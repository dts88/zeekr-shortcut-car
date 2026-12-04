/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import com.kooo.evcam.blackbox.BlackBox;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class MirrorLampSource {

    private static final String CAR_CLASS = "android.car.Car";
    private static final String LIFECYCLE_CLASS = "android.car.Car$CarServiceLifecycleListener";
    static final String SERVICE = "setting_zeekr";
    static final String BLIND_SPOT = Signal.BLIND_SPOT_LEFT.property;
    static final String DOOR_WARNING_LEFT = Signal.DOOR_WARNING_LEFT.property;
    static final String DOOR_WARNING_RIGHT = Signal.DOOR_WARNING_RIGHT.property;
    static final int AREA_LEFT = Signal.BLIND_SPOT_LEFT.zone;
    static final int AREA_RIGHT = Signal.BLIND_SPOT_RIGHT.zone;
    static final long RECONCILE_MS = 2000L;

    enum Link {
        CONNECTING,
        CONNECTED,
        UNAVAILABLE,
        FAILED
    }

    private final Telemetry telemetry;
    private final Context app;
    private volatile boolean stopped;
    private HandlerThread thread;
    private volatile Handler handler;
    private volatile Looper looper;

    private Object car;
    private Object base;
    private Method getProperty;
    private Method unregister;
    private volatile int blindSpotId = -1;
    private volatile int doorLeftId = -1;
    private volatile int doorRightId = -1;
    private int doorLeftArea;
    private int doorRightArea;
    private boolean blindLeftListed;
    private boolean blindRightListed;
    private final Map<Integer, Class<?>> types = new HashMap<>();
    private MirrorLamps lamps = MirrorLamps.UNKNOWN;
    private boolean readFailureNoted;
    private volatile Method idGetter;
    private volatile Method areaGetter;
    private volatile Method valueGetter;

    private final Runnable reconcile = this::reconcile;

    MirrorLampSource(Telemetry telemetry, Context context) {
        this.telemetry = telemetry;
        this.app = context.getApplicationContext();
    }

    void start() {
        thread = new HandlerThread("Telemetry-MirrorLamps");
        thread.start();
        looper = thread.getLooper();
        Handler h = new Handler(looper);
        handler = h;
        h.post(this::connect);
    }

    void stop() {
        stopped = true;
        Handler h = handler;
        HandlerThread t = thread;
        handler = null;
        thread = null;
        if (h != null) {
            h.removeCallbacksAndMessages(null);
            h.post(() -> {
                dropBase();
                disconnect();
            });
        }
        if (t != null) {
            t.quitSafely();
        }
    }

    private void connect() {
        if (stopped) {
            return;
        }
        Class<?> carClass;
        Method create;
        Class<?> lifecycle;
        try {
            carClass = Class.forName(CAR_CLASS, true, app.getClassLoader());
            lifecycle = Class.forName(LIFECYCLE_CLASS, true, carClass.getClassLoader());
            create = carClass.getMethod("createCar", Context.class, Handler.class, long.class, lifecycle);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            report(Link.UNAVAILABLE, "no createCar with a lifecycle listener (" + describe(e) + ")");
            return;
        } catch (Throwable t) {
            report(Link.FAILED, "car library failed: " + describe(t));
            return;
        }
        InvocationHandler lifecycleCalls = (proxy, method, args) -> {
            switch (method.getName()) {
                case "onLifecycleChanged":
                    boolean ready = args != null && args.length > 1 && Boolean.TRUE.equals(args[1]);
                    Handler h = handler;
                    if (h != null && !stopped) {
                        h.post(() -> onLifecycle(ready));
                    }
                    return null;
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return args != null && proxy == args[0];
                case "toString":
                    return "MirrorLampSource.lifecycle";
                default:
                    return null;
            }
        };
        try {
            Object listener = Proxy.newProxyInstance(lifecycle.getClassLoader(), new Class<?>[]{lifecycle}, lifecycleCalls);
            car = create.invoke(null, app, handler, 0L, listener);
            if (car == null) {
                report(Link.FAILED, "createCar returned null");
            }
        } catch (Throwable t) {
            report(Link.FAILED, "createCar failed: " + describe(t));
        }
    }

    private void onLifecycle(boolean ready) {
        if (stopped || car == null) {
            return;
        }
        dropBase();
        if (!ready) {
            update(MirrorLamps.UNKNOWN);
            report(Link.FAILED, "car service disconnected; the car library reconnects by itself");
            return;
        }
        attach();
    }

    private void attach() {
        try {
            Object manager = car.getClass().getMethod("getCarManager", String.class).invoke(car, SERVICE);
            if (manager == null) {
                report(Link.UNAVAILABLE, "no " + SERVICE + " manager");
                return;
            }
            Field field = field(manager.getClass(), "mMgr");
            if (field == null) {
                report(Link.UNAVAILABLE, "no mMgr in " + manager.getClass().getName());
                return;
            }
            field.setAccessible(true);
            Object b = field.get(manager);
            if (b == null) {
                report(Link.FAILED, "mMgr is null");
                return;
            }
            Map<Integer, Object> configs = configs(b);
            int blind = listed(configs, constant(manager.getClass(), BLIND_SPOT));
            int left = listed(configs, constant(manager.getClass(), DOOR_WARNING_LEFT));
            int right = listed(configs, constant(manager.getClass(), DOOR_WARNING_RIGHT));
            if (blind < 0 && left < 0 && right < 0) {
                report(Link.UNAVAILABLE, "none of the lamp properties is listed (" + configs.size() + " listed)");
                return;
            }
            int[] blindAreas = areas(configs.get(blind));
            blindLeftListed = blind >= 0 && contains(blindAreas, AREA_LEFT);
            blindRightListed = blind >= 0 && contains(blindAreas, AREA_RIGHT);
            doorLeftArea = firstArea(configs.get(left));
            doorRightArea = firstArea(configs.get(right));
            types.clear();
            types.put(blind, type(configs.get(blind)));
            types.put(left, type(configs.get(left)));
            types.put(right, type(configs.get(right)));
            getProperty = b.getClass().getMethod("getProperty", Class.class, int.class, int.class);
            unregister = b.getClass().getMethod("unregisterCallback");
            Method register = oneArgument(b.getClass(), "registerCallback");
            if (register == null || !register.getParameterTypes()[0].isInterface()) {
                report(Link.UNAVAILABLE, "no registerCallback(listener) on " + b.getClass().getName());
                return;
            }
            Class<?> callbackType = register.getParameterTypes()[0];
            Object callback = Proxy.newProxyInstance(callbackType.getClassLoader(), new Class<?>[]{callbackType}, events);
            blindSpotId = blind;
            doorLeftId = left;
            doorRightId = right;
            base = b;
            readFailureNoted = false;
            register.invoke(b, callback);
            update(readAll());
            report(Link.CONNECTED, "blind spot " + (blind < 0 ? "not listed" : (blindLeftListed ? "L" : "")
                    + (blindRightListed ? "R" : "")) + ", door warning " + (left < 0 ? "" : "L") + (right < 0 ? "" : "R")
                    + "; " + lamps);
        } catch (Throwable t) {
            dropBase();
            report(Link.FAILED, "attach failed: " + describe(t));
        }
    }

    private void dropBase() {
        Handler h = handler;
        if (h != null) {
            h.removeCallbacks(reconcile);
        }
        Object b = base;
        Method u = unregister;
        base = null;
        unregister = null;
        getProperty = null;
        blindSpotId = -1;
        doorLeftId = -1;
        doorRightId = -1;
        if (b != null && u != null) {
            try {
                u.invoke(b);
            } catch (Throwable ignored) {
            }
        }
    }

    private void disconnect() {
        Object c = car;
        car = null;
        if (c == null) {
            return;
        }
        try {
            c.getClass().getMethod("disconnect").invoke(c);
        } catch (Throwable ignored) {
        }
    }

    private final InvocationHandler events = (proxy, method, args) -> {
        switch (method.getName()) {
            case "onChangeEvent":
                if (args != null && args.length == 1 && args[0] != null) {
                    onEvent(args[0]);
                }
                return null;
            case "hashCode":
                return System.identityHashCode(proxy);
            case "equals":
                return args != null && proxy == args[0];
            case "toString":
                return "MirrorLampSource.events";
            default:
                return null;
        }
    };

    private void onEvent(Object value) {
        int id = intOf(value, getter(value, 0));
        if (id < 0 || (id != blindSpotId && id != doorLeftId && id != doorRightId)) {
            return;
        }
        if (Looper.myLooper() == looper) {
            handle(value, id);
            return;
        }
        Handler h = handler;
        if (h != null && !stopped) {
            h.post(() -> handle(value, id));
        }
    }

    private void handle(Object value, int id) {
        if (stopped || base == null) {
            return;
        }
        MirrorLamps.Lamp lamp = lampOf(id, intOf(value, getter(value, 1)));
        if (lamp == null) {
            return;
        }
        update(lamps.with(lamp, MirrorLamps.on(call(value, getter(value, 2)))));
    }

    private MirrorLamps.Lamp lampOf(int id, int area) {
        if (id == blindSpotId) {
            return area == AREA_LEFT ? MirrorLamps.Lamp.BLIND_SPOT_LEFT
                    : area == AREA_RIGHT ? MirrorLamps.Lamp.BLIND_SPOT_RIGHT : null;
        }
        if (id == doorLeftId) {
            return MirrorLamps.Lamp.DOOR_WARNING_LEFT;
        }
        return id == doorRightId ? MirrorLamps.Lamp.DOOR_WARNING_RIGHT : null;
    }

    private MirrorLamps readAll() {
        MirrorLamps read = MirrorLamps.UNKNOWN;
        for (MirrorLamps.Lamp lamp : MirrorLamps.Lamp.values()) {
            read = read.with(lamp, read(lamp));
        }
        return read;
    }

    private void reconcile() {
        if (stopped || base == null) {
            return;
        }
        MirrorLamps read = lamps;
        for (MirrorLamps.Lamp lamp : MirrorLamps.Lamp.values()) {
            if (Boolean.TRUE.equals(read.get(lamp))) {
                read = read.with(lamp, read(lamp));
            }
        }
        update(read);
        scheduleReconcile();
    }

    private void scheduleReconcile() {
        Handler h = handler;
        if (h == null || stopped) {
            return;
        }
        h.removeCallbacks(reconcile);
        if (base != null && lamps.anyOn()) {
            h.postDelayed(reconcile, RECONCILE_MS);
        }
    }

    private Boolean read(MirrorLamps.Lamp lamp) {
        int id;
        int area;
        switch (lamp) {
            case BLIND_SPOT_LEFT:
                id = blindLeftListed ? blindSpotId : -1;
                area = AREA_LEFT;
                break;
            case BLIND_SPOT_RIGHT:
                id = blindRightListed ? blindSpotId : -1;
                area = AREA_RIGHT;
                break;
            case DOOR_WARNING_LEFT:
                id = doorLeftId;
                area = doorLeftArea;
                break;
            default:
                id = doorRightId;
                area = doorRightArea;
                break;
        }
        Method get = getProperty;
        if (id < 0 || get == null || base == null) {
            return null;
        }
        try {
            Object value = get.invoke(base, types.get(id), id, area);
            return value == null ? null : MirrorLamps.on(call(value, getter(value, 2)));
        } catch (Throwable t) {
            if (!readFailureNoted) {
                readFailureNoted = true;
                BlackBox.note("后视镜灯：读不到 " + lamp + "（" + describe(t) + "），之后同样的不再记");
            }
            return null;
        }
    }

    private void update(MirrorLamps next) {
        if (next == lamps) {
            return;
        }
        boolean changed = !next.equals(lamps);
        lamps = next;
        if (changed) {
            BlackBox.note("后视镜灯：" + next);
            telemetry.publishLamps(this, next);
        }
        scheduleReconcile();
    }

    private void report(Link link, String detail) {
        telemetry.lampsReported(this, link, detail);
    }

    private Method getter(Object value, int which) {
        Method m = which == 0 ? idGetter : which == 1 ? areaGetter : valueGetter;
        if (m != null && m.getDeclaringClass().isInstance(value)) {
            return m;
        }
        try {
            Class<?> c = value.getClass();
            m = c.getMethod(which == 0 ? "getPropertyId" : which == 1 ? "getAreaId" : "getValue");
        } catch (NoSuchMethodException e) {
            return null;
        }
        if (which == 0) {
            idGetter = m;
        } else if (which == 1) {
            areaGetter = m;
        } else {
            valueGetter = m;
        }
        return m;
    }

    private static Object call(Object target, Method m) {
        if (m == null) {
            return null;
        }
        try {
            return m.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int intOf(Object target, Method m) {
        Object v = call(target, m);
        return v instanceof Integer ? (Integer) v : -1;
    }

    private static int constant(Class<?> manager, String name) {
        try {
            Field f = manager.getField(name);
            return f.getType() == int.class ? f.getInt(null) : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static Map<Integer, Object> configs(Object b) throws Exception {
        Map<Integer, Object> out = new HashMap<>();
        Object list = b.getClass().getMethod("getPropertyList").invoke(b);
        if (list instanceof List) {
            for (Object config : (List<?>) list) {
                if (config == null) {
                    continue;
                }
                Object id = config.getClass().getMethod("getPropertyId").invoke(config);
                if (id instanceof Integer) {
                    out.put((Integer) id, config);
                }
            }
        }
        return out;
    }

    private static int listed(Map<Integer, Object> configs, int id) {
        return id >= 0 && configs.containsKey(id) ? id : -1;
    }

    private static int[] areas(Object config) {
        if (config == null) {
            return new int[0];
        }
        try {
            Object areas = config.getClass().getMethod("getAreaIds").invoke(config);
            return areas instanceof int[] ? (int[]) areas : new int[0];
        } catch (Throwable t) {
            return new int[0];
        }
    }

    private static int firstArea(Object config) {
        int[] areas = areas(config);
        return areas.length > 0 ? areas[0] : 0;
    }

    private static boolean contains(int[] values, int value) {
        for (int v : values) {
            if (v == value) {
                return true;
            }
        }
        return false;
    }

    private static Class<?> type(Object config) {
        if (config == null) {
            return Integer.class;
        }
        try {
            Object type = config.getClass().getMethod("getPropertyType").invoke(config);
            return type instanceof Class ? (Class<?>) type : Integer.class;
        } catch (Throwable t) {
            return Integer.class;
        }
    }

    private static Field field(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            try {
                return k.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static Method oneArgument(Class<?> c, String name) {
        for (Method m : c.getMethods()) {
            if (m.getName().equals(name) && m.getParameterTypes().length == 1) {
                return m;
            }
        }
        return null;
    }

    static String describe(Throwable t) {
        Throwable e = t;
        while (e instanceof InvocationTargetException && e.getCause() != null) {
            e = e.getCause();
        }
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
    }
}
