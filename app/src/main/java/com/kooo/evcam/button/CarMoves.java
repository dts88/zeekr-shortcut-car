/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 jlunnn - https://github.com/jlunnn
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.telemetry.CarAccess;
import com.kooo.evcam.telemetry.CarNames;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.BiPredicate;

public final class CarMoves {

    static final long BACK_MS = 1000;
    static final long BACK_STEP_MS = 100;
    static final double STANDSTILL_KMH = 1.0;
    static final long FRAGRANCE_RECHECK_MS = 400;
    static final long DOOR_BACK_MS = 15_000;
    static final long DOOR_STEP_MS = 200;
    static final long DOOR_GAP_MS = 200;
    static final int VOLUME_UP_MAX = 5;
    static final long VOLUME_GAP_MS = 40;
    static final String TEMP_FIELD = "HVAC_FUNC_TEMP";
    static final float TEMP_STEP = 0.5f;
    static final float TEMP_MIN = 15.5f;
    static final float TEMP_MAX = 28.5f;
    static final String SPORT_SAVED = "sport_saved_mode";

    public static final int CIRCULATION_INNER = 1;
    public static final int CIRCULATION_OUTER = 2;
    public static final int CIRCULATION_AUTO = 3;

    static final int FOG_FLASHES = 3;
    static final long FOG_ON_MS = 350;
    static final long FOG_OFF_MS = 350;

    public enum Result {
        DONE,
        NO_CHANGE,
        UNAVAILABLE,
        POWER_SAVING,
        MOVING,
        NOT_FITTED
    }

    interface Job {
        Result run(Car car);
    }

    interface Names {
        Integer function(String iface, String field);

        int zone(String name);

        default int window(String name) {
            return CarNames.window(name);
        }
    }

    interface Memory {
        int get(String key, int fallback);

        void put(String key, int value);
    }

    interface Sleeper {
        void sleep(long ms);
    }

    private static final Names SYSTEM_NAMES = new Names() {
        @Override
        public Integer function(String iface, String field) {
            return CarNames.function(iface, field);
        }

        @Override
        public int zone(String name) {
            return CarNames.zone(name);
        }
    };

    private CarMoves() {
    }

    private static Handler handler;
    private static Handler main;

    private static synchronized Handler handler() {
        if (handler == null) {
            HandlerThread thread = new HandlerThread("SmartButtonCar");
            thread.start();
            handler = new Handler(thread.getLooper());
            main = new Handler(Looper.getMainLooper());
        }
        return handler;
    }

    static void run(Context app, String key, Job job, Consumer<Result> done) {
        run(app, CameraKeeper.Why.BUTTON, key, job, done);
    }

    static void run(Context app, CameraKeeper.Why why, String key, Job job, Consumer<Result> done) {
        run(app, why == CameraKeeper.Why.FLOATING ? By.FLOATING : By.BUTTON, key, job, done);
    }

    private enum By {
        BUTTON, FLOATING, AUTOMATION
    }

    private static void run(Context app, By by, String key, Job job, Consumer<Result> done) {
        Handler h = handler();
        Handler back = main;
        h.post(() -> {
            CarAccess access = Telemetry.get().carAccess();
            Result result;
            String detail;
            if (by != By.BUTTON && by != By.FLOATING && UserExit.isExited(app)) {
                result = Result.UNAVAILABLE;
                detail = "user exited";
            } else if (access == null) {
                result = Result.UNAVAILABLE;
                detail = "car interface not connected";
            } else {
                Car car = new Car(access, SYSTEM_NAMES, SystemClock::sleep, memory(app), app);
                if (by != By.BUTTON && by != By.FLOATING) {
                    car.blocked = () -> UserExit.isExited(app);
                }
                try {
                    result = job.run(car);
                } catch (RuntimeException e) {
                    result = Result.UNAVAILABLE;
                    car.note("failed: " + e);
                }
                detail = car.detail();
            }
            BlackBox.note((by == By.AUTOMATION ? "自动化 " : by == By.FLOATING ? "悬浮按钮动作 " : "灵动贴动作 ")
                    + key + "：" + result + "（" + detail + "）");
            Result r = result;
            back.post(() -> done.accept(r));
        });
    }

    public enum Target {
        SENTRY, DRIVE_MODE, CIRCULATION, REAR_CLIMATE, HILL_DESCENT, LOW_SPEED_BRAKING, TAILGATE_LIMIT, FRONT_CLIMATE,
        PARK_COMFORT
    }

    public static final int TAILGATE_MIN = 50;
    public static final int TAILGATE_MAX = 95;
    static final String PARK_COMFORT_FIELD = "SETTING_FUNC_PARK_COMFORT_MODE_TIMER";
    static final float PARK_COMFORT_ALWAYS = 8.5f;

    public static final class Outcome {
        public final Result result;
        public final Integer before;

        public Outcome(Result result, Integer before) {
            this.result = result;
            this.before = before;
        }
    }

    public static void automationRead(Context app, Target target, Consumer<Integer> seen) {
        query(app, c -> value(c, target), seen);
    }

