/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class ChannelScheduler {

    interface Clock {
        long now();
    }

    interface Poster {
        void post(Runnable task);

        void postDelayed(Runnable task, long delayMs);

        void cancel(Runnable task);
    }

    interface CameraPort {
        String cameraId();

        boolean open(Set<ChannelRules.Out> outputs, SingleCamera.OpenKind kind);

        boolean applyOutputs(Set<ChannelRules.Out> outputs);

        boolean rebuildSession(Set<ChannelRules.Out> outputs);

        void close(String why);

        void resolveSize();

        boolean sizeResolved();

        boolean deviceOpen();

        boolean holdsOrIsOpening();

        long busySince();

        CameraRound round();

        boolean owns(CameraRound round);

        SingleCamera.LastClose lastClose();

        SessionCounts.Snapshot sessionCounts();

        long lastResultAt();

        long captureFailures();

        long lostBuffers();

        String describeBusy();

        SingleCamera.SessionOutputs sessionOutputs();

        boolean stillCarries(ChannelRules.Out out);

        Set<ChannelRules.Out> declaredOutputs();

        Set<ChannelRules.Out> deadInSession();

        long firstFrameAt();

        long progressAgeMs();

        int sessionGeneration();

        long longestFrameGapSince(long since);

        String lastErrorName();

        void dropped(ChannelRules.Out out, SingleCamera.Drop why);

        void outputStates(Map<ChannelRules.Out, OutputState> states);
    }

    interface Facts {
        Set<CameraNeeds.Holder> holders();

        boolean headUnitSleeps();

        boolean mirrorWantsCabinRear();

        boolean screenOn();

        long darkForMs();

        boolean androidOff();

        boolean screenKnown();

        Integer sentry();

        boolean keepRecordingWhenDark();

        boolean driving();

        boolean foregroundService();

        boolean mainForeground();

        boolean serviceStartedWhileVisible();

        boolean heardAnything();

        long elapsedNow();

        long lastOthersChangeAt();

        boolean parked();

        boolean listenToCameraService(boolean on);

        boolean cameraServiceSettling();

        void headUnitWoke(List<String> cameraIds);

        CameraAvailabilityWatch.Word word(String cameraId);

        Vehicle vehicle();

        CameraHistory.Camera history(String cameraId);

        void ask(Consumer<CameraAvailabilityWatch.Asked> answered);

        void othersTook(String cameraId, long atElapsed);

        boolean frontCabinOneShot();

        ProcessJournal journal();
    }

    interface ProcessJournal {
        void sleep(String key, ChannelRules.Move move, long ms);

        void exit(String key, ChannelRules.Move move, long ms);

        void resumed();

        void woke(long sleptMs);

        void listening(boolean on, boolean parked);
    }

    interface PipelineHost extends Journal {
        Set<String> recordPlan();

        ChannelRules.RecordPrep recordPrep(String key);

        boolean writing(String key);

        void frontCabinRetired(String key);

        void retired();
    }

    interface Recording {
        void onLaneCameraStreaming(String key);

        void onLaneCameraGone(String key, Gone why, CameraTaken.Reason reason, ChannelRules.Why closed);

        void onLaneConditionChanged(String key);

        void onLaneWantersChanged(String key);

        void onLaneSealing(String key, ChannelRules.Why closed);
    }

    enum Gone {
        LOST,
        CLOSED,
        RESCUED
    }

    private static final Recording NO_RECORDING = new Recording() {
        @Override
        public void onLaneCameraStreaming(String key) {
        }

        @Override
        public void onLaneCameraGone(String key, Gone why, CameraTaken.Reason reason, ChannelRules.Why closed) {
        }

        @Override
        public void onLaneConditionChanged(String key) {
        }

        @Override
        public void onLaneWantersChanged(String key) {
        }

        @Override
        public void onLaneSealing(String key, ChannelRules.Why closed) {
        }
    };

    enum Unusable {
        SERVICE_FROM_BACKGROUND,
        NO_SERVICE,
        REPORTED
    }

    interface Journal {
        void needs(Set<CameraNeeds.Holder> holders, List<String> recordKeys);

        void holding(List<String> keys, Set<ChannelRules.Kind> outlets);

        void holdCancelled(List<String> keys, Set<CameraNeeds.Holder> by);

        void recognized(String key, String cameraId, boolean absent);

        void judged(Judgement judgement);

        void released(String key, String cameraId, CameraTaken.Verdict was, long heldMs, boolean asked,
                      boolean stillHeld);

        void stopLifted(String key, ChannelRules.Event.Cause cause, Set<CameraNeeds.Holder> holders);

        void surroundInDark(boolean kept, ChannelRules.Event.Cause why, Integer sentry, boolean keepSetting,
                            boolean recording, boolean recordsSurround);

        void gaveUp(String key);

        void stopped(String key, String lastError);

        void waiting(Wait wait);

        void held(Held held);

        void heldEnded(String key, String cameraId, int round, long ms, CameraTaken.Verdict mark, boolean wanted);

        void deferred(String key, Unusable why);

        void recordWaitEnded(String key, long waitedMs, boolean withRecord);

        void stepEnded(StepReport report);

        void opening(StepContext context);

        void recorded(StepRecord record);

        void openTrail(List<String> keys, List<Long> ms);

        void closing(List<String> keys, ChannelRules.Why why);

        void sealing(List<String> keys, ChannelRules.Why why);

        void sealed(String key, long waitedMs, boolean timedOut);

        void sealCalledOff(String key, long ms);

        void closeTimedOut(List<String> keys, long maxMs, boolean surround);

        void closeRound(String surroundKey, long surroundMs, boolean surroundTimedOut,
                        List<String> cabinKeys, List<Long> cabinMs, List<Carried> carried, List<Other> others);

        void closeAftermath(List<String> closedKeys, ChannelRules.Why why, List<Other> others);

        void coupling(Coupling c);

        void surroundFirst(SurroundFirst f);

        void rescueAftermath(String key, long stepMs, long measuredMs, ChannelRules.Move next, String nextKey,
                             List<Other> others);

        void openSpan(OpenSpan span);

        void retiring(String key, ChannelRules.Move move, long ms);

        void swapped(long retiredMs, boolean successor, List<Orphan> orphans);

        void stray(String cameraId, String report);

        void superseded();

        void asked(String key, String cameraId, CameraTaken.Verdict mark, int n, long heldMs, Boolean free,
                   boolean absent, boolean important);
    }

    private static final PipelineHost NO_HOST = new PipelineHost() {
        @Override
        public Set<String> recordPlan() {
            return Collections.emptySet();
        }

        @Override
        public ChannelRules.RecordPrep recordPrep(String key) {
            return ChannelRules.RecordPrep.NONE;
        }

        @Override
        public boolean writing(String key) {
            return false;
        }

        @Override
        public void frontCabinRetired(String key) {
        }

        @Override
        public void retired() {
        }

        @Override
        public void needs(Set<CameraNeeds.Holder> holders, List<String> recordKeys) {
        }

        @Override
        public void holding(List<String> keys, Set<ChannelRules.Kind> outlets) {
        }

        @Override
        public void holdCancelled(List<String> keys, Set<CameraNeeds.Holder> by) {
        }

        @Override
        public void recognized(String key, String cameraId, boolean absent) {
        }

        @Override
        public void judged(Judgement judgement) {
        }

        @Override
        public void released(String key, String cameraId, CameraTaken.Verdict was, long heldMs, boolean asked,
                             boolean stillHeld) {
        }

        @Override
        public void stopLifted(String key, ChannelRules.Event.Cause cause, Set<CameraNeeds.Holder> holders) {
        }

        @Override
        public void surroundInDark(boolean kept, ChannelRules.Event.Cause why, Integer sentry, boolean keepSetting,
                                   boolean recording, boolean recordsSurround) {
        }

        @Override
        public void gaveUp(String key) {
        }

        @Override
        public void stopped(String key, String lastError) {
        }

        @Override
        public void waiting(Wait wait) {
        }

        @Override
        public void held(Held held) {
        }

        @Override
        public void heldEnded(String key, String cameraId, int round, long ms, CameraTaken.Verdict mark,
                              boolean wanted) {
        }

        @Override
        public void deferred(String key, Unusable why) {
        }

        @Override
        public void recordWaitEnded(String key, long waitedMs, boolean withRecord) {
        }

        @Override
        public void stepEnded(StepReport report) {
        }

        @Override
        public void opening(StepContext context) {
        }

        @Override
        public void recorded(StepRecord record) {
        }

        @Override
        public void openTrail(List<String> keys, List<Long> ms) {
        }

        @Override
        public void closing(List<String> keys, ChannelRules.Why why) {
        }

        @Override
        public void sealing(List<String> keys, ChannelRules.Why why) {
        }

        @Override
        public void sealed(String key, long waitedMs, boolean timedOut) {
        }

        @Override
        public void sealCalledOff(String key, long ms) {
        }

        @Override
        public void closeTimedOut(List<String> keys, long maxMs, boolean surround) {
        }

        @Override
        public void closeRound(String surroundKey, long surroundMs, boolean surroundTimedOut,
                               List<String> cabinKeys, List<Long> cabinMs, List<Carried> carried, List<Other> others) {
        }

        @Override
        public void closeAftermath(List<String> closedKeys, ChannelRules.Why why, List<Other> others) {
        }

        @Override
        public void coupling(Coupling c) {
        }

        @Override
        public void surroundFirst(SurroundFirst f) {
        }

        @Override
        public void rescueAftermath(String key, long stepMs, long measuredMs, ChannelRules.Move next, String nextKey,
                                    List<Other> others) {
        }

        @Override
        public void openSpan(OpenSpan span) {
        }

        @Override
        public void retiring(String key, ChannelRules.Move move, long ms) {
        }

        @Override
        public void swapped(long retiredMs, boolean successor, List<Orphan> orphans) {
        }

        @Override
        public void stray(String cameraId, String report) {
        }

        @Override
        public void superseded() {
        }

        @Override
        public void asked(String key, String cameraId, CameraTaken.Verdict mark, int n, long heldMs, Boolean free,
                          boolean absent, boolean important) {
        }
    };

    static final class Judgement {
        final String key;
        final String cameraId;
        final CameraTaken.Verdict verdict;
        final ChannelRules.UnusableThen unusableThen;
        final ChannelRules.Failure.Origin origin;
        final CameraTaken.Reason reason;
        final long at;
        final long closeMs;
        final boolean heardAnything;
        final Boolean serviceFree;
        final boolean absent;
        final long wordBeforeCloseMs;
        final List<String> takenIds;
        final int attempt;

        Judgement(String key, String cameraId, CameraTaken.Verdict verdict, ChannelRules.UnusableThen unusableThen,
                  ChannelRules.Failure.Origin origin, CameraTaken.Reason reason, long at, long closeMs,
                  boolean heardAnything, Boolean serviceFree, boolean absent, long wordBeforeCloseMs,
                  List<String> takenIds, int attempt) {
            this.key = key;
            this.cameraId = cameraId;
            this.verdict = verdict;
            this.unusableThen = unusableThen;
            this.origin = origin;
            this.reason = reason;
            this.at = at;
            this.closeMs = closeMs;
            this.heardAnything = heardAnything;
            this.serviceFree = serviceFree;
            this.absent = absent;
            this.wordBeforeCloseMs = wordBeforeCloseMs;
            this.takenIds = takenIds;
            this.attempt = attempt;
        }
    }

    static final class Wait {
        final ChannelRules.Why why;
        final String key;
        final ChannelRules.Move pending;
        final long ms;
        final String busy;
        final long agoMs;
        final String wordCameraId;
        final Boolean wordFree;
        final boolean wordAbsent;
        final boolean weHoldIt;

        Wait(ChannelRules.Why why, String key, ChannelRules.Move pending, long ms, String busy, long agoMs,
             String wordCameraId, Boolean wordFree, boolean wordAbsent, boolean weHoldIt) {
            this.why = why;
            this.key = key;
            this.pending = pending;
            this.ms = ms;
            this.busy = busy;
            this.agoMs = agoMs;
            this.wordCameraId = wordCameraId;
            this.wordFree = wordFree;
            this.wordAbsent = wordAbsent;
            this.weHoldIt = weHoldIt;
        }
    }

    static final class StepReport {
        final ChannelRules.Move move;
        final ChannelRules.Why why;
        final String key;
        final ChannelRules.Rescue rescue;
        final int attempt;
        final long ageMs;
        final Set<CameraNeeds.Holder> forWhom;
        final Set<ChannelRules.Kind> outputs;
        final Set<ChannelRules.Kind> added;
        final Set<ChannelRules.Kind> removed;
        final boolean timedOut;
        final ChannelRules.Failure failure;
        final ChannelRules.Why dropped;
        final long startedAt;
        final long durationMs;
        final long configuredMs;
        final long frameMs;
        final SessionCounts.Snapshot counts;
        final List<Other> others;

        StepReport(ChannelRules.Move move, ChannelRules.Why why, String key, ChannelRules.Rescue rescue, int attempt,
                   long ageMs, Set<CameraNeeds.Holder> forWhom, Set<ChannelRules.Kind> outputs,
                   Set<ChannelRules.Kind> added, Set<ChannelRules.Kind> removed, boolean timedOut,
                   ChannelRules.Failure failure, ChannelRules.Why dropped, long startedAt, long durationMs,
                   long configuredMs, long frameMs, SessionCounts.Snapshot counts, List<Other> others) {
            this.move = move;
            this.why = why;
            this.key = key;
            this.rescue = rescue;
            this.attempt = attempt;
            this.ageMs = ageMs;
            this.forWhom = forWhom;
            this.outputs = outputs;
            this.added = added;
            this.removed = removed;
            this.timedOut = timedOut;
            this.failure = failure;
            this.dropped = dropped;
            this.startedAt = startedAt;
            this.durationMs = durationMs;
            this.configuredMs = configuredMs;
            this.frameMs = frameMs;
            this.counts = counts;
            this.others = others;
        }
    }

    static final class Vehicle {
        static final Vehicle UNKNOWN = new Vehicle(null, -1, -1, -1, -1);

        final Integer sentry;
        final Integer ignition;
        final long sinceIgnitionMs;
        final long sinceDoorMs;
        final long sinceScreenEventMs;
        final int importance;

        Vehicle(Integer sentry, long sinceIgnitionMs, long sinceDoorMs, long sinceScreenEventMs, int importance) {
            this(sentry, null, sinceIgnitionMs, sinceDoorMs, sinceScreenEventMs, importance);
        }

        Vehicle(Integer sentry, Integer ignition, long sinceIgnitionMs, long sinceDoorMs, long sinceScreenEventMs,
                int importance) {
            this.sentry = sentry;
            this.ignition = ignition;
            this.sinceIgnitionMs = sinceIgnitionMs;
            this.sinceDoorMs = sinceDoorMs;
            this.sinceScreenEventMs = sinceScreenEventMs;
            this.importance = importance;
        }
    }

    enum SurroundState {
        STREAMING,
        OPEN,
        CLOSED
    }

    static final class StepContext {
        final String key;
        final String cameraId;
        final ChannelRules.Move move;
        final ChannelRules.Rescue rescue;
        final long startedAt;
        final Vehicle vehicle;
        final boolean mainForeground;
        final long wordAgoMs;
        final Boolean wordFree;
        final boolean wordAbsent;
        final boolean wordOurs;
        final long sinceCloseMs;
        final long closeMs;
        final long heldMs;
        final long releasedAgoMs;
        final SurroundState surround;
        final CameraHistory.Camera history;
        final CameraHistory.Camera surroundHistory;

        StepContext(String key, String cameraId, ChannelRules.Move move, ChannelRules.Rescue rescue, long startedAt,
                    Vehicle vehicle, boolean mainForeground, long wordAgoMs, Boolean wordFree, boolean wordAbsent,
                    boolean wordOurs, long sinceCloseMs, long closeMs, long heldMs, long releasedAgoMs,
                    SurroundState surround, CameraHistory.Camera history, CameraHistory.Camera surroundHistory) {
            this.key = key;
            this.cameraId = cameraId;
            this.move = move;
            this.rescue = rescue;
            this.startedAt = startedAt;
            this.vehicle = vehicle;
            this.mainForeground = mainForeground;
            this.wordAgoMs = wordAgoMs;
            this.wordFree = wordFree;
            this.wordAbsent = wordAbsent;
            this.wordOurs = wordOurs;
            this.sinceCloseMs = sinceCloseMs;
            this.closeMs = closeMs;
            this.heldMs = heldMs;
            this.releasedAgoMs = releasedAgoMs;
            this.surround = surround;
            this.history = history;
            this.surroundHistory = surroundHistory;
        }
    }

    static final class StepRecord {
        final StepContext context;
        final StepStats.Move move;
        final StepStats.Result result;
        final long ms;
        final long configuredMs;
        final CameraTaken.Reason reason;
        final SessionCounts.Snapshot counts;
        final long oldCloseMs;
        final Other surround;
        final StepStats.CloseKind closeKind;
        final int lineage;
        final CameraHistory.Reset lineageReset;
        final Coupling coupling;
        final long surroundFirstStartMs;
        final long surroundFirstCabinMs;

        StepRecord(StepContext context, StepStats.Move move, StepStats.Result result, long ms, long configuredMs,
                   CameraTaken.Reason reason, SessionCounts.Snapshot counts, long oldCloseMs, Other surround) {
            this(context, move, result, ms, configuredMs, reason, counts, oldCloseMs, surround, null, 0, null, null);
        }

        StepRecord(StepContext context, StepStats.Move move, StepStats.Result result, long ms, long configuredMs,
                   CameraTaken.Reason reason, SessionCounts.Snapshot counts, long oldCloseMs, Other surround,
                   StepStats.CloseKind closeKind, int lineage, CameraHistory.Reset lineageReset, Coupling coupling) {
            this(context, move, result, ms, configuredMs, reason, counts, oldCloseMs, surround, closeKind, lineage,
                    lineageReset, coupling, -1, -1);
        }

        StepRecord(StepContext context, StepStats.Move move, StepStats.Result result, long ms, long configuredMs,
                   CameraTaken.Reason reason, SessionCounts.Snapshot counts, long oldCloseMs, Other surround,
                   StepStats.CloseKind closeKind, int lineage, CameraHistory.Reset lineageReset, Coupling coupling,
                   long surroundFirstStartMs, long surroundFirstCabinMs) {
            this.context = context;
            this.move = move;
            this.result = result;
            this.ms = ms;
            this.configuredMs = configuredMs;
            this.reason = reason;
            this.counts = counts;
            this.oldCloseMs = oldCloseMs;
            this.surround = surround;
            this.closeKind = closeKind;
            this.lineage = lineage;
            this.lineageReset = lineageReset;
            this.coupling = coupling;
            this.surroundFirstStartMs = surroundFirstStartMs;
            this.surroundFirstCabinMs = surroundFirstCabinMs;
        }
    }

    static final class Other {
        final String key;
        final long gapMs;
        final boolean sessionChanged;
        final ChannelRules.Move ours;
        final long oursAtMs;
        final long lastResultAt;

        Other(String key, long gapMs, boolean sessionChanged) {
            this(key, gapMs, sessionChanged, null, -1, 0);
        }

        Other(String key, long gapMs, boolean sessionChanged, ChannelRules.Move ours, long oursAtMs) {
            this(key, gapMs, sessionChanged, ours, oursAtMs, 0);
        }

        Other(String key, long gapMs, boolean sessionChanged, ChannelRules.Move ours, long oursAtMs, long lastResultAt) {
            this.key = key;
            this.gapMs = gapMs;
            this.sessionChanged = sessionChanged;
            this.ours = ours;
            this.oursAtMs = oursAtMs;
            this.lastResultAt = lastResultAt;
        }
    }

    static final class Coupling {
        enum Kind {
            PLANNED,
            LOSS,
            REOPEN
        }

        enum Phase {
            END,
            AFTER_1S,
            AFTER_30S
        }

        final Phase phase;
        final Kind kind;
        final ChannelRules.Why why;
        final CameraTaken.Reason reason;
        final long startedAt;
        final long endedAt;
        final List<String> keys;
        final List<Long> endedMs;
        final Other surround;
        final List<Trouble> trouble;
        final Vehicle vehicle;
        final boolean mainForeground;
        final int lineage;
        final CameraHistory.Reset lineageReset;
        final long lineageResetWall;
        final List<Other> others;
        final int deliveredAfter;
        final long measuredAt;

        Coupling(Phase phase, Kind kind, ChannelRules.Why why, CameraTaken.Reason reason, long startedAt, long endedAt,
                 List<String> keys, List<Long> endedMs, Other surround, List<Trouble> trouble, Vehicle vehicle,
                 boolean mainForeground, int lineage, CameraHistory.Reset lineageReset, long lineageResetWall,
                 List<Other> others, int deliveredAfter, long measuredAt) {
            this.phase = phase;
            this.kind = kind;
            this.why = why;
            this.reason = reason;
            this.startedAt = startedAt;
            this.endedAt = endedAt;
            this.keys = Collections.unmodifiableList(new ArrayList<>(keys));
            this.endedMs = Collections.unmodifiableList(new ArrayList<>(endedMs));
            this.surround = surround;
            this.trouble = Collections.unmodifiableList(new ArrayList<>(trouble));
            this.vehicle = vehicle;
            this.mainForeground = mainForeground;
            this.lineage = lineage;
            this.lineageReset = lineageReset;
            this.lineageResetWall = lineageResetWall;
            this.others = Collections.unmodifiableList(new ArrayList<>(others));
            this.deliveredAfter = deliveredAfter;
            this.measuredAt = measuredAt;
        }

        long lastResultAfterStartMs() {
            return surround.lastResultAt == 0 ? Long.MIN_VALUE : surround.lastResultAt - startedAt;
        }

        long lastResultAfterEndMs() {
            return surround.lastResultAt == 0 ? Long.MIN_VALUE : surround.lastResultAt - endedAt;
        }

        boolean deliveredAfterEnd() {
            return surround.lastResultAt > endedAt;
        }
    }

    static final class Trouble {
        final String key;
        final long failures;
        final long lost;

        Trouble(String key, long failures, long lost) {
            this.key = key;
            this.failures = failures;
            this.lost = lost;
        }
    }

    static final class SurroundFirst {
        enum End {
            FRAMED,
            NO_FRAMES,
            ERROR,
            UNWANTED,
            WINDING
        }

        final End end;
        final long startedAt;
        final long surroundMs;
        final boolean surroundTimedOut;
        final List<String> cabinKeys;
        final ChannelRules.Why cabinWhy;
        final long cabinMs;
        final boolean cabinTimedOut;
        final long reopenAfterMs;
        final long reopenMs;
        final long gapMs;
        final ChannelRules.Failure failure;
        final long endedAt;

        SurroundFirst(End end, long startedAt, long surroundMs, boolean surroundTimedOut, List<String> cabinKeys,
                      ChannelRules.Why cabinWhy, long cabinMs, boolean cabinTimedOut, long reopenAfterMs, long reopenMs,
                      long gapMs, ChannelRules.Failure failure, long endedAt) {
            this.end = end;
            this.startedAt = startedAt;
            this.surroundMs = surroundMs;
            this.surroundTimedOut = surroundTimedOut;
            this.cabinKeys = Collections.unmodifiableList(new ArrayList<>(cabinKeys));
            this.cabinWhy = cabinWhy;
            this.cabinMs = cabinMs;
            this.cabinTimedOut = cabinTimedOut;
            this.reopenAfterMs = reopenAfterMs;
            this.reopenMs = reopenMs;
            this.gapMs = gapMs;
            this.failure = failure;
            this.endedAt = endedAt;
        }
    }

    static final class OutputState {
        final ChannelRules.Kind kind;
        final ChannelRules.OutState state;
        final long since;

        OutputState(ChannelRules.Kind kind, ChannelRules.OutState state, long since) {
            this.kind = kind;
            this.state = state;
            this.since = since;
        }

        @Override
        public String toString() {
            return state + "@" + since;
        }
    }

    static final class Carried {
        final String key;
        final ChannelRules.Kind kind;
        final long keptMs;

        Carried(String key, ChannelRules.Kind kind, long keptMs) {
            this.key = key;
            this.kind = kind;
            this.keptMs = keptMs;
        }
    }

    static final class OpenSpan {
        final String key;
        final long openMs;
        final int added;
        final int deadRemoved;
        final int rescued;
        final int removedOnly;

        OpenSpan(String key, long openMs, int added, int deadRemoved, int rescued, int removedOnly) {
            this.key = key;
            this.openMs = openMs;
            this.added = added;
            this.deadRemoved = deadRemoved;
            this.rescued = rescued;
            this.removedOnly = removedOnly;
        }

        int reconfigured() {
            return added + deadRemoved + rescued + removedOnly;
        }
    }

    static final class Answer {
        final long at;
        final int n;
        final Boolean free;
        final boolean absent;

        Answer(long at, int n, Boolean free, boolean absent) {
            this.at = at;
            this.n = n;
            this.free = free;
            this.absent = absent;
        }
    }

    static final class Held {
        final String key;
        final String cameraId;
        final int round;
        final String ownerKey;
        final boolean ownRound;
        final String kinds;
        final long ms;

        Held(String key, String cameraId, int round, String ownerKey, boolean ownRound, String kinds, long ms) {
            this.key = key;
            this.cameraId = cameraId;
            this.round = round;
            this.ownerKey = ownerKey;
            this.ownRound = ownRound;
            this.kinds = kinds;
            this.ms = ms;
        }
    }

    static final class LaneView {
        final String key;
        final String cameraId;
        final ChannelRules.Condition condition;
        final boolean shouldOpen;
        final Set<CameraNeeds.Holder> wantedBy;
        final boolean holding;
        final long unwantedSince;
        final boolean cannotOpen;
        final boolean held;
        final boolean heldByClose;
        final int round;
        final String roundOwnerKey;
        final boolean roundOwnedByLane;
        final long roundSince;
        final CameraRound.Status roundStatus;
        final boolean releasedByDark;
        final ChannelRules.Device device;
        final long deviceSince;
        final long busySince;
        final long sessionSince;
        final List<OutputState> outputs;
        final Set<ChannelRules.Kind> handedOver;
        final CameraTaken.Verdict mark;
        final long markSince;
        final boolean absent;
        final Boolean serviceFree;
        final boolean serviceWordOurs;
        final long serviceWordAt;
        final int attempts;
        final int cycles;
        final boolean resting;
        final boolean ladderStopped;
        final long stoppedAt;
        final boolean lostForRescue;
        final boolean judging;
        final Judgement lastOpenFailure;
        final Judgement lastLoss;
        final int asks;
        final Answer lastAnswer;

        LaneView(ChannelRules.World w, ChannelRules.Lane lane, List<OutputState> outputs,
                 Set<ChannelRules.Kind> handedOver, Judgement lastOpenFailure, Judgement lastLoss, Answer lastAnswer,
                 CameraRound liveRound, boolean roundOwnedByLane) {
            this.key = lane.key;
            this.cameraId = lane.cameraId;
            this.condition = ChannelRules.condition(lane);
            this.shouldOpen = ChannelRules.shouldOpen(w, lane);
            this.wantedBy = Collections.unmodifiableSet(copyOf(ChannelRules.wantedBy(w, lane)));
            this.holding = ChannelRules.holding(w, lane);
            this.unwantedSince = lane.unwantedSince;
            this.cannotOpen = ChannelRules.cannotOpen(w, lane);
            this.held = ChannelRules.camHeld(lane);
            this.heldByClose = ChannelRules.heldByClose(w, lane);
            this.round = liveRound == null ? 0 : liveRound.number;
            this.roundOwnerKey = liveRound == null ? null : liveRound.ownerKey;
            this.roundOwnedByLane = roundOwnedByLane;
            this.roundSince = liveRound == null ? 0 : liveRound.since;
            this.roundStatus = liveRound == null ? null : liveRound.status();
            this.releasedByDark = ChannelRules.releasedByDark(w, lane);
            this.device = lane.device;
            this.deviceSince = lane.deviceSince;
            this.busySince = lane.busySince;
            this.sessionSince = lane.sessionSince;
            this.outputs = Collections.unmodifiableList(new ArrayList<>(outputs));
            this.handedOver = Collections.unmodifiableSet(handedOver);
            this.mark = lane.mark;
            this.markSince = lane.markSince;
            this.absent = lane.absent;
            this.serviceFree = lane.serviceFree;
            this.serviceWordOurs = lane.serviceWordOurs;
            this.serviceWordAt = lane.serviceWordAt;
            this.attempts = lane.ladder.attempts();
            this.cycles = lane.ladder.cycles();
            this.resting = lane.ladder.gaveUp();
            this.ladderStopped = lane.ladder.stopped();
            this.stoppedAt = lane.stoppedAt;
            this.lostForRescue = lane.lostForRescue;
            this.judging = lane.failure != null;
            this.lastOpenFailure = lastOpenFailure;
            this.lastLoss = lastLoss;
            this.asks = lane.asks;
            this.lastAnswer = lastAnswer;
        }
    }

    static final class Orphan {
        final String key;
        final String cameraId;
        final int round;
        final String kinds;
        final long outstandingSince;

        Orphan(String key, String cameraId, int round, String kinds, long outstandingSince) {
            this.key = key;
            this.cameraId = cameraId;
            this.round = round;
            this.kinds = kinds;
            this.outstandingSince = outstandingSince;
        }
    }

    static final class PendingView {
        final long since;
        final List<String> keys;

        PendingView(long since, List<String> keys) {
            this.since = since;
            this.keys = Collections.unmodifiableList(new ArrayList<>(keys));
        }
    }

    static final class Snapshot {
        final long at;
        final List<LaneView> lanes;
        final Set<CameraNeeds.Holder> holders;
        final List<String> recordKeys;
        final boolean screenOn;
        final boolean screenKnown;
        final boolean driving;
        final ChannelRules.SurroundInDark surroundInDark;
        final boolean surroundKept;
        final Integer sentry;
        final boolean keepWhenDark;
        final boolean foregroundService;
        final boolean mainForeground;
        final boolean serviceStartedWhileVisible;
        final boolean usable;
        final long unusableSince;
        final long sleepSince;
        final long exitSince;
        final long retiringSince;
        final PendingView waiting;
        final List<Orphan> orphans;
        final long lastOthersChangeAt;
        final long headUnitWokeAt;
        final long listenedSince;
        final ChannelRules.Step step;
        final ChannelRules.Move move;
        final ChannelRules.Why why;
        final String key;
        final ChannelRules.Move pending;
        final long waitMs;
        final String deferredKey;
        final long askedAt;
        final long answeredAt;
        final boolean answered;

        Snapshot(long at, ChannelRules.World w, List<LaneView> lanes, List<String> recordKeys, boolean mainForeground,
                 boolean serviceStartedWhileVisible, ChannelRules.Decision d, long answeredAt, boolean answered,
                 long retiringSince, PendingView pending, List<Orphan> orphans) {
            this.at = at;
            this.lanes = Collections.unmodifiableList(new ArrayList<>(lanes));
            this.holders = Collections.unmodifiableSet(copyOf(w.holders));
            this.recordKeys = Collections.unmodifiableList(new ArrayList<>(recordKeys));
            this.screenOn = w.screenOn;
            this.screenKnown = w.screenKnown;
            this.driving = w.driving;
            this.surroundInDark = w.surroundInDark;
            this.surroundKept = ChannelRules.surroundKept(w);
            this.sentry = w.sentry;
            this.keepWhenDark = w.keepWhenDark;
            this.foregroundService = w.foregroundService;
            this.mainForeground = mainForeground;
            this.serviceStartedWhileVisible = serviceStartedWhileVisible;
            this.usable = ChannelRules.usable(w);
            this.unusableSince = w.unusableSince;
            this.sleepSince = w.sleepSince;
            this.exitSince = w.exitSince;
            this.retiringSince = retiringSince;
            this.waiting = pending;
            this.orphans = Collections.unmodifiableList(new ArrayList<>(orphans));
            this.lastOthersChangeAt = w.lastOthersChangeAt;
            this.headUnitWokeAt = w.headUnitWokeAt;
            this.listenedSince = w.listenedSince;
            this.step = w.step;
            this.move = d.move;
            this.why = d.why;
            this.key = d.key();
            this.pending = d.pending;
            this.waitMs = d.ms;
            this.deferredKey = d.deferredKey;
            this.askedAt = w.lastAskAt;
            this.answeredAt = answeredAt;
            this.answered = answered;
        }
    }

    static final long OWN_WORD_GRACE_MS = ChannelRules.OWN_WORD_GRACE_MS;

    static final long AFTERMATH_MS = 30_000L;

    static final long COUPLING_CHECK_MS = 1_000L;

    private static volatile ChannelScheduler app;

    public static synchronized ChannelScheduler install(Clock clock, Poster poster, Facts facts) {
        if (app == null) {
            app = new ChannelScheduler(clock, poster, facts, CameraRounds.process());
        }
        return app;
    }

    static ChannelScheduler app() {
        return app;
    }

    static void wakeAll() {
        ChannelScheduler s = app;
        if (s != null) {
            s.wake();
        }
    }

    public static boolean closingAnywhere() {
        ChannelScheduler s = app;
        return s != null && s.closing();
    }

    public static void whenClosedEverywhere(Runnable done) {
        ChannelScheduler s = app;
        if (s == null) {
            if (done != null) {
                done.run();
            }
            return;
        }
        s.whenClosed(done);
    }

    public static void cancelClosedWaiter(Runnable done) {
        ChannelScheduler s = app;
        if (s != null) {
            s.cancelWhenClosed(done);
        }
    }

    public static ChannelRules.SurroundInDark surroundVerdict() {
        ChannelScheduler s = app;
        return s == null ? ChannelRules.SurroundInDark.RELEASED : s.verdict();
    }

    public static ChannelRules.Event.Cause surroundVerdictCause() {
        ChannelScheduler s = app;
        return s == null ? null : s.verdictCause();
    }

    public static ChannelRules.RecordInDark recordInDark() {
        ChannelScheduler s = app;
        return s == null ? ChannelRules.RecordInDark.RELEASED : s.recordVerdict();
    }

    static ChannelRules.DarkStart startsInDark(boolean surroundPlanned, boolean bySentryRise,
                                                      boolean cameraUsable) {
        ChannelScheduler s = app;
        return s == null ? ChannelRules.DarkStart.SLEEPS : s.darkStart(surroundPlanned, bySentryRise, cameraUsable);
    }

    static ChannelRules.DarkOutlook darkOutlook(boolean keepWhenDark, boolean surroundPlanned, boolean autoStart) {
        ChannelScheduler s = app;
        return ChannelRules.darkOutlook(keepWhenDark, surroundPlanned, s != null && s.facts.driving(),
                s == null ? null : s.facts.sentry(), autoStart);
    }

    static boolean onlySentryMissing(boolean keepWhenDark, boolean surroundPlanned, boolean autoStart) {
        ChannelScheduler s = app;
        return s != null && ChannelRules.onlySentryMissing(keepWhenDark, surroundPlanned, s.facts.driving(),
                s.facts.sentry(), autoStart);
    }

    public static void setSurroundVerdictListener(Runnable listener) {
        ChannelScheduler s = app;
        if (s != null) {
            s.setVerdictListener(listener);
        }
    }

    private final Clock clock;
    private final Poster poster;
    private final Facts facts;
    private final CameraRounds rounds;

    private final AtomicBoolean roundPosted = new AtomicBoolean();
    private final Runnable roundTask = this::round;
    private final Runnable timerTask = this::wake;

    private final Set<CameraNeeds.Holder> changedHolders = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final AtomicReference<Set<CameraNeeds.Holder>> notifiedHolders =
            new AtomicReference<>(EnumSet.noneOf(CameraNeeds.Holder.class));
    private final AtomicLong sleepNoticedAt = new AtomicLong();
    private volatile long exitAt;
    private volatile boolean askRequested;
    private final AtomicLong windingSince = new AtomicLong();
    private final List<Runnable> closedWaiters = new CopyOnWriteArrayList<>();
    private final ProcessJournal processJournal;
    private long sleepNoted;
    private boolean exitNoted;
    static final long SETTLING_RECHECK_MS = 100L;
    static final long SLEPT_MIN_MS = 1_000L;
    private long lastSleptMs = Long.MIN_VALUE;
    private long headUnitWokeAt;
    private long listenedSince;
    private Set<CameraNeeds.Holder> roundHolders;

    private ChannelRules.SurroundInDark latchSurround = ChannelRules.SurroundInDark.RELEASED;
    private Integer latchSentry;
    private ChannelRules.SurroundInDark verdict = ChannelRules.SurroundInDark.RELEASED;
    private ChannelRules.Event.Cause verdictCause;
    private ChannelRules.RecordInDark recordVerdict = ChannelRules.RecordInDark.RELEASED;
    private volatile Runnable verdictListener;

    private Pipeline attached;
    private Pipeline pending;
    private final List<Pipeline> orphans = new ArrayList<>();
    private long darkDueInMs = -1;
    private volatile Snapshot snapshot;

    ChannelScheduler(Clock clock, Poster poster, Facts facts, CameraRounds rounds) {
        this.clock = Objects.requireNonNull(clock);
        this.poster = Objects.requireNonNull(poster);
        this.facts = Objects.requireNonNull(facts);
        this.rounds = Objects.requireNonNull(rounds);
        this.processJournal = Objects.requireNonNull(facts.journal());
        this.attached = placeholder();
    }

    Pipeline register(PipelineHost host, Recording recording) {
        long now = clock.now();
        Pipeline p = new Pipeline(Objects.requireNonNull(host), recording, now, false);
        if (attached.placeholder) {
            attach(p);
        } else {
            Pipeline older = pending;
            pending = p;
            if (older != null) {
                older.finish();
            }
            if (attached.retireAt == 0) {
                attached.journal.superseded();
                attached.retire();
            }
        }
        wake();
        return p;
    }

    private Pipeline placeholder() {
        return new Pipeline(NO_HOST, NO_RECORDING, 0, true);
    }

    private void attach(Pipeline next) {
        attached = next;
        next.seedLatch(next.w);
    }

    private boolean swapIfDue(long now) {
        Pipeline old = attached;
        if (old.retireAt == 0 || !old.closedOrStuck(now)) {
            return false;
        }
        Pipeline next = pending != null ? pending : placeholder();
        pending = null;
        old.leaveWorld(now, !next.placeholder);
        attach(next);
        if (old.ownsLiveRound()) {
            orphans.add(old);
        } else {
            old.finish();
        }
        return true;
    }

    private void settleOrphans() {
        for (Iterator<Pipeline> it = orphans.iterator(); it.hasNext(); ) {
            Pipeline o = it.next();
            o.releaseHandedOver(false);
            if (!o.ownsLiveRound()) {
                it.remove();
                o.finish();
            }
        }
    }

    public void wake() {
        if (roundPosted.compareAndSet(false, true)) {
            poster.post(roundTask);
        }
    }

    void onNeedsChanged() {
        Set<CameraNeeds.Holder> now = facts.holders();
        Set<CameraNeeds.Holder> before = notifiedHolders.getAndSet(now);
        changedHolders.addAll(symmetricDifference(before, now));
        if (facts.headUnitSleeps()) {
            long at = clock.now();
            if (sleepNoticedAt.compareAndSet(0, at)) {
                windingSince.set(at);
            } else {
                windingSince.compareAndSet(0, at);
            }
        }
        wake();
    }

    public void exit() {
        if (exitAt != 0) {
            return;
        }
        long at = clock.now();
        exitAt = at;
        windingSince.set(at);
        wake();
    }

    public void resumeAfterExit() {
        if (exitAt == 0) {
            return;
        }
        exitAt = 0;
        wake();
    }

    void askNow() {
        askRequested = true;
        wake();
    }

    boolean closing() {
        long since = windingSince.get();
        return since != 0 && clock.now() - since < ChannelRules.EXIT_WAIT_MAX_MS;
    }

    void whenClosed(Runnable done) {
        if (done == null) {
            return;
        }
        if (!closing()) {
            done.run();
            return;
        }
        if (!closedWaiters.contains(done)) {
            closedWaiters.add(done);
        }
    }

    void cancelWhenClosed(Runnable done) {
        closedWaiters.remove(done);
    }

    private void tellClosedWaiters() {
        if (closedWaiters.isEmpty() || closing()) {
            return;
        }
        List<Runnable> due = new ArrayList<>(closedWaiters);
        closedWaiters.removeAll(due);
        for (Runnable done : due) {
            done.run();
        }
    }

    ChannelRules.SurroundInDark verdict() {
        return verdict;
    }

    ChannelRules.Event.Cause verdictCause() {
        return verdictCause;
    }

    ChannelRules.RecordInDark recordVerdict() {
        return recordVerdict;
    }

    ChannelRules.DarkStart darkStart(boolean surroundPlanned, boolean bySentryRise, boolean cameraUsable) {
        boolean androidOff = facts.androidOff();
        boolean driving = facts.driving();
        boolean keep = facts.keepRecordingWhenDark();
        boolean channelDark = ChannelRules.darkForChannel(!facts.screenOn(), facts.darkForMs(), androidOff);
        return ChannelRules.startsInDark(channelDark, ChannelRules.headUnitSleeps(androidOff, driving), keep,
                surroundPlanned, driving, keep && verdict == ChannelRules.SurroundInDark.KEPT, bySentryRise, cameraUsable);
    }

    void setVerdictListener(Runnable listener) {
        verdictListener = listener;
    }

    boolean ourStepInFlight(String cameraId) {
        Pipeline p = attached;
        ChannelRules.Lane lane = p.laneById(cameraId);
        if (lane != null && (lane.device == ChannelRules.Device.OPENING || lane.device == ChannelRules.Device.CLOSING
                || lane.device == ChannelRules.Device.LOSING || ChannelRules.reopenPending(p.w, lane))) {
            return true;
        }
        CameraRound live = rounds.live(cameraId);
        if (live != null && !live.holdsDevice()) {
            return true;
        }
        long ended = rounds.closedAt(cameraId);
        Long own = lane == null ? null : p.ownStepEndedAt.get(lane.key);
        if (own != null) {
            ended = Math.max(ended, own);
        }
        return ended != 0 && clock.now() - ended < OWN_WORD_GRACE_MS;
    }

    Pipeline carrierOf(String key, ChannelRules.Out out) {
        if (attached.sessionCarries(key, out)) {
            return attached;
        }
        for (Pipeline o : orphans) {
            if (o.sessionCarries(key, out)) {
                return o;
            }
        }
        return null;
    }

    Snapshot snapshot() {
        return snapshot;
    }

    private void round() {
        roundPosted.set(false);
        long now = clock.now();
        noticeWake(now);
        roundHolders = facts.holders();
        try {
            tendCameraService(roundHolders, now);
            if (facts.cameraServiceSettling()) {
                attached.observe(now);
                poster.cancel(timerTask);
                poster.postDelayed(timerTask, SETTLING_RECHECK_MS);
                return;
            }
            decide(now);
        } finally {
            roundHolders = null;
        }
    }

    private void decide(long now) {
        ChannelRules.Decision d = attached.run(now);
        Pipeline waiting = pending;
        if (waiting != null) {
            waiting.shadow(now);
        }
        settleOrphans();
        boolean swapped = swapIfDue(now);
        updateWinding(now);
        if (swapped) {
            wake();
        } else {
            arm(d, now);
            publish(d, now);
        }
        tellClosedWaiters();
    }

    private void noticeWake(long now) {
        long slept = facts.elapsedNow() - now;
        long before = lastSleptMs;
        lastSleptMs = slept;
        if (before == Long.MIN_VALUE || slept - before < SLEPT_MIN_MS) {
            return;
        }
        headUnitWokeAt = now;
        processJournal.woke(slept - before);
        List<String> ids = new ArrayList<>();
        for (ChannelRules.Lane lane : attached.w.lanes) {
            if (lane.cameraId != null && lane.device == ChannelRules.Device.CLOSED && !ids.contains(lane.cameraId)) {
                ids.add(lane.cameraId);
            }
        }
        facts.headUnitWoke(ids);
    }

    private void tendCameraService(Set<CameraNeeds.Holder> holders, long now) {
        boolean parked = facts.parked();
        boolean on = inUse(parked, !holders.isEmpty(), allClosed());
        if (facts.listenToCameraService(on)) {
            listenedSince = on ? now : 0;
            processJournal.listening(on, parked);
        }
    }

    static boolean inUse(boolean parked, boolean anyoneWants, boolean allClosed) {
        return !parked || anyoneWants || !allClosed;
    }

    private void updateWinding(long now) {
        Pipeline p = attached;
        boolean winding = exitAt != 0 || sleepNoticedAt.get() != 0 || p.retireAt != 0;
        if (winding) {
            if (allClosed()) {
                windingSince.set(0);
            } else {
                windingSince.compareAndSet(0, now);
            }
            return;
        }
        ChannelRules.Step step = p.w.step;
        if ((step == null || step.move != ChannelRules.Move.CLOSE) && exitAt == 0 && !facts.headUnitSleeps()) {
            windingSince.set(0);
        }
    }

    private void noteWinding(Pipeline p, long now) {
        ChannelRules.World w = p.w;
        ChannelRules.Step step = w.step;
        String key = step == null || step.keys.isEmpty() ? null : step.keys.get(0);
        ChannelRules.Move move = step == null ? null : step.move;
        long ms = step == null ? 0 : now - step.startedAt;
        if (w.sleepSince != 0 && sleepNoted != w.sleepSince) {
            sleepNoted = w.sleepSince;
            processJournal.sleep(key, move, ms);
        } else if (w.sleepSince == 0) {
            sleepNoted = 0;
        }
        if (w.exitSince != 0 && !exitNoted) {
            exitNoted = true;
            processJournal.exit(key, move, ms);
        } else if (w.exitSince == 0 && exitNoted) {
            exitNoted = false;
            processJournal.resumed();
        }
        if (w.retireSince != 0 && w.exitSince == 0 && !p.retireNoted) {
            p.retireNoted = true;
            p.journal.retiring(key, move, ms);
        }
    }

    private boolean allClosed() {
        if (!ChannelRules.allClosed(attached.w) || attached.portsHold()) {
            return false;
        }
        for (Pipeline o : orphans) {
            if (o.portsHold()) {
                return false;
            }
        }
        return true;
    }

    private void arm(ChannelRules.Decision d, long now) {
        Pipeline p = attached;
        poster.cancel(timerTask);
        if (p.placeholder) {
            return;
        }
        long delay = ChannelRules.TICK_MS;
        ChannelRules.Step step = p.w.step;
        if (step != null) {
            delay = Math.min(delay, step.startedAt + step.maxMs - now);
        }
        if (d.move == ChannelRules.Move.WAIT && d.ms >= 0) {
            delay = Math.min(delay, d.ms);
        }
        for (ChannelRules.Lane lane : p.w.lanes) {
            if (ChannelRules.holding(p.w, lane)) {
                delay = Math.min(delay, lane.unwantedSince + ChannelRules.HOLD_MS - now);
            }
            ChannelRules.Failure failure = lane.failure;
            if (failure != null && failure.closedAt != 0) {
                long due = failure.closedAt + ChannelRules.JUDGE_DELAY_MS;
                if (due > now) {
                    delay = Math.min(delay, due - now);
                }
            }
        }
        for (Aftermath a : p.aftermaths) {
            if (a.wakeAt > now) {
                delay = Math.min(delay, a.wakeAt - now);
            }
        }
        if (darkDueInMs >= 0) {
            delay = Math.min(delay, darkDueInMs);
        }
        long swapDue = p.swapDueIn(now);
        if (swapDue > 0) {
            delay = Math.min(delay, swapDue);
        }
        poster.postDelayed(timerTask, Math.max(1, delay));
    }

    private void publish(ChannelRules.Decision d, long now) {
        Pipeline p = attached;
        PendingView waiting = null;
        if (pending != null) {
            List<String> keys = new ArrayList<>();
            for (ChannelRules.Lane lane : pending.w.lanes) {
                keys.add(lane.key);
            }
            waiting = new PendingView(pending.registeredAt, keys);
        }
        List<Orphan> stuck = new ArrayList<>();
        for (Pipeline o : orphans) {
            stuck.addAll(o.orphanViews());
        }
        snapshot = new Snapshot(now, p.w, p.laneViews(), p.lastRecordKeys, p.mainWasForeground, p.serviceStartedVisible,
                d, p.lastAnsweredAt, p.lastAskAnswered, p.retireAt, waiting, stuck);
    }


    public final class Pipeline {
        private PipelineHost host;
        private Journal journal;
        private Recording recording;
        final long registeredAt;
        final boolean placeholder;
        long retireAt;
        private boolean finished;

        private final Map<String, CameraPort> ports = new LinkedHashMap<>();
        private ChannelRules.World w;

        private Running running;
        private String lastWait;
        private String lastDeferred;
        private final Set<CameraNeeds.Holder> lastHolders = EnumSet.noneOf(CameraNeeds.Holder.class);
        private final List<String> lastRecordKeys = new ArrayList<>();
        private boolean mainWasForeground;
        private boolean screenSeen;
        private boolean retireNoted;
        private final List<String> trailKeys = new ArrayList<>();
        private final List<Long> trailMs = new ArrayList<>();
        private CloseRound closeRound;
        private SurroundFirstRun surroundFirst;
        private final Map<String, Long> closedAt = new HashMap<>();
        private final Map<String, Long> lossCloseMs = new HashMap<>();
        private final Map<String, Long> wordAtRaw = new HashMap<>();
        private final Map<String, Long> askedWordAt = new HashMap<>();
        private final Map<String, Map<ChannelRules.Out, SingleCamera.Drop>> drops = new HashMap<>();
        private final Map<String, Set<ChannelRules.Out>> closedDropsTold = new HashMap<>();
        private final List<Aftermath> aftermaths = new ArrayList<>();
        private final Map<String, CloseWatch> lossWatches = new HashMap<>();
        private final List<CloseWatch> reopenWatches = new ArrayList<>();
        private final List<CloseWatch> closedWatches = new ArrayList<>();
        private final Map<String, Long> recordWaitSince = new HashMap<>();
        private final Map<String, Long> ownStepEndedAt = new HashMap<>();
        private final Map<String, long[]> releases = new HashMap<>();
        private final Map<String, Map<ChannelRules.Out, Runnable>> handedOver = new LinkedHashMap<>();

        private final Map<String, Map<ChannelRules.Out, OutputState>> outputStates = new HashMap<>();
        private final Map<String, Long> unneededSince = new HashMap<>();
        private final Map<String, Tally> tallies = new HashMap<>();
        private final Map<String, Judgement> lastOpenFailure = new HashMap<>();
        private final Map<String, Judgement> lastLoss = new HashMap<>();
        private final Map<String, Answer> answers = new HashMap<>();
        private long lastAnsweredAt;
        private boolean lastAskAnswered;
        private boolean serviceStartedVisible;

        private final Map<String, Long> toldStreaming = new HashMap<>();
        private final Map<String, ChannelRules.Condition> toldCondition = new HashMap<>();
        private final Map<String, Boolean> toldCannotOpen = new HashMap<>();
        private final Map<String, Boolean> toldReleasedByDark = new HashMap<>();
        private final Map<String, Boolean> toldHeldByClose = new HashMap<>();
        private final Map<String, Boolean> toldSealing = new HashMap<>();
        private final Map<String, ChannelRules.Why> toSeal = new LinkedHashMap<>();
        private final Map<String, CameraRound> liveRounds = new HashMap<>();
        private final Map<String, HeldNote> heldNoted = new HashMap<>();
        private final List<Left> gone = new ArrayList<>();

        Pipeline(PipelineHost host, Recording recording, long registeredAt, boolean placeholder) {
            this.host = host;
            this.journal = host;
            this.recording = recording == null ? NO_RECORDING : recording;
            this.registeredAt = registeredAt;
            this.placeholder = placeholder;
            this.w = newWorld(new ArrayList<>(), null);
        }

        private ChannelRules.World newWorld(List<ChannelRules.Lane> lanes, Set<String> enabled) {
            ChannelRules.World world = new ChannelRules.World(lanes, enabled);
            seedLatch(world);
            readScreen(world);
            readCar(world);
            world.exitSince = exitAt;
            world.retireSince = retireAt;
            return world;
        }

        void seedLatch(ChannelRules.World world) {
            world.surroundInDark = latchSurround;
            world.lastSentry = latchSentry;
        }

        void setLanes(Map<String, CameraPort> lanes) {
            setLanes(lanes, null);
        }

        void setLanes(Map<String, CameraPort> lanes, Set<String> enabled) {
            if (finished) {
                return;
            }
            ports.clear();
            List<ChannelRules.Lane> list = new ArrayList<>();
            for (Map.Entry<String, CameraPort> entry : lanes.entrySet()) {
                ports.put(entry.getKey(), entry.getValue());
                list.add(new ChannelRules.Lane(entry.getKey(), entry.getValue().cameraId()));
            }
            w = newWorld(list, enabled);
            running = null;
            lastWait = null;
            lastDeferred = null;
            trailKeys.clear();
            trailMs.clear();
            closeRound = null;
            surroundFirst = null;
            closedAt.clear();
            lossCloseMs.clear();
            wordAtRaw.clear();
            askedWordAt.clear();
            drops.clear();
            closedDropsTold.clear();
            aftermaths.clear();
            lossWatches.clear();
            reopenWatches.clear();
            closedWatches.clear();
            recordWaitSince.clear();
            ownStepEndedAt.clear();
            releases.clear();
            toldStreaming.clear();
            toldCondition.clear();
            toldCannotOpen.clear();
            toldReleasedByDark.clear();
            toldHeldByClose.clear();
            toldSealing.clear();
            toSeal.clear();
            liveRounds.clear();
            heldNoted.clear();
            gone.clear();
            outputStates.clear();
            unneededSince.clear();
            tallies.clear();
            lastOpenFailure.clear();
            lastLoss.clear();
            answers.clear();
            lastAnsweredAt = 0;
            lastAskAnswered = false;
            wake();
        }

        void retire() {
            if (finished) {
                return;
            }
            if (pending == this) {
                pending = null;
                finish();
                wake();
                return;
            }
            if (attached == this && retireAt == 0) {
                long at = clock.now();
                retireAt = at;
                w.retireSince = at;
                windingSince.compareAndSet(0, at);
                wake();
            }
        }

        public void wake() {
            ChannelScheduler.this.wake();
        }

        PipelineHost host() {
            return host;
        }

        Snapshot snapshot() {
            return ChannelScheduler.this.snapshot();
        }

        boolean ownsLiveRound() {
            for (CameraPort port : ports.values()) {
                CameraRound live = rounds.live(port.cameraId());
                if (live != null && port.owns(live)) {
                    return true;
                }
            }
            return false;
        }

        boolean closedOrStuck(long now) {
            for (ChannelRules.Lane lane : w.lanes) {
                if (lane.device == ChannelRules.Device.CLOSED) {
                    continue;
                }
                if (lane.device != ChannelRules.Device.CLOSING && lane.device != ChannelRules.Device.LOSING
                        || now - closeBegan(lane) < ChannelRules.IN_FLIGHT_MAX_MS) {
                    return false;
                }
            }
            return true;
        }

        private long closeBegan(ChannelRules.Lane lane) {
            long since = lane.deviceSince;
            CameraPort port = ports.get(lane.key);
            CameraRound live = rounds.live(lane.cameraId);
            if (port != null && live != null && port.owns(live)) {
                since = Math.max(since, live.outstandingSince());
            }
            return since;
        }

        long swapDueIn(long now) {
            if (retireAt == 0) {
                return -1;
            }
            long due = -1;
            for (ChannelRules.Lane lane : w.lanes) {
                if (lane.device == ChannelRules.Device.CLOSING || lane.device == ChannelRules.Device.LOSING) {
                    long left = closeBegan(lane) + ChannelRules.IN_FLIGHT_MAX_MS - now;
                    if (left > 0 && (due < 0 || left < due)) {
                        due = left;
                    }
                }
            }
            return due;
        }

        void leaveWorld(long now, boolean successor) {
            dispatchDrops();
            for (Aftermath a : aftermaths) {
                if (a.flushOnStop) {
                    a.dueAt = Math.min(a.dueAt, now);
                }
            }
            noteAftermaths(now);
            aftermaths.clear();
            List<Orphan> stuck = new ArrayList<>();
            Map<String, CameraPort> keep = new LinkedHashMap<>();
            for (ChannelRules.Lane lane : w.lanes) {
                CameraPort port = ports.get(lane.key);
                CameraRound live = rounds.live(lane.cameraId);
                if (port != null && live != null && port.owns(live)) {
                    keep.put(lane.key, port);
                    CameraRound.Status status = live.status();
                    stuck.add(new Orphan(lane.key, lane.cameraId, live.number, status.kinds(), status.outstandingSince));
                }
            }
            journal.swapped(now - retireAt, successor, stuck);
            recording = NO_RECORDING;
            ports.clear();
            ports.putAll(keep);
            w = newWorld(new ArrayList<>(), null);
            releaseHandedOver(false);
        }

        List<Orphan> orphanViews() {
            List<Orphan> views = new ArrayList<>();
            for (Map.Entry<String, CameraPort> entry : ports.entrySet()) {
                CameraRound live = rounds.live(entry.getValue().cameraId());
                if (live != null && entry.getValue().owns(live)) {
                    CameraRound.Status status = live.status();
                    views.add(new Orphan(entry.getKey(), live.cameraId, live.number, status.kinds(),
                            status.outstandingSince));
                }
            }
            return views;
        }

        void finish() {
            if (finished) {
                return;
            }
            finished = true;
            releaseHandedOver(true);
            PipelineHost was = host;
            host = NO_HOST;
            journal = NO_HOST;
            recording = NO_RECORDING;
            ports.clear();
            handedOver.clear();
            w = newWorld(new ArrayList<>(), null);
            was.retired();
        }

        void shadow(long now) {
            w.now = now;
            refresh(now, false);
            seedLatch(w);
            note(ChannelRules.settleMarks(w), now);
            dispatchDrops();
            releaseHandedOver(false);
            tellRecording();
        }

        void observe(long now) {
            w.now = now;
            refresh(now, false);
            if (placeholder) {
                return;
            }
            dispatchDrops();
            releaseHandedOver(false);
            tellRecording();
        }

        ChannelRules.Decision run(long now) {
            w.now = now;
            refresh(now, true);
            noteWinding(this, now);
            if (placeholder) {
                w.changed.clear();
                return ChannelRules.Decision.idle();
            }
            ChannelRules.Step step = w.step;
            ChannelRules.Outcome outcome = ChannelRules.outcome(w);
            if (step != null && outcome != ChannelRules.Outcome.RUNNING && outcome != ChannelRules.Outcome.NONE) {
                stepEnded(step, outcome, now);
                ChannelRules.finish(w, outcome);
            }
            List<ChannelRules.Event> settled = ChannelRules.settle(w);
            publishVerdict();
            note(settled, now);
            noteHeld(now);
            trackOutputs(now);
            pruneRecordWaits();
            ChannelRules.Decision d = ChannelRules.next(w);
            note(d.events, now);
            noteWait(d, now);
            execute(d, now);
            flushTrails(d);
            endSurroundFirstWithoutReopen(now);
            noteWatches(now);
            dispatchDrops();
            releaseHandedOver(false);
            maybeAsk();
            noteAftermaths(now);
            tellRecording();
            saveLatch();
            return d;
        }

        public void handOver(String key, ChannelRules.Out out, Runnable release) {
            if (key == null || out == null || release == null) {
                return;
            }
            if (finished) {
                release.run();
                return;
            }
            Map<ChannelRules.Out, Runnable> outs = handedOver.get(key);
            if (outs == null) {
                outs = new LinkedHashMap<>();
                handedOver.put(key, outs);
            }
            outs.put(out, release);
            wake();
        }

        boolean sessionCarries(String key, ChannelRules.Out out) {
            CameraPort port = ports.get(key);
            return !finished && port != null && out != null && port.stillCarries(out);
        }

        public boolean reclaim(String key, ChannelRules.Out out) {
            Map<ChannelRules.Out, Runnable> outs = handedOver.get(key);
            if (outs == null || outs.remove(out) == null) {
                return false;
            }
            if (outs.isEmpty()) {
                handedOver.remove(key);
            }
            return true;
        }

        boolean watchAfter(String tag, String key, long since, Consumer<List<Other>> report) {
            CameraPort port = ports.get(key);
            if (attached != this || port == null || tag == null || report == null) {
                return false;
            }
            for (Aftermath a : aftermaths) {
                if (tag.equals(a.tag)) {
                    return false;
                }
            }
            Map<String, Integer> generations = new LinkedHashMap<>();
            generations.put(key, port.sessionGeneration());
            aftermaths.add(new Aftermath(since, since + AFTERMATH_MS, tag, generations, report));
            wake();
            return true;
        }

        void onOpened(String cameraId) {
            ChannelRules.Lane lane = live(cameraId, "opened");
            if (lane == null) {
                return;
            }
            if (lane.device == ChannelRules.Device.OPENING || lane.device == ChannelRules.Device.CLOSED) {
                deviceOpened(lane, w.now);
            }
            wake();
        }

        void onClosed(String cameraId) {
            ChannelRules.Lane lane = live(cameraId, "closed");
            if (lane == null) {
                return;
            }
            if (lane.device == ChannelRules.Device.CLOSING || lane.device == ChannelRules.Device.OPEN) {
                setDevice(lane, ChannelRules.Device.CLOSED, w.now);
                closedAt.put(lane.key, w.now);
                ownStepEndedAt.put(lane.key, w.now);
            }
            wake();
        }

        void onCameraEvent() {
            wake();
        }

        void onLossStarted(String cameraId, int code) {
            ChannelRules.Lane lane = live(cameraId, "loss-started");
            if (lane == null) {
                return;
            }
            CameraTaken.Reason reason = CameraTaken.Reason.ofLoss(code);
            ChannelRules.lossStarted(w, lane, reason);
            noteGone(lane.key, Gone.LOST, reason, null);
            for (Iterator<CloseWatch> it = reopenWatches.iterator(); it.hasNext(); ) {
                if (lane.key.equals(it.next().key)) {
                    it.remove();
                }
            }
            lossWatches.put(lane.key, watch(Coupling.Kind.LOSS, null, reason, lane, w.now));
            wake();
        }

        void onLossClosed(String cameraId, long closeMs) {
            ChannelRules.Lane lane = live(cameraId, "loss-closed");
            if (lane == null) {
                return;
            }
            ChannelRules.lossClosed(w, lane);
            lossCloseMs.put(lane.key, closeMs);
            closedAt.put(lane.key, w.now);
            ownStepEndedAt.put(lane.key, w.now);
            CloseWatch watch = lossWatches.remove(lane.key);
            if (watch != null) {
                watch.ended(lane.key, w.now, closeMs);
                closedWatches.add(watch);
            }
            wake();
        }

        void onOpenFailed(String cameraId, CameraTaken.Reason reason) {
            ChannelRules.Lane lane = live(cameraId, "open-failed");
            if (lane == null) {
                return;
            }
            ChannelRules.openFailed(w, lane, reason);
            wake();
        }

        void onOutputDropped(String cameraId, ChannelRules.Out out, SingleCamera.Drop why) {
            CameraPort port = portById(cameraId);
            if (port != null && out != null
                    && (out.kind == ChannelRules.Kind.RECORD || ChannelRules.sideView(out.kind)
                    || out.kind == ChannelRules.Kind.MIRROR)) {
                port.dropped(out, why);
            }
            wake();
        }

        private ChannelRules.Lane live(String cameraId, String report) {
            if (attached != this) {
                Journal sink = finished ? attached.journal : journal;
                sink.stray(cameraId, report);
                wake();
                return null;
            }
            w.now = clock.now();
            return laneById(cameraId);
        }

        private CameraPort portById(String cameraId) {
            if (cameraId == null) {
                return null;
            }
            for (CameraPort port : ports.values()) {
                if (cameraId.equals(port.cameraId())) {
                    return port;
                }
            }
            return null;
        }

        public ChannelRules.Condition condition(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return lane == null ? ChannelRules.Condition.BRINGING_UP : ChannelRules.condition(lane);
        }

        public boolean usable(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return condition(key) == ChannelRules.Condition.STREAMING && (lane == null || lane.sealAskedAt == 0);
        }

        public boolean cannotOpen(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return lane != null && ChannelRules.cannotOpen(w, lane);
        }

        public boolean heldByClose(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return lane != null && ChannelRules.heldByClose(w, lane);
        }

        public boolean releasedByDark(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return lane != null && ChannelRules.releasedByDark(w, lane);
        }

        public boolean excludedFromPhoto(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return lane != null && ChannelRules.excludedFromPhoto(w, lane);
        }

        public boolean roundStuck(String key) {
            ChannelRules.Lane lane = w.lane(key);
            return lane != null && ChannelRules.roundStuck(w, lane);
        }

        public boolean parkedDark() {
            return ChannelRules.parkedDark(w);
        }

        List<LaneView> laneViews() {
            List<LaneView> lanes = new ArrayList<>();
            for (ChannelRules.Lane lane : w.lanes) {
                Map<ChannelRules.Out, OutputState> states = outputStates.get(lane.key);
                List<OutputState> outputs = new ArrayList<>();
                for (ChannelRules.Out out : lane.session) {
                    OutputState state = states == null ? null : states.get(out);
                    if (state != null) {
                        outputs.add(state);
                    }
                }
                Map<ChannelRules.Out, Runnable> handed = handedOver.get(lane.key);
                CameraRound live = liveRounds.get(lane.key);
                CameraPort port = ports.get(lane.key);
                lanes.add(new LaneView(w, lane, outputs,
                        handed == null ? EnumSet.noneOf(ChannelRules.Kind.class) : kinds(handed.keySet()),
                        lastOpenFailure.get(lane.key), lastLoss.get(lane.key), answers.get(lane.key),
                        live, port != null && port.owns(live)));
            }
            return lanes;
        }

        boolean portsHold() {
            for (CameraPort port : ports.values()) {
                if (port.holdsOrIsOpening()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public String toString() {
            return "Pipeline" + new LinkedHashSet<>(ports.keySet()) + (placeholder ? " placeholder"
                    : finished ? " finished" : attached == this ? (retireAt != 0 ? " retiring" : " attached")
                    : pending == this ? " pending" : " orphan");
        }


        private void refresh(long now, boolean run) {
            long offset = facts.elapsedNow() - now;
            Set<CameraNeeds.Holder> holders = roundHolders != null ? roundHolders : facts.holders();
            if (run) {
                for (java.util.Iterator<CameraNeeds.Holder> it = changedHolders.iterator(); it.hasNext(); ) {
                    w.changed.add(it.next());
                    it.remove();
                }
            }
            w.changed.addAll(symmetricDifference(w.holders, holders));
            w.holders.clear();
            w.holders.addAll(holders);
            w.recordPlan.clear();
            w.recordPlan.addAll(host.recordPlan());
            boolean mirrorCabin = facts.mirrorWantsCabinRear();
            if (mirrorCabin != w.mirrorCabin) {
                w.mirrorCabin = mirrorCabin;
                if (w.holders.contains(CameraNeeds.Holder.MIRROR)) {
                    w.changed.add(CameraNeeds.Holder.MIRROR);
                }
            }
            if (run) {
                noteNeeds();
            }

            boolean wasOn = w.screenOn;
            long darkDue = readScreen(w);
            if (run) {
                darkDueInMs = darkDue;
            }
            if (w.screenOn && (!wasOn || !screenSeen)) {
                w.screenOnAt = now;
            }
            screenSeen = true;
            w.foregroundService = facts.foregroundService();
            boolean main = facts.mainForeground();
            if (main && !mainWasForeground) {
                ChannelRules.mainCameForward(w);
            }
            mainWasForeground = main;
            w.mainForeground = main;
            serviceStartedVisible = facts.serviceStartedWhileVisible();
            w.cameraUsable = main || serviceStartedVisible;
            w.heardAnything = facts.heardAnything();
            w.lastOthersChangeAt = ourClock(facts.lastOthersChangeAt(), offset);
            w.headUnitWokeAt = headUnitWokeAt;
            w.listenedSince = listenedSince;
            w.frontCabinOneShot = facts.frontCabinOneShot();
            readCar(w);

            if (facts.headUnitSleeps()) {
                sleepNoticedAt.compareAndSet(0, now);
                w.sleepSince = sleepNoticedAt.get();
            } else {
                sleepNoticedAt.set(0);
                w.sleepSince = 0;
            }
            w.exitSince = exitAt;
            w.retireSince = retireAt;

            for (ChannelRules.Lane lane : w.lanes) {
                CameraPort port = ports.get(lane.key);
                if (port != null) {
                    refreshLane(lane, port, offset, now);
                }
            }
        }

        private long readScreen(ChannelRules.World world) {
            boolean dark = !facts.screenOn();
            long darkForMs = facts.darkForMs();
            boolean androidOff = facts.androidOff();
            world.screenOn = !ChannelRules.darkForChannel(dark, darkForMs, androidOff);
            world.screenDark = dark;
            world.androidOff = androidOff;
            world.screenKnown = facts.screenKnown();
            return ChannelRules.untilDarkForChannel(dark, darkForMs, androidOff);
        }

        private void readCar(ChannelRules.World world) {
            world.sentry = facts.sentry();
            world.keepWhenDark = facts.keepRecordingWhenDark();
            world.driving = facts.driving();
        }

        private void saveLatch() {
            if (w.exitSince != 0) {
                return;
            }
            latchSurround = w.surroundInDark;
            latchSentry = w.lastSentry;
        }

        private void publishVerdict() {
            if (w.exitSince != 0 || !w.screenKnown && !(ChannelRules.parkedDark(w) && w.androidOff)) {
                return;
            }
            ChannelRules.SurroundInDark now = ChannelRules.surroundVerdict(w);
            ChannelRules.RecordInDark record = ChannelRules.recordInDark(w);
            if (now == verdict && record == recordVerdict) {
                return;
            }
            verdict = now;
            verdictCause = w.surroundCause;
            recordVerdict = record;
            Runnable listener = verdictListener;
            if (listener != null) {
                listener.run();
            }
        }

        private void refreshLane(ChannelRules.Lane lane, CameraPort port, long offset, long now) {
            lane.busySince = port.busySince();
            noteRound(lane, port);
            SingleCamera.SessionOutputs session = port.sessionOutputs();
            lane.session.clear();
            lane.session.addAll(session.outputs);
            lane.sessionSince = session.since;
            lane.dead.clear();
            lane.dead.addAll(port.deadInSession());
            lane.declared.clear();
            lane.declared.addAll(port.declaredOutputs());
            lane.record = host.recordPrep(lane.key);
            lane.writing = host.writing(lane.key);
            lane.firstFrameAt = port.firstFrameAt();
            lane.progressAgeMs = port.progressAgeMs();
            reconcileDevice(lane, port, now);

            CameraAvailabilityWatch.Word word = facts.word(lane.cameraId);
            boolean wasAbsent = lane.absent;
            lane.serviceFree = word.free;
            lane.absent = word.absent;
            lane.serviceWordOurs = word.ours;
            lane.serviceWordAt = ourClock(word.at, offset);
            wordAtRaw.put(lane.key, word.at);
            if (wasAbsent && !lane.absent && !port.sizeResolved()) {
                port.resolveSize();
            }
        }

        private void noteRound(ChannelRules.Lane lane, CameraPort port) {
            CameraRound live = rounds.live(lane.cameraId);
            CameraRound.Status status = live == null ? null : live.status();
            lane.held = live != null && live != port.round();
            lane.outstandingSince = status == null ? 0 : status.outstandingSince;
            lane.closingSince = status != null && status.closing() ? status.outstandingSince : 0;
            lane.ourCloseAt = rounds.closedAt(lane.cameraId);
            if (live == null) {
                liveRounds.remove(lane.key);
            } else {
                liveRounds.put(lane.key, live);
            }
        }

        private void reconcileDevice(ChannelRules.Lane lane, CameraPort port, long now) {
            boolean open = port.deviceOpen();
            if (open && (lane.device == ChannelRules.Device.CLOSED || lane.device == ChannelRules.Device.OPENING)) {
                deviceOpened(lane, now);
            } else if (!open && lane.device == ChannelRules.Device.OPEN && port.busySince() == 0
                    && !port.holdsOrIsOpening()) {
                setDevice(lane, ChannelRules.Device.CLOSED, now);
            }
        }

        private void deviceOpened(ChannelRules.Lane lane, long now) {
            if (lane.device == ChannelRules.Device.CLOSED) {
                lane.failure = null;
            }
            setDevice(lane, ChannelRules.Device.OPEN, now);
            ownStepEndedAt.put(lane.key, now);
            if (!tallies.containsKey(lane.key)) {
                tallies.put(lane.key, new Tally(now));
            }
        }

        private void trackOutputs(long now) {
            for (ChannelRules.Lane lane : w.lanes) {
                if (ChannelRules.shouldOpen(w, lane)) {
                    unneededSince.remove(lane.key);
                } else if (!unneededSince.containsKey(lane.key)) {
                    unneededSince.put(lane.key, now);
                }
                Map<ChannelRules.Out, OutputState> before = outputStates.get(lane.key);
                Map<ChannelRules.Out, OutputState> after = new LinkedHashMap<>();
                for (ChannelRules.Out out : lane.session) {
                    ChannelRules.OutState state = ChannelRules.outState(w, lane, out);
                    OutputState was = before == null ? null : before.get(out);
                    after.put(out, was != null && was.state == state ? was : new OutputState(out.kind, state, now));
                }
                if (before != null && lane.busySince != 0 && lane.device != ChannelRules.Device.CLOSED) {
                    for (Map.Entry<ChannelRules.Out, OutputState> entry : before.entrySet()) {
                        if (!after.containsKey(entry.getKey())) {
                            after.put(entry.getKey(), entry.getValue());
                        }
                    }
                }
                if (sameStates(before, after)) {
                    continue;
                }
                Map<ChannelRules.Out, OutputState> frozen = Collections.unmodifiableMap(after);
                outputStates.put(lane.key, frozen);
                CameraPort port = ports.get(lane.key);
                if (port != null) {
                    port.outputStates(frozen);
                }
            }
        }

        private void noteNeeds() {
            List<String> recordKeys = new ArrayList<>();
            if (w.holders.contains(CameraNeeds.Holder.RECORDING)) {
                for (ChannelRules.Lane lane : w.lanes) {
                    if (w.recordPlan.contains(lane.key)) {
                        recordKeys.add(lane.key);
                    }
                }
            }
            if (lastHolders.equals(w.holders) && lastRecordKeys.equals(recordKeys)) {
                return;
            }
            lastHolders.clear();
            lastHolders.addAll(w.holders);
            lastRecordKeys.clear();
            lastRecordKeys.addAll(recordKeys);
            EnumSet<CameraNeeds.Holder> copy = EnumSet.noneOf(CameraNeeds.Holder.class);
            copy.addAll(w.holders);
            journal.needs(copy, new ArrayList<>(recordKeys));
        }

        private void stepEnded(ChannelRules.Step step, ChannelRules.Outcome outcome, long now) {
            Running r = running;
            running = null;
            if (step.move == ChannelRules.Move.CLOSE) {
                closeEnded(step, r, now);
                return;
            }
            if (r == null || step.keys.isEmpty()) {
                return;
            }
            String key = step.keys.get(0);
            ChannelRules.Lane lane = w.lane(key);
            CameraPort port = ports.get(key);
            if (lane == null) {
                return;
            }
            boolean timedOut = outcome == ChannelRules.Outcome.TIMED_OUT;
            ChannelRules.Failure failure = outcome == ChannelRules.Outcome.FAILED ? lane.failure : null;
            ChannelRules.Why dropped = null;
            if (outcome == ChannelRules.Outcome.DROPPED) {
                dropped = ChannelRules.reopenBlocked(w, lane);
                if (dropped == null) {
                    dropped = ChannelRules.Why.NOTHING;
                }
            }
            long endedAt = failure != null ? Math.max(step.startedAt, failure.at) : now;
            long frameMs = outcome == ChannelRules.Outcome.DONE && lane.firstFrameAt >= step.startedAt
                    ? lane.firstFrameAt - step.startedAt : -1;
            long configuredMs = lane.sessionSince >= step.startedAt ? lane.sessionSince - step.startedAt : -1;
            SessionCounts.Snapshot counts = port == null ? null : port.sessionCounts();
            if (counts != null && (counts.configuredAt == 0 || counts.configuredAt < step.startedAt)) {
                counts = null;
            }
            long durationMs = frameMs >= 0 ? frameMs : endedAt - step.startedAt;
            List<Other> others = othersSince(r.generations, step.startedAt);
            ChannelRules.Decision d = r.decision;
            journal.stepEnded(new StepReport(step.move, d.why, key, d.rescue, d.attempt, d.ms, d.forWhom,
                    kinds(d.outputs), kinds(d.added), kinds(d.removed), timedOut, failure, dropped, step.startedAt,
                    durationMs, configuredMs, frameMs, counts, others));
            if (step.move == ChannelRules.Move.OPEN) {
                trailKeys.add(key);
                trailMs.add(durationMs);
            }
            SingleCamera.LastClose lastClose = port == null ? null : port.lastClose();
            long oldCloseMs = d.rescue == ChannelRules.Rescue.REOPEN && lastClose != null
                    && lastClose.endedAt >= step.startedAt ? lastClose.ms : -1;
            StepStats.Result result = failure != null ? StepStats.Result.ERROR
                    : timedOut ? StepStats.Result.NO_FRAMES : StepStats.Result.FRAMED;
            SurroundFirstRun run = surroundFirst;
            boolean reopen = run != null && step.move == ChannelRules.Move.OPEN && run.reopenStartedAt == step.startedAt
                    && CameraSlots.KEY_SURROUND.equals(key);
            if (dropped == null) {
                record(r, key, result, durationMs, configuredMs, failure == null ? null : failure.reason, counts, oldCloseMs,
                        others, reopen ? step.startedAt - run.startedAt : -1, reopen ? run.cabinMs : -1);
            }
            if (reopen) {
                surroundFirst = null;
                journal.surroundFirst(run.ended(result == StepStats.Result.FRAMED ? SurroundFirst.End.FRAMED
                                : result == StepStats.Result.NO_FRAMES ? SurroundFirst.End.NO_FRAMES : SurroundFirst.End.ERROR,
                        durationMs, frameMs >= 0 ? lane.firstFrameAt - run.startedAt : -1, failure, endedAt));
            }
            if (step.move == ChannelRules.Move.RESCUE && !r.generations.isEmpty()) {
                final String rescued = key;
                final long startedAt = step.startedAt;
                final long stepMs = endedAt - step.startedAt;
                final Aftermath a = new Aftermath(startedAt, now + AFTERMATH_MS, null, r.generations, null);
                a.untilNextStep = true;
                a.wakeAt = 0;
                a.report = measured -> {
                    long measuredMs = w.now - startedAt;
                    if (measuredMs - stepMs >= COUPLING_CHECK_MS) {
                        journal.rescueAftermath(rescued, stepMs, measuredMs, a.nextMove, a.nextKey, measured);
                    }
                };
                aftermaths.add(a);
            }
        }

        private void record(Running r, String key, StepStats.Result result, long ms, long configuredMs,
                            CameraTaken.Reason reason, SessionCounts.Snapshot counts, long oldCloseMs, List<Other> others) {
            record(r, key, result, ms, configuredMs, reason, counts, oldCloseMs, others, -1, -1);
        }

        private void record(Running r, String key, StepStats.Result result, long ms, long configuredMs,
                            CameraTaken.Reason reason, SessionCounts.Snapshot counts, long oldCloseMs, List<Other> others,
                            long surroundFirstStartMs, long surroundFirstCabinMs) {
            StepContext context = r == null ? null : r.contexts.get(key);
            if (context == null) {
                return;
            }
            Other surround = null;
            if (!CameraSlots.KEY_SURROUND.equals(key)) {
                for (Other other : others) {
                    if (CameraSlots.KEY_SURROUND.equals(other.key)) {
                        surround = other;
                    }
                }
            }
            record(context, statsMove(r.decision), null, result, ms, configuredMs, reason, counts, oldCloseMs, surround,
                    null, surroundFirstStartMs, surroundFirstCabinMs);
        }

        private void record(StepContext context, StepStats.Move move, StepStats.CloseKind closeKind, StepStats.Result result,
                            long ms, long configuredMs, CameraTaken.Reason reason, SessionCounts.Snapshot counts,
                            long oldCloseMs, Other surround, Coupling coupling) {
            record(context, move, closeKind, result, ms, configuredMs, reason, counts, oldCloseMs, surround, coupling, -1, -1);
        }

        private void record(StepContext context, StepStats.Move move, StepStats.CloseKind closeKind, StepStats.Result result,
                            long ms, long configuredMs, CameraTaken.Reason reason, SessionCounts.Snapshot counts,
                            long oldCloseMs, Other surround, Coupling coupling, long surroundFirstStartMs,
                            long surroundFirstCabinMs) {
            int lineage = 0;
            CameraHistory.Reset lineageReset = null;
            if (coupling != null) {
                lineage = coupling.lineage;
                lineageReset = coupling.lineageReset;
            } else if (CameraSlots.KEY_SURROUND.equals(context.key)) {
                if (move == StepStats.Move.OPEN || move == StepStats.Move.REOPEN) {
                    CameraHistory.Camera now = facts.history(context.cameraId);
                    CameraHistory.Camera before = context.history;
                    boolean openedHere = now != null && now.lastOrdinal > 0 && (before == null
                            || now.lastOrdinal != before.lastOrdinal || now.lastResetWall != before.lastResetWall);
                    if (openedHere) {
                        lineage = now.lastOrdinal;
                        lineageReset = now.lastReset;
                    }
                }
            } else if (context.surroundHistory != null && context.surround != null
                    && context.surround != SurroundState.CLOSED) {
                lineage = context.surroundHistory.lastOrdinal;
                lineageReset = context.surroundHistory.lastReset;
            }
            journal.recorded(new StepRecord(context, move, result, ms, configuredMs, reason, counts, oldCloseMs, surround,
                    closeKind, lineage, lineageReset, coupling, surroundFirstStartMs, surroundFirstCabinMs));
        }

        private void closeEnded(ChannelRules.Step step, Running r, long now) {
            if (closeRound == null) {
                closeRound = new CloseRound();
            }
            List<Other> others = r == null ? Collections.<Other>emptyList() : othersSince(r.generations, step.startedAt);
            closeRound.noteOthers(others);
            boolean surroundStep = step.maxMs == ChannelRules.CLOSE_SURROUND_MAX_MS;
            List<String> stuck = new ArrayList<>();
            List<String> doneKeys = new ArrayList<>();
            List<Long> doneMs = new ArrayList<>();
            for (String key : step.keys) {
                ChannelRules.Lane lane = w.lane(key);
                if (lane == null) {
                    continue;
                }
                if (lane.device != ChannelRules.Device.CLOSED) {
                    stuck.add(key);
                    record(r, key, StepStats.Result.CLOSE_TIMED_OUT, step.maxMs, -1, null, null, -1, others);
                    continue;
                }
                Long at = closedAt.get(key);
                long ms = (at != null && at >= step.startedAt ? at : now) - step.startedAt;
                record(r, key, StepStats.Result.CLOSED, ms, -1, null, null, -1, others);
                int i = 0;
                while (i < doneMs.size() && doneMs.get(i) <= ms) {
                    i++;
                }
                doneKeys.add(i, key);
                doneMs.add(i, ms);
            }
            if (!stuck.isEmpty()) {
                journal.closeTimedOut(stuck, step.maxMs, surroundStep);
            }
            SurroundFirstRun run = surroundFirst;
            if (run != null && run.reopenStartedAt == 0) {
                if (surroundStep && r != null && r.decision.why == ChannelRules.Why.SURROUND_FIRST) {
                    run.surroundTimedOut = !stuck.isEmpty();
                    run.surroundMs = run.surroundTimedOut ? step.maxMs : doneMs.isEmpty() ? now - step.startedAt : doneMs.get(0);
                } else if (!surroundStep && run.cabinMs < 0) {
                    run.cabinKeys.addAll(doneKeys);
                    run.cabinKeys.addAll(stuck);
                    run.cabinWhy = r == null ? null : r.decision.why;
                    run.cabinTimedOut = !stuck.isEmpty();
                    run.cabinMs = run.cabinTimedOut ? step.maxMs
                            : doneMs.isEmpty() ? now - step.startedAt : doneMs.get(doneMs.size() - 1);
                }
            }
            if (surroundStep) {
                closeRound.surroundKey = step.keys.get(0);
                closeRound.surroundTimedOut = !stuck.isEmpty();
                closeRound.surroundMs = closeRound.surroundTimedOut ? step.maxMs
                        : doneMs.isEmpty() ? now - step.startedAt : doneMs.get(0);
            } else {
                closeRound.cabinKeys.addAll(doneKeys);
                closeRound.cabinMs.addAll(doneMs);
                CloseWatch watch = closeRound.watch;
                if (watch != null && watch.endedAt == 0) {
                    for (int i = 0; i < doneKeys.size(); i++) {
                        watch.keys.add(doneKeys.get(i));
                        watch.endedMs.add(doneMs.get(i));
                    }
                    for (String key : stuck) {
                        watch.keys.add(key);
                        watch.endedMs.add(-1L);
                    }
                    watch.endedAt = stuck.isEmpty() && !doneMs.isEmpty()
                            ? step.startedAt + doneMs.get(doneMs.size() - 1) : now;
                }
            }
        }

        private void note(List<ChannelRules.Event> events, long now) {
            for (ChannelRules.Event event : events) {
                switch (event.type) {
                    case HOLD_STARTED:
                        journal.holding(event.keys, outlets(event.keys));
                        break;
                    case HOLD_CANCELLED: {
                        ChannelRules.Lane lane = w.lane(event.keys.get(0));
                        journal.holdCancelled(event.keys, lane == null
                                ? EnumSet.noneOf(CameraNeeds.Holder.class) : copyOf(ChannelRules.wantedBy(w, lane)));
                        break;
                    }
                    case RECOGNIZED: {
                        ChannelRules.Lane lane = w.lane(event.keys.get(0));
                        if (lane != null) {
                            journal.recognized(lane.key, lane.cameraId, event.absent);
                        }
                        break;
                    }
                    case JUDGED:
                        judged(event, now);
                        break;
                    case RELEASED: {
                        ChannelRules.Lane lane = w.lane(event.keys.get(0));
                        if (lane != null) {
                            Long asked = askedWordAt.remove(lane.key);
                            boolean byAsk = asked != null && asked.equals(wordAtRaw.get(lane.key));
                            journal.released(lane.key, lane.cameraId, event.verdict, event.ms, byAsk,
                                    lane.device != ChannelRules.Device.CLOSED || ChannelRules.camHeld(lane));
                            if (event.verdict == CameraTaken.Verdict.TAKEN) {
                                releases.put(lane.key, new long[]{now, event.ms});
                            }
                        }
                        break;
                    }
                    case STOP_LIFTED:
                        journal.stopLifted(event.keys.get(0), event.cause, copyOf(w.holders));
                        break;
                    case WANTERS_CHANGED:
                        for (String key : event.keys) {
                            recording.onLaneWantersChanged(key);
                        }
                        break;
                    case GAVE_UP:
                        journal.gaveUp(event.keys.get(0));
                        break;
                    case STOPPED: {
                        CameraPort port = ports.get(event.keys.get(0));
                        journal.stopped(event.keys.get(0), port == null ? null : port.lastErrorName());
                        break;
                    }
                    case FRONT_CABIN_RETIRED:
                        host.frontCabinRetired(event.keys.get(0));
                        break;
                    case SURROUND_IN_DARK: {
                        ChannelRules.Lane lane = w.lane(event.keys.get(0));
                        journal.surroundInDark(ChannelRules.surroundKept(w), event.cause, w.sentry, w.keepWhenDark,
                                w.holders.contains(CameraNeeds.Holder.RECORDING),
                                lane != null && ChannelRules.keepsRecordOutput(w, lane));
                        break;
                    }
                    case SEAL_CALLED_OFF:
                        journal.sealCalledOff(event.keys.get(0), event.ms);
                        break;
                    default:
                        break;
                }
            }
        }

        private void judged(ChannelRules.Event event, long now) {
            ChannelRules.Lane lane = w.lane(event.keys.get(0));
            ChannelRules.Failure failure = event.failure;
            if (lane == null || failure == null) {
                return;
            }
            List<String> takenIds = new ArrayList<>();
            for (ChannelRules.Lane other : w.lanes) {
                if (other != lane && other.mark == CameraTaken.Verdict.TAKEN) {
                    takenIds.add(other.cameraId);
                }
            }
            long wordBeforeClose = lane.serviceWordAt != 0 && failure.closedAt != 0
                    ? failure.closedAt - lane.serviceWordAt : Long.MIN_VALUE;
            Long closeMs = lossCloseMs.get(lane.key);
            boolean loss = failure.origin == ChannelRules.Failure.Origin.LOSS;
            Judgement judgement = new Judgement(lane.key, lane.cameraId, event.verdict, event.unusableThen, failure.origin,
                    failure.reason, failure.at, loss && closeMs != null ? closeMs : -1, w.heardAnything, lane.serviceFree,
                    lane.absent, wordBeforeClose, takenIds, lane.ladder.attempts());
            if (loss) {
                lastLoss.put(lane.key, judgement);
            } else {
                lastOpenFailure.put(lane.key, judgement);
            }
            journal.judged(judgement);
            if (event.verdict == CameraTaken.Verdict.TAKEN) {
                facts.othersTook(lane.cameraId, failure.at + (facts.elapsedNow() - now));
            }
        }

        private Set<ChannelRules.Kind> outlets(List<String> keys) {
            Set<ChannelRules.Kind> kinds = EnumSet.noneOf(ChannelRules.Kind.class);
            for (String key : keys) {
                ChannelRules.Lane lane = w.lane(key);
                if (lane != null) {
                    kinds.addAll(kinds(ChannelRules.live(lane)));
                }
            }
            if (kinds.isEmpty()) {
                kinds.add(ChannelRules.Kind.SINK);
            }
            return kinds;
        }

        private void noteHeld(long now) {
            for (ChannelRules.Lane lane : w.lanes) {
                HeldNote noted = heldNoted.get(lane.key);
                if (noted != null && (liveRounds.get(lane.key) != noted.round || lane.outstandingSince != noted.since)) {
                    heldNoted.remove(lane.key);
                    journal.heldEnded(lane.key, lane.cameraId, noted.round.number, now - noted.since, lane.mark,
                            ChannelRules.shouldOpen(w, lane));
                    noted = null;
                }
                CameraRound live = liveRounds.get(lane.key);
                if (noted == null && live != null && ChannelRules.heldByClose(w, lane)) {
                    CameraPort port = ports.get(lane.key);
                    heldNoted.put(lane.key, new HeldNote(live, lane.outstandingSince));
                    journal.held(new Held(lane.key, lane.cameraId, live.number, live.ownerKey,
                            port != null && port.owns(live), live.status().kinds(), now - lane.outstandingSince));
                }
            }
        }

        private void noteWait(ChannelRules.Decision d, long now) {
            String sig = null;
            Wait wait = null;
            if (d.move == ChannelRules.Move.WAIT) {
                String key = d.key();
                switch (d.why) {
                    case LOSING:
                    case BUSY: {
                        CameraPort port = key == null ? null : ports.get(key);
                        ChannelRules.Lane lane = key == null ? null : w.lane(key);
                        long since = lane == null ? 0
                                : d.why == ChannelRules.Why.LOSING ? lane.deviceSince
                                : ChannelRules.closingInFlight(lane) ? lane.closingSince
                                : lane.busySince;
                        sig = d.why + "|" + key;
                        wait = new Wait(d.why, key, null, d.ms, port == null ? "" : port.describeBusy(),
                                since == 0 ? 0 : now - since, null, null, false, false);
                        break;
                    }
                    case QUIET:
                        sig = d.why + "|" + key + "|" + d.pending;
                        wait = quietWait(d, now);
                        break;
                    case WOKE:
                        sig = d.why + "|" + key + "|" + d.pending;
                        wait = new Wait(d.why, key, d.pending, d.ms, "", now - w.headUnitWokeAt, null, null, false, false);
                        break;
                    case UNHEARD:
                        sig = d.why + "|" + key + "|" + d.pending;
                        wait = new Wait(d.why, key, d.pending, d.ms, "", now - w.listenedSince, null, null, false, false);
                        break;
                    case RECORD_OUTPUT:
                        sig = d.why + "|" + key;
                        if (key != null && !recordWaitSince.containsKey(key)) {
                            recordWaitSince.put(key, now);
                        }
                        wait = new Wait(d.why, key, d.pending, d.ms, "", 0, null, null, false, false);
                        break;
                    case SCREEN_UNKNOWN:
                        sig = d.why + "|" + key;
                        wait = new Wait(d.why, key, d.pending, -1, "", 0, null, null, false, false);
                        break;
                    default:
                        sig = d.why.name();
                        break;
                }
            }
            if (wait != null && !Objects.equals(sig, lastWait)) {
                journal.waiting(wait);
            }
            lastWait = sig;

            if (!d.deferralKnown) {
                return;
            }
            String deferred = null;
            Unusable why = null;
            if (d.deferredKey != null) {
                why = w.unusableSince != 0 ? Unusable.REPORTED
                        : w.foregroundService ? Unusable.SERVICE_FROM_BACKGROUND : Unusable.NO_SERVICE;
                deferred = d.deferredKey + "|" + why;
            }
            if (deferred != null && !deferred.equals(lastDeferred)) {
                journal.deferred(d.deferredKey, why);
            }
            lastDeferred = deferred;
        }

        private void pruneRecordWaits() {
            if (recordWaitSince.isEmpty()) {
                return;
            }
            for (Iterator<String> it = recordWaitSince.keySet().iterator(); it.hasNext(); ) {
                ChannelRules.Lane lane = w.lane(it.next());
                if (lane == null || lane.recordWantedSince == 0 || lane.device != ChannelRules.Device.CLOSED
                        || lane.mark != null || ChannelRules.camHeld(lane) || ChannelRules.rescuing(lane)
                        || !ChannelRules.shouldOpen(w, lane)) {
                    it.remove();
                }
            }
        }

        private Wait quietWait(ChannelRules.Decision d, long now) {
            ChannelRules.Lane source = null;
            for (ChannelRules.Lane lane : w.lanes) {
                if (!lane.serviceWordOurs && lane.serviceWordAt != 0 && lane.serviceWordAt == w.lastOthersChangeAt) {
                    source = lane;
                    break;
                }
            }
            return new Wait(d.why, d.key(), d.pending, d.ms, "", now - w.lastOthersChangeAt,
                    source == null ? null : source.cameraId, source == null ? null : source.serviceFree,
                    source != null && source.absent, source != null && source.device == ChannelRules.Device.OPEN);
        }

        private void execute(ChannelRules.Decision d, long now) {
            if ((d.move == ChannelRules.Move.OPEN || d.move == ChannelRules.Move.APPLY
                    || d.move == ChannelRules.Move.RESCUE || d.move == ChannelRules.Move.CLOSE)
                    && d.half != ChannelRules.Half.OPEN) {
                cutAftermaths(d, now);
                nextStepStarts(d, now);
            }
            switch (d.move) {
                case OPEN:
                    open(d, now);
                    break;
                case APPLY:
                    apply(d, now);
                    break;
                case RESCUE:
                    rescue(d, now);
                    break;
                case CLOSE:
                    close(d, now);
                    break;
                case SEAL:
                    seal(d, now);
                    break;
                default:
                    break;
            }
        }

        private void cutAftermaths(ChannelRules.Decision d, long now) {
            for (Aftermath a : aftermaths) {
                for (String key : d.keys) {
                    Integer generation = a.generations.get(key);
                    CameraPort port = ports.get(key);
                    if (generation == null || port == null || a.cut.containsKey(key)) {
                        continue;
                    }
                    a.cut.put(key, new Other(key, port.longestFrameGapSince(a.since),
                            port.sessionGeneration() != generation, d.move, now - a.since, port.lastResultAt()));
                }
            }
        }

        private void nextStepStarts(ChannelRules.Decision d, long now) {
            for (Aftermath a : aftermaths) {
                if (a.untilNextStep && a.nextMove == null) {
                    a.dueAt = Math.min(a.dueAt, now);
                    a.nextMove = d.move;
                    a.nextKey = d.key();
                }
            }
        }

        private void open(ChannelRules.Decision d, long now) {
            String key = d.key();
            ChannelRules.Lane lane = w.lane(key);
            CameraPort port = ports.get(key);
            if (lane == null || port == null) {
                return;
            }
            Long waitedSince = recordWaitSince.remove(key);
            if (waitedSince != null) {
                journal.recordWaitEnded(key, now - waitedSince, hasKind(d.outputs, ChannelRules.Kind.RECORD));
            }
            if (!port.open(d.outputs, SingleCamera.OpenKind.PLAIN)) {
                return;
            }
            setDevice(lane, ChannelRules.Device.OPENING, now);
            begin(d, now);
        }

        private void apply(ChannelRules.Decision d, long now) {
            String key = d.key();
            ChannelRules.Lane lane = w.lane(key);
            CameraPort port = ports.get(key);
            if (lane == null || port == null || !port.applyOutputs(d.outputs)) {
                return;
            }
            queueRemoved(lane, d.outputs);
            begin(d, now);
        }

        private void rescue(ChannelRules.Decision d, long now) {
            String key = d.key();
            ChannelRules.Lane lane = w.lane(key);
            CameraPort port = ports.get(key);
            if (lane == null || port == null) {
                return;
            }
            if (d.half == ChannelRules.Half.CLOSE) {
                closeHalf(lane, port, d, now);
                return;
            }
            if (d.half == ChannelRules.Half.OPEN) {
                openHalf(lane, port, d, now);
                return;
            }
            boolean rebuild = d.rescue == ChannelRules.Rescue.REBUILD;
            boolean started = rebuild ? port.rebuildSession(d.outputs) : port.open(d.outputs, SingleCamera.OpenKind.PLAIN);
            if (!started) {
                return;
            }
            if (lane.device == ChannelRules.Device.OPEN || lane.device == ChannelRules.Device.OPENING) {
                noteGone(key, Gone.RESCUED, null, null);
            }
            queueRemoved(lane, d.outputs);
            if (!rebuild) {
                setDevice(lane, ChannelRules.Device.OPENING, now);
            }
            begin(d, now);
        }

        private void closeHalf(ChannelRules.Lane lane, CameraPort port, ChannelRules.Decision d, long now) {
            CameraRound live = rounds.live(lane.cameraId);
            if (live != null && port.owns(live) && live.phase() == CameraRound.Phase.LOSING) {
                return;
            }
            noteGone(lane.key, Gone.RESCUED, null, null);
            reopenWatches.add(watch(Coupling.Kind.REOPEN, null, null, lane, now));
            queueRemoved(lane, d.outputs);
            setDevice(lane, ChannelRules.Device.CLOSING, now);
            port.close(REOPEN_CLOSE);
            begin(d, now);
        }

        private void openHalf(ChannelRules.Lane lane, CameraPort port, ChannelRules.Decision d, long now) {
            if (!port.open(d.outputs, SingleCamera.OpenKind.RESCUE)) {
                return;
            }
            setDevice(lane, ChannelRules.Device.OPENING, now);
            ChannelRules.begin(w, d);
        }

        private void close(ChannelRules.Decision d, long now) {
            List<String> keys = new ArrayList<>();
            for (String key : d.keys) {
                ChannelRules.Lane lane = w.lane(key);
                if (lane == null || ports.get(key) == null) {
                    continue;
                }
                keys.add(key);
                if (lane.sealAskedAt != 0) {
                    journal.sealed(key, now - lane.sealAskedAt, lane.writing);
                }
                noteClosing(lane, now);
                setDevice(lane, ChannelRules.Device.CLOSING, now);
                closedAt.remove(key);
                noteGone(key, Gone.CLOSED, null, d.why);
            }
            if (keys.isEmpty()) {
                return;
            }
            journal.closing(keys, d.why);
            if (d.why == ChannelRules.Why.SURROUND_FIRST) {
                surroundFirst = new SurroundFirstRun(now);
            }
            String why = closeWhy(d.why);
            for (String key : keys) {
                ports.get(key).close(why);
            }
            begin(d, now);
        }

        private void seal(ChannelRules.Decision d, long now) {
            List<String> keys = new ArrayList<>();
            for (String key : d.keys) {
                if (w.lane(key) != null && ports.get(key) != null) {
                    keys.add(key);
                    toSeal.put(key, d.why);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            journal.sealing(keys, d.why);
            ChannelRules.begin(w, d);
        }

        private void begin(ChannelRules.Decision d, long now) {
            ChannelRules.begin(w, d);
            Map<String, Integer> generations = new LinkedHashMap<>();
            for (ChannelRules.Lane lane : w.lanes) {
                CameraPort port = ports.get(lane.key);
                if (!d.keys.contains(lane.key) && port != null && ChannelRules.streaming(lane)) {
                    generations.put(lane.key, port.sessionGeneration());
                }
            }
            Map<String, StepContext> contexts = new LinkedHashMap<>();
            Vehicle vehicle = facts.vehicle();
            for (String key : d.keys) {
                ChannelRules.Lane lane = w.lane(key);
                if (lane != null) {
                    contexts.put(key, context(d, lane, vehicle == null ? Vehicle.UNKNOWN : vehicle, now));
                }
            }
            running = new Running(d, generations, contexts);
            if (d.move == ChannelRules.Move.CLOSE && closeRound != null) {
                closeRound.begun(now, d.why, generations);
                if (closeRound.watch == null && closesCabinBesideSurround(d)) {
                    closeRound.watch = watch(Coupling.Kind.PLANNED, d.why, null, null, now);
                }
            }
            noteTally(d, now);
            SurroundFirstRun run = surroundFirst;
            if (run != null && run.reopenStartedAt == 0 && d.move == ChannelRules.Move.OPEN
                    && CameraSlots.KEY_SURROUND.equals(d.key())) {
                run.reopenStartedAt = now;
            }
            boolean opensDevice = d.move == ChannelRules.Move.OPEN
                    || d.move == ChannelRules.Move.RESCUE && d.rescue == ChannelRules.Rescue.REOPEN;
            if (opensDevice) {
                for (StepContext context : contexts.values()) {
                    journal.opening(context);
                }
            }
        }

        private StepContext context(ChannelRules.Decision d, ChannelRules.Lane lane, Vehicle vehicle, long now) {
            return context(d.move, d.rescue, lane, vehicle, now);
        }

        private StepContext context(ChannelRules.Move move, ChannelRules.Rescue rescue, ChannelRules.Lane lane,
                                    Vehicle vehicle, long now) {
            CameraPort port = ports.get(lane.key);
            SingleCamera.LastClose last = port == null ? null : port.lastClose();
            long[] release = releases.get(lane.key);
            ChannelRules.Lane surround = w.lane(CameraSlots.KEY_SURROUND);
            CameraHistory.Camera surroundHistory = surround == null || surround == lane ? null
                    : facts.history(surround.cameraId);
            return new StepContext(lane.key, lane.cameraId, move, rescue, now, vehicle, w.mainForeground,
                    lane.serviceWordAt == 0 ? -1 : Math.max(0, now - lane.serviceWordAt), lane.serviceFree, lane.absent,
                    lane.serviceWordOurs, last == null ? -1 : Math.max(0, now - last.endedAt), last == null ? -1 : last.ms,
                    release == null ? -1 : release[1], release == null ? -1 : Math.max(0, now - release[0]),
                    surroundState(lane), facts.history(lane.cameraId), surroundHistory);
        }

        private SurroundState surroundState(ChannelRules.Lane lane) {
            ChannelRules.Lane surround = w.lane(CameraSlots.KEY_SURROUND);
            if (surround == null || surround == lane) {
                return null;
            }
            if (ChannelRules.streaming(surround)) {
                return SurroundState.STREAMING;
            }
            return surround.device == ChannelRules.Device.OPEN || surround.device == ChannelRules.Device.OPENING
                    ? SurroundState.OPEN : SurroundState.CLOSED;
        }

        private void noteTally(ChannelRules.Decision d, long now) {
            String key = d.key();
            if (key == null || d.move != ChannelRules.Move.OPEN && d.move != ChannelRules.Move.APPLY
                    && d.move != ChannelRules.Move.RESCUE) {
                return;
            }
            Tally tally = tallies.get(key);
            if (tally == null || d.move == ChannelRules.Move.OPEN) {
                tally = new Tally(now);
                tallies.put(key, tally);
            }
            if (d.move == ChannelRules.Move.RESCUE) {
                tally.rescued++;
            } else if (d.move == ChannelRules.Move.APPLY) {
                if (d.why == ChannelRules.Why.DEAD) {
                    tally.deadRemoved++;
                } else if (!d.added.isEmpty()) {
                    tally.added++;
                } else {
                    tally.removedOnly++;
                }
            }
        }

        private void noteClosing(ChannelRules.Lane lane, long now) {
            if (closeRound == null) {
                closeRound = new CloseRound();
            }
            closeRound.keys.add(lane.key);
            Long unneeded = unneededSince.get(lane.key);
            long until = unneeded == null ? now : unneeded;
            Map<ChannelRules.Out, OutputState> states = outputStates.get(lane.key);
            for (ChannelRules.Out out : lane.session) {
                OutputState state = states == null ? null : states.get(out);
                if (state != null && state.state == ChannelRules.OutState.KEPT && state.since < until) {
                    closeRound.carried.add(new Carried(lane.key, out.kind, until - state.since));
                }
            }
            Tally tally = tallies.remove(lane.key);
            if (tally != null) {
                closeRound.spans.add(new OpenSpan(lane.key, now - tally.openedAt, tally.added, tally.deadRemoved,
                        tally.rescued, tally.removedOnly));
            }
        }

        private void queueRemoved(ChannelRules.Lane lane, Set<ChannelRules.Out> next) {
            Map<ChannelRules.Out, SingleCamera.Drop> queued = drops.get(lane.key);
            if (queued != null) {
                queued.keySet().removeAll(next);
            }
            for (ChannelRules.Out out : lane.session) {
                if (out.kind == ChannelRules.Kind.RECORD && !next.contains(out)) {
                    queueDrop(lane.key, out, SingleCamera.Drop.REMOVED);
                }
            }
        }

        private void queueDrop(String key, ChannelRules.Out out, SingleCamera.Drop why) {
            Map<ChannelRules.Out, SingleCamera.Drop> queued = drops.get(key);
            if (queued == null) {
                queued = new LinkedHashMap<>();
                drops.put(key, queued);
            }
            queued.put(out, why);
        }

        private void dispatchDrops() {
            for (Iterator<Map.Entry<String, Map<ChannelRules.Out, SingleCamera.Drop>>> it = drops.entrySet().iterator();
                 it.hasNext(); ) {
                Map.Entry<String, Map<ChannelRules.Out, SingleCamera.Drop>> entry = it.next();
                ChannelRules.Lane lane = w.lane(entry.getKey());
                CameraPort port = ports.get(entry.getKey());
                if (lane == null || port == null) {
                    it.remove();
                    continue;
                }
                boolean closed = lane.device == ChannelRules.Device.CLOSED;
                for (Iterator<Map.Entry<ChannelRules.Out, SingleCamera.Drop>> outs = entry.getValue().entrySet().iterator();
                     outs.hasNext(); ) {
                    Map.Entry<ChannelRules.Out, SingleCamera.Drop> drop = outs.next();
                    if (closed) {
                        outs.remove();
                        if (toldClosed(lane.key).add(drop.getKey())) {
                            port.dropped(drop.getKey(), SingleCamera.Drop.CLOSED);
                        }
                    } else if (lane.device == ChannelRules.Device.OPEN && lane.busySince == 0
                            && !lane.session.contains(drop.getKey())) {
                        outs.remove();
                        port.dropped(drop.getKey(), drop.getValue());
                    }
                }
                if (entry.getValue().isEmpty()) {
                    it.remove();
                }
            }
            for (ChannelRules.Lane lane : w.lanes) {
                CameraPort port = ports.get(lane.key);
                if (lane.device != ChannelRules.Device.CLOSED || port == null) {
                    closedDropsTold.remove(lane.key);
                    continue;
                }
                Set<ChannelRules.Out> told = closedDropsTold.get(lane.key);
                if (told != null) {
                    told.retainAll(lane.declared);
                }
                if (ChannelRules.keepsRecordOutput(w, lane)) {
                    continue;
                }
                for (ChannelRules.Out out : new ArrayList<>(lane.declared)) {
                    if (out.kind == ChannelRules.Kind.RECORD && toldClosed(lane.key).add(out)) {
                        port.dropped(out, SingleCamera.Drop.CLOSED);
                    }
                }
            }
        }

        private Set<ChannelRules.Out> toldClosed(String key) {
            Set<ChannelRules.Out> told = closedDropsTold.get(key);
            if (told == null) {
                told = new LinkedHashSet<>();
                closedDropsTold.put(key, told);
            }
            return told;
        }

        private void releaseHandedOver(boolean all) {
            if (handedOver.isEmpty()) {
                return;
            }
            List<Runnable> due = new ArrayList<>();
            for (Iterator<Map.Entry<String, Map<ChannelRules.Out, Runnable>>> it = handedOver.entrySet().iterator();
                 it.hasNext(); ) {
                Map.Entry<String, Map<ChannelRules.Out, Runnable>> entry = it.next();
                ChannelRules.Lane lane = w.lane(entry.getKey());
                CameraPort port = ports.get(entry.getKey());
                boolean orphan = lane == null && port != null;
                boolean idle = lane == null || port == null
                        || (port.busySince() == 0
                        && (lane.device == ChannelRules.Device.OPEN || lane.device == ChannelRules.Device.CLOSED));
                SingleCamera.SessionOutputs session = port == null ? SingleCamera.SessionOutputs.NONE : port.sessionOutputs();
                for (Iterator<Map.Entry<ChannelRules.Out, Runnable>> outs = entry.getValue().entrySet().iterator();
                     outs.hasNext(); ) {
                    Map.Entry<ChannelRules.Out, Runnable> handed = outs.next();
                    boolean gone = orphan ? !port.stillCarries(handed.getKey()) : idle && !session.carries(handed.getKey());
                    if (all || gone) {
                        outs.remove();
                        due.add(handed.getValue());
                    }
                }
                if (entry.getValue().isEmpty()) {
                    it.remove();
                }
            }
            for (Runnable release : due) {
                release.run();
            }
        }

        private void flushTrails(ChannelRules.Decision d) {
            ChannelRules.Step step = w.step;
            boolean opening = d.move == ChannelRules.Move.OPEN
                    || step != null && step.move == ChannelRules.Move.OPEN
                    || d.move == ChannelRules.Move.WAIT && (d.pending == ChannelRules.Move.OPEN
                    || d.why == ChannelRules.Why.RECORD_OUTPUT || d.why == ChannelRules.Why.JUDGING);
            if (!opening && !trailKeys.isEmpty()) {
                journal.openTrail(new ArrayList<>(trailKeys), new ArrayList<>(trailMs));
                trailKeys.clear();
                trailMs.clear();
            }
            boolean closing = d.move == ChannelRules.Move.CLOSE || d.move == ChannelRules.Move.SEAL
                    || step != null && step.move == ChannelRules.Move.CLOSE
                    || d.move == ChannelRules.Move.WAIT && (d.why == ChannelRules.Why.SURROUND_CLOSING
                    || d.why == ChannelRules.Why.SEALING);
            if (!closing && closeRound != null) {
                CloseRound round = closeRound;
                closeRound = null;
                journal.closeRound(round.surroundKey, round.surroundMs, round.surroundTimedOut,
                        round.cabinKeys, round.cabinMs, round.carried, round.staying());
                for (OpenSpan span : round.spans) {
                    journal.openSpan(span);
                }
                Map<String, Integer> staying = new LinkedHashMap<>(round.generations);
                staying.keySet().removeAll(round.keys);
                CloseWatch watch = round.watch;
                boolean wakesAsBefore = round.startedAt != 0 && !staying.isEmpty();
                if (watch != null && watch.endedAt != 0 && !watch.keys.isEmpty() && !round.keys.contains(watch.surroundKey)
                        && ports.get(watch.surroundKey) != null) {
                    watch.staying.putAll(staying);
                    closed(watch, wakesAsBefore ? round.startedAt + AFTERMATH_MS : 0);
                } else if (wakesAsBefore) {
                    final List<String> closedKeys = Collections.unmodifiableList(new ArrayList<>(round.keys));
                    final ChannelRules.Why why = round.why;
                    aftermaths.add(new Aftermath(round.startedAt, round.startedAt + AFTERMATH_MS, null, staying,
                            others -> journal.closeAftermath(closedKeys, why, others)));
                }
            }
        }

        private CloseWatch watch(Coupling.Kind kind, ChannelRules.Why why, CameraTaken.Reason reason, ChannelRules.Lane lane,
                                 long now) {
            Vehicle vehicle = facts.vehicle();
            if (vehicle == null) {
                vehicle = Vehicle.UNKNOWN;
            }
            ChannelRules.Lane surround = w.lane(CameraSlots.KEY_SURROUND);
            CameraPort surroundPort = surround == null ? null : ports.get(surround.key);
            boolean couples = surroundPort != null && surround.device == ChannelRules.Device.OPEN
                    && (lane == null || lane != surround);
            Map<String, long[]> base = new LinkedHashMap<>();
            for (Map.Entry<String, CameraPort> entry : ports.entrySet()) {
                base.put(entry.getKey(), new long[]{entry.getValue().captureFailures(), entry.getValue().lostBuffers()});
            }
            CameraHistory.Camera lineage = couples ? facts.history(surround.cameraId) : null;
            CloseWatch watch = new CloseWatch(kind, why, reason, lane == null ? null : lane.key, now, couples,
                    couples ? surround.key : null, couples ? surroundPort.sessionGeneration() : 0, base,
                    lane == null ? null : context(ChannelRules.Move.CLOSE, null, lane, vehicle, now),
                    couples ? context(ChannelRules.Move.CLOSE, null, surround, vehicle, now) : null,
                    w.mainForeground, lineage);
            watch.surroundStreaming = couples && ChannelRules.streaming(surround);
            return watch;
        }

        private boolean closesCabinBesideSurround(ChannelRules.Decision d) {
            ChannelRules.Lane surround = w.lane(CameraSlots.KEY_SURROUND);
            if (surround == null || surround.device != ChannelRules.Device.OPEN || d.keys.contains(surround.key)) {
                return false;
            }
            for (String key : d.keys) {
                if (!CameraSlots.KEY_SURROUND.equals(key)) {
                    return true;
                }
            }
            return false;
        }

        private void noteWatches(long now) {
            for (Iterator<CloseWatch> it = reopenWatches.iterator(); it.hasNext(); ) {
                CloseWatch watch = it.next();
                CameraPort port = ports.get(watch.key);
                SingleCamera.LastClose last = port == null ? null : port.lastClose();
                if (last != null && last.endedAt >= watch.startedAt) {
                    it.remove();
                    watch.startedAt = Math.max(watch.startedAt, last.endedAt - last.ms);
                    watch.ended(watch.key, last.endedAt, last.ms);
                    closedWatches.add(watch);
                } else if (port == null || now - watch.startedAt > ChannelRules.IN_FLIGHT_MAX_MS) {
                    it.remove();
                }
            }
            if (closedWatches.isEmpty()) {
                return;
            }
            List<CloseWatch> due = new ArrayList<>(closedWatches);
            closedWatches.clear();
            for (CloseWatch watch : due) {
                if (watch.context != null) {
                    record(watch.context, StepStats.Move.CLOSE, watch.kind == Coupling.Kind.LOSS
                                    ? StepStats.CloseKind.LOSS : StepStats.CloseKind.REOPEN, StepStats.Result.CLOSED,
                            watch.closeMs, -1, watch.reason, null, -1, null, null);
                }
                if (watch.couples) {
                    closed(watch, 0);
                }
            }
        }

        private void closed(final CloseWatch watch, long wakeAt) {
            if (!watch.couples || ports.get(watch.surroundKey) == null) {
                return;
            }
            coupled(watch, Coupling.Phase.END, null);
            Map<String, Integer> surround = new LinkedHashMap<>();
            surround.put(watch.surroundKey, watch.surroundGeneration);
            Aftermath oneSecond = new Aftermath(watch.startedAt, watch.endedAt + COUPLING_CHECK_MS, null, surround,
                    measured -> coupled(watch, Coupling.Phase.AFTER_1S, measured));
            oneSecond.wakeAt = 0;
            aftermaths.add(oneSecond);
            Map<String, Integer> later = new LinkedHashMap<>(watch.staying);
            later.put(watch.surroundKey, watch.surroundGeneration);
            Aftermath thirty = new Aftermath(watch.startedAt, watch.endedAt + AFTERMATH_MS, null, later,
                    measured -> coupled(watch, Coupling.Phase.AFTER_30S, measured));
            thirty.flushOnStop = true;
            thirty.wakeAt = wakeAt;
            aftermaths.add(thirty);
        }

        private void coupled(CloseWatch watch, Coupling.Phase phase, List<Other> measured) {
            long now = w.now;
            Other surround = null;
            List<Other> others = new ArrayList<>();
            if (measured != null) {
                for (Other other : measured) {
                    if (other.key.equals(watch.surroundKey)) {
                        surround = other;
                    }
                    if (watch.staying.containsKey(other.key)) {
                        others.add(other);
                    }
                }
            }
            CameraPort port = ports.get(watch.surroundKey);
            if (surround == null) {
                if (port == null) {
                    return;
                }
                surround = new Other(watch.surroundKey, port.longestFrameGapSince(watch.startedAt),
                        port.sessionGeneration() != watch.surroundGeneration, null, -1, port.lastResultAt());
            }
            List<Trouble> trouble = new ArrayList<>();
            for (Map.Entry<String, long[]> entry : watch.base.entrySet()) {
                CameraPort lanePort = ports.get(entry.getKey());
                if (lanePort != null) {
                    trouble.add(new Trouble(entry.getKey(), Math.max(0, lanePort.captureFailures() - entry.getValue()[0]),
                            Math.max(0, lanePort.lostBuffers() - entry.getValue()[1])));
                }
            }
            Vehicle vehicle = facts.vehicle();
            CameraHistory.Camera lineage = watch.lineage;
            Coupling c = new Coupling(phase, watch.kind, watch.why, watch.reason, watch.startedAt, watch.endedAt,
                    watch.keys, watch.endedMs, surround, trouble, vehicle == null ? Vehicle.UNKNOWN : vehicle,
                    watch.mainForeground, lineage == null ? 0 : lineage.lastOrdinal,
                    lineage == null ? null : lineage.lastReset, lineage == null ? 0 : lineage.lastResetWall,
                    phase == Coupling.Phase.AFTER_30S && watch.kind == Coupling.Kind.PLANNED ? others
                            : Collections.<Other>emptyList(), watch.deliveredAfter, now);
            if (phase == Coupling.Phase.AFTER_1S) {
                watch.deliveredAfter = c.deliveredAfterEnd() ? 1 : 0;
            }
            journal.coupling(c);
            if (phase == Coupling.Phase.AFTER_30S && watch.surroundContext != null && watch.surroundStreaming) {
                record(watch.surroundContext, StepStats.Move.COUPLE, watch.kind == Coupling.Kind.PLANNED ? null
                                : watch.kind == Coupling.Kind.LOSS ? StepStats.CloseKind.LOSS : StepStats.CloseKind.REOPEN,
                        surround.gapMs >= StepStats.SURROUND_STALL_MS ? StepStats.Result.STALLED : StepStats.Result.STEADY,
                        surround.gapMs, -1, watch.reason, null, -1, surround, c);
            }
        }

        private void endSurroundFirstWithoutReopen(long now) {
            SurroundFirstRun run = surroundFirst;
            if (run == null || run.reopenStartedAt != 0 || w.step != null) {
                return;
            }
            ChannelRules.Lane lane = w.lane(CameraSlots.KEY_SURROUND);
            boolean winding = ChannelRules.winding(w);
            if (lane != null && !winding
                    && (lane.device != ChannelRules.Device.CLOSED || ChannelRules.shouldOpen(w, lane))) {
                return;
            }
            surroundFirst = null;
            journal.surroundFirst(run.ended(winding ? SurroundFirst.End.WINDING : SurroundFirst.End.UNWANTED, -1, -1, null,
                    now));
        }

        private void noteAftermaths(long now) {
            List<Aftermath> due = new ArrayList<>();
            for (Iterator<Aftermath> it = aftermaths.iterator(); it.hasNext(); ) {
                Aftermath a = it.next();
                if (now >= a.dueAt) {
                    it.remove();
                    due.add(a);
                }
            }
            for (Aftermath a : due) {
                List<Other> others = new ArrayList<>();
                for (Other measured : othersSince(a.generations, a.since)) {
                    Other cut = a.cut.get(measured.key);
                    others.add(cut != null ? cut : measured);
                }
                if (!others.isEmpty()) {
                    a.report.accept(others);
                }
            }
        }

        private List<Other> othersSince(Map<String, Integer> generations, long since) {
            List<Other> others = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : generations.entrySet()) {
                CameraPort other = ports.get(entry.getKey());
                if (other != null) {
                    others.add(new Other(entry.getKey(), other.longestFrameGapSince(since),
                            other.sessionGeneration() != entry.getValue(), null, -1, other.lastResultAt()));
                }
            }
            return others;
        }

        private void maybeAsk() {
            boolean forced = askRequested;
            askRequested = false;
            boolean due = ChannelRules.askDue(w);
            if (!due && !(forced && anyMarked())) {
                return;
            }
            final List<String> keys = new ArrayList<>();
            for (ChannelRules.Lane lane : w.lanes) {
                if (lane.mark != null && ChannelRules.wanted(w, lane)) {
                    keys.add(lane.key);
                }
            }
            ChannelRules.asked(w);
            facts.ask(asked -> poster.post(() -> answered(keys, asked)));
        }

        private boolean anyMarked() {
            for (ChannelRules.Lane lane : w.lanes) {
                if (lane.mark != null) {
                    return true;
                }
            }
            return false;
        }

        private void answered(List<String> keys, CameraAvailabilityWatch.Asked asked) {
            if (attached != this) {
                return;
            }
            long now = clock.now();
            lastAnsweredAt = now;
            lastAskAnswered = asked.answered();
            for (CameraAvailabilityWatch.Correction fix : asked.corrections) {
                ChannelRules.Lane lane = laneById(fix.cameraId);
                if (lane != null) {
                    askedWordAt.put(lane.key, facts.word(fix.cameraId).at);
                }
            }
            for (String key : keys) {
                ChannelRules.Lane lane = w.lane(key);
                if (lane == null || lane.mark == null) {
                    continue;
                }
                CameraAvailabilityWatch.Word word = facts.word(lane.cameraId);
                int n = lane.asks;
                answers.put(key, new Answer(now, n, word.free, word.absent));
                journal.asked(key, lane.cameraId, lane.mark, n, now - lane.markSince, word.free, word.absent, n % 10 == 1);
            }
            wake();
        }

        private void noteGone(String key, Gone why, CameraTaken.Reason reason, ChannelRules.Why closed) {
            gone.add(new Left(key, why, reason, closed));
        }

        private void tellRecording() {
            Map<String, ChannelRules.Why> sealing = new LinkedHashMap<>(toSeal);
            toSeal.clear();
            for (Map.Entry<String, ChannelRules.Why> s : sealing.entrySet()) {
                recording.onLaneSealing(s.getKey(), s.getValue());
            }
            List<Left> left = new ArrayList<>(gone);
            gone.clear();
            for (Left g : left) {
                toldStreaming.remove(g.key);
                recording.onLaneCameraGone(g.key, g.why, g.reason, g.closed);
            }
            List<String> changed = new ArrayList<>();
            List<String> streamingNow = new ArrayList<>();
            for (ChannelRules.Lane lane : w.lanes) {
                ChannelRules.Condition condition = ChannelRules.condition(lane);
                boolean conditionChanged = toldCondition.put(lane.key, condition) != condition;
                boolean cannotOpen = ChannelRules.cannotOpen(w, lane);
                boolean cannotOpenChanged = !Boolean.valueOf(cannotOpen).equals(toldCannotOpen.put(lane.key, cannotOpen));
                boolean dark = ChannelRules.releasedByDark(w, lane);
                boolean darkChanged = !Boolean.valueOf(dark).equals(toldReleasedByDark.put(lane.key, dark));
                boolean held = ChannelRules.heldByClose(w, lane);
                boolean heldChanged = !Boolean.valueOf(held).equals(toldHeldByClose.put(lane.key, held));
                boolean sealingNow = lane.sealAskedAt != 0;
                boolean sealingChanged = !Boolean.valueOf(sealingNow).equals(toldSealing.put(lane.key, sealingNow));
                if (conditionChanged || cannotOpenChanged || darkChanged || heldChanged || sealingChanged) {
                    changed.add(lane.key);
                }
                long session = ChannelRules.streaming(lane) ? lane.sessionSince : 0L;
                Long told = toldStreaming.put(lane.key, session);
                if (session != 0 && (told == null || told != session)) {
                    streamingNow.add(lane.key);
                }
            }
            for (String key : changed) {
                recording.onLaneConditionChanged(key);
            }
            for (String key : streamingNow) {
                recording.onLaneCameraStreaming(key);
            }
        }

        private ChannelRules.Lane laneById(String cameraId) {
            if (cameraId == null) {
                return null;
            }
            for (ChannelRules.Lane lane : w.lanes) {
                if (cameraId.equals(lane.cameraId)) {
                    return lane;
                }
            }
            return null;
        }
    }

    private static void setDevice(ChannelRules.Lane lane, ChannelRules.Device device, long now) {
        lane.device = device;
        lane.deviceSince = now;
    }

    private static boolean sameStates(Map<ChannelRules.Out, OutputState> before,
                                      Map<ChannelRules.Out, OutputState> after) {
        if (before == null) {
            return after.isEmpty();
        }
        if (before.size() != after.size()) {
            return false;
        }
        for (Map.Entry<ChannelRules.Out, OutputState> entry : after.entrySet()) {
            if (before.get(entry.getKey()) != entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    private static long ourClock(long atElapsed, long offset) {
        return atElapsed == 0 ? 0 : Math.max(1, atElapsed - offset);
    }

    private static StepStats.Move statsMove(ChannelRules.Decision d) {
        switch (d.move) {
            case OPEN:
                return StepStats.Move.OPEN;
            case APPLY:
                return StepStats.Move.APPLY;
            case RESCUE:
                return d.rescue == ChannelRules.Rescue.REBUILD ? StepStats.Move.REBUILD : StepStats.Move.REOPEN;
            default:
                return StepStats.Move.CLOSE;
        }
    }

    static final String REOPEN_CLOSE = "reopen";

    private static String closeWhy(ChannelRules.Why why) {
        switch (why) {
            case EXIT:
                return "exit";
            case SLEEP:
                return "head-unit-sleeps";
            case SCREEN_OFF:
                return "screen-off";
            case DARK_RELEASE:
                return "dark-release";
            case SURROUND_FIRST:
                return "surround-first";
            case HOLD_OVER:
                return "hold-over";
            case REBUILD:
                return "rebuild";
            default:
                return "unwanted";
        }
    }

    private static Set<ChannelRules.Kind> kinds(Set<ChannelRules.Out> outs) {
        Set<ChannelRules.Kind> kinds = EnumSet.noneOf(ChannelRules.Kind.class);
        for (ChannelRules.Out out : outs) {
            kinds.add(out.kind);
        }
        return kinds;
    }

    private static boolean hasKind(Set<ChannelRules.Out> outs, ChannelRules.Kind kind) {
        for (ChannelRules.Out out : outs) {
            if (out.kind == kind) {
                return true;
            }
        }
        return false;
    }

    private static Set<CameraNeeds.Holder> copyOf(Set<CameraNeeds.Holder> holders) {
        Set<CameraNeeds.Holder> copy = EnumSet.noneOf(CameraNeeds.Holder.class);
        copy.addAll(holders);
        return copy;
    }

    private static Set<CameraNeeds.Holder> symmetricDifference(Set<CameraNeeds.Holder> a, Set<CameraNeeds.Holder> b) {
        Set<CameraNeeds.Holder> diff = EnumSet.noneOf(CameraNeeds.Holder.class);
        for (CameraNeeds.Holder holder : CameraNeeds.Holder.values()) {
            if (a.contains(holder) != b.contains(holder)) {
                diff.add(holder);
            }
        }
        return diff;
    }

    private static final class HeldNote {
        final CameraRound round;
        final long since;

        HeldNote(CameraRound round, long since) {
            this.round = round;
            this.since = since;
        }
    }

    private static final class Running {
        final ChannelRules.Decision decision;
        final Map<String, Integer> generations;
        final Map<String, StepContext> contexts;

        Running(ChannelRules.Decision decision, Map<String, Integer> generations, Map<String, StepContext> contexts) {
            this.decision = decision;
            this.generations = generations;
            this.contexts = contexts;
        }
    }

    private static final class CloseRound {
        String surroundKey;
        long surroundMs;
        boolean surroundTimedOut;
        final List<String> cabinKeys = new ArrayList<>();
        final List<Long> cabinMs = new ArrayList<>();
        final List<String> keys = new ArrayList<>();
        final List<Carried> carried = new ArrayList<>();
        final List<OpenSpan> spans = new ArrayList<>();
        long startedAt;
        ChannelRules.Why why;
        final Map<String, Integer> generations = new LinkedHashMap<>();
        final Map<String, Other> others = new LinkedHashMap<>();
        CloseWatch watch;

        void begun(long at, ChannelRules.Why stepWhy, Map<String, Integer> stepGenerations) {
            if (startedAt == 0) {
                startedAt = at;
                why = stepWhy;
            }
            for (Map.Entry<String, Integer> entry : stepGenerations.entrySet()) {
                if (!generations.containsKey(entry.getKey())) {
                    generations.put(entry.getKey(), entry.getValue());
                }
            }
        }

        void noteOthers(List<Other> stepOthers) {
            for (Other other : stepOthers) {
                Other before = others.get(other.key);
                others.put(other.key, before == null ? other : new Other(other.key,
                        Math.max(before.gapMs, other.gapMs), before.sessionChanged || other.sessionChanged));
            }
        }

        List<Other> staying() {
            List<Other> staying = new ArrayList<>();
            for (Other other : others.values()) {
                if (!keys.contains(other.key)) {
                    staying.add(other);
                }
            }
            return staying;
        }
    }

    private static final class SurroundFirstRun {
        final long startedAt;
        long surroundMs = -1;
        boolean surroundTimedOut;
        final List<String> cabinKeys = new ArrayList<>();
        ChannelRules.Why cabinWhy;
        long cabinMs = -1;
        boolean cabinTimedOut;
        long reopenStartedAt;

        SurroundFirstRun(long startedAt) {
            this.startedAt = startedAt;
        }

        SurroundFirst ended(SurroundFirst.End end, long reopenMs, long gapMs, ChannelRules.Failure failure, long endedAt) {
            return new SurroundFirst(end, startedAt, surroundMs, surroundTimedOut, cabinKeys,
                    cabinKeys.isEmpty() ? null : cabinWhy, cabinMs, cabinTimedOut,
                    reopenStartedAt == 0 ? -1 : reopenStartedAt - startedAt, reopenMs, gapMs, failure, endedAt);
        }
    }

    private static final class Aftermath {
        final long since;
        long dueAt;
        final String tag;
        final Map<String, Integer> generations;
        Consumer<List<Other>> report;
        final Map<String, Other> cut = new LinkedHashMap<>();
        boolean untilNextStep;
        ChannelRules.Move nextMove;
        String nextKey;
        boolean flushOnStop;
        long wakeAt;

        Aftermath(long since, long dueAt, String tag, Map<String, Integer> generations, Consumer<List<Other>> report) {
            this.since = since;
            this.dueAt = dueAt;
            this.wakeAt = dueAt;
            this.tag = tag;
            this.generations = generations;
            this.report = report;
        }
    }

    private static final class CloseWatch {
        final Coupling.Kind kind;
        final ChannelRules.Why why;
        final CameraTaken.Reason reason;
        final String key;
        long startedAt;
        final List<String> keys = new ArrayList<>();
        final List<Long> endedMs = new ArrayList<>();
        long endedAt;
        long closeMs = -1;
        final boolean couples;
        boolean surroundStreaming;
        final String surroundKey;
        final int surroundGeneration;
        final Map<String, long[]> base;
        final StepContext context;
        final StepContext surroundContext;
        final boolean mainForeground;
        final CameraHistory.Camera lineage;
        final Map<String, Integer> staying = new LinkedHashMap<>();
        int deliveredAfter = -1;

        CloseWatch(Coupling.Kind kind, ChannelRules.Why why, CameraTaken.Reason reason, String key, long startedAt,
                   boolean couples, String surroundKey, int surroundGeneration, Map<String, long[]> base,
                   StepContext context, StepContext surroundContext, boolean mainForeground,
                   CameraHistory.Camera lineage) {
            this.kind = kind;
            this.why = why;
            this.reason = reason;
            this.key = key;
            this.startedAt = startedAt;
            this.couples = couples;
            this.surroundKey = surroundKey;
            this.surroundGeneration = surroundGeneration;
            this.base = base;
            this.context = context;
            this.surroundContext = surroundContext;
            this.mainForeground = mainForeground;
            this.lineage = lineage;
        }

        void ended(String laneKey, long at, long ms) {
            keys.clear();
            endedMs.clear();
            keys.add(laneKey);
            endedMs.add(Math.max(0, at - startedAt));
            endedAt = at;
            closeMs = ms;
        }
    }

    private static final class Left {
        final String key;
        final Gone why;
        final CameraTaken.Reason reason;
        final ChannelRules.Why closed;

        Left(String key, Gone why, CameraTaken.Reason reason, ChannelRules.Why closed) {
            this.key = key;
            this.why = why;
            this.reason = reason;
            this.closed = closed;
        }
    }

    private static final class Tally {
        final long openedAt;
        int added;
        int deadRemoved;
        int rescued;
        int removedOnly;

        Tally(long openedAt) {
            this.openedAt = openedAt;
        }
    }

    @Override
    public String toString() {
        return "ChannelScheduler[" + attached + (pending == null ? "" : ", pending " + pending)
                + (orphans.isEmpty() ? "" : ", orphans " + orphans) + "]";
    }
}
