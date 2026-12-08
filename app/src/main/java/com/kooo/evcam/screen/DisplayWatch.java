/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.blackbox.ChangeTracker;

import java.util.Map;
import java.util.TreeMap;

public final class DisplayWatch {

    private static final String TAG = "DisplayWatch";
    private static final int MAX_LINES_PER_WINDOW = 8;
    private static final long WINDOW_MS = 5 * 60_000L;
    private static final String REMOVED = "REMOVED";
    private static final String SHOWN = "displays";

    private static boolean installed;
    private static volatile DisplayManager displays;
    private static volatile PowerManager power;
    private static volatile Handler watch;

    private static final ChangeTracker STATES = new ChangeTracker(MAX_LINES_PER_WINDOW, WINDOW_MS);
    private static final Map<Integer, String> NAMES = new TreeMap<>();
    private static long drainAtMs = -1;
    private static final Runnable DRAIN = DisplayWatch::drainNow;

    private DisplayWatch() {
    }

    static synchronized void install(Context context) {
        if (installed || context == null) {
            return;
        }
        installed = true;
        try {
            power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            final DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            if (dm == null) {
                AppLog.w(TAG, "no DisplayManager, display states not logged");
                return;
            }
            displays = dm;
            HandlerThread thread = new HandlerThread("DisplayWatch");
            thread.start();
            final Handler h = new Handler(thread.getLooper());
            watch = h;
            h.post(() -> start(dm, h));
        } catch (RuntimeException e) {
            AppLog.w(TAG, "install failed: " + e);
        }
    }

    private static void start(DisplayManager dm, Handler h) {
        try {
            dm.registerDisplayListener(LISTENER, h);
            StringBuilder all = new StringBuilder();
            for (Display d : dm.getDisplays()) {
                int id = d.getDisplayId();
                String state = stateName(d.getState());
                NAMES.put(id, d.getName());
                STATES.seed(key(id), state);
                append(all, label(id, d.getName()) + state);
            }
            STATES.seed(SHOWN, shown());
            BlackBox.note("显示屏起点：" + all + "；可交互=" + (interactiveNow() ? "是" : "否"));
        } catch (RuntimeException e) {
            AppLog.w(TAG, "start failed: " + e);
        }
    }

    public static String describeNow() {
        DisplayManager dm = displays;
        if (dm == null) {
            return ChangeTracker.UNKNOWN;
        }
        try {
            StringBuilder all = new StringBuilder();
            for (Display d : dm.getDisplays()) {
                append(all, label(d.getDisplayId(), d.getName()) + stateName(d.getState()));
            }
            return all.toString();
        } catch (RuntimeException e) {
            return ChangeTracker.UNKNOWN;
        }
    }

    public static boolean interactiveNow() {
        PowerManager pm = power;
        try {
            return pm == null || pm.isInteractive();
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static String stateName(int state) {
        switch (state) {
            case Display.STATE_UNKNOWN: return "UNKNOWN";
            case Display.STATE_OFF: return "OFF";
            case Display.STATE_ON: return "ON";
            case Display.STATE_DOZE: return "DOZE";
            case Display.STATE_DOZE_SUSPEND: return "DOZE_SUSPEND";
            case Display.STATE_VR: return "VR";
            case Display.STATE_ON_SUSPEND: return "ON_SUSPEND";
            default: return "STATE_" + state;
        }
    }

    private static final DisplayManager.DisplayListener LISTENER = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int displayId) {
            seen(displayId);
        }

        @Override
        public void onDisplayRemoved(int displayId) {
            gone(displayId);
        }

        @Override
        public void onDisplayChanged(int displayId) {
            seen(displayId);
        }
    };

    private static void seen(int displayId) {
        try {
            DisplayManager dm = displays;
            Display d = dm == null ? null : dm.getDisplay(displayId);
            if (d == null) {
                return;
            }
            String name = d.getName();
            String state = stateName(d.getState());
            long now = SystemClock.elapsedRealtime();
            noteOverflow(now);
            String k = key(displayId);
            boolean known = STATES.value(k) != null;
            NAMES.put(displayId, name);
            if (known) {
                noteChange(displayId, name, STATES.change(k, state, now));
            } else {
                STATES.seed(k, state);
                noteShown(now, displayId, name, ChangeTracker.UNKNOWN + " → " + state, true);
            }
            scheduleDrain();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "display " + displayId + ": " + e);
        }
    }

    private static void gone(int displayId) {
        try {
            String k = key(displayId);
            String last = STATES.value(k);
            if (last == null) {
                return;
            }
            long now = SystemClock.elapsedRealtime();
            noteOverflow(now);
            String name = NAMES.remove(displayId);
            STATES.forget(k);
            noteShown(now, displayId, name, last + " → " + REMOVED, false);
            scheduleDrain();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "display " + displayId + " removed: " + e);
        }
    }

    private static void noteChange(int displayId, String name, String change) {
        if (change == null) {
            return;
        }
        BlackBox.noteImportant("显示屏：" + label(displayId, name) + change + "；可交互=" + (interactiveNow() ? "是" : "否"));
    }

    private static void noteShown(long now, int displayId, String name, String change, boolean added) {
        String shown = STATES.change(SHOWN, shown(), now);
        if (shown == null) {
            return;
        }
        BlackBox.noteImportant("显示屏：" + label(displayId, name) + change + (added ? "（新增）" : "")
                + "；现有屏 " + shown + "；可交互=" + (interactiveNow() ? "是" : "否"));
    }

    private static void noteOverflow(long now) {
        for (Map.Entry<String, String> item : STATES.drain(now).entrySet()) {
            if (SHOWN.equals(item.getKey())) {
                BlackBox.note("显示屏（限量后补记，时刻不是变化的时刻）：现有屏 " + item.getValue());
            } else {
                int id = Integer.parseInt(item.getKey());
                BlackBox.note("显示屏（限量后补记，时刻不是变化的时刻）：" + label(id, NAMES.get(id)) + item.getValue());
            }
        }
    }

    private static void scheduleDrain() {
        Handler h = watch;
        long at = STATES.nextDrainAt();
        if (h == null || at < 0 || (drainAtMs >= 0 && drainAtMs <= at)) {
            return;
        }
        h.removeCallbacks(DRAIN);
        drainAtMs = at;
        h.postDelayed(DRAIN, Math.max(0L, at - SystemClock.elapsedRealtime()));
    }

    private static void drainNow() {
        drainAtMs = -1;
        try {
            noteOverflow(SystemClock.elapsedRealtime());
            scheduleDrain();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "catch-up failed: " + e);
        }
    }

    private static String key(int displayId) {
        return String.valueOf(displayId);
    }

    private static String shown() {
        StringBuilder ids = new StringBuilder();
        for (Integer id : NAMES.keySet()) {
            if (ids.length() > 0) {
                ids.append(',');
            }
            ids.append(id);
        }
        return ids.toString();
    }

    private static String label(int displayId, String name) {
        return displayId + "（" + (name == null ? ChangeTracker.UNKNOWN : name) + "）";
    }

    private static void append(StringBuilder all, String item) {
        if (all.length() > 0) {
            all.append('，');
        }
        all.append(item);
    }
}