    public static void automationAvailable(Context app, Target target, Consumer<Integer> seen) {
        query(app, c -> available(c, target), seen);
    }

    public static void automationWrite(Context app, String key, Target target, int value,
                                       BiPredicate<Integer, String> stillWanted, Consumer<Outcome> done) {
        Integer[] before = {null};
        run(app, By.AUTOMATION, key, automationJob(target, value, stillWanted, before),
                result -> done.accept(new Outcome(result, before[0])));
    }

    public static void automationRestore(Context app, String key, Target target, int ours, int previous,
                                         Consumer<Result> done) {
        run(app, By.AUTOMATION, key + " restore", restoreJob(target, ours, previous), done);
    }

    static Job automationJob(Target target, int value, BiPredicate<Integer, String> stillWanted, Integer[] before) {
        return c -> {
            Integer cur = value(c, target);
            before[0] = cur;
            if (cur != null && cur == value) {
                c.note("already " + hex(cur));
                return Result.DONE;
            }
            Integer ignition = c.access.read(Signal.IGNITION.id);
            Object gear = Signal.GEAR.decode(c.access.sensorEvent(Signal.GEAR.id));
            String letter = gear instanceof String ? (String) gear : null;
            if (!stillWanted.test(ignition, letter)) {
                c.note("no longer wanted (gear " + (letter == null ? "?" : letter) + "), not written");
                return Result.MOVING;
            }
            return set(c, target, value, cur);
        };
    }

    static Job restoreJob(Target target, int ours, int previous) {
        return c -> {
            Integer cur = value(c, target);
            if (cur == null || cur != ours) {
                c.note("now " + hex(cur) + ", not " + hex(ours) + ": changed since, left");
                return Result.DONE;
            }
            return set(c, target, previous, cur);
        };
    }

    private static void query(Context app, java.util.function.Function<Car, Integer> read, Consumer<Integer> seen) {
        Handler h = handler();
        Handler back = main;
        h.post(() -> {
            CarAccess access = Telemetry.get().carAccess();
            Integer v = null;
            if (access != null && !UserExit.isExited(app)) {
                try {
                    v = read.apply(new Car(access, SYSTEM_NAMES, SystemClock::sleep, null, null));
                } catch (RuntimeException e) {
                    v = null;
                }
            }
            Integer out = v;
            back.post(() -> seen.accept(out));
        });
    }

    static Integer value(Car c, Target target) {
        switch (target) {
            case SENTRY: {
                Integer id = c.function(SENTRY_FIELD, SENTRY_IFACE);
                Integer v = id == null ? null : c.read(id, c.zone(CarNames.ALL));
                return v == null ? null : v == 1 || v == 2 ? Integer.valueOf(1) : v == 0 ? Integer.valueOf(0) : null;
            }
            case DRIVE_MODE:
                return c.access.read(Signal.DRIVE_MODE.id);
            case CIRCULATION: {
                Integer id = c.function("HVAC_FUNC_CIRCULATION", "IHvac");
                Integer v = id == null ? null : c.read(id, c.all());
                if (v == null) {
                    return null;
                }
                int offset = v - id;
                return offset >= CIRCULATION_INNER && offset <= CIRCULATION_AUTO ? Integer.valueOf(offset) : null;
            }
            case REAR_CLIMATE:
                return power(c, CarNames.ROW_2);
            case FRONT_CLIMATE:
                return power(c, CarNames.ROW_1);
            case HILL_DESCENT: {
                Integer id = c.function("SETTING_FUNC_HDC_SWITCH", "IADAS");
                Integer v = id == null ? null : c.access.read(id);
                return v != null && (v == 0 || v == 1) ? v : null;
            }
            case LOW_SPEED_BRAKING: {
                Integer id = c.function("SETTING_FUNC_PEB_MODE", "IADAS");
                Integer on = c.function("PEB_MODE_PEB", "IVehicle");
                Integer v = id == null ? null : c.access.read(id);
                if (v == null) {
                    return null;
                }
                return v == 0 ? Integer.valueOf(0) : on != null && v.intValue() == on ? Integer.valueOf(1) : null;
            }
            case TAILGATE_LIMIT: {
                Integer id = c.function("BCM_FUN_TAILGATE_PERC", "IBcm");
                Integer v = id == null ? null : c.access.read(id);
                return v != null && v >= 0 && v <= 100 ? v : null;
            }
            case PARK_COMFORT: {
                Integer id = c.function(PARK_COMFORT_FIELD, "IVehicle");
                Float v = id == null ? null : c.access.readFloat(id, c.all());
                if (v == null || v < 0f || v > PARK_COMFORT_ALWAYS + 0.01f) {
                    return null;
                }
                return v < 0.01f ? Integer.valueOf(0) : Integer.valueOf(1);
            }
            default:
                return null;
        }
    }

    static Integer available(Car c, Target target) {
        return target == Target.HILL_DESCENT ? hillDescentAvailable(c) : Integer.valueOf(1);
    }

