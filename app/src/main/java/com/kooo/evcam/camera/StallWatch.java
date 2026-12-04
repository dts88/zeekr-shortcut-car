/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.os.StatFs;
import android.os.SystemClock;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.update.UpdateFlow;
import com.kooo.evcam.zeekr.RearViewMirrorService;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public final class StallWatch {

    private static final String TAG = "StallWatch";

    private static final long TICK_ACTIVE_MS = 500L;
    private static final long TICK_IDLE_MS = 2000L;
    private static final long HEALTH_INTERVAL_MS = 60_000L;
    private static final long SLOW_OP_MS = 300L;
    private static final long LOOPER_LOG_GAP_MS = 30_000L;
    private static final long TROUBLE_LOG_GAP_MS = 5_000L;
    private static final long LOOPER_SHOW_WAIT_MS = 100L;
    private static final long FILE_LIMIT_BYTES = 512L * 1024L;
    private static final int STALL_TAIL_LINES = 200;
    private static final int RECOVER_TAIL_LINES = 60;
    private static final int LOGCAT_LINES = 600;
    private static final int STACK_DEPTH = 32;
    private static final long MB = 1024L * 1024L;
    private static final String DIR = "stall";
    private static final String FILE = "reports.log";
    private static final String OLD_FILE = "reports.1.log";
    static final int KEEP_REPORTS = 5;

    private static final Heartbeat MIRROR = new Heartbeat();
    private static final Map<String, Heartbeat> CAPTURE = new ConcurrentHashMap<>();
    private static final Map<String, Heartbeat> ENCODER = new ConcurrentHashMap<>();
    private static final Map<String, Heartbeat> WRITER = new ConcurrentHashMap<>();
    private static final Map<String, Trouble> TROUBLE = new ConcurrentHashMap<>();
    private static final Map<String, LooperProbe> LOOPERS = new ConcurrentHashMap<>();
    private static final Map<SingleCamera, Boolean> CAMERAS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<String, StallRules.State> STATES = new HashMap<>();
    private static final Map<String, Boolean> SAVED = new HashMap<>();
    private static final StallRules.Budget BUDGET = new StallRules.Budget();
    private static long lastHealthMs = Long.MIN_VALUE / 2;
    private static boolean mirrorWasWatched;

    private static final Runnable TICK = StallWatch::tick;
    private static final Object FILE_LOCK = new Object();

    private static volatile Context appContext;
    private static volatile Handler watchHandler;
    private static volatile Handler mainHandler;
    private static volatile boolean foreground;
    private static final AtomicBoolean RESTING = new AtomicBoolean();

    private StallWatch() {
    }

    public static long now() {
        return SystemClock.uptimeMillis();
    }

    public static synchronized void start(Context context) {
        if (watchHandler != null || context == null) {
            return;
        }
        appContext = context.getApplicationContext();
        mainHandler = new Handler(Looper.getMainLooper());
        watchLooper("main", mainHandler);
        HandlerThread thread = new HandlerThread(TAG, Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        watchHandler = new Handler(thread.getLooper());
        watchHandler.postDelayed(TICK, TICK_IDLE_MS);
        com.kooo.evcam.screen.ScreenState.addListener(new com.kooo.evcam.screen.ScreenState.Listener() {
            @Override
            public void onScreenOff() {
            }

            @Override
            public void onScreenOn() {
                wake(null);
            }
        });
    }

    public static Heartbeat capture(String cameraId) {
        return CAPTURE.computeIfAbsent(String.valueOf(cameraId), key -> new Heartbeat());
    }

    public static void watchEncoder(String cameraId, Heartbeat beat) {
        if (beat != null) {
            ENCODER.put(String.valueOf(cameraId), beat);
            wake("recorder " + cameraId);
        }
    }

    public static void unwatchEncoder(String cameraId, Heartbeat beat) {
        if (beat != null) {
            ENCODER.remove(String.valueOf(cameraId), beat);
        }
    }

    public static void watchWriter(String cameraId, Heartbeat beat) {
        if (beat != null) {
            WRITER.put(String.valueOf(cameraId), beat);
            wake("writer " + cameraId);
        }
    }

    public static void unwatchWriter(String cameraId, Heartbeat beat) {
        if (beat != null) {
            WRITER.remove(String.valueOf(cameraId), beat);
        }
    }

    public static void registerCamera(SingleCamera camera) {
        if (camera != null) {
            CAMERAS.put(camera, Boolean.TRUE);
        }
    }

    public static void mirrorFrame() {
        MIRROR.beat(now());
    }

    public static void armMirror(boolean on) {
        if (on) {
            MIRROR.arm(now(), StallRules.ARM_GRACE_MS);
            wake("mirror");
        } else {
            MIRROR.disarm();
        }
        AppLog.d(TAG, "mirror watch " + (on ? "on" : "off"));
    }

    public static boolean isForeground() {
        return foreground;
    }

    private static final long IMPORTANCE_EVERY_MS = 2_000L;
    private static volatile int importance = -1;
    private static long importanceReadAt = Long.MIN_VALUE / 2;

    public static int importance() {
        return importance;
    }

    private static void refreshImportance(long now) {
        if (now - importanceReadAt < IMPORTANCE_EVERY_MS) {
            return;
        }
        importanceReadAt = now;
        try {
            ActivityManager.RunningAppProcessInfo info = new ActivityManager.RunningAppProcessInfo();
            ActivityManager.getMyMemoryState(info);
            importance = info.importance;
        } catch (Throwable t) {
            AppLog.d(TAG, "importance unavailable: " + t);
        }
    }

    static void setForeground(boolean value) {
        if (foreground != value) {
            foreground = value;
            AppLog.d(TAG, "main window " + (value ? "foreground" : "background"));
            ChannelScheduler.wakeAll();
        }
    }

    public static void watchLooper(String name, Handler handler) {
        if (name != null && handler != null) {
            LOOPERS.put(name, new LooperProbe(name, handler));
            wake(name);
        }
    }

    public static void unwatchLooper(String name) {
        if (name != null) {
            LOOPERS.remove(name);
        }
    }

    public static void unwatchLooper(String name, Handler handler) {
        if (name != null && handler != null) {
            LOOPERS.computeIfPresent(name, (key, probe) -> probe.handler == handler ? null : probe);
        }
    }

    public static void noteOp(Heartbeat beat, String cameraId, String op, long startMs) {
        long took = now() - startMs;
        beat.noteOp(op, took);
        if (took >= SLOW_OP_MS) {
            AppLog.w(TAG, "slow " + op + " on camera " + cameraId + ": " + took + "ms");
        }
    }

    public static void runTask(Heartbeat beat, String cameraId, String task, Runnable body) {
        long start = now();
        beat.beginTask(task, start);
        try {
            body.run();
        } finally {
            beat.endTask();
            long took = now() - start;
            beat.noteOp(task, took);
            AppLog.i(TAG, task + " on camera " + cameraId + " took " + took + "ms");
        }
    }

    public static void bufferLost(String cameraId, String target) {
        Trouble trouble = trouble(cameraId);
        trouble.lost.incrementAndGet();
        trouble.lastLostTarget = target;
        maybeLogTrouble(trouble, cameraId);
    }

    public static void captureFailed(String cameraId, int reason) {
        Trouble trouble = trouble(cameraId);
        trouble.failed.incrementAndGet();
        trouble.lastFailReason = reason;
        maybeLogTrouble(trouble, cameraId);
    }

    public static String exportText(Context context, int maxReportChars) {
        long now = now();
        StringBuilder sb = new StringBuilder(32 * 1024);
        sb.append("===== stall watch: state at export | ")
                .append(wallClock(System.currentTimeMillis())).append(" =====\n");
        appendState(sb, now, true);
        sb.append("===== stall watch: saved reports, oldest first =====\n");
        Context ctx = context != null ? context.getApplicationContext() : appContext;
        String saved = readReports(ctx);
        if (saved.isEmpty()) {
            sb.append("(none saved)\n");
        } else {
            sb.append(fitReports(saved, KEEP_REPORTS, maxReportChars));
        }
        sb.append("===== previous process exits, newest first =====\n");
        appendExitReasons(sb, ctx);
        sb.append("===== crash in the previous run =====\n");
        appendPreviousCrash(sb, ctx);
        return sb.toString();
    }

    private static void tick() {
        try {
            check(now());
        } catch (Throwable t) {
            AppLog.w(TAG, "check failed: " + t);
        }
        refreshImportance(now());
        Handler handler = watchHandler;
        if (handler == null) {
            return;
        }
        if (restsNow()) {
            RESTING.set(true);
            if (restsNow()) {
                com.kooo.evcam.blackbox.BlackBox.note("卡顿监测：屏幕黑满 30 秒、相机都关了、没有要盯的，停下，"
                        + "亮屏或再有要盯的时接着看");
                return;
            }
            if (!RESTING.compareAndSet(true, false)) {
                return;
            }
        }
        handler.postDelayed(TICK, isActive() ? TICK_ACTIVE_MS : TICK_IDLE_MS);
    }

    private static boolean restsNow() {
        boolean busy = isActive() || !CameraRounds.process().liveIds().isEmpty() || watchesThreadsBesidesMain();
        return StallRules.rests(com.kooo.evcam.screen.ScreenState.dark(),
                com.kooo.evcam.screen.ScreenState.darkForMs(), busy);
    }

    private static boolean watchesThreadsBesidesMain() {
        for (String name : LOOPERS.keySet()) {
            if (!"main".equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static void wake(String what) {
        if (!RESTING.compareAndSet(true, false)) {
            return;
        }
        Handler handler = watchHandler;
        if (handler != null) {
            handler.post(TICK);
        }
        com.kooo.evcam.blackbox.BlackBox.note("卡顿监测：" + (what == null ? "亮屏" : "要盯 " + what)
                + "，接着看");
    }

    private static boolean isActive() {
        if (MIRROR.isArmed()) {
            return true;
        }
        for (Heartbeat beat : ENCODER.values()) {
            if (beat.isArmed()) {
                return true;
            }
        }
        for (Heartbeat beat : WRITER.values()) {
            if (beat.isArmed()) {
                return true;
            }
        }
        return false;
    }

    private static void check(long now) {
        boolean active = isActive();

        for (LooperProbe probe : LOOPERS.values()) {
            noteLooperInBlackBox(probe, now);
            long blocked = probe.blockedMs(now);
            if (blocked > StallRules.LOOPER_STALL_MS && now - probe.lastLogMs >= LOOPER_LOG_GAP_MS) {
                probe.lastLogMs = now;
                Thread thread = probe.handler.getLooper().getThread();
                StringBuilder stack = new StringBuilder();
                appendStack(stack, thread, thread.getStackTrace());
                AppLog.w(TAG, "thread " + probe.name + " has not run a queued task for "
                        + blocked + "ms\n" + stack);
            }
            probe.poke(now);
        }

        boolean screenOn = isScreenOn();
        checkDisplay(now, screenOn);
        boolean mirrorWatched = MIRROR.isArmed() && screenOn
                && RearViewMirrorService.isWindowVisibleForStall();
        if (mirrorWatched && !mirrorWasWatched) {
            MIRROR.rebase(now, StallRules.ARM_GRACE_MS);
        }
        mirrorWasWatched = mirrorWatched;
        step("mirror", mirrorWatched, MIRROR.ageMs(now), StallRules.MIRROR_STALL_MS, now,
                "super mirror showed no new frame");

        for (Map.Entry<String, Heartbeat> entry : ENCODER.entrySet()) {
            Heartbeat beat = entry.getValue();
            step("recorder " + entry.getKey(), beat.isArmed(), beat.ageMs(now),
                    StallRules.ENCODER_STALL_MS, now, "recording received no camera frame");
        }

        for (Map.Entry<String, Heartbeat> entry : WRITER.entrySet()) {
            Heartbeat beat = entry.getValue();
            String task = beat.task();
            long busyMs = task == null ? 0L : Math.max(0L, beat.taskAgeMs(now));
            step("writer " + entry.getKey(), beat.isArmed(), busyMs,
                    StallRules.WRITER_STALL_MS, now, "recording writer stuck in " + task);
        }

        if (active && now - lastHealthMs >= HEALTH_INTERVAL_MS) {
            lastHealthMs = now;
            AppLog.i(TAG, health(now, screenOn));
        }
    }

    private static void step(String key, boolean watched, long ageMs, long thresholdMs,
                             long now, String what) {
        StallRules.State state = STATES.get(key);
        if (state == null) {
            state = new StallRules.State();
            STATES.put(key, state);
        }
        StallRules.Transition transition = StallRules.step(state, watched, ageMs, thresholdMs, now);
        if (transition == StallRules.Transition.STALLED) {
            String headline = "STALL " + key + ": " + what + " for " + ageMs + "ms";
            if (BUDGET.tryTake(now)) {
                SAVED.put(key, true);
                AppLog.w(TAG, headline + ", saving report");
                append(report(headline, now, STALL_TAIL_LINES, true));
            } else {
                SAVED.put(key, false);
                AppLog.w(TAG, headline + ", report limit reached, not saved");
            }
        } else if (transition == StallRules.Transition.RECOVERED) {
            long lasted = now - state.stalledSinceMs();
            String headline = (watched ? "RECOVER " : "END (no longer watched) ")
                    + key + " after " + lasted + "ms";
            AppLog.w(TAG, headline);
            if (Boolean.TRUE.equals(SAVED.get(key))) {
                append(report(headline, now, RECOVER_TAIL_LINES, false));
            }
        }
    }

    private static String health(long now, boolean screenOn) {
        StringBuilder sb = new StringBuilder("health");
        sb.append(" fg=").append(foreground).append(" screen=").append(screenOn ? "on" : "off");
        float mirrorRate = MIRROR.takeRate(now);
        sb.append(" | mirror ").append(MIRROR.isArmed() ? fps(mirrorRate) : "off");
        for (Map.Entry<String, Heartbeat> entry : new TreeMap<>(CAPTURE).entrySet()) {
            sb.append(" | cam ").append(entry.getKey()).append(' ')
                    .append(fps(entry.getValue().takeRate(now)));
            Trouble trouble = TROUBLE.get(entry.getKey());
            if (trouble != null) {
                long lost = trouble.lost.get();
                long failed = trouble.failed.get();
                if (lost != trouble.lostAtHealth || failed != trouble.failedAtHealth) {
                    sb.append(" lost+").append(lost - trouble.lostAtHealth)
                            .append(" failed+").append(failed - trouble.failedAtHealth);
                }
                trouble.lostAtHealth = lost;
                trouble.failedAtHealth = failed;
            }
        }
        for (Map.Entry<String, Heartbeat> entry : new TreeMap<>(ENCODER).entrySet()) {
            Heartbeat beat = entry.getValue();
            float rate = beat.takeRate(now);
            String slowest = beat.takeSlowestOp();
            if (beat.isArmed()) {
                sb.append(" | rec ").append(entry.getKey()).append(' ').append(fps(rate));
                if (slowest != null) {
                    sb.append(" slowest ").append(slowest);
                }
            }
        }
        for (Map.Entry<String, Heartbeat> entry : new TreeMap<>(WRITER).entrySet()) {
            Heartbeat beat = entry.getValue();
            float rate = beat.takeRate(now);
            String slowest = beat.takeSlowestOp();
            if (beat.isArmed()) {
                sb.append(" | write ").append(entry.getKey()).append(' ').append(fps(rate));
                if (slowest != null) {
                    sb.append(" slowest ").append(slowest);
                }
            }
        }
        sb.append(" | max lag");
        for (LooperProbe probe : sortedLoopers()) {
            sb.append(' ').append(probe.name).append('=').append(probe.takeMaxLag()).append("ms");
        }
        Runtime rt = Runtime.getRuntime();
        sb.append(" | heap ").append((rt.totalMemory() - rt.freeMemory()) / MB)
                .append('/').append(rt.maxMemory() / MB).append("MB");
        return sb.toString();
    }

    private static String report(String headline, long now, int tailLines, boolean full) {
        StringBuilder sb = new StringBuilder(64 * 1024);
        sb.append("===== ").append(headline).append(" | ")
                .append(wallClock(System.currentTimeMillis())).append(" =====\n");
        appendState(sb, now, full);
        sb.append("--- app log, last ").append(tailLines).append(" lines ---\n");
        for (String line : AppLog.tail(tailLines)) {
            sb.append(line).append('\n');
        }
        if (full) {
            sb.append("--- logcat, this process ---\n");
            appendLogcat(sb);
        }
        sb.append("===== end =====\n\n");
        return sb.toString();
    }

    private static void appendState(StringBuilder sb, long now, boolean withStacks) {
        Context ctx = appContext;
        sb.append("app ").append(ctx != null ? safe(() -> UpdateFlow.currentVersion(ctx)) : "?")
                .append(" mainWindowForeground=").append(foreground)
                .append(" screenOn=").append(!com.kooo.evcam.screen.ScreenState.dark())
                .append(" android=").append(isScreenOn() ? "on" : "off")
                .append(" uptime=").append(now).append("ms\n");
        sb.append(safe(RearViewMirrorService::describeForStall)).append('\n');
        sb.append(safe(com.kooo.evcam.zeekr.SideViewService::describeForStall)).append('\n');
        sb.append("signals: ").append(describeBeats(now)).append('\n');
        sb.append("threads: ").append(describeLoopers(now)).append('\n');
        sb.append("main screen surround preview: ")
                .append(safe(com.kooo.evcam.zeekr.FourLaneContainer::describeAttached)).append('\n');
        appendCameras(sb);
        sb.append("main window preview: ").append(safe(PreviewFrameRates::describe)).append('\n');
        appendMemory(sb, ctx);
        if (withStacks) {
            sb.append("--- thread stacks ---\n");
            appendThreads(sb);
        }
    }

    private static String describeBeats(long now) {
        StringBuilder sb = new StringBuilder();
        sb.append("mirror ").append(describeBeat(MIRROR, now, true));
        for (Map.Entry<String, Heartbeat> entry : new TreeMap<>(CAPTURE).entrySet()) {
            sb.append(" | capture results ").append(entry.getKey()).append(' ')
                    .append(describeBeat(entry.getValue(), now, false));
            Trouble trouble = TROUBLE.get(entry.getKey());
            if (trouble != null) {
                sb.append(", lost buffers ").append(trouble.lost.get())
                        .append(" (last on ").append(trouble.lastLostTarget).append(')')
                        .append(", failed captures ").append(trouble.failed.get())
                        .append(" (last reason ").append(trouble.lastFailReason).append(')');
            }
        }
        for (Map.Entry<String, Heartbeat> entry : new TreeMap<>(ENCODER).entrySet()) {
            sb.append(" | recorder ").append(entry.getKey()).append(' ')
                    .append(describeBeat(entry.getValue(), now, true));
        }
        for (Map.Entry<String, Heartbeat> entry : new TreeMap<>(WRITER).entrySet()) {
            sb.append(" | writer ").append(entry.getKey()).append(' ')
                    .append(describeBeat(entry.getValue(), now, true));
        }
        return sb.toString();
    }

    private static String describeBeat(Heartbeat beat, long now, boolean showWatch) {
        StringBuilder sb = new StringBuilder();
        if (showWatch) {
            sb.append(beat.isArmed() ? "[watched] " : "[not watched] ");
        }
        long age = beat.ageMs(now);
        if (beat.count() == 0) {
            sb.append("no frame yet");
        } else if (age < 0) {
            sb.append("waiting for first frame, ").append(beat.count()).append(" total");
        } else {
            sb.append("last ").append(age).append("ms ago, ").append(beat.count()).append(" total");
        }
        String task = beat.task();
        if (task != null) {
            sb.append(", busy with ").append(task).append(" for ").append(beat.taskAgeMs(now)).append("ms");
        }
        return sb.toString();
    }

    private static String describeLoopers(long now) {
        StringBuilder sb = new StringBuilder();
        for (LooperProbe probe : sortedLoopers()) {
            if (sb.length() > 0) {
                sb.append(" | ");
            }
            long blocked = probe.blockedMs(now);
            sb.append(probe.name)
                    .append(blocked >= LOOPER_SHOW_WAIT_MS ? " WAITING " + blocked + "ms" : " ok")
                    .append(" (max lag ").append(probe.maxLagMs).append("ms)");
        }
        return sb.length() == 0 ? "none watched" : sb.toString();
    }

    private static void appendCameras(StringBuilder sb) {
        List<SingleCamera> cameras;
        synchronized (CAMERAS) {
            cameras = new ArrayList<>(CAMERAS.keySet());
        }
        if (cameras.isEmpty()) {
            sb.append("cameras: none created\n");
            return;
        }
        for (SingleCamera camera : cameras) {
            sb.append(safe(camera::describeForStall)).append('\n');
        }
    }

    private static void appendMemory(StringBuilder sb, Context ctx) {
        Runtime rt = Runtime.getRuntime();
        sb.append("memory: java ").append((rt.totalMemory() - rt.freeMemory()) / MB)
                .append('/').append(rt.maxMemory() / MB).append("MB, native ")
                .append(Debug.getNativeHeapAllocatedSize() / MB).append("MB");
        if (ctx != null) {
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(info);
                    sb.append(", system available ").append(info.availMem / MB)
                            .append("MB low=").append(info.lowMemory);
                }
            } catch (Exception e) {
                sb.append(", system memory unavailable: ").append(e);
            }
            try {
                for (File dir : ctx.getExternalFilesDirs(null)) {
                    if (dir != null) {
                        StatFs fs = new StatFs(dir.getPath());
                        sb.append(" | free ").append(fs.getAvailableBytes() / MB)
                                .append("MB on ").append(dir.getPath());
                    }
                }
            } catch (Exception e) {
                sb.append(" | storage unavailable: ").append(e);
            }
        }
        sb.append('\n');
    }

    private static void appendThreads(StringBuilder sb) {
        Map<Thread, StackTraceElement[]> all = new HashMap<>(Thread.getAllStackTraces());
        int listedBySystem = all.size();
        for (LooperProbe probe : LOOPERS.values()) {
            Thread thread = probe.handler.getLooper().getThread();
            if (!all.containsKey(thread)) {
                all.put(thread, thread.getStackTrace());
            }
        }
        List<Thread> threads = new ArrayList<>(all.keySet());
        Collections.sort(threads, (a, b) -> a.getName().compareTo(b.getName()));
        int skipped = 0;
        for (Thread thread : threads) {
            if (isInteresting(thread)) {
                appendStack(sb, thread, all.get(thread));
            } else {
                skipped++;
            }
        }
        sb.append('(').append(skipped).append(" other threads not shown; the system listed ")
                .append(listedBySystem).append(")\n");
    }

    private static boolean isInteresting(Thread thread) {
        String name = thread.getName();
        return "main".equals(name) || name.startsWith("Camera-") || name.startsWith("Encoder-")
                || name.startsWith("CodecRecorder-") || name.startsWith("CameraRecording")
                || thread.getState() == Thread.State.BLOCKED;
    }

    private static void appendStack(StringBuilder sb, Thread thread, StackTraceElement[] stack) {
        sb.append('"').append(thread.getName()).append("\" ").append(thread.getState()).append('\n');
        if (stack == null) {
            return;
        }
        int shown = Math.min(stack.length, STACK_DEPTH);
        for (int i = 0; i < shown; i++) {
            sb.append("    at ").append(stack[i]).append('\n');
        }
        if (stack.length > shown) {
            sb.append("    ... ").append(stack.length - shown).append(" more\n");
        }
    }

    private static void appendLogcat(StringBuilder sb) {
        java.lang.Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{
                    "logcat", "-d", "-v", "time", "-t", String.valueOf(LOGCAT_LINES),
                    "--pid=" + Process.myPid()});
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!LogcatNoise.isNoise(line)) {
                        sb.append(LogcatNoise.clip(line)).append('\n');
                    }
                }
            }
        } catch (Exception e) {
            sb.append("(logcat unavailable: ").append(e).append(")\n");
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    private static void appendExitReasons(StringBuilder sb, Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            sb.append("(not available on this Android version)\n");
            return;
        }
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            List<ApplicationExitInfo> exits = am == null ? null
                    : am.getHistoricalProcessExitReasons(ctx.getPackageName(), 0, 8);
            if (exits == null || exits.isEmpty()) {
                sb.append("(none recorded)\n");
                return;
            }
            for (ApplicationExitInfo exit : exits) {
                sb.append(wallClock(exit.getTimestamp()))
                        .append(" pid=").append(exit.getPid())
                        .append(' ').append(exitReasonName(exit.getReason()))
                        .append(" status=").append(exit.getStatus())
                        .append(" importance=").append(exit.getImportance())
                        .append(" pss=").append(exit.getPss() / 1024).append("MB");
                if (exit.getDescription() != null) {
                    sb.append(" (").append(exit.getDescription()).append(')');
                }
                sb.append('\n');
            }
        } catch (Exception e) {
            sb.append("(unavailable: ").append(e).append(")\n");
        }
    }

    private static String exitReasonName(int reason) {
        switch (reason) {
            case ApplicationExitInfo.REASON_EXIT_SELF:
                return "EXIT_SELF";
            case ApplicationExitInfo.REASON_SIGNALED:
                return "SIGNALED";
            case ApplicationExitInfo.REASON_LOW_MEMORY:
                return "LOW_MEMORY";
            case ApplicationExitInfo.REASON_CRASH:
                return "CRASH";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:
                return "CRASH_NATIVE";
            case ApplicationExitInfo.REASON_ANR:
                return "ANR";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                return "INITIALIZATION_FAILURE";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE:
                return "PERMISSION_CHANGE";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                return "EXCESSIVE_RESOURCE_USAGE";
            case ApplicationExitInfo.REASON_USER_REQUESTED:
                return "USER_REQUESTED";
            case ApplicationExitInfo.REASON_USER_STOPPED:
                return "USER_STOPPED";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED:
                return "DEPENDENCY_DIED";
            case ApplicationExitInfo.REASON_OTHER:
                return "OTHER";
            default:
                return "UNKNOWN(" + reason + ")";
        }
    }

    private static void appendPreviousCrash(StringBuilder sb, Context ctx) {
        if (ctx == null) {
            sb.append("(no context)\n");
            return;
        }
        List<String> lines = AppLog.getPreviousSessionLogs(ctx);
        int at = -1;
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).contains("APPLICATION CRASH")) {
                at = i;
                break;
            }
        }
        if (at < 0) {
            sb.append("(none)\n");
            return;
        }
        for (int i = at; i < Math.min(lines.size(), at + 40); i++) {
            sb.append(lines.get(i)).append('\n');
        }
    }

    private static void append(String text) {
        Context ctx = appContext;
        if (ctx == null) {
            return;
        }
        synchronized (FILE_LOCK) {
            File dir = new File(ctx.getFilesDir(), DIR);
            if (!dir.isDirectory() && !dir.mkdirs()) {
                AppLog.w(TAG, "cannot create " + dir);
                return;
            }
            File current = new File(dir, FILE);
            if (current.length() > FILE_LIMIT_BYTES) {
                File old = new File(dir, OLD_FILE);
                if (old.exists() && !old.delete()) {
                    AppLog.w(TAG, "cannot delete " + old);
                }
                if (!current.renameTo(old)) {
                    AppLog.w(TAG, "cannot rotate " + current);
                }
            }
            try (Writer writer = new OutputStreamWriter(
                    new FileOutputStream(current, true), StandardCharsets.UTF_8)) {
                writer.write(text);
            } catch (IOException e) {
                AppLog.w(TAG, "cannot write report: " + e.getMessage());
            }
        }
    }

    private static String readReports(Context ctx) {
        if (ctx == null) {
            return "";
        }
        File dir = new File(ctx.getFilesDir(), DIR);
        StringBuilder sb = new StringBuilder();
        synchronized (FILE_LOCK) {
            for (String name : new String[]{OLD_FILE, FILE}) {
                File file = new File(dir, name);
                if (!file.isFile()) {
                    continue;
                }
                try {
                    sb.append(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    sb.append("(cannot read ").append(name).append(": ").append(e.getMessage()).append(")\n");
                }
            }
        }
        return sb.toString();
    }

    static String fitReports(String saved, int keep, int maxChars) {
        List<String> groups = new ArrayList<>();
        StringBuilder current = null;
        String[] lines = saved.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i == lines.length - 1 && line.isEmpty()) {
                break;
            }
            boolean header = line.startsWith("===== ") && !line.startsWith("===== end");
            if (current == null || header && line.startsWith("===== STALL ")) {
                if (current != null && current.length() > 0) {
                    groups.add(current.toString());
                }
                current = new StringBuilder();
            }
            current.append(line).append('\n');
        }
        if (current != null && current.toString().trim().length() > 0) {
            groups.add(current.toString());
        }
        int dropped = Math.max(0, groups.size() - keep);
        List<String> kept = groups.subList(dropped, groups.size());
        StringBuilder sb = new StringBuilder();
        if (dropped > 0) {
            sb.append("(").append(dropped).append(" older reports not shown; the newest ").append(kept.size())
                    .append(" follow)\n");
        }
        int total = 0;
        for (String group : kept) {
            total += group.length();
        }
        int budget = kept.isEmpty() ? maxChars : Math.max(1, maxChars / kept.size());
        for (String group : kept) {
            sb.append(total <= maxChars || group.length() <= budget ? group : clipMiddle(group, budget));
        }
        return sb.toString();
    }

    private static String clipMiddle(String text, int budget) {
        int headEnd = text.lastIndexOf('\n', Math.max(0, budget * 2 / 3));
        int tailStart = text.indexOf('\n', Math.max(0, text.length() - budget / 3));
        if (headEnd < 0 || tailStart < 0 || tailStart <= headEnd) {
            return text.substring(0, Math.min(text.length(), budget)) + "\n(... report cut ...)\n";
        }
        return text.substring(0, headEnd + 1) + "(... " + (tailStart - headEnd - 1)
                + " characters cut from the middle of this report ...)" + text.substring(tailStart);
    }

    private static Trouble trouble(String cameraId) {
        return TROUBLE.computeIfAbsent(String.valueOf(cameraId), key -> new Trouble());
    }

    private static void maybeLogTrouble(Trouble trouble, String cameraId) {
        long now = now();
        if (now - trouble.lastLogMs < TROUBLE_LOG_GAP_MS) {
            return;
        }
        trouble.lastLogMs = now;
        AppLog.w(TAG, "camera " + cameraId + ": lost buffers " + trouble.lost.get()
                + " (last on " + trouble.lastLostTarget + "), failed captures " + trouble.failed.get()
                + " (last reason " + trouble.lastFailReason + ")");
    }

    private static final long LOOPER_BLACKBOX_MS = 2000L;

    private static void noteLooperInBlackBox(LooperProbe probe, long now) {
        if (probe.stuckSinceMs != 0L && !probe.pending) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("线程 " + probe.name + " 恢复，卡了 "
                    + probe.lastLagMs + "ms");
            probe.stuckSinceMs = 0L;
            return;
        }
        long blocked = probe.blockedMs(now);
        if (probe.stuckSinceMs == 0L && blocked >= LOOPER_BLACKBOX_MS) {
            probe.stuckSinceMs = probe.postedAtMs;
            Thread thread = probe.handler.getLooper().getThread();
            com.kooo.evcam.blackbox.BlackBox.noteImportant("线程 " + probe.name + " 卡住 " + blocked
                    + "ms 还没恢复，正在：" + whereStuck(thread.getStackTrace()));
        }
    }

    static String whereStuck(StackTraceElement[] stack) {
        if (stack == null || stack.length == 0) {
            return "?";
        }
        StringBuilder sb = new StringBuilder();
        int top = Math.min(3, stack.length);
        for (int i = 0; i < top; i++) {
            if (i > 0) {
                sb.append(" <- ");
            }
            sb.append(shortFrame(stack[i]));
        }
        int last = top - 1;
        for (int i = top; i < stack.length; i++) {
            if (stack[i].getClassName().startsWith("com.kooo.")) {
                sb.append(i == last + 1 ? " <- " : " ... ").append(shortFrame(stack[i]));
                last = i;
            }
        }
        return sb.toString();
    }

    private static String shortFrame(StackTraceElement frame) {
        String cls = frame.getClassName();
        return cls.substring(cls.lastIndexOf('.') + 1) + "." + frame.getMethodName();
    }

    private static final long DISPLAY_STALL_MS = 2000L;
    private static volatile boolean frameRequestQueued;
    private static volatile long frameRequestedAtMs;
    private static volatile long displayStuckSinceMs;

    private static final android.view.Choreographer.FrameCallback FRAME = frameTimeNanos -> {
        long since = displayStuckSinceMs;
        if (since != 0L) {
            displayStuckSinceMs = 0L;
            com.kooo.evcam.blackbox.BlackBox.noteImportant("显示恢复：停了 " + (now() - since) + "ms");
        }
        frameRequestedAtMs = 0L;
    };

    private static final Runnable REQUEST_FRAME = () -> {
        frameRequestQueued = false;
        frameRequestedAtMs = now();
        android.view.Choreographer.getInstance().postFrameCallback(FRAME);
    };

    private static void checkDisplay(long now, boolean screenOn) {
        Handler main = mainHandler;
        if (main == null) {
            return;
        }
        if (!screenOn) {
            long since = displayStuckSinceMs;
            if (since != 0L) {
                displayStuckSinceMs = 0L;
                com.kooo.evcam.blackbox.BlackBox.noteImportant("显示卡住那一段随息屏结束（卡了 "
                        + (now - since) + "ms）");
            }
            frameRequestedAtMs = 0L;
            return;
        }
        if (frameRequestQueued) {
            return;
        }
        long requested = frameRequestedAtMs;
        if (requested == 0L) {
            frameRequestQueued = true;
            if (!main.post(REQUEST_FRAME)) {
                frameRequestQueued = false;
            }
            return;
        }
        long waited = now - requested;
        if (waited >= DISPLAY_STALL_MS && displayStuckSinceMs == 0L) {
            LooperProbe mainProbe = LOOPERS.get("main");
            if (mainProbe == null || mainProbe.blockedMs(now) < StallRules.LOOPER_STALL_MS) {
                displayStuckSinceMs = requested;
                com.kooo.evcam.blackbox.BlackBox.noteImportant("显示卡住：亮屏 " + waited
                        + "ms 没有新的一帧，主线程正常");
            }
        }
    }

    private static List<LooperProbe> sortedLoopers() {
        List<LooperProbe> list = new ArrayList<>(LOOPERS.values());
        Collections.sort(list, (a, b) -> a.name.compareTo(b.name));
        return list;
    }

    private static boolean isScreenOn() {
        Context ctx = appContext;
        if (ctx == null) {
            return true;
        }
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isInteractive();
    }

    private static String fps(float rate) {
        return rate < 0 ? "n/a" : String.format(Locale.US, "%.1ffps", rate);
    }

    private static String wallClock(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date(millis));
    }

    private static String safe(Supplier<String> supplier) {
        try {
            return supplier.get();
        } catch (Exception e) {
            return "(unavailable: " + e + ")";
        }
    }

    private static final class Trouble {
        final AtomicLong lost = new AtomicLong();
        final AtomicLong failed = new AtomicLong();
        volatile String lastLostTarget = "-";
        volatile int lastFailReason = -1;
        volatile long lastLogMs = Long.MIN_VALUE / 2;
        long lostAtHealth;
        long failedAtHealth;
    }

    private static final class LooperProbe implements Runnable {
        final String name;
        final Handler handler;
        volatile boolean pending;
        volatile long postedAtMs;
        volatile long maxLagMs;
        volatile long lastLagMs;
        long lastLogMs = Long.MIN_VALUE / 2;
        long stuckSinceMs;

        LooperProbe(String name, Handler handler) {
            this.name = name;
            this.handler = handler;
        }

        @Override
        public void run() {
            long lag = now() - postedAtMs;
            lastLagMs = lag;
            if (lag > maxLagMs) {
                maxLagMs = lag;
            }
            pending = false;
        }

        void poke(long nowMs) {
            if (pending) {
                return;
            }
            postedAtMs = nowMs;
            pending = true;
            if (!handler.post(this)) {
                pending = false;
            }
        }

        long blockedMs(long nowMs) {
            return pending ? nowMs - postedAtMs : 0L;
        }

        long takeMaxLag() {
            long value = maxLagMs;
            maxLagMs = 0L;
            return value;
        }
    }
}
