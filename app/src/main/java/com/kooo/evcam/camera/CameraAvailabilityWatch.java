/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.blackbox.BlackBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class CameraAvailabilityWatch {

    private static final String TAG = "CameraAvailability";

    private static final Map<String, Boolean> AVAILABLE = new ConcurrentHashMap<>();
    private static final Map<String, Long> SINCE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> OURS = new ConcurrentHashMap<>();

    private static CameraManager.AvailabilityCallback callback;
    private static volatile boolean everHeard;

    private static final Ledger LEDGER = new Ledger();

    private static volatile Listener listener;

    private static volatile CameraManager cameraManager;

    private static volatile Handler mainHandler;

    private static final String[] KEYS = {CameraSlots.KEY_SURROUND, CameraSlots.KEY_CABIN_FRONT,
            CameraSlots.KEY_CABIN_REAR};

    private CameraAvailabilityWatch() {
    }

    public static synchronized boolean start(Context context) {
        if (callback != null || context == null) {
            return false;
        }
        Context app = context.getApplicationContext();
        if (app == null) {
            app = context;
        }
        CameraManager cm = (CameraManager) app.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) {
            return false;
        }
        CameraHolderSuspects.attach(context);
        Handler main = main();
        Watcher watcher = new Watcher();
        callback = watcher;
        try {
            cm.registerAvailabilityCallback(watcher, main);
        } catch (Exception e) {
            AppLog.w(TAG, "registerAvailabilityCallback failed: " + e);
            callback = null;
            return false;
        }
        cameraManager = cm;
        main.post(watcher::replayCollected);
        return true;
    }

    public static synchronized boolean stop() {
        CameraManager.AvailabilityCallback watcher = callback;
        if (watcher == null) {
            return false;
        }
        callback = null;
        if (watcher instanceof Watcher) {
            ((Watcher) watcher).stopped = true;
        }
        CameraManager cm = cameraManager;
        if (cm != null) {
            try {
                cm.unregisterAvailabilityCallback(watcher);
            } catch (Exception e) {
                AppLog.w(TAG, "unregisterAvailabilityCallback failed: " + e);
            }
        }
        LEDGER.reset();
        AVAILABLE.clear();
        SINCE.clear();
        OURS.clear();
        CameraContention.reset();
        return true;
    }

    public static synchronized boolean listening() {
        return callback != null;
    }

    public static synchronized boolean settling() {
        return callback instanceof Watcher && ((Watcher) callback).replaying;
    }

    private static final class Watcher extends CameraManager.AvailabilityCallback {
        private boolean replaying = true;
        boolean stopped;
        private final Map<String, Boolean> replay = new TreeMap<>();

        @Override
        public void onCameraAccessPrioritiesChanged() {
            if (stopped) {
                return;
            }
            CameraContention.prioritiesChanged();
            Listener l = listener;
            if (l != null) {
                try {
                    l.onAccessPrioritiesChanged();
                } catch (RuntimeException e) {
                    AppLog.e(TAG, "listener.onAccessPrioritiesChanged failed", e);
                }
            }
        }

        @Override
        public void onCameraAvailable(@NonNull String cameraId) {
            onWord(cameraId, true);
        }

        @Override
        public void onCameraUnavailable(@NonNull String cameraId) {
            onWord(cameraId, false);
        }

        private void onWord(String cameraId, boolean available) {
            if (stopped) {
                return;
            }
            if (replaying) {
                replay.put(cameraId, available);
            }
            heard(cameraId, available, replaying);
        }

        void replayCollected() {
            if (stopped) {
                return;
            }
            replaying = false;
            settleReplay(replay, false);
            wake();
        }
    }

    private static void heard(String cameraId, boolean available, boolean replay) {
        everHeard = true;
        long now = SystemClock.elapsedRealtime();
        Word before = LEDGER.word(cameraId);
        boolean holdsOrOpen = weHoldOrOpen(cameraId);
        boolean holdsDevice = weHoldDevice(cameraId);
        Cause cause = LEDGER.heard(cameraId, available, replay, ourStepInFlight(cameraId), holdsOrOpen, now);
        boolean vanished = !available && !replay && !holdsOrOpen && !listed(cameraId);
        changed(cameraId, available, vanished);
        if (cause == Cause.SAME) {
            return;
        }
        boolean cameBack = cause == Cause.OTHERS && before.absent;
        if (cameBack) {
            StepLog.cameraReset(cameraId, CameraHistory.Reset.CAME_BACK);
        }
        if (available) {
            BlackBox.noteImportant("相机服务: " + cameraId + " 空闲"
                    + (cause == Cause.INITIAL ? "（初始状态）"
                    : cause == Cause.OURS ? ""
                    : holdsDevice ? "（可我们开着它：相机服务乱报，算别人引起的变化）"
                    : cameBack ? "（回来了：之前相机服务的缓存里没有它）" : ""));
        } else {
            BlackBox.noteImportant("相机服务: " + cameraId + " 被占用"
                    + (holdsOrOpen ? "（我们开着）"
                    : vanished ? "（不是我们：它从相机列表消失了）"
                    : "（不是我们：别的程序，或相机服务里没清掉的占用）")
                    + (cause == Cause.INITIAL ? "（初始状态）"
                    : cause == Cause.OURS && !holdsOrOpen ? "（我们这边正在关它：算在途）"
                    : cause == Cause.OTHERS && holdsOrOpen ? "（相机服务改口，算别人引起的变化）"
                    : cameBack ? "（回来了：之前相机服务的缓存里没有它）" : ""));
        }
        wake();
    }

    private static void changed(String cameraId, boolean available, boolean vanished) {
        Boolean before = AVAILABLE.put(cameraId, available);
        if (before != null && before == available) {
            return;
        }
        boolean ours = weHoldOrOpen(cameraId);
        boolean spurious = available && weHoldDevice(cameraId);
        long now = SystemClock.elapsedRealtime();
        SINCE.put(cameraId, now);
        OURS.put(cameraId, ours);
        if (available) {
            if (!spurious) {
                CameraContention.othersReleased(cameraId);
            }
        } else if (!ours) {
            CameraContention.othersTook(cameraId, before == null, vanished);
        }
    }

    static boolean weHoldOrOpen(String cameraId) {
        CameraRound live = CameraRounds.process().live(cameraId);
        return live != null && live.holdsInService();
    }

    private static boolean weHoldDevice(String cameraId) {
        CameraRound live = CameraRounds.process().live(cameraId);
        return live != null && live.holdsDevice();
    }

    static boolean listed(String cameraId) {
        CameraManager cm = cameraManager;
        if (cm == null || cameraId == null) {
            return true;
        }
        try {
            for (String id : cm.getCameraIdList()) {
                if (cameraId.equals(id)) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            AppLog.w(TAG, "getCameraIdList failed: " + e);
            return true;
        }
    }

    public static boolean heardAnything() {
        return everHeard;
    }

    public static Map<String, long[]> snapshot() {
        Map<String, long[]> out = new TreeMap<>();
        long now = SystemClock.elapsedRealtime();
        for (Map.Entry<String, Boolean> e : AVAILABLE.entrySet()) {
            Long since = SINCE.get(e.getKey());
            Boolean ours = OURS.get(e.getKey());
            out.put(e.getKey(), new long[]{
                    e.getValue() ? 1 : 0,
                    since == null ? -1 : now - since,
                    ours != null && ours ? 1 : 0,
            });
        }
        return out;
    }

    interface Listener {
        boolean ourStepInFlight(String cameraId);

        void onServiceChanged();

        default void onAccessPrioritiesChanged() {
            onServiceChanged();
        }
    }

    static void setListener(Listener l) {
        listener = l;
    }

    static Word word(String cameraId) {
        return LEDGER.word(cameraId);
    }

    static long lastOthersChangeAt() {
        return LEDGER.lastOthersChangeAt();
    }

    static void ask(Consumer<Asked> then) {
        Handler main = main();
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> ask(then));
            return;
        }
        CameraManager cm = cameraManager;
        if (cm == null) {
            AppLog.w(TAG, "问相机服务：还没开始听（start 没做成），问不了");
            answer(then, new Asked(new TreeMap<>(), new ArrayList<>()));
            return;
        }
        Asker asker = new Asker(cm, then);
        try {
            cm.registerAvailabilityCallback(asker, main);
        } catch (Exception e) {
            AppLog.w(TAG, "问相机服务：registerAvailabilityCallback failed: " + e);
            answer(then, new Asked(new TreeMap<>(), new ArrayList<>()));
            return;
        }
        main.post(asker::collected);
    }

    static final class Asked {
        final Map<String, Boolean> replay;
        final List<Correction> corrections;

        Asked(Map<String, Boolean> replay, List<Correction> corrections) {
            this.replay = Collections.unmodifiableMap(new TreeMap<>(replay));
            this.corrections = Collections.unmodifiableList(new ArrayList<>(corrections));
        }

        boolean answered() {
            return !replay.isEmpty();
        }
    }

    private static final class Asker extends CameraManager.AvailabilityCallback {
        private final CameraManager cm;
        private final Consumer<Asked> then;
        private final Map<String, Boolean> replay = new TreeMap<>();
        private boolean done;

        Asker(CameraManager cm, Consumer<Asked> then) {
            this.cm = cm;
            this.then = then;
        }

        @Override
        public void onCameraAvailable(@NonNull String cameraId) {
            if (!done) {
                replay.put(cameraId, true);
            }
        }

        @Override
        public void onCameraUnavailable(@NonNull String cameraId) {
            if (!done) {
                replay.put(cameraId, false);
            }
        }

        void collected() {
            done = true;
            try {
                cm.unregisterAvailabilityCallback(this);
            } catch (Exception e) {
                AppLog.w(TAG, "unregisterAvailabilityCallback failed: " + e);
            }
            if (!listening()) {
                answer(then, new Asked(new TreeMap<>(), new ArrayList<>()));
                return;
            }
            List<Correction> fixes = settleReplay(replay, true);
            answer(then, new Asked(replay, fixes));
            wake();
        }
    }

    private static List<Correction> settleReplay(Map<String, Boolean> replay, boolean asked) {
        List<Correction> fixes = LEDGER.replayed(replay, ourCameraIds(), SystemClock.elapsedRealtime());
        if (replay.isEmpty()) {
            AppLog.w(TAG, (asked ? "问相机服务" : "注册回放") + "：一声都没有（多半没连上相机服务），不据此记「不在」");
            return fixes;
        }
        if (asked) {
            AppLog.i(TAG, "问相机服务：" + replay + (fixes.isEmpty() ? "，和记录一致" : "，对不上：" + fixes));
        } else {
            AppLog.i(TAG, "注册回放收全了：" + replay + (fixes.isEmpty() ? "" : "；补上 " + fixes));
        }
        for (Correction fix : fixes) {
            if (!asked && fix.nowAbsent()) {
                BlackBox.noteImportant("相机服务: " + fix.cameraId
                        + " 不在（初始状态：回放里没有它，相机服务的缓存里没有这一路）");
            } else if (asked && fix.changed()) {
                if (fix.wasAbsent && !fix.nowAbsent()) {
                    StepLog.cameraReset(fix.cameraId, CameraHistory.Reset.CAME_BACK);
                }
                BlackBox.noteImportant("问相机服务：表上 " + fix.cameraId + " "
                        + (fix.wasAbsent ? "不在" : Boolean.TRUE.equals(fix.before) ? "空闲" : "被占用")
                        + "，它现在" + (fix.nowAbsent() ? "没有这一路（相机服务的缓存里没有它）→ 记为不在"
                        : (Boolean.TRUE.equals(fix.after) ? "说空闲" : "说被占用")
                        + (fix.wasAbsent ? "（它回来了）" : "（漏收了一声）") + " → 照它说的改"));
            }
        }
        return fixes;
    }

    static boolean ourStepInFlight(String cameraId) {
        Listener l = listener;
        if (l != null) {
            try {
                return l.ourStepInFlight(cameraId);
            } catch (RuntimeException e) {
                AppLog.e(TAG, "listener.ourStepInFlight failed", e);
            }
        }
        CameraRound live = CameraRounds.process().live(cameraId);
        return live != null && !live.holdsDevice();
    }

    private static void wake() {
        Listener l = listener;
        if (l != null) {
            try {
                l.onServiceChanged();
            } catch (RuntimeException e) {
                AppLog.e(TAG, "listener.onServiceChanged failed", e);
            }
        }
    }

    private static void answer(Consumer<Asked> then, Asked asked) {
        try {
            then.accept(asked);
        } catch (RuntimeException e) {
            AppLog.e(TAG, "ask answer failed", e);
        }
    }

    private static List<String> ourCameraIds() {
        List<String> ids = new ArrayList<>();
        try {
            MultiCameraManager manager = CameraManagerHolder.getInstance().getCameraManager();
            if (manager == null) {
                return ids;
            }
            for (String key : KEYS) {
                SingleCamera camera = manager.getCamera(key);
                String id = camera == null ? null : camera.getCameraId();
                if (id != null && !ids.contains(id)) {
                    ids.add(id);
                }
            }
        } catch (Exception e) {
            AppLog.w(TAG, "ourCameraIds: " + e);
        }
        return ids;
    }

    private static Handler main() {
        Handler handler = mainHandler;
        if (handler == null) {
            synchronized (CameraAvailabilityWatch.class) {
                handler = mainHandler;
                if (handler == null) {
                    handler = new Handler(Looper.getMainLooper());
                    mainHandler = handler;
                }
            }
        }
        return handler;
    }

    enum Cause {
        INITIAL,
        SAME,
        OURS,
        OTHERS
    }

    static Cause classify(boolean replay, Boolean before, boolean available, boolean ourStepInFlight) {
        if (replay) {
            return Cause.INITIAL;
        }
        if (before != null && before == available) {
            return Cause.SAME;
        }
        return ourStepInFlight ? Cause.OURS : Cause.OTHERS;
    }

    static final class Correction {
        final String cameraId;
        final Boolean before;
        final boolean wasAbsent;
        final Boolean after;

        Correction(String cameraId, Boolean before, boolean wasAbsent, Boolean after) {
            this.cameraId = cameraId;
            this.before = before;
            this.wasAbsent = wasAbsent;
            this.after = after;
        }

        boolean nowAbsent() {
            return after == null;
        }

        boolean changed() {
            return before != null || wasAbsent;
        }

        @Override
        public String toString() {
            return cameraId + ": " + word(before, wasAbsent) + " -> " + word(after, after == null);
        }

        private static String word(Boolean available, boolean absent) {
            if (absent) {
                return "absent";
            }
            return available == null ? "?" : available ? "free" : "busy";
        }
    }

    static List<Correction> merge(Map<String, Boolean> recorded, Set<String> absent, Map<String, Boolean> replay,
                                  Collection<String> slots) {
        Set<String> ids = new TreeSet<>();
        ids.addAll(recorded.keySet());
        ids.addAll(absent);
        ids.addAll(replay.keySet());
        for (String id : slots) {
            if (id != null) {
                ids.add(id);
            }
        }
        List<Correction> out = new ArrayList<>();
        for (String id : ids) {
            boolean wasAbsent = absent.contains(id);
            Boolean before = wasAbsent ? null : recorded.get(id);
            Boolean after = replay.get(id);
            if (after == null) {
                if (!wasAbsent) {
                    out.add(new Correction(id, before, false, null));
                }
            } else if (wasAbsent || !after.equals(before)) {
                out.add(new Correction(id, before, wasAbsent, after));
            }
        }
        return out;
    }

    static final class Word {
        static final Word NONE = new Word(null, false, false, 0L);

        final Boolean free;
        final boolean absent;
        final boolean ours;
        final long at;

        Word(Boolean free, boolean absent, boolean ours, long at) {
            this.free = free;
            this.absent = absent;
            this.ours = ours;
            this.at = at;
        }

        static Word absentSince(long at) {
            return new Word(null, true, false, at);
        }

        @Override
        public String toString() {
            return (absent ? "absent" : free == null ? "?" : free ? "free" : "busy") + (ours ? " ours" : "") + " @" + at;
        }
    }

    static final class Ledger {
        private final Map<String, Word> words = new HashMap<>();
        private long firstReplayAt;
        private long lastOthersChangeAt;

        synchronized Cause heard(String cameraId, boolean available, boolean replay, boolean ourStepInFlight,
                                 boolean weHoldOrOpen, long now) {
            Word before = words.get(cameraId);
            Cause cause = classify(replay, before == null ? null : before.free, available, ourStepInFlight);
            switch (cause) {
                case SAME:
                    break;
                case INITIAL:
                    words.put(cameraId, new Word(available, false, !available && weHoldOrOpen, now));
                    break;
                case OURS:
                    words.put(cameraId, new Word(available, false, true, now));
                    break;
                default:
                    words.put(cameraId, new Word(available, false, false, now));
                    lastOthersChangeAt = now;
                    break;
            }
            return cause;
        }

        synchronized List<Correction> replayed(Map<String, Boolean> replay, Collection<String> slots, long now) {
            if (replay.isEmpty()) {
                return new ArrayList<>();
            }
            Map<String, Boolean> recorded = new HashMap<>();
            Set<String> absent = new HashSet<>();
            for (Map.Entry<String, Word> e : words.entrySet()) {
                Word word = e.getValue();
                if (word.absent) {
                    absent.add(e.getKey());
                } else if (word.free != null) {
                    recorded.put(e.getKey(), word.free);
                }
            }
            if (firstReplayAt != 0) {
                for (String slot : slots) {
                    if (slot != null && !words.containsKey(slot)) {
                        absent.add(slot);
                    }
                }
            }
            List<Correction> fixes = merge(recorded, absent, replay, slots);
            for (Correction fix : fixes) {
                words.put(fix.cameraId, fix.nowAbsent() ? Word.absentSince(now) : new Word(fix.after, false, false, now));
                if (fix.changed()) {
                    lastOthersChangeAt = now;
                }
            }
            if (firstReplayAt == 0) {
                firstReplayAt = now;
            }
            return fixes;
        }

        synchronized void reset() {
            words.clear();
            firstReplayAt = 0;
            lastOthersChangeAt = 0;
        }

        synchronized Word word(String cameraId) {
            Word word = words.get(cameraId);
            if (word != null) {
                return word;
            }
            return firstReplayAt != 0 ? Word.absentSince(firstReplayAt) : Word.NONE;
        }

        synchronized long lastOthersChangeAt() {
            return lastOthersChangeAt;
        }
    }
}