    static Result set(Car c, Target target, int value, Integer before) {
        switch (target) {
            case SENTRY: {
                Integer id = c.function(SENTRY_FIELD, SENTRY_IFACE);
                return id == null ? Result.UNAVAILABLE : c.set(id, c.zone(CarNames.ALL), value == 1 ? 1 : 0);
            }
            case DRIVE_MODE:
                return c.writePlain(Signal.DRIVE_MODE.id, value, before);
            case CIRCULATION: {
                Integer id = c.function("HVAC_FUNC_CIRCULATION", "IHvac");
                if (id == null || value < CIRCULATION_INNER || value > CIRCULATION_AUTO) {
                    return Result.UNAVAILABLE;
                }
                int zone = c.all();
                if (value == CIRCULATION_INNER) {
                    Integer defrost = c.function("HVAC_FUNC_DEFROST_FRONT_MAX", "IHvac");
                    Integer on = defrost == null ? null : c.read(defrost, zone);
                    if (on == null || on != 0) {
                        c.note("front defrost " + hex(on) + ", circulation left at " + hex(before));
                        return Result.DONE;
                    }
                }
                return c.set(id, zone, id + value);
            }
            case REAR_CLIMATE: {
                Integer power = c.function("HVAC_FUNC_POWER", "IHvac");
                return power == null ? Result.UNAVAILABLE : c.set(power, c.zone(CarNames.ROW_2), value == 1 ? 1 : 0);
            }
            case HILL_DESCENT: {
                Integer id = c.function("SETTING_FUNC_HDC_SWITCH", "IADAS");
                if (id == null) {
                    return Result.UNAVAILABLE;
                }
                String status = c.access.status(id, c.all());
                if (!active(status)) {
                    c.note("hill descent " + status);
                    return Result.UNAVAILABLE;
                }
                if (before == null) {
                    c.note("hill descent switch unreadable, not written");
                    return Result.UNAVAILABLE;
                }
                return c.writePlain(id, value == 1 ? 1 : 0, before);
            }
            case LOW_SPEED_BRAKING: {
                Integer id = c.function("SETTING_FUNC_PEB_MODE", "IADAS");
                Integer on = c.function("PEB_MODE_PEB", "IVehicle");
                if (id == null || (value == 1 && on == null)) {
                    return Result.UNAVAILABLE;
                }
                return c.setPlain(id, value == 1 ? on : 0);
            }
            case TAILGATE_LIMIT: {
                Integer id = c.function("BCM_FUN_TAILGATE_PERC", "IBcm");
                if (id == null || value < TAILGATE_MIN || value > TAILGATE_MAX) {
                    return Result.UNAVAILABLE;
                }
                Integer trunk = c.read(Signal.DOOR_TRUNK.id, Signal.DOOR_TRUNK.zone);
                if (trunk == null || trunk != 0) {
                    c.note("tailgate " + (trunk == null ? "?" : "open") + ", limit not written");
                    return Result.MOVING;
                }
                if (!c.write(id, 0, value)) {
                    return Result.UNAVAILABLE;
                }
                return c.back(() -> c.access.read(id), value, before);
            }
            case PARK_COMFORT: {
                Integer id = c.function(PARK_COMFORT_FIELD, "IVehicle");
                if (id == null || !c.writeFloat(id, c.all(), value == 1 ? PARK_COMFORT_ALWAYS : 0f)) {
                    return Result.UNAVAILABLE;
                }
                return c.back(() -> value(c, Target.PARK_COMFORT), value == 1 ? 1 : 0, before);
            }
            default:
                c.note(target + " is read-only");
                return Result.UNAVAILABLE;
        }
    }

    static Integer hillDescentAvailable(Car c) {
        Integer id = c.function("SETTING_FUNC_HDC_SWITCH", "IADAS");
        if (id == null) {
            return null;
        }
        String status = c.access.status(id, c.all());
        if (active(status)) {
            return 1;
        }
        if (status != null) {
            String s = status.trim().toLowerCase(Locale.US);
            if (s.equals("notactive") || s.endsWith(".notactive")) {
                return 0;
            }
        }
        return null;
    }

    private static Integer power(Car c, String row) {
        Integer power = c.function("HVAC_FUNC_POWER", "IHvac");
        Integer v = power == null ? null : c.read(power, c.zone(row));
        return v != null && (v == 0 || v == 1) ? v : null;
    }

    private static final java.util.Map<String, Turning> turning = new java.util.HashMap<>();

    private static final class Turning {
        int delta;
        java.util.function.BiConsumer<Result, String> done;
    }

