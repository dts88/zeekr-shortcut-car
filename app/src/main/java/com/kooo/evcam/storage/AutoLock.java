/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.storage;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.camera.StoragePlan;
import com.kooo.evcam.profile.RecordSpecs;
import com.kooo.evcam.settings.Languages;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class AutoLock implements Telemetry.Listener {

    private static final String TAG = "AutoLock";
    private static final String USER = "auto-lock";
    private static final long TOAST_GAP_MS = 4_000L;
    static final long HAZARD_TICK_MS = 30_000L;
    private static final int ROUND_HAZARD_ON = -2;
    private static final int ROUND_HAZARD_ONGOING = -1;

    private enum Source {
        FLASH,
        HAZARD,
        BUTTON;

        boolean enabled(Context context) {
            switch (this) {
                case FLASH:
                    return flashEnabled(context);
                case HAZARD:
                    return hazardEnabled(context);
                default:
                    return FootageLocks.enabled(context);
            }
        }
    }

    private static final AutoLock INSTANCE = new AutoLock();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Handler worker;

    private Context app;
    private boolean watching;
    private Boolean lastFlash;
    private Boolean lastHazard;
    private long hazardSinceMs;
    private final Runnable hazardTick = this::hazardTick;
    private long lastToastAt;

    private Map<String, Long> segmentMs = new HashMap<>();

    private AutoLock() {
        HandlerThread thread = new HandlerThread("AutoLock");
        thread.start();
        worker = new Handler(thread.getLooper());
    }

    public static AutoLock get() {
        return INSTANCE;
    }

    public static boolean flashEnabled(Context context) {
        return FootageLocks.enabled(context) && new AppConfig(context).isFlashLockEnabled();
    }

    public static boolean hazardEnabled(Context context) {
        return FootageLocks.enabled(context) && new AppConfig(context).isHazardLockEnabled();
    }

    public void recordingStarted(Context context) {
        final Context appContext = context.getApplicationContext();
        worker.post(() -> segmentMs = segmentLengths(appContext));
        main.post(() -> {
            app = appContext;
            update();
        });
    }

    public void recordingStopped() {
        main.post(this::update);
    }

    private boolean recording() {
        return app != null && CameraKeeper.get(app).isRecording();
    }

    public void settingsChanged(Context context) {
        if (context == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        main.post(() -> {
            if (app == null) {
                app = appContext;
            }
            update();
        });
    }

    private void update() {
        boolean want = recording() && (flashEnabled(app) || hazardEnabled(app));
        if (hazardSinceMs > 0 && (!want || !hazardEnabled(app))) {
            hazardOff(System.currentTimeMillis());
        }
        if (want == watching) {
            return;
        }
        watching = want;
        Telemetry telemetry = Telemetry.get();
        if (want) {
            Readings now = telemetry.readings();
            lastFlash = now.bool(Signal.HIGH_BEAM_FLASH);
            lastHazard = hazardOn(now);
            telemetry.addListener(this);
            telemetry.acquire(app, USER);
            BlackBox.note("车机信号自动锁定：录像期间看闪远光、双闪信号");
        } else {
            telemetry.removeListener(this);
            telemetry.release(USER);
            lastFlash = null;
            lastHazard = null;
            BlackBox.note("车机信号自动锁定：不再看闪远光、双闪信号（" + (recording() ? "开关关了" : "录像停了") + "）");
        }
    }

    private static Boolean hazardOn(Readings readings) {
        Integer indicator = readings.code(Signal.INDICATOR);
        return indicator == null ? null : indicator == 3;
    }

    @Override
    public void onReadingsChanged(Readings readings) {
        if (!watching) {
            return;
        }
        long now = System.currentTimeMillis();
        Boolean flash = readings.bool(Signal.HIGH_BEAM_FLASH);
        boolean rising = Boolean.TRUE.equals(flash) && !Boolean.TRUE.equals(lastFlash);
        lastFlash = flash;
        if (rising && flashEnabled(app)) {
            lockAround(app, now, Source.FLASH);
        }
        Boolean hazard = hazardOn(readings);
        if (Boolean.TRUE.equals(hazard) && !Boolean.TRUE.equals(lastHazard) && hazardEnabled(app)) {
            hazardOnAt(now);
        } else if (Boolean.FALSE.equals(hazard) && hazardSinceMs > 0) {
            hazardOff(now);
        }
        if (hazard != null) {
            lastHazard = hazard;
        }
    }

    public void lockNow(Context context) {
        final long momentMs = System.currentTimeMillis();
        final Context appContext = context.getApplicationContext();
        main.post(() -> {
            if (!CameraKeeper.get(appContext).isRecording()) {
                BlackBox.note("悬浮按钮锁定：没在录，不锁");
                toast(appContext, R.string.msg_footage_nothing_here);
            } else if (!FootageLocks.enabled(appContext)) {
                BlackBox.note("悬浮按钮锁定：「锁定影像」关着，不锁");
                toast(appContext, R.string.msg_footage_lock_needs_setting);
            } else {
                lockAround(appContext, momentMs, Source.BUTTON);
            }
        });
    }

    private void lockAround(Context context, long momentMs, Source source) {
        lockWindow(context, LockWindow.around(momentMs), momentMs, source,
                source == Source.FLASH ? R.string.msg_flash_locked : 0);
    }

    private void lockWindow(Context context, LockWindow window, long nowMs, Source source, int toast) {
        final Reply reply = source == Source.BUTTON ? new Reply(context) : null;
        worker.post(() -> pass(context, window, 0, source, reply, toast));
        worker.postDelayed(() -> pass(context, window, 1, source, reply, 0),
                Math.max(0L, window.endMs - nowMs) + LockWindow.SECOND_PASS_DELAY_MS);
    }

    private void hazardOnAt(long nowMs) {
        hazardSinceMs = nowMs;
        final Context context = app;
        final LockWindow window = LockWindow.hazard(nowMs, nowMs);
        worker.post(() -> pass(context, window, ROUND_HAZARD_ON, Source.HAZARD, null, R.string.msg_hazard_locked));
        main.removeCallbacks(hazardTick);
        main.postDelayed(hazardTick, HAZARD_TICK_MS);
    }

    private void hazardTick() {
        if (hazardSinceMs <= 0 || app == null) {
            return;
        }
        final Context context = app;
        final LockWindow window = LockWindow.hazard(hazardSinceMs, System.currentTimeMillis());
        worker.post(() -> pass(context, window, ROUND_HAZARD_ONGOING, Source.HAZARD, null, 0));
        main.postDelayed(hazardTick, HAZARD_TICK_MS);
    }

    private void hazardOff(long nowMs) {
        main.removeCallbacks(hazardTick);
        long since = hazardSinceMs;
        hazardSinceMs = 0;
        if (since > 0 && app != null) {
            lockWindow(app, LockWindow.hazard(since, nowMs), nowMs, Source.HAZARD, 0);
        }
    }

    private void pass(Context context, LockWindow window, int round, Source source, Reply reply, int toast) {
        if (!source.enabled(context)) {
            BlackBox.noteImportant((source == Source.FLASH ? "闪远光自动锁定" : source == Source.HAZARD ? "双闪自动锁定" : "悬浮按钮锁定")
                    + (round == ROUND_HAZARD_ON ? "（双闪亮起）" : round == ROUND_HAZARD_ONGOING ? "（双闪中）"
                            : round == 0 ? (source == Source.HAZARD ? "（双闪关闭）" : "（当时）") : "（补锁）")
                    + " " + describe(window) + "：开关已关，不锁");
            return;
        }
        Map<File, Set<String>> byListDir = scan(context);
        Set<String> all = new HashSet<>();
        for (Set<String> names : byListDir.values()) {
            all.addAll(names);
        }
        Set<String> hit = window.overlapping(all, segmentMs, longest(segmentMs));
        List<String> locking = new ArrayList<>();
        int alreadyLocked = 0;
        boolean found = false;
        Map<File, Set<String>> toLock = new LinkedHashMap<>();
        for (Map.Entry<File, Set<String>> entry : byListDir.entrySet()) {
            Set<String> names = new TreeSet<>(entry.getValue());
            names.retainAll(hit);
            if (names.isEmpty()) {
                continue;
            }
            found = true;
            Set<String> listed = FootageLocks.read(entry.getKey());
            if (listed != null) {
                int before = names.size();
                names.removeAll(listed);
                alreadyLocked += before - names.size();
            }
            if (!names.isEmpty()) {
                locking.addAll(names);
                toLock.put(entry.getKey(), names);
            }
        }
        FootageLocks.Result result = reply != null ? reply.after(round, found, toLock.size())
                : toast != 0 ? toastWhenLocked(toast) : null;
        for (Map.Entry<File, Set<String>> entry : toLock.entrySet()) {
            FootageLocks.set(entry.getKey(), entry.getValue(), true, result);
        }
        boolean log = round != ROUND_HAZARD_ONGOING || !locking.isEmpty();
        if (log) {
            BlackBox.noteImportant((source == Source.FLASH ? "闪远光自动锁定" : source == Source.HAZARD ? "双闪自动锁定" : "悬浮按钮锁定")
                    + (round == ROUND_HAZARD_ON ? "（双闪亮起）" : round == ROUND_HAZARD_ONGOING ? "（双闪中）"
                            : round == 0 ? (source == Source.HAZARD ? "（双闪关闭）" : "（当时）") : "（补锁）")
                    + " " + describe(window)
                    + "：" + (locking.isEmpty() ? "没有新的要锁" : "锁上 " + locking.size() + " 个 " + locking)
                    + (alreadyLocked > 0 ? "，已经锁着 " + alreadyLocked + " 个" : "")
                    + (hit.isEmpty() ? "（盘上没有这段时间的录像）" : ""));
        }
    }

    private FootageLocks.Result toastWhenLocked(int message) {
        return ok -> {
            if (ok) {
                toastLocked(message);
            }
        };
    }

    private void toastLocked(int message) {
        Context context = app;
        long now = SystemClock.uptimeMillis();
        if (context == null || (lastToastAt > 0 && now - lastToastAt < TOAST_GAP_MS)) {
            return;
        }
        lastToastAt = now;
        Toast.makeText(context, Languages.localized(context).getString(message), Toast.LENGTH_SHORT).show();
    }

    private final class Reply {
        private final Context context;
        private boolean claimed;

        Reply(Context context) {
            this.context = context;
        }

        FootageLocks.Result after(int round, boolean found, int lists) {
            if (claimed) {
                return null;
            }
            if (!found) {
                if (round == 1) {
                    claimed = true;
                    main.post(() -> toast(context, R.string.msg_footage_nothing_here));
                }
                return null;
            }
            claimed = true;
            if (lists == 0) {
                main.post(() -> toast(context, R.string.msg_footage_locked_around));
                return null;
            }
            final int[] left = {lists};
            final boolean[] failed = {false};
            return ok -> {
                failed[0] |= !ok;
                if (--left[0] == 0) {
                    toast(context, failed[0] ? R.string.msg_footage_lock_failed : R.string.msg_footage_locked_around);
                }
            };
        }
    }

    private static void toast(Context context, int message) {
        Toast.makeText(context, Languages.localized(context).getString(message),
                message == R.string.msg_footage_lock_failed ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
    }

    private static Map<File, Set<String>> scan(Context context) {
        Map<File, Set<String>> byListDir = new LinkedHashMap<>();
        File video = StorageHelper.getVideoDir(context);
        File actual = StorageHelper.lastRecordingDir();
        collect(byListDir, video, video);
        if (actual != null) {
            collect(byListDir, actual, actual);
        }
        return byListDir;
    }

    private static void collect(Map<File, Set<String>> out, File dir, File listDir) {
        Set<String> names = ownClips(dir);
        if (names.isEmpty()) {
            return;
        }
        File key = listDir.getAbsoluteFile();
        Set<String> set = out.get(key);
        if (set == null) {
            set = new TreeSet<>();
            out.put(key, set);
        }
        set.addAll(names);
    }

    private static Set<String> ownClips(File dir) {
        Set<String> out = new TreeSet<>();
        String[] names = dir == null ? null : dir.list();
        if (names != null) {
            for (String name : names) {
                if (StoragePlan.isOwnClip(name)) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    private static Map<String, Long> segmentLengths(Context context) {
        Map<String, Long> out = new HashMap<>();
        for (String key : RecordSpecs.enabledCameraKeys(context)) {
            out.put(CameraSlots.suffixFor(key),
                    RecordSpecs.segmentMs(RecordSpecs.forCameraKey(context, key).segmentMinutes));
        }
        AppLog.d(TAG, "segment lengths " + out);
        return out;
    }

    private static long longest(Map<String, Long> lengths) {
        long longest = RecordSpecs.segmentMs(RecordSpecs.DEFAULT_SEGMENT_MINUTES);
        for (Long ms : lengths.values()) {
            if (ms != null && ms > longest) {
                longest = ms;
            }
        }
        return longest;
    }

    private static String describe(LockWindow window) {
        SimpleDateFormat format = new SimpleDateFormat("HH:mm:ss", Locale.US);
        return format.format(new Date(window.startMs)) + "-" + format.format(new Date(window.endMs));
    }
}
