/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.blackbox;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ChangeTracker {

    public static final String UNKNOWN = "?";

    private static final class Entry {
        String last;
        String logged;
        long windowStartMs;
        int inWindow;
        int skipped;
    }

    private final int maxPerWindow;
    private final long windowMs;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public ChangeTracker(int maxPerWindow, long windowMs) {
        this.maxPerWindow = maxPerWindow;
        this.windowMs = windowMs;
    }

    public void seed(String key, String value) {
        Entry e = entry(key);
        e.last = value;
        e.logged = value;
    }

    public String change(String key, String value, long nowMs) {
        Entry e = entry(key);
        if (same(e.last, value)) {
            return null;
        }
        e.last = value;
        if (e.inWindow == 0 || nowMs - e.windowStartMs >= windowMs) {
            e.windowStartMs = nowMs;
            e.inWindow = 0;
        }
        if (e.inWindow >= maxPerWindow) {
            e.skipped++;
            return null;
        }
        e.inWindow++;
        String text = arrow(e.logged, value, e.skipped);
        e.logged = value;
        e.skipped = 0;
        return text;
    }

    public Map<String, String> drain(long nowMs) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> item : entries.entrySet()) {
            Entry e = item.getValue();
            if (e.skipped == 0 || nowMs - e.windowStartMs < windowMs) {
                continue;
            }
            out.put(item.getKey(), arrow(e.logged, e.last, e.skipped));
            e.logged = e.last;
            e.skipped = 0;
            e.windowStartMs = nowMs;
            e.inWindow = 1;
        }
        return out;
    }

    public long nextDrainAt() {
        long next = -1;
        for (Entry e : entries.values()) {
            if (e.skipped > 0) {
                long at = e.windowStartMs + windowMs;
                if (next < 0 || at < next) {
                    next = at;
                }
            }
        }
        return next;
    }

    public String value(String key) {
        Entry e = entries.get(key);
        return e == null ? null : e.last;
    }

    public void forget(String key) {
        entries.remove(key);
    }

    private Entry entry(String key) {
        Entry e = entries.get(key);
        if (e == null) {
            e = new Entry();
            entries.put(key, e);
        }
        return e;
    }

    private static boolean same(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    static String arrow(String from, String to, int skipped) {
        return (from == null ? UNKNOWN : from) + " → " + (to == null ? UNKNOWN : to)
                + (skipped > 0 ? " (+" + skipped + " skipped)" : "");
    }
}