    static void dial(Context app, String key, KnobDials.Dial dial, int delta,
                     java.util.function.BiConsumer<Result, String> done) {
        if (delta != 0) {
            synchronized (turning) {
                Turning t = turning.get(key);
                if (t != null) {
                    t.delta += delta;
                    t.done = done;
                    return;
                }
                t = new Turning();
                t.delta = delta;
                t.done = done;
                turning.put(key, t);
            }
        }
        Handler h = handler();
        Handler back = main;
        h.post(() -> {
            CarAccess access = Telemetry.get().carAccess();
            Car car = access == null ? null : new Car(access, SYSTEM_NAMES, SystemClock::sleep, memory(app), app);
            Result result = car == null ? Result.UNAVAILABLE : Result.DONE;
            String text = null;
            int total = 0;
            int writes = 0;
            java.util.function.BiConsumer<Result, String> finish = done;
            if (delta != 0) {
                for (Turning got = claim(key); got.delta != 0; got = claim(key)) {
                    finish = got.done;
                    total += got.delta;
                    writes++;
                    if (car != null) {
                        try {
                            result = dial.turn(car, got.delta);
                        } catch (RuntimeException e) {
                            result = Result.UNAVAILABLE;
                            car.note("failed: " + e);
                        }
                    }
                }
            }
            if (car != null) {
                try {
                    text = dial.shown(car, app, total);
                } catch (RuntimeException e) {
                    car.note("failed: " + e);
                }
            }
            if (delta != 0) {
                String detail = car == null ? "car interface not connected" : car.detail();
                BlackBox.note("X旋钮动作 " + key + " " + total + (writes > 1 ? "（并成 " + writes + " 次写）" : "")
                        + "：" + result + "（" + detail + "）");
            }
            Result r = result;
            String t = text;
            java.util.function.BiConsumer<Result, String> callback = finish;
            back.post(() -> callback.accept(r, t));
        });
    }

    private static Turning claim(String key) {
        synchronized (turning) {
            Turning t = turning.get(key);
            Turning got = new Turning();
            if (t == null) {
                return got;
            }
            got.delta = t.delta;
            got.done = t.done;
            t.delta = 0;
            if (got.delta == 0) {
                turning.remove(key);
            }
            return got;
        }
    }

    static void look(Context app, KnobDials.Dial dial, Consumer<KnobDials.Positions> seen) {
        Handler h = handler();
        Handler back = main;
        h.post(() -> {
            CarAccess access = Telemetry.get().carAccess();
            KnobDials.Positions positions = null;
            if (access != null) {
                Car car = new Car(access, SYSTEM_NAMES, SystemClock::sleep, memory(app), app);
                try {
                    positions = dial.positions(car, app);
                } catch (RuntimeException e) {
                    positions = null;
                }
            }
            KnobDials.Positions p = positions;
            back.post(() -> seen.accept(p));
        });
    }

    private static Memory memory(Context app) {
        SharedPreferences prefs = app.getSharedPreferences(SmartButtons.STATE, Context.MODE_PRIVATE);
        return new Memory() {
            @Override
            public int get(String key, int fallback) {
                return prefs.getInt(key, fallback);
            }

            @Override
            public void put(String key, int value) {
                prefs.edit().putInt(key, value).apply();
            }
        };
    }

    static int glow() {
        CarAccess access = Telemetry.get().carAccess();
        return access == null ? -1 : glow(new Car(access, SYSTEM_NAMES, SystemClock::sleep, null, null));
    }

    static final int KEEP_TINT = -2;
    static final int[] THEMES = {0xE9947D, 0xD6ADF1, 0x78E8C9, 0xED9049, 0x76ABE8, 0xD1E259};

    static int glow(Car car) {
        Integer zones = car.function("SETTING_FUNC_AMBIENCE_LIGHT_MAINZONES", "IAmbienceLight");
        Integer on = zones == null ? null : car.access.read(zones);
        if (on == null || on != 1) {
            return -1;
        }
        Integer main = car.function("SETTING_FUNC_AMBIENCE_LIGHT_MAINCOLOR", "IAmbienceLight", "IVehicle");
        Integer mode = main == null ? null : car.access.read(main);
        if (main != null && mode != null && mode == main + 4) {
            return KEEP_TINT;
        }
        if (main != null && mode != null && mode == main + 1) {
            Integer theme = car.function("SETTING_FUNC_AMBIENCE_LIGHT_THEME_COLOR", "IAmbienceLight");
            Integer n = theme == null ? null : car.access.read(theme);
            return THEMES[n != null && n >= 1 && n <= THEMES.length ? n - 1 : 0];
        }
        for (String field : new String[] {"SETTING_FUNC_AMBIENCE_LIGHT_MAINZONES_COLOR_SET",
                "SETTING_FUNC_AMBIENCE_LIGHT_TOPZONES_COLOR_SET"}) {
            Integer id = car.function(field, "IAmbienceLight");
            Integer color = id == null ? null : car.access.read(id);
            if (color != null && (color >>> 24) != 0) {
                return color & 0xFFFFFF;
            }
        }
        return -1;
    }

    static final class Car {
        final CarAccess access;
        final Names names;
        final Sleeper sleeper;
        final Memory memory;
        final Context app;
        BooleanSupplier blocked;
        private final StringBuilder detail = new StringBuilder();

        Car(CarAccess access, Names names, Sleeper sleeper, Memory memory, Context app) {
            this.access = access;
            this.names = names;
            this.sleeper = sleeper;
            this.memory = memory;
            this.app = app;
        }

