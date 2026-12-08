/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.blackbox.BlackBox;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class CameraHolderSuspects {

    private static final String TAG = "CameraHolderSuspects";

    static final long BEFORE_MS = 10_000L;
    static final long AFTER_MS = 3_000L;
    static final long QUERY_DELAY_MS = AFTER_MS + 2_000L;
    static final int MAX_LISTED = 6;
    static final long NO_ACCESS_NOTE_MS = 30 * 60 * 1000L;
    static final int MAX_PACKAGES_PER_CAMERA = 32;
    static final int MAX_CAMERAS = 8;

    static final int FGS_START = 0;
    static final int FGS_STOP = 1;
    static final int TO_FOREGROUND = 2;
    static final int TO_BACKGROUND = 3;

    private static final Object LOCK = new Object();
    private static volatile Context appContext;
    private static Handler worker;
    private static long lastNoAccessNoteAt = -1;
    private static final Map<String, Tally> TALLY = new TreeMap<>();

    private CameraHolderSuspects() {
    }

    static final class Event {
        final String pkg;
        final int type;
        final long atMs;

        Event(String pkg, int type, long atMs) {
            this.pkg = pkg;
            this.type = type;
            this.atMs = atMs;
        }
    }

    static final class Suspect {
        final String pkg;
        final int kind;
        final long offsetMs;

        Suspect(String pkg, int kind, long offsetMs) {
            this.pkg = pkg;
            this.kind = kind;
            this.offsetMs = offsetMs;
        }
    }

    static int kindOf(int usageEventType) {
        switch (usageEventType) {
            case UsageEvents.Event.FOREGROUND_SERVICE_START:
                return FGS_START;
            case UsageEvents.Event.FOREGROUND_SERVICE_STOP:
                return FGS_STOP;
            case UsageEvents.Event.ACTIVITY_RESUMED:
                return TO_FOREGROUND;
            case UsageEvents.Event.ACTIVITY_PAUSED:
                return TO_BACKGROUND;
            default:
                return -1;
        }
    }

    static List<Suspect> find(List<Event> events, long atMs, String ownPackage) {
        Map<String, Suspect> closest = new LinkedHashMap<>();
        for (Event e : events) {
            int kind = kindOf(e.type);
            if (kind < 0 || e.pkg == null || e.pkg.equals(ownPackage)) {
                continue;
            }
            long offset = e.atMs - atMs;
            if (offset < -BEFORE_MS || offset > AFTER_MS) {
                continue;
            }
            String key = e.pkg + '\n' + kind;
            Suspect old = closest.get(key);
            if (old == null || Math.abs(offset) < Math.abs(old.offsetMs)) {
                closest.put(key, new Suspect(e.pkg, kind, offset));
            }
        }
        List<Suspect> out = new ArrayList<>(closest.values());
        Collections.sort(out, (a, b) -> {
            int byDistance = Long.compare(Math.abs(a.offsetMs), Math.abs(b.offsetMs));
            if (byDistance != 0) {
                return byDistance;
            }
            int byTime = Long.compare(a.offsetMs, b.offsetMs);
            if (byTime != 0) {
                return byTime;
            }
            int byPackage = a.pkg.compareTo(b.pkg);
            return byPackage != 0 ? byPackage : Integer.compare(a.kind, b.kind);
        });
        return out;
    }

    static String describe(List<Suspect> suspects, String... kindNames) {
        StringBuilder sb = new StringBuilder();
        int listed = Math.min(suspects.size(), MAX_LISTED);
        for (int i = 0; i < listed; i++) {
            Suspect s = suspects.get(i);
            if (i > 0) {
                sb.append('；');
            }
            sb.append(s.pkg).append(' ').append(kindNames[s.kind]).append(' ').append(seconds(s.offsetMs));
        }
        if (suspects.size() > listed) {
            sb.append("；…+").append(suspects.size() - listed);
        }
        return sb.toString();
    }

    static String seconds(long offsetMs) {
        return String.format(Locale.US, "%+.1f s", offsetMs / 1000.0);
    }

    public static final class Tally {
        private int lookups;
        private int dropped;
        private final Map<String, Integer> packages = new HashMap<>();

        void add(List<Suspect> found) {
            lookups++;
            Set<String> seen = new LinkedHashSet<>();
            for (Suspect s : found) {
                seen.add(s.pkg);
            }
            for (String pkg : seen) {
                Integer n = packages.get(pkg);
                if (n != null) {
                    packages.put(pkg, n + 1);
                } else if (packages.size() < MAX_PACKAGES_PER_CAMERA) {
                    packages.put(pkg, 1);
                } else {
                    dropped++;
                }
            }
        }

        Tally copy() {
            Tally c = new Tally();
            c.lookups = lookups;
            c.dropped = dropped;
            c.packages.putAll(packages);
            return c;
        }

        public int lookups() {
            return lookups;
        }

        public int dropped() {
            return dropped;
        }

        public List<Map.Entry<String, Integer>> ranked() {
            List<Map.Entry<String, Integer>> out = new ArrayList<>(packages.entrySet());
            Collections.sort(out, (a, b) -> {
                int byCount = Integer.compare(b.getValue(), a.getValue());
                return byCount != 0 ? byCount : a.getKey().compareTo(b.getKey());
            });
            return out;
        }
    }

    static void attach(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
    }

    public static boolean isEnabled(Context context) {
        try {
            return context != null && new AppConfig(context).isCameraHolderSuspectsEnabled();
        } catch (Throwable t) {
            AppLog.w(TAG, "read switch: " + t);
            return false;
        }
    }

    public static boolean hasUsageAccess(Context context) {
        try {
            AppOpsManager appOps = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) {
                return false;
            }
            int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), context.getPackageName());
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS)
                        == PackageManager.PERMISSION_GRANTED;
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }

    static void lookAround(String cameraId, boolean taken) {
        lookAround(cameraId, taken, System.currentTimeMillis());
    }

    static void lookAround(String cameraId, boolean taken, long atMs) {
        Context app = appContext;
        if (app == null || !isEnabled(app)) {
            return;
        }
        try {
            worker().postDelayed(() -> {
                try {
                    report(app, cameraId, taken, atMs);
                } catch (Throwable t) {
                    AppLog.w(TAG, "report: " + t);
                }
            }, QUERY_DELAY_MS);
        } catch (Throwable t) {
            AppLog.w(TAG, "schedule: " + t);
        }
    }

    private static Handler worker() {
        synchronized (LOCK) {
            if (worker == null) {
                HandlerThread thread = new HandlerThread(TAG, Process.THREAD_PRIORITY_BACKGROUND);
                thread.start();
                worker = new Handler(thread.getLooper());
            }
            return worker;
        }
    }

    private static void report(Context app, String cameraId, boolean taken, long atMs) {
        boolean granted = hasUsageAccess(app);
        if (granted) {
            lastNoAccessNoteAt = -1;
        } else {
            long now = SystemClock.elapsedRealtime();
            if (lastNoAccessNoteAt >= 0 && now - lastNoAccessNoteAt < NO_ACCESS_NOTE_MS) {
                return;
            }
            lastNoAccessNoteAt = now;
        }
        List<Suspect> found = Collections.emptyList();
        String failure = null;
        if (granted) {
            try {
                found = find(query(app, atMs - BEFORE_MS, atMs + AFTER_MS + 1), atMs, app.getPackageName());
                tally(cameraId, found);
            } catch (Throwable t) {
                AppLog.w(TAG, "queryEvents: " + t);
                failure = t.getClass().getSimpleName();
            }
        }
        BlackBox.noteImportant("争用：" + clock(atMs) + (taken ? " 占用" : " 放开") + "相机 " + cameraId
                + " 的嫌疑应用（不是定论）："
                + (!granted ? "查不到（未授权使用情况访问，" + (NO_ACCESS_NOTE_MS / 60_000L) + " 分钟内不再提示）"
                : failure != null ? "查询失败（" + failure + "）"
                : found.isEmpty() ? "这段时间没有别的应用启动或停止前台服务、切换前后台"
                : describe(found, "前台服务启动", "前台服务停止", "切到前台", "切到后台")));
    }

    private static List<Event> query(Context app, long beginMs, long endMs) {
        List<Event> out = new ArrayList<>();
        UsageStatsManager usm = (UsageStatsManager) app.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) {
            return out;
        }
        UsageEvents events = usm.queryEvents(beginMs, endMs);
        if (events == null) {
            return out;
        }
        UsageEvents.Event e = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            if (kindOf(e.getEventType()) >= 0) {
                out.add(new Event(e.getPackageName(), e.getEventType(), e.getTimeStamp()));
            }
        }
        return out;
    }

    private static void tally(String cameraId, List<Suspect> found) {
        synchronized (LOCK) {
            Tally tally = TALLY.get(cameraId);
            if (tally == null) {
                if (TALLY.size() >= MAX_CAMERAS) {
                    return;
                }
                tally = new Tally();
                TALLY.put(cameraId, tally);
            }
            tally.add(found);
        }
    }

    public static Map<String, Tally> tally() {
        Map<String, Tally> out = new TreeMap<>();
        synchronized (LOCK) {
            for (Map.Entry<String, Tally> e : TALLY.entrySet()) {
                out.put(e.getKey(), e.getValue().copy());
            }
        }
        return out;
    }

    private static String clock(long wallMs) {
        return new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(wallMs));
    }
}
