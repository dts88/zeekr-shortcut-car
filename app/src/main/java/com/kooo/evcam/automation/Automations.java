/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 calvinbui - https://github.com/calvinbui
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.button.CarMoves;
import com.kooo.evcam.screen.ScreenState;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class Automations {

    static final String STATE = "automation_state";
    static final String KEY_AWAITING_NEXT_DRIVE = "awaiting_next_drive";
    static final String KEY_CONFIRMED = "confirmed_";
    static final long VERIFY_MS = 5_000L;

    interface World {
        long now();

        void later(long delayMs, Runnable action);

        List<Rule> rules();

        boolean linkConnected();

        Integer ignition();

        String gear();

        Integer battery();

        int minuteOfDay();

        int weekday();

        boolean userExited();

        void read(Setting setting, Consumer<Integer> seen);

        void available(Setting setting, Consumer<Integer> seen);

        void write(String key, Setting setting, int value, BiPredicate<Integer, String> stillWanted,
                   Consumer<CarMoves.Outcome> done);

        void restore(String key, Setting setting, int ours, int previous);

        void note(String line);

        boolean awaitingNextDrive();

        void setAwaitingNextDrive(boolean awaiting);

        Integer confirmed(Setting setting);

        void setConfirmed(Setting setting, Integer value);

        void wantReadings(boolean want);

        List<Place> places();

        Position position();
    }

    static final class Position {
        final Double latitude;
        final Double longitude;
        final Float accuracy;
        final Long at;
        final Float speedKmh;

        Position(Double latitude, Double longitude, Float accuracy, Long at, Float speedKmh) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracy = accuracy;
            this.at = at;
            this.speedKmh = speedKmh;
        }
    }

    private static volatile Automations instance;

    private final World world;
    private boolean lit;
    private String lastGear;
    private final List<Run> runs = new ArrayList<>();
    private final Map<Setting, Watch> watches = new EnumMap<>(Setting.class);
    private final Map<Setting, long[]> ownWrites = new EnumMap<>(Setting.class);
    private int watchGen;
    private boolean readingsWanted;
    private boolean placesWanted;
    private final PositionTrack track = new PositionTrack();
    private final Map<String, Boolean> placeIn = new HashMap<>();

    Automations(World world) {
        this.world = world;
    }

    public static synchronized void install(Context context) {
        if (instance != null) {
            return;
        }
        Automations a = new Automations(new SystemWorld(context.getApplicationContext()));
        instance = a;
        ScreenState.addListener(new ScreenState.Listener() {
            @Override
            public void onScreenOff() {
                a.screenWentDark();
            }

            @Override
            public void onScreenOn() {
                a.screenWentLit();
            }
        });
        Telemetry.get().addListener(readings -> a.readingsChanged());
        ScreenState.whenKnown(() -> a.processStarted(ScreenState.dark(), BlackBox.rebootedSinceLastRun()));
    }

    public static void resumeAfterExit() {
        Automations a = instance;
        if (a != null) {
            a.world.later(0, a::userReturned);
        }
    }

    void screenWentDark() {
        lit = false;
        watchGen++;
        world.setAwaitingNextDrive(true);
        wantReadings(false);
        forgetPlaces();
        dropAll("熄屏了（人下车了）：不再写车，没做完的不做，等着恢复的不恢复");
    }

    void screenWentLit() {
        lit = true;
        startWatching();
        getIn();
    }

    void processStarted(boolean dark, boolean rebooted) {
        lit = !dark;
        if (lit) {
            startWatching();
            if (RunRules.startsAtProcessStart(world.awaitingNextDrive(), rebooted)) {
                getIn();
            }
        }
    }

    void userReturned() {
        if (lit && world.awaitingNextDrive()) {
            getIn();
        }
    }

    void readingsChanged() {
        trackPlaces();
        String gear = world.gear();
        if (gear == null) {
            return;
        }
        String old = lastGear;
        lastGear = gear;
        if (old == null || old.equals(gear)) {
            return;
        }
        endRuns(t -> t.kind == Trigger.Kind.GEAR && old.equals(t.gear));
        if (!lit) {
            return;
        }
        fire(Trigger.gear(gear));
    }

    private void getIn() {
        if (world.userExited()) {
            world.setAwaitingNextDrive(true);
            return;
        }
        world.setAwaitingNextDrive(false);
        fire(Trigger.getIn());
    }

    private static final class Watch {
        Steady steady = Steady.NONE;
        boolean busy;
    }

    private void startWatching() {
        int gen = ++watchGen;
        watches.clear();
        world.later(0, () -> watchTick(gen));
    }

    private void watchTick(int gen) {
        if (gen != watchGen || !lit) {
            return;
        }
        List<Rule> rules = world.rules();
        if (!anyEnabled(rules)) {
            watches.clear();
            wantReadings(false);
            forgetPlaces();
            return;
        }
        world.later(RunRules.WATCH_MS, () -> watchTick(gen));
        boolean places = needsPlaces(rules);
        if (!places) {
            forgetPlaces();
        }
        placesWanted = places;
        wantReadings(needsBattery(rules) || places);
        Set<Setting> wanted = watched(rules);
        watches.keySet().retainAll(wanted);
        if (wanted.isEmpty() || world.userExited() || !world.linkConnected() || !RunRules.powered(world.ignition())) {
            watches.clear();
            return;
        }
        for (Setting s : wanted) {
            Watch w = watches.get(s);
            if (w == null) {
                w = new Watch();
                watches.put(s, w);
            }
            if (w.busy) {
                continue;
            }
            w.busy = true;
            Watch watch = w;
            world.read(s, v -> seen(gen, s, watch, v));
        }
    }

    private void seen(int gen, Setting s, Watch w, Integer v) {
        w.busy = false;
        if (gen != watchGen || watches.get(s) != w) {
            return;
        }
        w.steady = w.steady.next(v);
        if (!w.steady.justConfirmed()) {
            return;
        }
        int now = w.steady.value;
        Integer prev = world.confirmed(s);
        if (prev != null && prev == now) {
            return;
        }
        world.setConfirmed(s, now);
        if (prev == null) {
            return;
        }
        String from = s.value(prev);
        String to = s.value(now);
        if (from != null) {
            endRuns(t -> t.kind == Trigger.Kind.STATE && t.setting == s && from.equals(t.value));
        }
        if (to == null) {
            return;
        }
        if (own(s, now)) {
            world.note("自动化 " + s.key + "->" + to + "：是自动化写的，不算触发");
            return;
        }
        fire(Trigger.state(s, to));
    }

    private static Set<Setting> watched(List<Rule> rules) {
        Set<Setting> set = EnumSet.noneOf(Setting.class);
        for (Rule r : rules) {
            if (!r.enabled) {
                continue;
            }
            if (r.trigger.kind == Trigger.Kind.STATE) {
                set.add(r.trigger.setting);
            }
            for (Condition c : r.conditions) {
                if (c.kind == Condition.Kind.STATE_IS) {
                    set.add(c.setting);
                }
            }
        }
        return set;
    }

    private static boolean anyEnabled(List<Rule> rules) {
        for (Rule r : rules) {
            if (r.enabled) {
                return true;
            }
        }
        return false;
    }

    private static void rulesChanged() {
        Automations a = instance;
        if (a != null) {
            a.world.later(0, () -> {
                if (a.lit) {
                    a.startWatching();
                }
            });
        }
    }

    private static boolean needsBattery(List<Rule> rules) {
        for (Rule r : rules) {
            if (r.enabled && r.needsBattery()) {
                return true;
            }
        }
        return false;
    }

    private static boolean needsPlaces(List<Rule> rules) {
        for (Rule r : rules) {
            if (r.enabled && r.needsPlace()) {
                return true;
            }
        }
        return false;
    }

    private void wantReadings(boolean want) {
        if (want != readingsWanted) {
            readingsWanted = want;
            world.wantReadings(want);
        }
    }

    private void forgetPlaces() {
        placesWanted = false;
        placeIn.clear();
        track.clear();
    }

    private void trackPlaces() {
        if (!lit || !placesWanted) {
            return;
        }
        long now = world.now();
        Position p = world.position();
        track.update(p.latitude, p.longitude, p.accuracy, p.at, p.speedKmh, now);
        if (!track.hasFix()) {
            return;
        }
        double u = track.uncertainty(now);
        List<Place> places = world.places();
        Set<String> ids = new HashSet<>();
        for (Place place : places) {
            ids.add(place.id);
        }
        placeIn.keySet().retainAll(ids);
        for (int i = 0; i < places.size(); i++) {
            Place place = places.get(i);
            Boolean was = placeIn.get(place.id);
            Whereabouts.Side side = Whereabouts.side(place, track.latitude(), track.longitude(), u, was);
            if (side == Whereabouts.Side.UNSURE) {
                continue;
            }
            boolean in = side == Whereabouts.Side.IN;
            if (was != null && was == in) {
                continue;
            }
            placeIn.put(place.id, in);
            String which = "自动化 地点 " + (i + 1) + "：";
            if (was == null) {
                world.note(which + (in ? "在里面" : "不在") + "（这一趟的起点，不算到达、离开；误差 " + Math.round(u) + " m）");
                continue;
            }
            world.note(which + (in ? "到达" : "离开") + "（误差 " + Math.round(u) + " m）");
            String id = place.id;
            if (in) {
                fire(Trigger.arrive(id));
            } else {
                endRuns(t -> t.kind == Trigger.Kind.ARRIVE && id.equals(t.place));
                fire(Trigger.leave(id));
            }
        }
    }

    private Boolean inPlace(String id) {
        if (PlaceStore.indexOf(world.places(), id) < 0) {
            return false;
        }
        return placeIn.get(id);
    }

    private void markOwn(Setting s, int code) {
        ownWrites.put(s, new long[]{code, world.now()});
    }

    private boolean own(Setting s, int code) {
        long[] w = ownWrites.get(s);
        return w != null && w[0] == code && world.now() - w[1] <= RunRules.OWN_WRITE_MS;
    }

    private enum Status {
        WAITING, DONE, SKIPPED, FAILED
    }

    private static final class Step {
        final Change change;
        Status status = Status.WAITING;
        boolean busy;
        int writes;
        long lastWriteAt;
        long lastAskAt = Long.MIN_VALUE / 2;
        long notBefore;
        Steady available = Steady.NONE;
        Integer before;
        volatile boolean leftPark;

        Step(Change change) {
            this.change = change;
        }
    }

    private final class Run {
        final Rule rule;
        final int number;
        final Trigger trigger;
        final long startedAt;
        final List<Step> steps = new ArrayList<>();
        volatile boolean ended;
        boolean checked;

        Run(Rule rule, int number, Trigger trigger, long startedAt) {
            this.rule = rule;
            this.number = number;
            this.trigger = trigger;
            this.startedAt = startedAt;
            for (Change c : rule.changes) {
                steps.add(new Step(c));
            }
        }

        String tag() {
            return "#" + number + " " + trigger.describe();
        }
    }

    private void fire(Trigger trigger) {
        if (trigger == null) {
            return;
        }
        List<Rule> rules = world.rules();
        for (int i = 0; i < rules.size(); i++) {
            Rule r = rules.get(i);
            if (r.enabled && trigger.equals(r.trigger)) {
                Run run = new Run(r, i + 1, trigger, world.now());
                runs.add(run);
                tick(run);
            }
        }
    }

    private void tick(Run run) {
        if (run.ended) {
            return;
        }
        if (world.userExited()) {
            if (run.trigger.kind == Trigger.Kind.GET_IN) {
                world.setAwaitingNextDrive(true);
            }
            drop(run, "用户退出了，没做");
            return;
        }
        long now = world.now();
        long since = now - run.startedAt;
        boolean ready = world.linkConnected() && RunRules.powered(world.ignition())
                && (run.trigger.kind != Trigger.Kind.GET_IN || since >= RunRules.SETTLE_MS);
        if (!run.checked) {
            if (!ready) {
                if (since > RunRules.WINDOW_MS) {
                    drop(run, "车辆接口、点火一直没就绪（" + (world.linkConnected() ? "连着" : "没连着") + "），没做");
                } else {
                    world.later(RunRules.TICK_MS, () -> tick(run));
                }
                return;
            }
            int failed = failedCondition(run.rule);
            if (failed == UNKNOWN) {
                if (since > RunRules.WINDOW_MS) {
                    drop(run, "条件要的读数一直读不到，没做");
                } else {
                    world.later(RunRules.TICK_MS, () -> tick(run));
                }
                return;
            }
            if (failed > 0) {
                drop(run, "条件 " + failed + "（" + run.rule.conditions.get(failed - 1).describe() + "）不成立，没做");
                return;
            }
            run.checked = true;
            world.note("自动化 " + run.tag() + "：条件成立，开始");
        }
        boolean waiting = false;
        for (Step step : run.steps) {
            if (step.status != Status.WAITING) {
                continue;
            }
            if (!step.busy) {
                advance(run, step, now, since, ready);
            }
            waiting |= step.status == Status.WAITING;
        }
        if (waiting) {
            world.later(RunRules.TICK_MS, () -> tick(run));
        } else if (!run.rule.restores()) {
            runs.remove(run);
        }
    }

    private static final int UNKNOWN = -1;

    private int failedCondition(Rule rule) {
        Condition.Facts facts = new Condition.Facts() {
            @Override
            public String gear() {
                return world.gear();
            }

            @Override
            public Integer battery() {
                return world.battery();
            }

            @Override
            public Integer state(Setting setting) {
                Watch w = watches.get(setting);
                return w != null && w.steady.confirmed() ? w.steady.value : null;
            }

            @Override
            public int minuteOfDay() {
                return world.minuteOfDay();
            }

            @Override
            public int weekday() {
                return world.weekday();
            }

            @Override
            public Boolean inPlace(String id) {
                return Automations.this.inPlace(id);
            }
        };
        boolean unknown = false;
        for (int i = 0; i < rule.conditions.size(); i++) {
            Boolean holds = rule.conditions.get(i).holds(facts);
            if (holds == null) {
                unknown = true;
            } else if (!holds) {
                return i + 1;
            }
        }
        return unknown ? UNKNOWN : 0;
    }

    private void advance(Run run, Step step, long now, long since, boolean ready) {
        if (now < step.notBefore) {
            return;
        }
        Setting s = step.change.setting;
        String gear = world.gear();
        boolean available = step.available.confirmed() && Integer.valueOf(1).equals(step.available.value);
        switch (RunRules.decide(since, ready, s.parkOnly(), gear, s.waitsUntilAvailable(), available,
                now - step.lastAskAt, step.writes, now - step.lastWriteAt, s.maxWrites())) {
            case WAIT:
                return;
            case ASK:
                step.busy = true;
                step.lastAskAt = now;
                world.available(s, v -> {
                    step.busy = false;
                    step.available = step.available.next(v);
                });
                return;
            case WRITE:
                step.busy = true;
                step.writes++;
                world.write("#" + run.number + " " + step.change.describe(), s, step.change.code(),
                        (ignition, liveGear) -> stillWanted(run, step, ignition, liveGear),
                        outcome -> written(run, step, outcome));
                return;
            case LEFT_PARK:
                finish(run, step, Status.SKIPPED, "已挂出 P 挡（" + gear + "），没写");
                return;
            case TIMED_OUT:
                finish(run, step, Status.SKIPPED, "等了 " + RunRules.WINDOW_MS / 1000 + " 秒没就绪，没写");
                return;
            default:
                finish(run, step, Status.FAILED, "写了 " + step.writes + " 次都没成");
        }
    }

    private boolean stillWanted(Run run, Step step, Integer ignition, String gear) {
        boolean parkOnly = step.change.setting.parkOnly();
        if (parkOnly && gear != null && !"P".equals(gear)) {
            step.leftPark = true;
        }
        return !run.ended && !world.userExited() && RunRules.powered(ignition) && (!parkOnly || "P".equals(gear));
    }

    private void written(Run run, Step step, CarMoves.Outcome outcome) {
        step.busy = false;
        step.lastWriteAt = world.now();
        if (outcome.result == CarMoves.Result.DONE) {
            step.before = outcome.before;
            markOwn(step.change.setting, step.change.code());
            finish(run, step, Status.DONE, null);
            if (run.ended) {
                restore(run, step);
            } else {
                world.later(VERIFY_MS, () -> verify(run, step));
            }
            return;
        }
        if (outcome.result == CarMoves.Result.MOVING) {
            step.writes--;
            if (step.leftPark) {
                finish(run, step, Status.SKIPPED, "临写前读到已挂出 P 挡，没写");
            } else {
                step.notBefore = world.now() + RunRules.RETRY_MS;
            }
            return;
        }
        if (!run.ended && step.writes >= step.change.setting.maxWrites()) {
            finish(run, step, Status.FAILED, "写了 " + step.writes + " 次都没成");
        }
    }

    private void verify(Run run, Step step) {
        if (run.ended) {
            return;
        }
        Setting s = step.change.setting;
        world.read(s, v -> {
            if (v == null || v != step.change.code()) {
                world.note("自动化 " + run.tag() + " " + step.change.describe() + "：写成 " + VERIFY_MS / 1000
                        + " 秒后读到 " + s.value(v) + "，车自己改回去了");
            }
        });
    }

    private void finish(Run run, Step step, Status status, String why) {
        step.status = status;
        if (why != null) {
            world.note("自动化 " + run.tag() + " " + step.change.describe() + "：" + why);
        }
    }

    private void dropAll(String why) {
        for (Run run : new ArrayList<>(runs)) {
            run.ended = true;
            world.note("自动化 " + run.tag() + "：" + why);
        }
        runs.clear();
    }

    private void drop(Run run, String why) {
        run.ended = true;
        runs.remove(run);
        world.note("自动化 " + run.tag() + "：" + why);
    }

    private void endRuns(Predicate<Trigger> which) {
        for (Iterator<Run> it = runs.iterator(); it.hasNext(); ) {
            Run run = it.next();
            if (!which.test(run.trigger)) {
                continue;
            }
            it.remove();
            run.ended = true;
            if (!run.rule.restores()) {
                continue;
            }
            for (Step step : run.steps) {
                if (step.status == Status.DONE) {
                    restore(run, step);
                }
            }
        }
    }

    private void restore(Run run, Step step) {
        if (!run.rule.restores() || step.before == null) {
            return;
        }
        if (!step.change.setting.restorable()) {
            world.note("自动化 " + run.tag() + " " + step.change.describe() + "：这一样结束时不恢复（每写一次车尾响两声）");
            return;
        }
        if (!lit) {
            world.note("自动化 " + run.tag() + " " + step.change.describe() + "：熄屏了（人下车了），不恢复");
            return;
        }
        int ours = step.change.code();
        int previous = step.before;
        if (previous == ours) {
            return;
        }
        Setting s = step.change.setting;
        markOwn(s, previous);
        world.restore("#" + run.number + " " + step.change.describe(), s, ours, previous);
    }

    private static final class SystemWorld implements World {
        private final Context app;
        private final AppConfig config;
        private final SharedPreferences state;
        private final Handler main = new Handler(Looper.getMainLooper());
        @SuppressWarnings({"FieldCanBeLocal", "unused"})
        private final SharedPreferences.OnSharedPreferenceChangeListener rulesListener;
        private String parsedJson;
        private List<Rule> parsed = Collections.emptyList();
        private String parsedPlacesJson;
        private List<Place> parsedPlaces = Collections.emptyList();

        SystemWorld(Context app) {
            this.app = app;
            this.config = new AppConfig(app);
            this.state = app.getSharedPreferences(STATE, Context.MODE_PRIVATE);
            this.rulesListener = config.onAutomationRulesChanged(Automations::rulesChanged);
        }

        @Override
        public long now() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public void later(long delayMs, Runnable action) {
            main.postDelayed(action, delayMs);
        }

        @Override
        public List<Rule> rules() {
            String json = config.getAutomationRules();
            if (!json.equals(parsedJson)) {
                parsedJson = json;
                parsed = RuleStore.parse(json);
            }
            return parsed;
        }

        @Override
        public List<Place> places() {
            String json = config.getAutomationPlaces();
            if (!json.equals(parsedPlacesJson)) {
                parsedPlacesJson = json;
                parsedPlaces = PlaceStore.parse(json);
            }
            return parsedPlaces;
        }

        @Override
        public Position position() {
            com.kooo.evcam.telemetry.VehicleState v = Telemetry.get().latest();
            return v == null ? new Position(null, null, null, null, null)
                    : new Position(v.latitude, v.longitude, v.positionAccuracy, v.positionAt, v.speedKmh);
        }

        @Override
        public boolean linkConnected() {
            return Telemetry.get().carLinkConnected();
        }

        @Override
        public Integer ignition() {
            return readings().code(Signal.IGNITION);
        }

        @Override
        public String gear() {
            return readings().text(Signal.GEAR);
        }

        @Override
        public Integer battery() {
            Float b = readings().number(Signal.BATTERY);
            return b == null ? null : Math.round(b);
        }

        private Readings readings() {
            return Telemetry.get().readings();
        }

        @Override
        public int minuteOfDay() {
            Calendar c = Calendar.getInstance();
            return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        }

        @Override
        public int weekday() {
            return (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7;
        }

        @Override
        public boolean userExited() {
            return UserExit.isExited(app);
        }

        @Override
        public void read(Setting setting, Consumer<Integer> seen) {
            CarMoves.automationRead(app, setting.target, seen);
        }

        @Override
        public void available(Setting setting, Consumer<Integer> seen) {
            CarMoves.automationAvailable(app, setting.target, seen);
        }

        @Override
        public void write(String key, Setting setting, int value, BiPredicate<Integer, String> stillWanted,
                          Consumer<CarMoves.Outcome> done) {
            CarMoves.automationWrite(app, key, setting.target, value, stillWanted, done);
        }

        @Override
        public void restore(String key, Setting setting, int ours, int previous) {
            CarMoves.automationRestore(app, key, setting.target, ours, previous, result -> {
            });
        }

        @Override
        public void note(String line) {
            BlackBox.note(line);
        }

        @Override
        public boolean awaitingNextDrive() {
            return state.getBoolean(KEY_AWAITING_NEXT_DRIVE, false);
        }

        @Override
        public void setAwaitingNextDrive(boolean awaiting) {
            if (awaitingNextDrive() != awaiting) {
                state.edit().putBoolean(KEY_AWAITING_NEXT_DRIVE, awaiting).apply();
            }
        }

        @Override
        public Integer confirmed(Setting setting) {
            String key = KEY_CONFIRMED + setting.key;
            return state.contains(key) ? state.getInt(key, 0) : null;
        }

        @Override
        public void setConfirmed(Setting setting, Integer value) {
            String key = KEY_CONFIRMED + setting.key;
            if (value == null) {
                state.edit().remove(key).apply();
            } else {
                state.edit().putInt(key, value).apply();
            }
        }

        @Override
        public void wantReadings(boolean want) {
            if (want) {
                Telemetry.get().acquire(app, "automation");
            } else {
                Telemetry.get().release("automation");
            }
        }
    }
}