        void note(String text) {
            if (detail.length() > 0) {
                detail.append("; ");
            }
            detail.append(text);
        }

        String detail() {
            return detail.toString();
        }

        int zone(String name) {
            return names.zone(name);
        }

        int all() {
            return names.zone(CarNames.ALL);
        }

        Integer function(String field, String... ifaces) {
            for (String iface : ifaces) {
                Integer id = names.function(iface, field);
                if (id != null) {
                    return id;
                }
            }
            note("no " + field);
            return null;
        }

        Integer read(int id, int zone) {
            if (zone == all()) {
                Integer v = access.read(id, zone);
                return v != null ? v : access.read(id);
            }
            return access.read(id, zone);
        }

        boolean write(int id, int zone, int value) {
            if (blocked()) {
                return false;
            }
            boolean accepted = access.write(id, zone, value);
            if (!accepted && zone == all()) {
                if (blocked()) {
                    return false;
                }
                accepted = access.write(id, value);
            }
            note(String.format(Locale.US, "write %s@%s=%s %s", hex(id), hex(zone), hex(value), accepted ? "ok" : "refused"));
            return accepted;
        }

        boolean writeFloat(int id, int zone, float value) {
            if (blocked()) {
                return false;
            }
            boolean accepted = access.writeFloat(id, zone, value);
            note(String.format(Locale.US, "write %s@%s=%s %s", hex(id), hex(zone), value, accepted ? "ok" : "refused"));
            return accepted;
        }

        Result set(int id, int zone, int value) {
            Integer before = read(id, zone);
            if (!write(id, zone, value)) {
                return Result.UNAVAILABLE;
            }
            return back(() -> read(id, zone), value, before);
        }

        private boolean blocked() {
            if (blocked == null || !blocked.getAsBoolean()) {
                return false;
            }
            note("user exited, not written");
            return true;
        }

        Result setPlain(int id, int value) {
            return writePlain(id, value, access.read(id));
        }

        Result writePlain(int id, int value, Integer before) {
            if (blocked()) {
                return Result.UNAVAILABLE;
            }
            boolean accepted = access.write(id, value);
            note(String.format(Locale.US, "write %s=%s %s", hex(id), hex(value), accepted ? "ok" : "refused"));
            if (!accepted) {
                return Result.UNAVAILABLE;
            }
            return back(() -> access.read(id), value, before);
        }

        Result changed(java.util.function.Supplier<Integer> reader, int before) {
            Integer seen = null;
            for (long n = BACK_MS / BACK_STEP_MS, waited = BACK_STEP_MS; n > 0; n--, waited += BACK_STEP_MS) {
                sleeper.sleep(BACK_STEP_MS);
                seen = reader.get();
                if (seen != null && seen != before) {
                    note("changed to " + hex(seen) + " after " + waited + " ms");
                    return Result.DONE;
                }
            }
            note("still " + hex(seen) + " after " + BACK_MS + " ms");
            return Result.NO_CHANGE;
        }

        private Result back(java.util.function.Supplier<Integer> reader, int value, Integer before) {
            Integer seen = null;
            for (long n = BACK_MS / BACK_STEP_MS, waited = BACK_STEP_MS; n > 0; n--, waited += BACK_STEP_MS) {
                sleeper.sleep(BACK_STEP_MS);
                seen = reader.get();
                if (seen != null && seen == value) {
                    note("back after " + waited + " ms");
                    return Result.DONE;
                }
            }
            note("before " + hex(before) + ", still " + hex(seen) + " after " + BACK_MS + " ms");
            return Result.NO_CHANGE;
        }

        Result closed(List<Signal> doors) {
            for (long waited = DOOR_STEP_MS; waited <= DOOR_BACK_MS; waited += DOOR_STEP_MS) {
                sleeper.sleep(DOOR_STEP_MS);
                if (allClosed(doors)) {
                    note("closed after " + waited + " ms");
                    return Result.DONE;
                }
            }
            StringBuilder still = new StringBuilder();
            boolean stopped = false;
            for (Signal door : doors) {
                Integer v = read(door.id, door.zone);
                stopped |= v != null && v == door.id + 1;
                still.append(' ').append(hex(door.zone)).append('=').append(hex(v));
            }
            note((stopped ? "stopped halfway" : "not closed") + " after " + DOOR_BACK_MS + " ms:" + still);
            return stopped ? Result.UNAVAILABLE : Result.NO_CHANGE;
        }

        private boolean allClosed(List<Signal> doors) {
            for (Signal door : doors) {
                Integer v = read(door.id, door.zone);
                if (v == null || v != 0) {
                    return false;
                }
            }
            return true;
        }

        boolean powerSaving() {
            Integer id = names.function("IVehicle", "SETTING_FUNC_POWER_SAVING_MODE");
            if (id == null) {
                return false;
            }
            Integer v = read(id, all());
            return v != null && v == 1;
        }

        boolean standingStill() {
            Float mps = access.sensor(Signal.SPEED.id);
            note("speed " + (mps == null ? "?" : String.format(Locale.US, "%.1f km/h", mps * 3.6f)));
            return mps != null && mps * 3.6 <= STANDSTILL_KMH;
        }
    }

