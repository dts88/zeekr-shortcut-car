/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import android.content.Context;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.settings.DeveloperMode;

import java.util.LinkedHashSet;
import java.util.Set;

public final class InfoBar {

    public static final int HEIGHT = 100;

    public static final String POSITION = InfoBarLayout.POSITION_ITEM;

    private static final String RECORDING = "recording";

    private static final Object LOCK = new Object();
    private static volatile Set<String> stored;
    private static volatile int version;
    private static Context recording;

    private InfoBar() {
    }

    public static boolean isOnForRecording(Context context) {
        return new AppConfig(context).isInfoBarEnabled();
    }

    public static boolean selectable(Signal signal) {
        return signal.usable() || DeveloperMode.isUnlocked();
    }

    public static Set<String> selection(Context context) {
        Set<String> effective = new LinkedHashSet<>();
        for (String name : stored(context)) {
            if (POSITION.equals(name)) {
                effective.add(name);
                continue;
            }
            Signal signal = signalNamed(name);
            if (signal != null && selectable(signal)) {
                effective.add(name);
            }
        }
        return effective;
    }

    public static void setSelected(Context context, String item, boolean selected) {
        synchronized (LOCK) {
            Set<String> next = new LinkedHashSet<>(stored(context));
            boolean changed = selected ? next.add(item) : next.remove(item);
            if (!changed) {
                return;
            }
            new AppConfig(context).setInfoBarItems(next);
            stored = next;
            version++;
            if (recording != null) {
                syncLamps(recording);
            }
        }
        Telemetry.get().selectionChanged();
    }

    public static void recordingStarted(Context context) {
        Context app = context.getApplicationContext();
        synchronized (LOCK) {
            recording = app;
            Telemetry.get().acquire(app, RECORDING);
            syncLamps(app);
        }
    }

    public static void recordingStopped() {
        synchronized (LOCK) {
            recording = null;
            Telemetry.get().release(RECORDING);
            Telemetry.get().releaseLamps(RECORDING);
        }
    }

    private static void syncLamps(Context app) {
        if (wantsLamps(selection(app))) {
            Telemetry.get().acquireLamps(app, RECORDING);
        } else {
            Telemetry.get().releaseLamps(RECORDING);
        }
    }

    static boolean wantsLamps(Set<String> selection) {
        for (Signal s : Signal.values()) {
            if (s.kind == Signal.Kind.SETTING && selection.contains(s.name())) {
                return true;
            }
        }
        return false;
    }

    public static int selectionVersion() {
        return version * 2 + (DeveloperMode.isUnlocked() ? 1 : 0);
    }

    private static Set<String> stored(Context context) {
        Set<String> current = stored;
        if (current == null) {
            synchronized (LOCK) {
                current = stored;
                if (current == null) {
                    current = new AppConfig(context).getInfoBarItems();
                    stored = current;
                }
            }
        }
        return current;
    }

    private static Signal signalNamed(String name) {
        try {
            return Signal.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
