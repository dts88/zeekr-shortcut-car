/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CameraHistory {

    static final String VERSION = "h1";

    public enum Reset {
        BOOT,
        TAKEN,
        CAME_BACK,
        WOKE
    }

    public static final class Camera {
        public final String id;
        public final int opens;
        public final Reset reset;
        public final long resetWall;
        public final long resetElapsed;
        public final long sinceWall;
        public final int lastOrdinal;
        public final Reset lastReset;
        public final long lastResetWall;
        public final long closedElapsed;
        public final long closeMs;
        public final String closeWhy;

        Camera(State s) {
            this.id = s.id;
            this.opens = s.opens;
            this.reset = s.reset;
            this.resetWall = s.resetWall;
            this.resetElapsed = s.resetElapsed;
            this.sinceWall = s.sinceWall;
            this.lastOrdinal = s.lastOrdinal;
            this.lastReset = s.lastReset;
            this.lastResetWall = s.lastResetWall;
            this.closedElapsed = s.closedElapsed;
            this.closeMs = s.closeMs;
            this.closeWhy = s.closeWhy;
        }
    }

    private static final class State {
        final String id;
        int opens;
        Reset reset;
        long resetWall;
        long resetElapsed = -1;
        long sinceWall;
        int lastOrdinal;
        Reset lastReset;
        long lastResetWall;
        long closedElapsed = -1;
        long closeMs = -1;
        String closeWhy;

        State(String id) {
            this.id = id;
        }

        void resetAt(Reset why, long wall, long elapsed) {
            opens = 0;
            reset = why;
            resetWall = wall;
            resetElapsed = elapsed;
        }

        void closeFrom(State other) {
            closedElapsed = other.closedElapsed;
            closeMs = other.closeMs;
            closeWhy = other.closeWhy;
        }

        void forgetClose() {
            closedElapsed = -1;
            closeMs = -1;
            closeWhy = null;
        }
    }

    private final Map<String, State> cameras = new LinkedHashMap<>();
    private boolean restored;
    private long bootWall;

    public synchronized int opened(String id, long wallNow) {
        if (id == null) {
            return 0;
        }
        State s = state(id, wallNow);
        s.opens++;
        s.lastOrdinal = s.opens;
        s.lastReset = s.reset;
        s.lastResetWall = s.resetWall;
        return s.opens;
    }

    public synchronized void reset(String id, Reset why, long wallNow, long elapsedNow) {
        if (id == null || why == null) {
            return;
        }
        state(id, wallNow).resetAt(why, wallNow, elapsedNow);
    }

    public synchronized void closed(String id, long wallNow, long elapsedNow, long ms, String why) {
        if (id == null) {
            return;
        }
        State s = state(id, wallNow);
        s.closedElapsed = elapsedNow;
        s.closeMs = ms;
        s.closeWhy = why;
    }

    public synchronized Camera camera(String id) {
        State s = id == null ? null : cameras.get(id);
        return s == null ? null : new Camera(s);
    }

    public synchronized boolean restored() {
        return restored;
    }

    public synchronized void restore(String text, boolean rebooted, long wallNow, long elapsedNow) {
        Map<String, State> stored = new LinkedHashMap<>();
        long[] head = new long[]{-1, 0};
        decode(text, stored, head);
        boolean boot = rebooted || head[0] > elapsedNow;
        if (boot) {
            bootWall = wallNow - elapsedNow;
            for (State s : stored.values()) {
                s.resetAt(Reset.BOOT, bootWall, 0);
                s.forgetClose();
            }
        } else if (head[1] != 0 && bootWall == 0) {
            bootWall = head[1];
        }
        for (State mem : cameras.values()) {
            State old = stored.get(mem.id);
            if (old == null) {
                if (boot && mem.reset == null) {
                    anchorAtBoot(mem);
                }
                stored.put(mem.id, mem);
                continue;
            }
            if (mem.reset == null) {
                if (mem.lastOrdinal > 0) {
                    old.lastOrdinal = old.opens + mem.lastOrdinal;
                    old.lastReset = old.reset;
                    old.lastResetWall = old.resetWall;
                }
                old.opens += mem.opens;
            } else {
                long sinceWall = old.sinceWall;
                old.resetAt(mem.reset, mem.resetWall, mem.resetElapsed);
                old.opens = mem.opens;
                old.sinceWall = sinceWall;
                if (mem.lastOrdinal > 0) {
                    old.lastOrdinal = mem.lastOrdinal;
                    old.lastReset = mem.lastReset;
                    old.lastResetWall = mem.lastResetWall;
                }
            }
            if (mem.closedElapsed >= 0) {
                old.closeFrom(mem);
            }
        }
        cameras.clear();
        cameras.putAll(stored);
        restored = true;
    }

    public synchronized String encode(long elapsedNow) {
        StringBuilder sb = new StringBuilder(VERSION).append(" e=").append(elapsedNow);
        put(sb, "bw", bootWall, 0);
        sb.append('\n');
        for (State s : cameras.values()) {
            sb.append("c=").append(StepStats.token(s.id));
            put(sb, "n", s.opens, 0);
            put(sb, "r", s.reset == null ? null : s.reset.name());
            put(sb, "rw", s.resetWall, 0);
            put(sb, "re", s.resetElapsed, -1);
            put(sb, "sw", s.sinceWall, 0);
            put(sb, "lo", s.lastOrdinal, 0);
            put(sb, "lr", s.lastReset == null ? null : s.lastReset.name());
            put(sb, "lw", s.lastResetWall, 0);
            put(sb, "ce", s.closedElapsed, -1);
            put(sb, "cm", s.closeMs, -1);
            put(sb, "cw", s.closeWhy == null ? null : StepStats.token(s.closeWhy));
            sb.append('\n');
        }
        return sb.toString();
    }

    private static void decode(String text, Map<String, State> out, long[] head) {
        if (text == null) {
            return;
        }
        String[] lines = text.split("\n");
        Map<String, String> first = lines.length == 0 ? null : fields(lines[0]);
        if (first == null || !first.containsKey(VERSION)) {
            return;
        }
        try {
            head[0] = number(first, "e", -1);
            head[1] = number(first, "bw", 0);
        } catch (IllegalArgumentException e) {
            head[0] = -1;
            head[1] = 0;
            return;
        }
        for (int i = 1; i < lines.length; i++) {
            Map<String, String> f = fields(lines[i]);
            String id = f == null ? null : f.get("c");
            if (id == null || id.isEmpty()) {
                continue;
            }
            try {
                State s = new State(id);
                s.opens = (int) number(f, "n", 0);
                s.reset = reset(f.get("r"));
                s.resetWall = number(f, "rw", 0);
                s.resetElapsed = number(f, "re", -1);
                s.sinceWall = number(f, "sw", 0);
                s.lastOrdinal = (int) number(f, "lo", 0);
                s.lastReset = reset(f.get("lr"));
                s.lastResetWall = number(f, "lw", 0);
                s.closedElapsed = number(f, "ce", -1);
                s.closeMs = number(f, "cm", -1);
                s.closeWhy = f.get("cw");
                out.put(id, s);
            } catch (IllegalArgumentException e) {
            }
        }
    }

    private State state(String id, long wallNow) {
        State s = cameras.get(id);
        if (s == null) {
            s = new State(id);
            s.sinceWall = wallNow;
            if (bootWall != 0) {
                anchorAtBoot(s);
            }
            cameras.put(id, s);
        }
        return s;
    }

    private void anchorAtBoot(State s) {
        int opens = s.opens;
        s.resetAt(Reset.BOOT, bootWall, 0);
        s.opens = opens;
        if (s.lastOrdinal > 0 && s.lastReset == null) {
            s.lastReset = Reset.BOOT;
            s.lastResetWall = bootWall;
        }
    }

    private static void put(StringBuilder sb, String name, long value, long fallback) {
        if (value != fallback) {
            sb.append(' ').append(name).append('=').append(value);
        }
    }

    private static void put(StringBuilder sb, String name, String value) {
        if (value != null && !value.isEmpty()) {
            sb.append(' ').append(name).append('=').append(value);
        }
    }

    private static Map<String, String> fields(String line) {
        if (line == null || line.trim().isEmpty()) {
            return null;
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String part : line.trim().split(" ")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                values.put(part.substring(0, eq), part.substring(eq + 1));
            } else if (!part.isEmpty()) {
                values.put(part, "");
            }
        }
        return values;
    }

    private static Reset reset(String name) {
        return name == null || name.isEmpty() ? null : Reset.valueOf(name);
    }

    private static long number(Map<String, String> values, String name, long fallback) {
        String v = values.get(name);
        return v == null ? fallback : Long.parseLong(v);
    }

    synchronized List<String> ids() {
        return new ArrayList<>(cameras.keySet());
    }
}