    static Job saving(Job job) {
        return c -> c.powerSaving() ? Result.POWER_SAVING : job.run(c);
    }

    static Job standstill(Job job) {
        return c -> c.standingStill() ? job.run(c) : Result.MOVING;
    }

    private static final String SENTRY_IFACE = "IVehicle";
    private static final String SENTRY_FIELD = "SETTING_FUNC_VSTD_MODE_STS";

    static Job sentryToggle() {
        return toggle(SENTRY_IFACE, SENTRY_FIELD, CarNames.ALL);
    }

    static Job parkComfortToggle() {
        return c -> {
            Integer cur = value(c, Target.PARK_COMFORT);
            return set(c, Target.PARK_COMFORT, cur != null && cur == 1 ? 0 : 1, cur);
        };
    }

    static Job sentryOn() {
        return c -> {
            Integer id = c.function(SENTRY_FIELD, SENTRY_IFACE);
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.zone(CarNames.ALL);
            Integer cur = c.read(id, zone);
            if (cur != null && (cur == 1 || cur == 2)) {
                c.note("already " + hex(cur));
                return Result.DONE;
            }
            return c.set(id, zone, 1);
        };
    }

    static Job sentryOff() {
        return c -> {
            Integer id = c.function(SENTRY_FIELD, SENTRY_IFACE);
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.zone(CarNames.ALL);
            Integer cur = c.read(id, zone);
            if (cur != null && cur == 0) {
                c.note("already " + hex(cur));
                return Result.DONE;
            }
            if (cur == null || cur != 1) {
                c.note(SENTRY_FIELD + " read " + hex(cur) + ", not 0/1");
                return Result.UNAVAILABLE;
            }
            return c.set(id, zone, 0);
        };
    }

    static String failureText(Context app, String label, Result result) {
        switch (result) {
            case DONE:
                return null;
            case NO_CHANGE:
                return app.getString(com.kooo.evcam.R.string.msg_car_action_no_change, label);
            case POWER_SAVING:
                return app.getString(com.kooo.evcam.R.string.msg_car_action_power_saving);
            case MOVING:
                return app.getString(com.kooo.evcam.R.string.msg_car_action_standstill);
            case NOT_FITTED:
                return app.getString(com.kooo.evcam.R.string.msg_car_action_no_fragrance);
            case UNAVAILABLE:
            default:
                return app.getString(com.kooo.evcam.R.string.msg_car_action_unavailable, label);
        }
    }

    static Job toggle(String iface, String field, String zoneName) {
        return toggleAny(field, zoneName, iface);
    }

    static Job toggleAny(String field, String zoneName, String... ifaces) {
        return c -> {
            Integer id = c.function(field, ifaces);
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.zone(zoneName);
            Integer cur = c.read(id, zone);
            Integer next = flipped(cur);
            if (next == null) {
                c.note(field + " read " + hex(cur) + ", not 0/1");
                return Result.UNAVAILABLE;
            }
            return c.set(id, zone, next);
        };
    }

    static Job mirrors() {
        return c -> {
            Integer id = c.function("BCM_FUNC_FOLD_REAR_MIRROR", "IBcm");
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.all();
            Integer cur = c.read(id, zone);
            if (cur == null || (cur != 0 && cur != 1)) {
                c.note("mirror read " + hex(cur) + ", not 0/1");
                return Result.UNAVAILABLE;
            }
            if (!c.write(id, zone, cur)) {
                return Result.UNAVAILABLE;
            }
            return c.changed(() -> c.read(id, zone), cur);
        };
    }

    static Job closeDoors(Signal... doors) {
        return c -> {
            List<Signal> closing = new ArrayList<>();
            int known = 0;
            int open = 0;
            for (Signal door : doors) {
                String which = "door " + hex(door.zone);
                Integer cur = c.read(door.id, door.zone);
                if (cur == null || (cur != 0 && cur != 1 && cur != door.id + 1)) {
                    c.note(which + " read " + hex(cur));
                    continue;
                }
                known++;
                if (cur == 0) {
                    c.note(which + " closed");
                    continue;
                }
                open++;
                String status = c.access.status(door.id, door.zone);
                if (!active(status)) {
                    c.note(which + " " + (status == null ? "status ?" : status));
                    continue;
                }
                if (!closing.isEmpty()) {
                    c.sleeper.sleep(DOOR_GAP_MS);
                }
                if (c.write(door.id, door.zone, 0)) {
                    closing.add(door);
                }
            }
            if (known == 0) {
                return Result.UNAVAILABLE;
            }
            if (open == 0) {
                return Result.DONE;
            }
            if (closing.isEmpty()) {
                return Result.UNAVAILABLE;
            }
            return c.closed(closing);
        };
    }

    static Job onUnlessOn(String iface, String field, String zoneName) {
        return c -> {
            Integer id = c.function(field, iface);
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.zone(zoneName);
            Integer cur = c.read(id, zone);
            return c.set(id, zone, cur != null && cur == 1 ? 0 : 1);
        };
    }

