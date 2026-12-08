/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class ChannelRules {

    public static final long TICK_MS = 2_000L;

    public static final long QUIET_MS = CameraTaken.QUIET_MS;

    public static final long WAKE_REINIT_MS = 5_000L;

    public static final long WAKE_SETTLE_MS = WAKE_REINIT_MS + QUIET_MS;

    public static final long ASK_EVERY_MS = CameraTaken.ASK_EVERY_MS;

    public static final long HOLD_MS = 30_000L;

    public static final long SLEEP_GRACE_MS = 1_000L;

    public static final long STEP_MAX_MS = 15_000L;

    public static final long RECORD_OUTPUT_WAIT_MS = 2_000L;

    public static final long SEAL_MAX_MS = 5_000L;

    public static final long CLOSE_SURROUND_MAX_MS = 10_000L;

    public static final long CLOSE_CABINS_MAX_MS = 30_000L;

    public static final long ORDERED_CLOSE_MAX_MS = SEAL_MAX_MS + CLOSE_SURROUND_MAX_MS + SEAL_MAX_MS + CLOSE_CABINS_MAX_MS;

    public static final long JUDGE_DELAY_MS = 300L;

    public static final long REOPEN_GAP_MS = 300L;

    public static final long IN_FLIGHT_MAX_MS = SingleCamera.IN_FLIGHT_MAX_MS;

    static final long OWN_WORD_GRACE_MS = 500L;

    public static final long EXIT_WAIT_MAX_MS = IN_FLIGHT_MAX_MS + ORDERED_CLOSE_MAX_MS + 5_000L;

    public static final long WAKE_HOLD_MAX_MS = SLEEP_GRACE_MS + ORDERED_CLOSE_MAX_MS;

    private ChannelRules() {
    }

    public enum Kind {
        PREVIEW,
        MIRROR,
        SIDE,
        HUD,
        SIDE_SECOND,
        RECORD,
        SINK
    }

    public static final class Out {
        public static final Out SINK = new Out(Kind.SINK, "sink");

        public final Kind kind;
        public final Object consumer;

        public Out(Kind kind, Object consumer) {
            this.kind = Objects.requireNonNull(kind);
            this.consumer = Objects.requireNonNull(consumer);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Out)) {
                return false;
            }
            Out other = (Out) o;
            return kind == other.kind && consumer.equals(other.consumer);
        }

        @Override
        public int hashCode() {
            return 31 * kind.hashCode() + consumer.hashCode();
        }

        @Override
        public String toString() {
            return kind.name();
        }
    }

    public enum Device {
        CLOSED,
        OPENING,
        OPEN,
        CLOSING,
        LOSING
    }

    enum RecordPrep {
        NONE,
        PREPARING,
        FAILED
    }

    static final class Failure {

        enum Origin {
            LOSS,
            OPEN,
            REOPEN
        }

        final CameraTaken.Reason reason;
        final Origin origin;
        final long at;
        final long stepStartedAt;
        long closedAt;

        Failure(CameraTaken.Reason reason, Origin origin, long at, long stepStartedAt) {
            this.reason = reason;
            this.origin = origin;
            this.at = at;
            this.stepStartedAt = stepStartedAt;
        }

        @Override
        public String toString() {
            return origin + " " + reason;
        }
    }

    static final class Lane {
        final String key;
        final String cameraId;

        Device device = Device.CLOSED;
        long deviceSince;
        long busySince;
        long closingSince;
        boolean held;
        long outstandingSince;
        long ourCloseAt;
        final Set<Out> session = new LinkedHashSet<>();
        long sessionSince;
        final Set<Out> dead = new LinkedHashSet<>();
        final Set<Out> declared = new LinkedHashSet<>();
        RecordPrep record = RecordPrep.NONE;
        boolean writing;
        long firstFrameAt;
        long progressAgeMs;
        boolean absent;
        Boolean serviceFree;
        boolean serviceWordOurs;
        long serviceWordAt;

        Failure failure;
        CameraTaken.Verdict mark;
        long markSince;
        final CameraLiveness.State ladder = new CameraLiveness.State();
        boolean lostForRescue;
        long stoppedAt;
        long unwantedSince;
        boolean holdNoted;
        long excusedBusySince;
        boolean reopenClose;
        int asks;
        long recordWantedSince;
        long sealAskedAt;

        Lane(String key, String cameraId) {
            this.key = Objects.requireNonNull(key);
            this.cameraId = cameraId;
        }

        @Override
        public String toString() {
            return key + "(" + cameraId + ") " + device + (mark != null ? " " + mark : "")
                    + " session=" + session + (dead.isEmpty() ? "" : " dead=" + dead);
        }
    }

    static final class World {
        final List<Lane> lanes;
        long now;

        final Set<CameraNeeds.Holder> holders = EnumSet.noneOf(CameraNeeds.Holder.class);
        final Set<String> recordPlan = new LinkedHashSet<>();
        final Set<String> enabled = new LinkedHashSet<>();
        final Set<CameraNeeds.Holder> changed = EnumSet.noneOf(CameraNeeds.Holder.class);
        boolean screenOn;
        boolean screenDark;
        boolean screenKnown = true;
        boolean androidOff;
        Integer sentry;
        boolean keepWhenDark;
        boolean driving;
        boolean mirrorCabin;
        long screenOnAt;
        boolean foregroundService;
        boolean cameraUsable;
        boolean mainForeground;
        boolean heardAnything;
        long lastOthersChangeAt;
        long headUnitWokeAt;
        long listenedSince;
        long sleepSince;
        long exitSince;
        long retireSince;
        Step step;

        long unusableSince;
        long mainForwardAt;
        long lastAskAt;
        SurroundInDark surroundInDark = SurroundInDark.RELEASED;
        Integer lastSentry;
        Event.Cause surroundCause;

        boolean frontCabinOneShot;
        boolean frontCabinRetired;

        World(List<Lane> lanes) {
            this(lanes, null);
        }

        World(List<Lane> lanes, Set<String> enabled) {
            List<String> keys = new ArrayList<>();
            for (Lane lane : lanes) {
                keys.add(lane.key);
            }
            List<Lane> ordered = new ArrayList<>();
            for (String key : CameraSlots.openOrder(keys)) {
                for (Lane lane : lanes) {
                    if (lane.key.equals(key) && !ordered.contains(lane)) {
                        ordered.add(lane);
                        break;
                    }
                }
            }
            this.lanes = Collections.unmodifiableList(ordered);
            for (Lane lane : this.lanes) {
                if (enabled == null || enabled.contains(lane.key)) {
                    this.enabled.add(lane.key);
                }
            }
        }

        Lane lane(String key) {
            for (Lane lane : lanes) {
                if (lane.key.equals(key)) {
                    return lane;
                }
            }
            return null;
        }
    }

    enum Move {
        IDLE,
        WAIT,
        OPEN,
        APPLY,
        RESCUE,
        CLOSE,
        SEAL
    }

    enum Why {
        STEP,
        LOSING,
        BUSY,
        SURROUND_CLOSING,
        JUDGING,
        QUIET,
        UNHEARD,
        WOKE,
        RECORD_OUTPUT,
        SCREEN_UNKNOWN,
        CLOSING,
        SEALING,
        UNUSABLE,
        UNWANTED,
        HOLD_OVER,
        SCREEN_OFF,
        DARK_RELEASE,
        SURROUND_FIRST,
        SLEEP,
        EXIT,
        REBUILD,
        WANTED,
        DEAD,
        MISSING,
        NO_OUTLET,
        DOWN,
        NO_PROGRESS,
        NOTHING
    }

    enum Rescue {
        REBUILD,
        REOPEN
    }

    enum Half {
        CLOSE,
        OPEN
    }

    static final class Step {
        final Move move;
        final List<String> keys;
        final Set<Out> outputs;
        final Rescue rescue;
        final long startedAt;
        final long maxMs;
        final boolean split;
        final long openedAt;

        Step(Move move, List<String> keys, Set<Out> outputs, Rescue rescue, long startedAt, long maxMs) {
            this(move, keys, outputs, rescue, startedAt, maxMs, false, 0);
        }

        Step(Move move, List<String> keys, Set<Out> outputs, Rescue rescue, long startedAt, long maxMs, boolean split,
             long openedAt) {
            this.move = move;
            this.keys = Collections.unmodifiableList(new ArrayList<>(keys));
            this.outputs = Collections.unmodifiableSet(new LinkedHashSet<>(outputs));
            this.rescue = rescue;
            this.startedAt = startedAt;
            this.maxMs = maxMs;
            this.split = split;
            this.openedAt = openedAt;
        }

        Step withOpenHalf(long at) {
            return new Step(move, keys, outputs, rescue, startedAt, maxMs, split, at);
        }

        @Override
        public String toString() {
            return move + (rescue != null ? "/" + rescue : "") + (split ? openedAt == 0 ? "/close-half" : "/open-half" : "")
                    + " " + keys + " " + outputs;
        }
    }

    static final class Decision {
        final Move move;
        final Why why;
        List<String> keys = Collections.emptyList();
        Set<Out> outputs = Collections.emptySet();
        Set<Out> added = Collections.emptySet();
        Set<Out> removed = Collections.emptySet();
        Rescue rescue;
        Half half;
        int attempt;
        Set<CameraNeeds.Holder> forWhom = Collections.emptySet();
        Move pending;
        long ms = -1;
        long maxMs;
        String deferredKey;
        boolean deferralKnown;
        final List<Event> events = new ArrayList<>();

        private Decision(Move move, Why why) {
            this.move = move;
            this.why = why;
        }

        static Decision idle() {
            return new Decision(Move.IDLE, Why.NOTHING);
        }

        static Decision waitFor(Why why, String key, long ms) {
            Decision d = new Decision(Move.WAIT, why);
            if (key != null) {
                d.keys = Collections.singletonList(key);
            }
            d.ms = ms;
            return d;
        }

        private Decision about(Move move) {
            this.pending = move;
            return this;
        }

        String key() {
            return keys.isEmpty() ? null : keys.get(0);
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder().append(move).append(' ').append(why).append(' ').append(keys);
            if (pending != null) {
                sb.append(" pending=").append(pending);
            }
            if (rescue != null) {
                sb.append(' ').append(rescue).append(half != null ? "/" + half : "").append(" #").append(attempt);
            }
            if (!outputs.isEmpty()) {
                sb.append(" out=").append(outputs);
            }
            if (deferredKey != null) {
                sb.append(" deferred=").append(deferredKey);
            }
            return sb.toString();
        }
    }

    public static final class Event {
        enum Type {
            HOLD_STARTED,
            HOLD_CANCELLED,
            RECOGNIZED,
            JUDGED,
            RELEASED,
            STOP_LIFTED,
            WANTERS_CHANGED,
            GAVE_UP,
            STOPPED,
            FRONT_CABIN_RETIRED,
            SURROUND_IN_DARK,
            SEAL_CALLED_OFF
        }

        public enum Cause {
            NEEDS_CHANGED,
            SCREEN_ON,
            SERVICE_FREE,
            DARK_ONSET,
            SENTRY_ON,
            SENTRY_OFF,
            ANDROID_OFF
        }

        final Type type;
        final List<String> keys;
        CameraTaken.Verdict verdict;
        Failure failure;
        long ms;
        Cause cause;
        boolean absent;
        UnusableThen unusableThen;

        Event(Type type, List<String> keys) {
            this.type = type;
            this.keys = Collections.unmodifiableList(new ArrayList<>(keys));
        }

        Event(Type type, String key) {
            this(type, Collections.singletonList(key));
        }

        @Override
        public String toString() {
            return type + " " + keys + (verdict != null ? " " + verdict : "") + (cause != null ? " " + cause : "");
        }
    }

    enum UnusableThen {
        WAIT_FOR_MAIN,
        MAIN_CAME_BACK,
        LADDER
    }

    static void lossStarted(World w, Lane lane, CameraTaken.Reason reason) {
        lane.device = Device.LOSING;
        lane.deviceSince = w.now;
        lane.failure = new Failure(reason, Failure.Origin.LOSS, w.now, w.now);
    }

    static void lossClosed(World w, Lane lane) {
        lane.device = Device.CLOSED;
        lane.deviceSince = w.now;
        if (lane.failure != null && lane.failure.closedAt == 0) {
            lane.failure.closedAt = w.now;
        }
    }

    static void openFailed(World w, Lane lane, CameraTaken.Reason reason) {
        Step step = w.step;
        boolean ours = step != null && step.keys.contains(lane.key);
        Failure.Origin origin = ours && step.move == Move.RESCUE ? Failure.Origin.REOPEN : Failure.Origin.OPEN;
        lane.device = Device.CLOSED;
        lane.deviceSince = w.now;
        lane.failure = new Failure(reason, origin, w.now, ours ? step.startedAt : w.now);
        lane.failure.closedAt = w.now;
    }

    static void mainCameForward(World w) {
        w.unusableSince = 0;
        w.mainForwardAt = w.now;
    }

    enum Outcome {
        NONE,
        RUNNING,
        DONE,
        FAILED,
        TIMED_OUT,
        DROPPED
    }

    static Outcome outcome(World w) {
        Step step = w.step;
        if (step == null) {
            return Outcome.NONE;
        }
        boolean late = w.now - step.startedAt >= step.maxMs;
        if (step.move == Move.CLOSE) {
            for (String key : step.keys) {
                Lane lane = w.lane(key);
                if (lane != null && lane.device != Device.CLOSED) {
                    return late ? Outcome.TIMED_OUT : Outcome.RUNNING;
                }
            }
            return Outcome.DONE;
        }
        Lane lane = w.lane(step.keys.get(0));
        if (lane == null) {
            return Outcome.DONE;
        }
        if (lane.failure != null && lane.failure.at >= step.startedAt) {
            return Outcome.FAILED;
        }
        if (lane.device == Device.OPEN && lane.firstFrameAt != 0 && lane.firstFrameAt >= step.startedAt) {
            return Outcome.DONE;
        }
        if (late) {
            return Outcome.TIMED_OUT;
        }
        return openHalfDue(step, lane) && reopenBlocked(w, lane) != null ? Outcome.DROPPED : Outcome.RUNNING;
    }

    static void finish(World w, Outcome outcome) {
        Step step = w.step;
        if (step == null || outcome == Outcome.NONE || outcome == Outcome.RUNNING) {
            return;
        }
        if (outcome == Outcome.TIMED_OUT) {
            for (String key : step.keys) {
                Lane lane = w.lane(key);
                if (lane == null) {
                    continue;
                }
                lane.excusedBusySince = lane.busySince;
                if (step.move == Move.OPEN) {
                    count(lane, step.startedAt);
                }
            }
        }
        w.step = null;
    }

    static void begin(World w, Decision d) {
        if (d.move == Move.IDLE || d.move == Move.WAIT) {
            return;
        }
        if (d.move == Move.SEAL) {
            for (String key : d.keys) {
                Lane lane = w.lane(key);
                if (lane != null) {
                    lane.sealAskedAt = w.now;
                }
            }
            return;
        }
        if (d.half == Half.OPEN) {
            if (w.step != null && w.step.split) {
                w.step = w.step.withOpenHalf(w.now);
            }
            return;
        }
        if (d.move == Move.CLOSE || d.half == Half.CLOSE) {
            for (String key : d.keys) {
                Lane lane = w.lane(key);
                if (lane != null) {
                    lane.reopenClose = d.half == Half.CLOSE;
                }
            }
        }
        w.step = new Step(d.move, d.keys, d.outputs, d.rescue, w.now, d.maxMs, d.half == Half.CLOSE, 0);
    }

    static List<Event> settle(World w) {
        List<Event> events = new ArrayList<>();
        Set<CameraNeeds.Holder> changed = EnumSet.noneOf(CameraNeeds.Holder.class);
        changed.addAll(w.changed);
        w.changed.clear();
        judgeSurroundInDark(w, events);
        retireFrontCabin(w, events);
        for (Lane lane : w.lanes) {
            if (!wantsKind(w, lane, Kind.RECORD)) {
                lane.recordWantedSince = 0;
            } else if (lane.recordWantedSince == 0) {
                lane.recordWantedSince = w.now;
            }
        }
        noteNeeds(w, events);
        recognize(w, events);
        judgeDue(w, events);
        release(w, events);
        liftStops(w, changed, events);
        clearLadders(w);
        forgetSeals(w, events);
        return events;
    }

    private static void forgetSeals(World w, List<Event> events) {
        for (Lane lane : w.lanes) {
            if (lane.sealAskedAt == 0) {
                continue;
            }
            if (lane.device != Device.OPEN && lane.device != Device.OPENING) {
                lane.sealAskedAt = 0;
            } else if (!closing(w, lane)) {
                Event event = new Event(Event.Type.SEAL_CALLED_OFF, lane.key);
                event.ms = w.now - lane.sealAskedAt;
                events.add(event);
                lane.sealAskedAt = 0;
            }
        }
    }

    static List<Event> settleMarks(World w) {
        List<Event> events = new ArrayList<>();
        recognize(w, events);
        release(w, events);
        return events;
    }

    private static void retireFrontCabin(World w, List<Event> events) {
        if (!w.frontCabinOneShot || w.frontCabinRetired || w.screenOn) {
            return;
        }
        for (Lane lane : w.lanes) {
            if (isCabinFront(lane) && w.enabled.contains(lane.key)) {
                w.frontCabinRetired = true;
                events.add(new Event(Event.Type.FRONT_CABIN_RETIRED, Collections.singletonList(lane.key)));
                return;
            }
        }
    }

    static boolean retiredFrontCabin(World w, Lane lane) {
        return w.frontCabinRetired && isCabinFront(lane);
    }

    public enum SurroundInDark {
        LIT,
        KEPT,
        RELEASED
    }

    static boolean sentryOn(Integer sentry) {
        return sentry != null && (sentry == 1 || sentry == 2);
    }

    static boolean parkedDark(World w) {
        return !w.screenOn && !w.driving;
    }

    static boolean surroundKept(World w) {
        return w.keepWhenDark && w.surroundInDark == SurroundInDark.KEPT;
    }

    static SurroundInDark surroundVerdict(World w) {
        if (!parkedDark(w)) {
            return SurroundInDark.LIT;
        }
        return surroundKept(w) ? SurroundInDark.KEPT : SurroundInDark.RELEASED;
    }

    static int darkFps(SurroundInDark verdict, int chosen) {
        return verdict == SurroundInDark.KEPT && chosen > 0 ? chosen : 0;
    }

    enum FpsChange {
        NONE,
        NEXT_SEGMENT,
        CUT_NOW
    }

    static FpsChange darkFpsChange(int from, int to) {
        if (from == to) {
            return FpsChange.NONE;
        }
        boolean lower = to > 0 && (from == 0 || to < from);
        return lower ? FpsChange.NEXT_SEGMENT : FpsChange.CUT_NOW;
    }

    public enum RecordStop {
        USER,
        SCREEN_OFF,
        STORAGE_FULL,
        STORAGE_CANNOT_FREE,
        STORAGE_LOCKED,
        NO_DATA,
        WRITE_STALLED,
        START_FAILED,
        UNKNOWN
    }

    public static boolean resumesAfter(RecordStop why) {
        return why == RecordStop.NO_DATA || why == RecordStop.UNKNOWN || why == RecordStop.WRITE_STALLED
                || why == RecordStop.START_FAILED;
    }

    public static final int RESUME_TRIES = 3;
    public static final long RESUME_COUNTS_MS = 60_000L;

    public static boolean resumeAllowed(int triedSoFar) {
        return triedSoFar < RESUME_TRIES;
    }

    public enum RecordPhase {
        IDLE,
        PREPARING,
        RECORDING,
        STOPPING;

        public boolean recording() {
            return this == PREPARING || this == RECORDING;
        }
    }

    public enum PipelineReport {
        STARTED,
        START_FAILED,
        STOPPED
    }

    public enum ReportStep {
        IGNORE,
        NOTE,
        END,
        SETTLED
    }

    public static final long STOP_DEADLINE_MS = 20_000L;

    public static ReportStep onPipelineReport(RecordPhase phase, PipelineReport report) {
        switch (report) {
            case STARTED:
                return phase.recording() ? ReportStep.NOTE : ReportStep.IGNORE;
            case START_FAILED:
                return phase.recording() ? ReportStep.END : ReportStep.IGNORE;
            case STOPPED:
                return phase == RecordPhase.STOPPING ? ReportStep.SETTLED
                        : phase.recording() ? ReportStep.END : ReportStep.IGNORE;
            default:
                return ReportStep.IGNORE;
        }
    }

    public static RecordStop endReason(RecordPhase phase, PipelineReport report) {
        return report == PipelineReport.START_FAILED && phase == RecordPhase.PREPARING
                ? RecordStop.START_FAILED : RecordStop.UNKNOWN;
    }

    public static final long DISK_FAST_EVERY_MS = 2_000L;
    public static final long DISK_FAST_FOR_MS = 120_000L;
    public static final long START_RETRY_MS = 30_000L;

    public static long nextStartCheckMs(long diskWaitSince, long now) {
        return inFastDiskWait(diskWaitSince, now) ? DISK_FAST_EVERY_MS : START_RETRY_MS;
    }

    public static boolean inFastDiskWait(long diskWaitSince, long now) {
        return diskWaitSince != 0 && now - diskWaitSince < DISK_FAST_FOR_MS;
    }

    public static boolean autoStartMoment(boolean usedThisTrip, boolean appStarting, boolean dark) {
        return !usedThisTrip && appStarting && !dark;
    }

    public static boolean startLookOwed(boolean usedThisTrip, boolean appStarting, boolean dark) {
        return !usedThisTrip && appStarting && dark;
    }

    public static boolean foregroundServiceNeeded(boolean exited, boolean autoStartOnBoot, boolean recording,
                                                  boolean wanted, boolean parked, boolean sentryCanStart) {
        if (exited) {
            return false;
        }
        if (recording) {
            return true;
        }
        if (parked) {
            return wanted && sentryCanStart;
        }
        return autoStartOnBoot || wanted;
    }

    public static boolean sentryCanStartWhileParked(boolean keepWhenDark, boolean surroundPlanned, boolean headUnitSlept) {
        return keepWhenDark && surroundPlanned && !headUnitSlept;
    }

    public static boolean driving(String gear, Float speedKmh) {
        if (gear != null) {
            return !"P".equals(gear);
        }
        return speedKmh != null && speedKmh > 0f;
    }

    public static boolean headUnitSleeps(boolean androidOff, boolean driving) {
        return androidOff && !driving;
    }

    public enum RecordInDark {
        LIT,
        KEEP,
        SLEEPS,
        SETTING_OFF,
        NO_SURROUND,
        RELEASED;

        public boolean stops() {
            return this != LIT && this != KEEP;
        }
    }

    public static RecordInDark recordInDark(boolean channelDark, boolean sleeps, boolean keepWhenDark,
                                            boolean surroundPlanned, boolean driving, boolean surroundKept) {
        if (!channelDark) {
            return RecordInDark.LIT;
        }
        if (sleeps) {
            return RecordInDark.SLEEPS;
        }
        if (!keepWhenDark) {
            return RecordInDark.SETTING_OFF;
        }
        if (!surroundPlanned) {
            return RecordInDark.NO_SURROUND;
        }
        return driving || surroundKept ? RecordInDark.KEEP : RecordInDark.RELEASED;
    }

    static RecordInDark recordInDark(World w) {
        return recordInDark(!w.screenOn, headUnitSleeps(w.androidOff, w.driving), w.keepWhenDark, surroundPlanned(w),
                w.driving, surroundKept(w));
    }

    static boolean surroundPlanned(World w) {
        return w.recordPlan.isEmpty() ? w.enabled.contains(CameraSlots.KEY_SURROUND)
                : w.recordPlan.contains(CameraSlots.KEY_SURROUND);
    }

    public static boolean resumesOnLit(boolean keepWhenDark, boolean autoStart) {
        return keepWhenDark || autoStart;
    }

    public enum DarkStart {
        STARTS,
        SLEEPS,
        NO_SURROUND,
        SETTING_OFF,
        RELEASED,
        NO_SENTRY_RISE,
        CAMERA_UNUSABLE
    }

    public static DarkStart startsInDark(boolean channelDark, boolean sleeps, boolean keepWhenDark,
                                         boolean surroundPlanned, boolean driving, boolean surroundKept,
                                         boolean bySentryRise, boolean cameraUsable) {
        if (sleeps) {
            return DarkStart.SLEEPS;
        }
        if (!surroundPlanned) {
            return DarkStart.NO_SURROUND;
        }
        if (!keepWhenDark) {
            return DarkStart.SETTING_OFF;
        }
        if (!channelDark || driving) {
            return DarkStart.STARTS;
        }
        if (!surroundKept) {
            return DarkStart.RELEASED;
        }
        if (!bySentryRise) {
            return DarkStart.NO_SENTRY_RISE;
        }
        return cameraUsable ? DarkStart.STARTS : DarkStart.CAMERA_UNUSABLE;
    }

    public enum RecordStep {
        NOTHING,
        STOP,
        START
    }

    public static RecordStep onRecordVerdict(RecordInDark verdict, Event.Cause cause, boolean dark, boolean busy) {
        if (!dark) {
            return RecordStep.NOTHING;
        }
        if (busy) {
            return verdict.stops() ? RecordStep.STOP : RecordStep.NOTHING;
        }
        return verdict == RecordInDark.KEEP && cause == Event.Cause.SENTRY_ON ? RecordStep.START : RecordStep.NOTHING;
    }

    public enum DarkOutlook {
        CONTINUE,
        PAUSE,
        STOP
    }

    public static DarkOutlook darkOutlook(boolean keepWhenDark, boolean surroundPlanned, boolean driving, Integer sentry,
                                          boolean autoStart) {
        if (keepWhenDark && surroundPlanned && (driving || sentryOn(sentry))) {
            return DarkOutlook.CONTINUE;
        }
        return resumesOnLit(keepWhenDark, autoStart) ? DarkOutlook.PAUSE : DarkOutlook.STOP;
    }

    public static boolean onlySentryMissing(boolean keepWhenDark, boolean surroundPlanned, boolean driving, Integer sentry,
                                            boolean autoStart) {
        return sentry != null && sentry == 0
                && darkOutlook(keepWhenDark, surroundPlanned, driving, sentry, autoStart) != DarkOutlook.CONTINUE
                && darkOutlook(keepWhenDark, surroundPlanned, driving, 1, autoStart) == DarkOutlook.CONTINUE;
    }

    static void judgeSurroundInDark(World w, List<Event> events) {
        SurroundInDark was = w.surroundInDark;
        Event.Cause why = null;
        w.surroundCause = null;
        if (!w.screenOn && headUnitSleeps(w.androidOff, w.driving)) {
            if (was == SurroundInDark.LIT && w.lastSentry == null) {
                w.lastSentry = w.sentry != null ? w.sentry : 0;
            }
            w.surroundInDark = SurroundInDark.RELEASED;
            why = Event.Cause.ANDROID_OFF;
        } else if (!w.screenKnown) {
            return;
        } else if (w.screenOn || w.driving) {
            w.surroundInDark = SurroundInDark.LIT;
        } else if (was == SurroundInDark.LIT) {
            w.surroundInDark = sentryOn(w.sentry) ? SurroundInDark.KEPT : SurroundInDark.RELEASED;
            if (w.sentry == null) {
                w.lastSentry = 0;
            }
            why = Event.Cause.DARK_ONSET;
        } else if (w.sentry != null && w.sentry == 0) {
            w.surroundInDark = SurroundInDark.RELEASED;
            why = Event.Cause.SENTRY_OFF;
        } else if (sentryOn(w.sentry) && w.lastSentry != null && !sentryOn(w.lastSentry)) {
            w.surroundInDark = SurroundInDark.KEPT;
            why = Event.Cause.SENTRY_ON;
        }
        if (why != Event.Cause.ANDROID_OFF && w.sentry != null) {
            w.lastSentry = w.sentry;
        }
        if (why != null && (w.surroundInDark != was || why == Event.Cause.DARK_ONSET)) {
            w.surroundCause = why;
        }
        if (w.surroundCause != null && w.lane(CameraSlots.KEY_SURROUND) != null) {
            Event event = new Event(Event.Type.SURROUND_IN_DARK, CameraSlots.KEY_SURROUND);
            event.cause = why;
            events.add(event);
        }
    }

    private static void noteNeeds(World w, List<Event> events) {
        List<String> started = new ArrayList<>();
        List<String> cancelled = new ArrayList<>();
        for (Lane lane : w.lanes) {
            if (wanted(w, lane)) {
                if (lane.holdNoted && lane.device == Device.OPEN && lane.unwantedSince != 0
                        && w.now - lane.unwantedSince < HOLD_MS) {
                    cancelled.add(lane.key);
                }
                lane.unwantedSince = 0;
                lane.holdNoted = false;
                continue;
            }
            if (lane.unwantedSince == 0) {
                lane.unwantedSince = w.now;
            }
            if (!lane.holdNoted && holding(w, lane)) {
                lane.holdNoted = true;
                started.add(lane.key);
            }
        }
        if (!started.isEmpty()) {
            events.add(new Event(Event.Type.HOLD_STARTED, started));
        }
        if (!cancelled.isEmpty()) {
            events.add(new Event(Event.Type.HOLD_CANCELLED, cancelled));
        }
    }

    private static void recognize(World w, List<Event> events) {
        for (Lane lane : w.lanes) {
            if (lane.mark != null || lane.failure != null || lane.device != Device.CLOSED || reopenPending(w, lane)) {
                continue;
            }
            boolean othersHold = Boolean.FALSE.equals(lane.serviceFree) && !stillOurs(w, lane);
            if (!lane.absent && !othersHold) {
                continue;
            }
            lane.mark = CameraTaken.Verdict.TAKEN;
            lane.markSince = w.now;
            lane.lostForRescue = false;
            Event event = new Event(Event.Type.RECOGNIZED, lane.key);
            event.verdict = CameraTaken.Verdict.TAKEN;
            event.absent = lane.absent;
            events.add(event);
        }
    }

    private static boolean stillOurs(World w, Lane lane) {
        return lane.serviceWordOurs
                && (w.now - Math.max(lane.deviceSince, lane.ourCloseAt) < OWN_WORD_GRACE_MS || camHeld(lane));
    }

    private static void judgeDue(World w, List<Event> events) {
        List<Lane> due = new ArrayList<>();
        for (Lane lane : w.lanes) {
            Failure failure = lane.failure;
            if (failure == null) {
                continue;
            }
            boolean ready = failure.closedAt != 0
                    ? w.now - failure.closedAt >= JUDGE_DELAY_MS
                    : w.now - failure.at >= IN_FLIGHT_MAX_MS;
            if (!ready) {
                return;
            }
            due.add(lane);
        }
        List<Lane> rest = new ArrayList<>();
        for (Lane lane : due) {
            if (verdictOf(w, lane) == CameraTaken.Verdict.TAKEN) {
                applyVerdict(w, lane, CameraTaken.Verdict.TAKEN, events);
            } else {
                rest.add(lane);
            }
        }
        for (Lane lane : rest) {
            applyVerdict(w, lane, verdictOf(w, lane), events);
        }
    }

    private static CameraTaken.Verdict verdictOf(World w, Lane lane) {
        return CameraTaken.judge(lane.failure.reason, w.heardAnything, Boolean.TRUE.equals(lane.serviceFree),
                lane.absent, anotherTaken(w, lane));
    }

    private static void applyVerdict(World w, Lane lane, CameraTaken.Verdict verdict, List<Event> events) {
        Failure failure = lane.failure;
        lane.failure = null;
        UnusableThen unusableThen = null;
        if (verdict == CameraTaken.Verdict.UNUSABLE) {
            unusableThen = w.mainForwardAt > failure.stepStartedAt ? UnusableThen.MAIN_CAME_BACK
                    : w.mainForeground ? UnusableThen.LADDER : UnusableThen.WAIT_FOR_MAIN;
        }
        switch (verdict) {
            case TAKEN:
            case BLOCKED:
                lane.mark = verdict;
                lane.markSince = failure.at;
                lane.lostForRescue = false;
                lane.asks = 0;
                break;
            case UNUSABLE:
                if (unusableThen == UnusableThen.LADDER) {
                    rescueLater(lane, failure);
                } else if (unusableThen == UnusableThen.WAIT_FOR_MAIN && w.unusableSince == 0) {
                    w.unusableSince = w.now;
                }
                break;
            default:
                rescueLater(lane, failure);
                break;
        }
        Event event = new Event(Event.Type.JUDGED, lane.key);
        event.verdict = verdict;
        event.unusableThen = unusableThen;
        event.failure = failure;
        events.add(event);
    }

    private static void rescueLater(Lane lane, Failure failure) {
        if (failure.origin == Failure.Origin.OPEN) {
            count(lane, failure.stepStartedAt);
        } else if (failure.origin == Failure.Origin.LOSS) {
            lane.lostForRescue = true;
        }
    }

    private static void release(World w, List<Event> events) {
        for (Lane lane : w.lanes) {
            if (lane.mark == CameraTaken.Verdict.TAKEN && CameraTaken.releases(lane.mark,
                    freeSinceMarked(lane), lane.absent, anyTaken(w))) {
                free(w, lane, events);
            }
        }
        for (Lane lane : w.lanes) {
            if (lane.mark == CameraTaken.Verdict.BLOCKED && CameraTaken.releases(lane.mark,
                    freeSinceMarked(lane), lane.absent, anyTaken(w))) {
                free(w, lane, events);
            }
        }
    }

    private static boolean freeSinceMarked(Lane lane) {
        return Boolean.TRUE.equals(lane.serviceFree) && lane.serviceWordAt >= lane.markSince;
    }

    private static void free(World w, Lane lane, List<Event> events) {
        Event event = new Event(Event.Type.RELEASED, lane.key);
        event.verdict = lane.mark;
        event.ms = w.now - lane.markSince;
        lane.mark = null;
        lane.markSince = 0;
        lane.asks = 0;
        lane.ladder.released();
        lane.lostForRescue = false;
        lane.stoppedAt = 0;
        events.add(event);
    }

    private static void liftStops(World w, Set<CameraNeeds.Holder> changed, List<Event> events) {
        List<String> concerned = new ArrayList<>();
        for (Lane lane : w.lanes) {
            boolean wantersChanged = wantersChanged(w, lane, changed);
            if (wantersChanged) {
                concerned.add(lane.key);
            }
            if (!lane.ladder.stopped() || !wanted(w, lane)) {
                continue;
            }
            Event.Cause cause;
            boolean lifted;
            if (wantersChanged) {
                cause = Event.Cause.NEEDS_CHANGED;
                lifted = lane.ladder.registerChanged();
            } else if (w.screenOnAt > lane.stoppedAt) {
                cause = Event.Cause.SCREEN_ON;
                lifted = lane.ladder.liftStop();
            } else if (Boolean.TRUE.equals(lane.serviceFree) && lane.serviceWordAt > lane.stoppedAt) {
                cause = Event.Cause.SERVICE_FREE;
                lifted = lane.ladder.liftStop();
            } else {
                continue;
            }
            if (!lifted) {
                continue;
            }
            lane.stoppedAt = 0;
            lane.lostForRescue = lane.device == Device.CLOSED;
            Event event = new Event(Event.Type.STOP_LIFTED, lane.key);
            event.cause = cause;
            events.add(event);
        }
        if (!concerned.isEmpty()) {
            events.add(new Event(Event.Type.WANTERS_CHANGED, concerned));
        }
    }

    static boolean wantersChanged(World w, Lane lane, Set<CameraNeeds.Holder> changed) {
        for (CameraNeeds.Holder holder : changed) {
            if (holderWants(w, lane, holder)) {
                return true;
            }
        }
        return false;
    }

    private static void clearLadders(World w) {
        for (Lane lane : w.lanes) {
            if (lane.busySince == 0) {
                lane.excusedBusySince = 0;
            }
            if (!rescuing(lane)) {
                continue;
            }
            if (!wanted(w, lane) || streaming(lane)) {
                lane.ladder.released();
                lane.lostForRescue = false;
                lane.stoppedAt = 0;
            }
        }
    }

    static boolean askDue(World w) {
        if (winding(w)) {
            return false;
        }
        if (w.lastAskAt != 0 && w.now - w.lastAskAt < ASK_EVERY_MS) {
            return false;
        }
        for (Lane lane : w.lanes) {
            if (lane.mark != null && wanted(w, lane)) {
                return true;
            }
        }
        return false;
    }

    static void asked(World w) {
        w.lastAskAt = w.now;
        for (Lane lane : w.lanes) {
            if (lane.mark != null && wanted(w, lane)) {
                lane.asks++;
            }
        }
    }

    static Set<CameraNeeds.Holder> wantedBy(World w, Lane lane) {
        Set<CameraNeeds.Holder> by = EnumSet.noneOf(CameraNeeds.Holder.class);
        for (CameraNeeds.Holder holder : w.holders) {
            if (holderWants(w, lane, holder)) {
                by.add(holder);
            }
        }
        return by;
    }

    static boolean wanted(World w, Lane lane) {
        for (CameraNeeds.Holder holder : w.holders) {
            if (holderWants(w, lane, holder)) {
                return true;
            }
        }
        return false;
    }

    private static boolean holderWants(World w, Lane lane, CameraNeeds.Holder holder) {
        if (releasedByDark(w, lane)) {
            return false;
        }
        if (parkedDark(w) && holder != CameraNeeds.Holder.RECORDING) {
            return false;
        }
        switch (holder) {
            case PREVIEW:
                return w.screenOn && w.enabled.contains(lane.key) && !retiredFrontCabin(w, lane);
            case RECORDING:
                return w.recordPlan.contains(lane.key) && !retiredFrontCabin(w, lane);
            case MIRROR:
                return mirrorWants(w, lane);
            case SIDE_VIEW:
                return isSurround(lane);
            default:
                return w.enabled.contains(lane.key) && !retiredFrontCabin(w, lane);
        }
    }

    static boolean holding(World w, Lane lane) {
        return lane.device == Device.OPEN && w.screenOn && w.foregroundService && !winding(w)
                && !wanted(w, lane) && lane.unwantedSince != 0 && w.now - lane.unwantedSince < HOLD_MS;
    }

    static boolean shouldOpen(World w, Lane lane) {
        return !winding(w) && (wanted(w, lane) || holding(w, lane));
    }

    static boolean winding(World w) {
        return w.exitSince != 0 || w.sleepSince != 0 || w.retireSince != 0;
    }

    static boolean darkForChannel(boolean dark, long darkForMs, boolean androidOff) {
        return dark && (androidOff || darkForMs < 0 || darkForMs >= HOLD_MS);
    }

    static long untilDarkForChannel(boolean dark, long darkForMs, boolean androidOff) {
        return !dark || darkForChannel(dark, darkForMs, androidOff) ? -1 : HOLD_MS - darkForMs;
    }

    static boolean releasedByDark(World w, Lane lane) {
        if (isSurround(lane)) {
            return surroundVerdict(w) == SurroundInDark.RELEASED;
        }
        return !w.screenOn || w.screenDark && lane.device == Device.CLOSED && !reopenPending(w, lane);
    }

    static boolean keepsRecordOutput(World w, Lane lane) {
        return w.holders.contains(CameraNeeds.Holder.RECORDING) && w.recordPlan.contains(lane.key)
                && !retiredFrontCabin(w, lane);
    }

    private static boolean wantsKind(World w, Lane lane, Kind kind) {
        if (releasedByDark(w, lane) || parkedDark(w) && kind != Kind.RECORD) {
            return false;
        }
        switch (kind) {
            case PREVIEW:
                return w.holders.contains(CameraNeeds.Holder.PREVIEW) && w.screenOn && w.enabled.contains(lane.key)
                        && !retiredFrontCabin(w, lane);
            case MIRROR:
                return w.holders.contains(CameraNeeds.Holder.MIRROR) && mirrorWants(w, lane);
            case SIDE:
            case SIDE_SECOND:
            case HUD:
                return w.holders.contains(CameraNeeds.Holder.SIDE_VIEW) && isSurround(lane);
            case RECORD:
                return w.holders.contains(CameraNeeds.Holder.RECORDING) && w.recordPlan.contains(lane.key)
                        && !retiredFrontCabin(w, lane);
            default:
                return false;
        }
    }

    static boolean sideView(Kind kind) {
        return kind == Kind.SIDE || kind == Kind.SIDE_SECOND || kind == Kind.HUD;
    }

    static final Kind[] YIELD_ORDER = {Kind.SIDE_SECOND, Kind.HUD, Kind.SIDE, Kind.MIRROR, Kind.RECORD};

    static final Kind[] SIDE_DROP_ORDER = {Kind.SIDE, Kind.SIDE_SECOND, Kind.HUD};

    static final int CONFIG_FAIL_RETRIES = 3;
    static final long CONFIG_RETRY_MS = 200L;
    static final long CONFIG_RETRY_RECORDING_MS = 500L;

    static List<Out> sharedOverflow(List<Out> shared, int limit) {
        int excess = shared.size() - Math.max(1, limit);
        List<Out> drop = new ArrayList<>();
        for (Kind kind : YIELD_ORDER) {
            if (!sideView(kind)) {
                continue;
            }
            for (int i = 1; i < shared.size() && excess > 0; i++) {
                if (shared.get(i).kind == kind) {
                    drop.add(shared.get(i));
                    excess--;
                }
            }
        }
        return drop;
    }

    static final class ConfigRetry {
        final boolean dropJpeg;
        final List<Out> drop;
        final long delayMs;
        final int sameRetries;

        ConfigRetry(boolean dropJpeg, List<Out> drop, long delayMs, int sameRetries) {
            this.dropJpeg = dropJpeg;
            this.drop = Collections.unmodifiableList(new ArrayList<>(drop));
            this.delayMs = delayMs;
            this.sameRetries = sameRetries;
        }
    }

    static ConfigRetry onConfigFailed(Collection<Out> carried, boolean jpeg, int sameRetries) {
        if (jpeg) {
            return new ConfigRetry(true, Collections.emptyList(), CONFIG_RETRY_MS, sameRetries);
        }
        List<Out> sides = new ArrayList<>();
        for (Kind kind : SIDE_DROP_ORDER) {
            Out out = firstOf(carried, kind);
            if (out != null) {
                sides.add(out);
            }
        }
        if (!sides.isEmpty()) {
            return new ConfigRetry(false, sides, CONFIG_RETRY_MS, sameRetries);
        }
        if (firstOf(carried, Kind.RECORD) != null) {
            for (Kind kind : YIELD_ORDER) {
                Out out = firstOf(carried, kind);
                if (out != null) {
                    return new ConfigRetry(false, Collections.singletonList(out), CONFIG_RETRY_RECORDING_MS,
                            sameRetries);
                }
            }
        }
        return sameRetries < CONFIG_FAIL_RETRIES
                ? new ConfigRetry(false, Collections.emptyList(), CONFIG_RETRY_MS, sameRetries + 1)
                : new ConfigRetry(false, Collections.emptyList(), 0L, 0);
    }

    private static Out firstOf(Collection<Out> outs, Kind kind) {
        for (Out out : outs) {
            if (out.kind == kind) {
                return out;
            }
        }
        return null;
    }

    static boolean retryOnNewPipeline(Kind kind) {
        return kind == Kind.MIRROR;
    }

    static long recordRetryAfter(int refusals) {
        return refusals < CameraLiveness.MAX_ATTEMPTS ? CameraLiveness.RETRY_GAP_MS : 0L;
    }

    static Set<Out> wantedOutputs(World w, Lane lane) {
        Set<Out> want = new LinkedHashSet<>();
        for (Out out : lane.declared) {
            if (!lane.dead.contains(out) && wantsKind(w, lane, out.kind)) {
                want.add(out);
            }
        }
        return want;
    }

    static Set<Out> live(Lane lane) {
        Set<Out> live = new LinkedHashSet<>(lane.session);
        live.removeAll(lane.dead);
        return live;
    }

    enum OutState {
        WANTED,
        KEPT,
        DEAD
    }

    static OutState outState(World w, Lane lane, Out out) {
        if (lane.dead.contains(out)) {
            return OutState.DEAD;
        }
        if (out.kind == Kind.SINK || wantedOutputs(w, lane).contains(out)) {
            return OutState.WANTED;
        }
        return OutState.KEPT;
    }

    static Set<Out> composition(World w, Lane lane) {
        Set<Out> want = wantedOutputs(w, lane);
        if (!want.isEmpty()) {
            return want;
        }
        Set<Out> live = live(lane);
        return live.isEmpty() ? Collections.singleton(Out.SINK) : live;
    }

    static Set<Out> openOutputs(World w, Lane lane) {
        Set<Out> want = wantedOutputs(w, lane);
        return want.isEmpty() ? Collections.singleton(Out.SINK) : want;
    }

    static boolean streaming(Lane lane) {
        return lane.device == Device.OPEN && lane.firstFrameAt != 0 && lane.progressAgeMs < CameraLiveness.STUCK_MS;
    }

    static boolean rescuing(Lane lane) {
        return lane.lostForRescue || onLadder(lane);
    }

    private static boolean onLadder(Lane lane) {
        return lane.ladder.attempts() > 0 || lane.ladder.gaveUp() || lane.ladder.stopped();
    }

    static boolean anyTaken(World w) {
        for (Lane lane : w.lanes) {
            if (lane.mark == CameraTaken.Verdict.TAKEN) {
                return true;
            }
        }
        return false;
    }

    private static boolean anotherTaken(World w, Lane self) {
        for (Lane lane : w.lanes) {
            if (lane != self && lane.mark == CameraTaken.Verdict.TAKEN) {
                return true;
            }
        }
        return false;
    }

    static boolean allClosed(World w) {
        for (Lane lane : w.lanes) {
            if (lane.device != Device.CLOSED) {
                return false;
            }
        }
        return true;
    }

    static boolean isSurround(Lane lane) {
        return CameraSlots.KEY_SURROUND.equals(lane.key);
    }

    static boolean isCabinRear(Lane lane) {
        return CameraSlots.KEY_CABIN_REAR.equals(lane.key);
    }

    static boolean isCabinFront(Lane lane) {
        return CameraSlots.KEY_CABIN_FRONT.equals(lane.key);
    }

    static boolean mirrorWants(World w, Lane lane) {
        return isSurround(lane) || w.mirrorCabin && isCabinRear(lane);
    }

    public enum Condition {
        STREAMING,
        BRINGING_UP,
        TAKEN,
        RESCUING,
        GAVE_UP
    }

    static Condition condition(Lane lane) {
        if (lane.mark != null) {
            return Condition.TAKEN;
        }
        if (streaming(lane)) {
            return Condition.STREAMING;
        }
        if (lane.ladder.stopped()) {
            return Condition.GAVE_UP;
        }
        if (lane.failure != null || rescuing(lane)) {
            return Condition.RESCUING;
        }
        return Condition.BRINGING_UP;
    }

    static boolean usable(World w) {
        return w.cameraUsable && w.unusableSince == 0;
    }

    static boolean cannotOpen(World w, Lane lane) {
        return lane.device == Device.CLOSED && !usable(w) && shouldOpen(w, lane) || heldByClose(w, lane);
    }

    static boolean camHeld(Lane lane) {
        return lane.held;
    }

    static boolean heldByClose(World w, Lane lane) {
        return shouldOpen(w, lane) && roundStuck(w, lane);
    }

    static boolean roundStuck(World w, Lane lane) {
        return lane.device != Device.OPEN && lane.outstandingSince != 0
                && w.now - lane.outstandingSince >= IN_FLIGHT_MAX_MS;
    }

    static boolean excludedFromPhoto(World w, Lane lane) {
        return retiredFrontCabin(w, lane)
                || !streaming(lane) && (lane.mark != null || lane.ladder.stopped() || roundStuck(w, lane)
                || releasedByDark(w, lane) || parkedDark(w));
    }

    static Decision next(World w) {
        long now = w.now;
        Decision inFlight = inFlight(w);
        if (inFlight != null) {
            if (w.sleepSince == 0) {
                return inFlight;
            }
            long graceLeft = SLEEP_GRACE_MS - (now - w.sleepSince);
            if (graceLeft > 0) {
                inFlight.ms = inFlight.ms < 0 ? graceLeft : Math.min(inFlight.ms, graceLeft);
                return inFlight;
            }
        }
        Decision close = closeStep(w);
        if (close != null) {
            return sealFirst(w, close);
        }
        if (winding(w)) {
            for (Lane lane : w.lanes) {
                if (lane.device != Device.CLOSED) {
                    return Decision.waitFor(Why.CLOSING, lane.key, -1);
                }
            }
            return Decision.idle();
        }
        String judgingKey = null;
        long judgingLeft = 0;
        for (Lane lane : w.lanes) {
            Failure failure = lane.failure;
            if (failure == null) {
                continue;
            }
            long left = failure.closedAt != 0
                    ? JUDGE_DELAY_MS - (now - failure.closedAt)
                    : IN_FLIGHT_MAX_MS - (now - failure.at);
            if (judgingKey == null || left > judgingLeft) {
                judgingKey = lane.key;
                judgingLeft = left;
            }
        }
        if (judgingKey != null) {
            return Decision.waitFor(Why.JUDGING, judgingKey, Math.max(0, judgingLeft));
        }
        boolean usable = usable(w);

        for (Lane lane : w.lanes) {
            if (!hasDead(lane) || !reconfigurable(lane) || !shouldOpen(w, lane)) {
                continue;
            }
            long quietLeft = quietLeft(w, lane);
            if (quietLeft > 0) {
                return Decision.waitFor(quietWhy(w, lane), lane.key, quietLeft).about(Move.APPLY);
            }
            return apply(w, lane, Why.DEAD);
        }

        String deferredKey = null;
        String unknownKey = null;
        for (Lane lane : w.lanes) {
            if (lane.device != Device.CLOSED || lane.mark != null || camHeld(lane) || rescuing(lane)
                    || !shouldOpen(w, lane)) {
                continue;
            }
            if (!w.screenKnown) {
                unknownKey = lane.key;
                break;
            }
            if (!usable) {
                deferredKey = lane.key;
                break;
            }
            long quietLeft = quietLeft(w, lane);
            if (quietLeft > 0) {
                return withDeferred(Decision.waitFor(quietWhy(w, lane), lane.key, quietLeft).about(Move.OPEN), deferredKey);
            }
            long recordLeft = recordOutputLeft(w, lane);
            if (recordLeft > 0) {
                return withDeferred(Decision.waitFor(Why.RECORD_OUTPUT, lane.key, recordLeft).about(Move.OPEN),
                        deferredKey);
            }
            return withDeferred(open(w, lane), deferredKey);
        }

        for (Lane lane : w.lanes) {
            Why why = applyWhy(w, lane);
            if (why == null) {
                continue;
            }
            long quietLeft = quietLeft(w, lane);
            if (quietLeft > 0) {
                return withDeferred(Decision.waitFor(quietWhy(w, lane), lane.key, quietLeft).about(Move.APPLY), deferredKey);
            }
            return withDeferred(apply(w, lane, why), deferredKey);
        }

        List<Event> ladderEvents = new ArrayList<>();
        for (Lane lane : w.lanes) {
            long age = rescueAge(w, lane);
            if (age < 0) {
                continue;
            }
            boolean canRebuild = framedSession(lane);
            boolean noReopen = reopenGate(w, lane) != null;
            if (noReopen && !(canRebuild && !onLadder(lane))) {
                if (!usable && deferredKey == null) {
                    deferredKey = lane.key;
                }
                continue;
            }
            long quietLeft = quietLeft(w, lane);
            if (quietLeft > 0) {
                if (lane.ladder.gaveUp()) {
                    continue;
                }
                Decision waiting = Decision.waitFor(quietWhy(w, lane), lane.key, quietLeft).about(Move.RESCUE);
                waiting.events.addAll(ladderEvents);
                return withDeferred(waiting, deferredKey);
            }
            CameraLiveness.Action action = CameraLiveness.step(lane.ladder, true, age, now);
            if (action == CameraLiveness.Action.RESET) {
                Decision d = rescue(w, lane, canRebuild && lane.ladder.attempts() == 1, age);
                d.events.addAll(ladderEvents);
                return withDeferred(d, deferredKey);
            }
            if (action == CameraLiveness.Action.GIVE_UP) {
                ladderEvents.add(new Event(Event.Type.GAVE_UP, lane.key));
            } else if (action == CameraLiveness.Action.STOP) {
                lane.stoppedAt = now;
                ladderEvents.add(new Event(Event.Type.STOPPED, lane.key));
            }
        }
        if (unknownKey != null) {
            Decision waiting = Decision.waitFor(Why.SCREEN_UNKNOWN, unknownKey, -1).about(Move.OPEN);
            waiting.events.addAll(ladderEvents);
            return waiting;
        }
        Decision idle = Decision.idle();
        idle.events.addAll(ladderEvents);
        return withDeferred(idle, deferredKey);
    }

    static long quietLeft(World w, Lane lane) {
        return Math.max(Math.max(othersLeft(w), unheardLeft(w)), wokeLeft(w, lane));
    }

    static Why quietWhy(World w, Lane lane) {
        long others = othersLeft(w);
        long unheard = unheardLeft(w);
        long woke = wokeLeft(w, lane);
        if (woke > 0 && woke >= others && woke >= unheard) {
            return Why.WOKE;
        }
        return unheard > 0 && unheard >= others ? Why.UNHEARD : Why.QUIET;
    }

    private static long othersLeft(World w) {
        return w.lastOthersChangeAt == 0 ? 0 : QUIET_MS - (w.now - w.lastOthersChangeAt);
    }

    private static long unheardLeft(World w) {
        return w.listenedSince == 0 ? 0 : QUIET_MS - (w.now - w.listenedSince);
    }

    private static long wokeLeft(World w, Lane lane) {
        return w.headUnitWokeAt == 0 || lane.device != Device.CLOSED ? 0 : WAKE_SETTLE_MS - (w.now - w.headUnitWokeAt);
    }

    private static Decision inFlight(World w) {
        long now = w.now;
        Step step = w.step;
        if (step != null && now - step.startedAt < step.maxMs) {
            Decision half = openHalf(w, step);
            if (half != null) {
                return half;
            }
            return Decision.waitFor(Why.STEP, step.keys.isEmpty() ? null : step.keys.get(0),
                    step.maxMs - (now - step.startedAt));
        }
        for (Lane lane : w.lanes) {
            if (lane.device == Device.LOSING && now - lane.deviceSince < IN_FLIGHT_MAX_MS) {
                return Decision.waitFor(Why.LOSING, lane.key, IN_FLIGHT_MAX_MS - (now - lane.deviceSince));
            }
        }
        for (Lane lane : w.lanes) {
            if (closingInFlight(lane) && now - lane.closingSince < IN_FLIGHT_MAX_MS) {
                return Decision.waitFor(Why.BUSY, lane.key, IN_FLIGHT_MAX_MS - (now - lane.closingSince));
            }
        }
        for (Lane lane : w.lanes) {
            if (lane.busySince != 0 && lane.busySince != lane.excusedBusySince
                    && now - lane.busySince < IN_FLIGHT_MAX_MS) {
                return Decision.waitFor(Why.BUSY, lane.key, IN_FLIGHT_MAX_MS - (now - lane.busySince));
            }
        }
        return null;
    }

    static boolean closingInFlight(Lane lane) {
        return lane.closingSince != 0 && (lane.device != Device.CLOSING || lane.reopenClose);
    }

    static boolean reopenPending(World w, Lane lane) {
        Step step = w.step;
        return step != null && step.split && step.openedAt == 0 && step.keys.contains(lane.key);
    }

    private static boolean openHalfDue(Step step, Lane lane) {
        return step.split && step.openedAt == 0 && lane.device == Device.CLOSED && !camHeld(lane)
                && lane.outstandingSince == 0;
    }

    private static Decision openHalf(World w, Step step) {
        Lane lane = step.keys.isEmpty() ? null : w.lane(step.keys.get(0));
        if (lane == null || !openHalfDue(step, lane)) {
            return null;
        }
        if (reopenBlocked(w, lane) != null) {
            return Decision.waitFor(Why.STEP, lane.key, 0);
        }
        long gapLeft = REOPEN_GAP_MS - (w.now - step.startedAt);
        if (gapLeft > 0) {
            return Decision.waitFor(Why.STEP, lane.key, gapLeft);
        }
        Decision d = new Decision(Move.RESCUE, Why.NO_PROGRESS);
        d.keys = Collections.singletonList(lane.key);
        d.rescue = Rescue.REOPEN;
        d.half = Half.OPEN;
        d.outputs = step.outputs;
        d.maxMs = step.maxMs;
        return d;
    }

    static Why reopenBlocked(World w, Lane lane) {
        if (winding(w) || !wanted(w, lane)) {
            return closeWhy(w, lane);
        }
        return reopenGate(w, lane);
    }

    private static Why reopenGate(World w, Lane lane) {
        if (!usable(w)) {
            return Why.UNUSABLE;
        }
        if (!w.screenKnown) {
            return Why.SCREEN_UNKNOWN;
        }
        if (w.screenDark && !w.driving && !isSurround(lane)) {
            return Why.DARK_RELEASE;
        }
        return camHeld(lane) ? Why.BUSY : null;
    }

    private static Decision closeStep(World w) {
        List<Lane> toClose = unwanted(w);
        if (toClose.isEmpty()) {
            return null;
        }
        Lane first = toClose.get(0);
        if (isSurround(first)) {
            return close(Collections.singletonList(first), closeWhy(w, first), CLOSE_SURROUND_MAX_MS);
        }
        Lane surround = w.lane(CameraSlots.KEY_SURROUND);
        if (surroundFirst(w, surround)) {
            return close(Collections.singletonList(surround), Why.SURROUND_FIRST, CLOSE_SURROUND_MAX_MS);
        }
        if (surround != null && (surround.device == Device.CLOSING || surround.device == Device.LOSING)
                && w.now - surround.deviceSince < CLOSE_SURROUND_MAX_MS) {
            return Decision.waitFor(Why.SURROUND_CLOSING, surround.key,
                    CLOSE_SURROUND_MAX_MS - (w.now - surround.deviceSince));
        }
        return close(toClose, closeWhy(w, first), CLOSE_CABINS_MAX_MS);
    }

    private static boolean surroundFirstDue(World w, Lane surround) {
        List<Lane> toClose = unwanted(w);
        return !toClose.isEmpty() && !isSurround(toClose.get(0)) && surroundFirst(w, surround);
    }

    private static boolean surroundFirst(World w, Lane surround) {
        return surround != null && (surround.device == Device.OPEN || surround.device == Device.OPENING)
                && shouldOpen(w, surround) && usable(w) && w.screenKnown && surround.mark == null
                && !rescuing(surround) && !camHeld(surround);
    }

    private static List<Lane> unwanted(World w) {
        List<Lane> lanes = new ArrayList<>();
        for (Lane lane : w.lanes) {
            if ((lane.device == Device.OPEN || lane.device == Device.OPENING) && !shouldOpen(w, lane)) {
                lanes.add(lane);
            }
        }
        return lanes;
    }

    static boolean closing(World w, Lane lane) {
        if (lane.device != Device.OPEN && lane.device != Device.OPENING) {
            return false;
        }
        if (!shouldOpen(w, lane)) {
            return true;
        }
        return isSurround(lane) && surroundFirstDue(w, lane);
    }

    private static Decision sealFirst(World w, Decision close) {
        if (close.move != Move.CLOSE) {
            return close;
        }
        List<String> ask = new ArrayList<>();
        String waitKey = null;
        long waitLeft = 0;
        for (String key : close.keys) {
            Lane lane = w.lane(key);
            if (lane == null || !lane.writing) {
                continue;
            }
            if (lane.sealAskedAt == 0) {
                ask.add(key);
                continue;
            }
            long left = SEAL_MAX_MS - (w.now - lane.sealAskedAt);
            if (left > 0 && (waitKey == null || left > waitLeft)) {
                waitKey = key;
                waitLeft = left;
            }
        }
        if (!ask.isEmpty()) {
            Decision d = new Decision(Move.SEAL, close.why);
            d.keys = Collections.unmodifiableList(ask);
            d.maxMs = SEAL_MAX_MS;
            return d;
        }
        if (waitKey != null) {
            return Decision.waitFor(Why.SEALING, waitKey, waitLeft).about(Move.CLOSE);
        }
        return close;
    }

    private static Decision close(List<Lane> lanes, Why why, long maxMs) {
        Decision d = new Decision(Move.CLOSE, why);
        List<String> keys = new ArrayList<>();
        for (Lane lane : lanes) {
            keys.add(lane.key);
        }
        d.keys = Collections.unmodifiableList(keys);
        d.maxMs = maxMs;
        return d;
    }

    private static Why closeWhy(World w, Lane lane) {
        if (w.exitSince != 0) {
            return Why.EXIT;
        }
        if (w.sleepSince != 0) {
            return Why.SLEEP;
        }
        if (w.retireSince != 0) {
            return Why.REBUILD;
        }
        if (releasedByDark(w, lane) && !isSurround(lane)) {
            return Why.DARK_RELEASE;
        }
        if (!w.screenOn) {
            return Why.SCREEN_OFF;
        }
        if (w.foregroundService && lane.unwantedSince != 0 && w.now - lane.unwantedSince >= HOLD_MS) {
            return Why.HOLD_OVER;
        }
        return Why.UNWANTED;
    }

    private static boolean hasDead(Lane lane) {
        for (Out out : lane.session) {
            if (lane.dead.contains(out)) {
                return true;
            }
        }
        return false;
    }

    private static long recordOutputLeft(World w, Lane lane) {
        if (!wantsKind(w, lane, Kind.RECORD) || lane.record == RecordPrep.FAILED || lane.recordWantedSince == 0) {
            return 0;
        }
        for (Out out : lane.declared) {
            if (out.kind == Kind.RECORD && !lane.dead.contains(out)) {
                return 0;
            }
        }
        return RECORD_OUTPUT_WAIT_MS - (w.now - lane.recordWantedSince);
    }

    private static Decision open(World w, Lane lane) {
        Decision d = new Decision(Move.OPEN, Why.WANTED);
        d.keys = Collections.singletonList(lane.key);
        d.outputs = openOutputs(w, lane);
        d.forWhom = wantedBy(w, lane);
        d.maxMs = STEP_MAX_MS;
        return d;
    }

    private static Why applyWhy(World w, Lane lane) {
        if (!reconfigurable(lane) || !shouldOpen(w, lane)) {
            return null;
        }
        Set<Out> live = live(lane);
        if (live.isEmpty()) {
            return Why.NO_OUTLET;
        }
        return live.containsAll(wantedOutputs(w, lane)) ? null : Why.MISSING;
    }

    private static boolean reconfigurable(Lane lane) {
        return framedSession(lane) && lane.busySince == 0;
    }

    private static boolean framedSession(Lane lane) {
        return lane.device == Device.OPEN && lane.sessionSince != 0 && lane.firstFrameAt != 0;
    }

    private static Decision apply(World w, Lane lane, Why why) {
        Set<Out> target = composition(w, lane);
        Set<Out> added = new LinkedHashSet<>(target);
        added.removeAll(lane.session);
        Set<Out> removed = new LinkedHashSet<>(lane.session);
        removed.removeAll(target);
        Decision d = new Decision(Move.APPLY, why);
        d.keys = Collections.singletonList(lane.key);
        d.outputs = target;
        d.added = added;
        d.removed = removed;
        d.maxMs = STEP_MAX_MS;
        return d;
    }

    private static long rescueAge(World w, Lane lane) {
        if (lane.mark != null || lane.failure != null || lane.ladder.stopped() || !wanted(w, lane)) {
            return -1;
        }
        if (lane.device != Device.OPEN && (lane.busySince != 0 || camHeld(lane) || lane.outstandingSince != 0)) {
            return -1;
        }
        switch (lane.device) {
            case CLOSED:
                return rescuing(lane) ? Long.MAX_VALUE : -1;
            case OPEN:
            case OPENING:
                return lane.progressAgeMs >= CameraLiveness.STUCK_MS ? lane.progressAgeMs : -1;
            default:
                return -1;
        }
    }

    private static Decision rescue(World w, Lane lane, boolean rebuild, long age) {
        Decision d = new Decision(Move.RESCUE, lane.device == Device.CLOSED ? Why.DOWN : Why.NO_PROGRESS);
        d.keys = Collections.singletonList(lane.key);
        d.rescue = rebuild ? Rescue.REBUILD : Rescue.REOPEN;
        d.half = !rebuild && lane.device != Device.CLOSED ? Half.CLOSE : null;
        d.outputs = rebuild ? composition(w, lane) : openOutputs(w, lane);
        d.attempt = lane.ladder.attempts();
        d.ms = age == Long.MAX_VALUE ? -1 : age;
        d.maxMs = STEP_MAX_MS;
        return d;
    }

    private static Decision withDeferred(Decision d, String deferredKey) {
        d.deferredKey = deferredKey;
        d.deferralKnown = true;
        return d;
    }

    private static void count(Lane lane, long at) {
        if (onLadder(lane)) {
            return;
        }
        CameraLiveness.step(lane.ladder, true, Long.MAX_VALUE, at);
    }
}