    static Job levels(String iface, String field, String zoneName) {
        return c -> {
            Integer id = c.function(field, iface);
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.zone(zoneName);
            return c.set(id, zone, nextLevel(id, c.read(id, zone)));
        };
    }

    static Job rearSeatsHeat() {
        return c -> {
            Integer id = c.function("HVAC_FUNC_SEAT_HEATING", "IHvac");
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int left = c.zone(CarNames.ROW_2_LEFT);
            int v = nextLevel(id, c.read(id, left));
            Result l = c.set(id, left, v);
            Result r = c.set(id, c.zone(CarNames.ROW_2_RIGHT), v);
            return l == Result.DONE ? r : l;
        };
    }

    static Job massage(String zoneName) {
        return c -> {
            Integer sw = c.function("HVAC_FUNC_SEAT_MASSAGE_SWITCH", "IHvac");
            Integer level = c.function("HVAC_FUNC_SEAT_MASSAGE", "IHvac");
            if (sw == null || level == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.zone(zoneName);
            Integer on = c.read(sw, zone);
            Integer cur = c.read(level, zone);
            if (on == null || on == 0) {
                c.write(sw, zone, 1);
                return c.set(level, zone, level + 3);
            }
            if (cur != null && cur == level + 1) {
                return c.set(sw, zone, 0);
            }
            return c.set(level, zone, nextLevel(level, cur));
        };
    }

    static Job circulation() {
        return c -> {
            Integer id = c.function("HVAC_FUNC_CIRCULATION", "IHvac");
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.all();
            return c.set(id, zone, next(c.read(id, zone), id + 2, id + 3, id + 2, id + 1));
        };
    }

    static Job write(String iface, String field, String zoneName, int value) {
        return c -> {
            Integer id = c.function(field, iface);
            return id == null ? Result.UNAVAILABLE : c.set(id, c.zone(zoneName), value);
        };
    }

    static Job drivingLights() {
        return c -> {
            Integer day = c.function("BCM_FUNC_AUX_DAY_TI_RUNNG_LI_SWITCH", "ILamp");
            Integer position = c.function("BCM_FUNC_AUX_POSN_LAMP_SWITCH", "ILamp");
            if (day == null || position == null) {
                return Result.UNAVAILABLE;
            }
            int zone = c.all();
            Integer cur = c.read(position, zone);
            int v = cur != null && cur == 1 ? 0 : 1;
            c.write(day, zone, v);
            return c.set(position, zone, v);
        };
    }

    static Job rearFogFlash() {
        return c -> {
            int id = Signal.REAR_FOG.id;
            Integer before = c.access.read(id);
            c.note("before " + hex(before));
            boolean accepted = false;
            boolean sawOn = false;
            for (int i = 0; i < FOG_FLASHES; i++) {
                boolean on = c.access.write(id, 1);
                accepted |= on;
                c.sleeper.sleep(FOG_ON_MS);
                Integer mid = c.access.read(id);
                boolean off = c.access.write(id, 0);
                accepted |= off;
                c.sleeper.sleep(FOG_OFF_MS);
                Integer after = c.access.read(id);
                sawOn |= mid != null && mid == 1;
                c.note("flash " + (i + 1) + ": on " + (on ? "ok" : "refused") + "->" + hex(mid)
                        + ", off " + (off ? "ok" : "refused") + "->" + hex(after));
            }
            if (!accepted) {
                return Result.UNAVAILABLE;
            }
            return sawOn ? Result.DONE : Result.NO_CHANGE;
        };
    }

    static Job fragrance() {
        return c -> {
            Integer sw = c.function("HVAC_FUNC_AIR_FRAGRANCE_SWITCH", "IHvac");
            Integer level = c.function("HVAC_FUNC_AIR_FRAGRANCE_LEVEL", "IFragrance", "IHvac");
            Integer slots = c.function("HVAC_FUNC_AIR_FRAGRANCE_SLOT", "IFragrance");
            Integer type = c.function("HVAC_FUNC_AIR_FRAGRANCE_TYPE_ID", "IFragrance");
            if (sw == null || level == null || slots == null || type == null) {
                return Result.UNAVAILABLE;
            }
            boolean fitted = false;
            int slot = 0;
            for (int n = 1; n <= 3; n++) {
                int s = slots + n;
                fitted |= fitted(c.access.read(type, s));
                Integer inUse = c.access.read(slots, s);
                if (inUse != null && inUse == 1 && slot == 0) {
                    slot = s;
                }
            }
            if (!fitted) {
                return Result.NOT_FITTED;
            }
            if (slot == 0) {
                slot = slots + 1;
            }
            Integer on = c.access.read(sw, 0);
            if (on == null || on == 0) {
                c.write(level, slot, level + 1);
                c.write(sw, 0, 1);
                c.sleeper.sleep(FRAGRANCE_RECHECK_MS);
                Integer again = c.access.read(sw, 0);
                if (again == null || again == 0) {
                    c.write(sw, 0, 1);
                    c.write(level, slot, level + 1);
                }
                return c.back(() -> c.access.read(sw, 0), 1, on);
            }
            int v = next(c.access.read(level, slot), level + 1, 0, level + 1, level + 2, level + 3);
            Result r = c.set(level, slot, v);
            if (v == 0) {
                c.write(sw, 0, 0);
            }
            return r;
        };
    }

    static Job driveMode(int mode) {
        return c -> c.setPlain(Signal.DRIVE_MODE.id, mode);
    }

    static Job sport() {
        return c -> {
            int id = Signal.DRIVE_MODE.id;
            Integer cur = c.access.read(id);
            if (cur != null && cur == Signal.DRIVE_MODE_SPORT) {
                return c.setPlain(id, c.memory.get(SPORT_SAVED, Signal.DRIVE_MODE_STANDARD));
            }
            if (cur != null) {
                c.memory.put(SPORT_SAVED, cur);
            }
            return c.setPlain(id, Signal.DRIVE_MODE_SPORT);
        };
    }

    static Job volume(int steps) {
        return volume(steps, AudioManager.STREAM_MUSIC);
    }

    static Job volume(int steps, int stream) {
        return c -> {
            AudioManager audio = c.app == null ? null : c.app.getSystemService(AudioManager.class);
            if (audio == null || steps == 0) {
                return Result.UNAVAILABLE;
            }
            int n = steps > 0 ? Math.min(steps, VOLUME_UP_MAX) : -steps;
            int direction = steps > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
            for (int i = 0; i < n; i++) {
                audio.adjustSuggestedStreamVolume(direction, stream, AudioManager.FLAG_SHOW_UI);
                if (i + 1 < n) {
                    c.sleeper.sleep(VOLUME_GAP_MS);
                }
            }
            c.note("volume " + (steps > 0 ? "+" : "-") + n + " via the suggested stream " + stream);
            return Result.DONE;
        };
    }

    static Job temperature(int steps) {
        return temperature(steps, true, CarNames.DRIVER, CarNames.PASSENGER);
    }

    static Job temperature(int steps, boolean open, String... zoneNames) {
        return c -> {
            Integer id = c.function(TEMP_FIELD, "IHvac");
            if (id == null) {
                return Result.UNAVAILABLE;
            }
            int first = c.zone(zoneNames[0]);
            Float now = c.access.readFloat(id, first);
            if (now == null) {
                c.note("temperature unreadable");
                return Result.UNAVAILABLE;
            }
            float to = nextTemperature(now, steps);
            c.note(String.format(Locale.US, "temperature %.1f -> %.1f", now, to));
            if (to == now) {
                return Result.DONE;
            }
            if (open) {
                openClimate(c, c.zone(CarNames.ROW_1));
            }
            boolean accepted = true;
            for (String name : zoneNames) {
                accepted &= c.access.writeFloat(id, c.zone(name), to);
            }
            c.note(accepted ? "written" : "refused");
            if (!accepted) {
                return Result.UNAVAILABLE;
            }
            for (long n = BACK_MS / BACK_STEP_MS, waited = BACK_STEP_MS; n > 0; n--, waited += BACK_STEP_MS) {
                c.sleeper.sleep(BACK_STEP_MS);
                Float seen = c.access.readFloat(id, first);
                if (seen != null && Math.abs(seen - to) < 0.01f) {
                    c.note("back after " + waited + " ms");
                    return Result.DONE;
                }
            }
            c.note("not back after " + BACK_MS + " ms");
            return Result.NO_CHANGE;
        };
    }

    static void openClimate(Car c, int row) {
        Integer power = c.function("HVAC_FUNC_POWER", "IHvac");
        if (power == null) {
            return;
        }
        Integer on = c.read(power, row);
        if (on == null || on != 1) {
            c.write(power, row, 1);
        }
    }

    static float nextTemperature(float now, int steps) {
        float to = Math.round((now + TEMP_STEP * steps) * 2) / 2f;
        return Math.max(TEMP_MIN, Math.min(TEMP_MAX, to));
    }

    static boolean active(String status) {
        if (status == null) {
            return false;
        }
        String s = status.trim().toLowerCase(Locale.US);
        return s.equals("active") || s.endsWith(".active");
    }

    static Integer flipped(Integer cur) {
        if (cur == null) {
            return null;
        }
        return cur == 0 ? Integer.valueOf(1) : cur == 1 ? Integer.valueOf(0) : null;
    }

    static int next(Integer cur, int unknown, int... order) {
        if (cur != null) {
            for (int i = 0; i < order.length; i++) {
                if (order[i] == cur) {
                    return order[(i + 1) % order.length];
                }
            }
        }
        return unknown;
    }

    static int nextLevel(int id, Integer cur) {
        return next(cur, id + 3, 0, id + 3, id + 2, id + 1);
    }

    static boolean fitted(Integer type) {
        return type != null && type > 0 && type != 255;
    }

    static String hex(Integer v) {
        return v == null ? "?" : String.format(Locale.US, "0x%X", v);
    }
}
