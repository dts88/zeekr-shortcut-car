/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class StepStats {

    public static final int MAX = 200;

    public static final long SLOW_CLOSE_MS = 1_000L;

    public static final long SURROUND_STALL_MS = 1_000L;

    static final String VERSION = "v1";

    private StepStats() {
    }

    public enum Move {
        OPEN,
        REOPEN,
        REBUILD,
        APPLY,
        CLOSE,
        COUPLE
    }

    public enum CloseKind {
        LOSS,
        REOPEN
    }

    public enum Result {
        FRAMED,
        NO_FRAMES,
        ERROR,
        CLOSED,
        CLOSE_TIMED_OUT,
        STEADY,
        STALLED
    }

    public static final class Entry {
        public final long at;
        public final String key;
        public final String cameraId;
        public final Move move;
        public final Result result;
        public final long ms;
        public final long configuredMs;
        public final String error;
        public final String counts;
        public final long starts;
        public final long results;
        public final long failures;
        public final long lost;
        public final long oldCloseMs;
        public final int sentry;
        public final int mainForeground;
        public final int importance;
        public final long sinceCloseMs;
        public final long closeMs;
        public final long heldMs;
        public final long releasedAgoMs;
        public final long wordAgoMs;
        public final int wordOurs;
        public final long sinceIgnitionMs;
        public final long sinceDoorMs;
        public final long sinceScreenMs;
        public final String surround;
        public final long surroundGapMs;
        public final int surroundChanged;
        public final CloseKind closeKind;
        public final int lineage;
        public final String lineageReset;
        public final String closedKeys;
        public final String closeWhy;
        public final long lastResultMs;
        public final int deliveredAfter;
        public final String ours;
        public final long oursAtMs;
        public final String ignition;
        public final long surroundFirstMs;
        public final long surroundFirstCabinMs;

        public Entry(Builder b) {
            this.at = b.at;
            this.key = b.key;
            this.cameraId = b.cameraId;
            this.move = b.move;
            this.result = b.result;
            this.ms = b.ms;
            this.configuredMs = b.configuredMs;
            this.error = b.error;
            this.counts = b.counts;
            this.starts = b.starts;
            this.results = b.results;
            this.failures = b.failures;
            this.lost = b.lost;
            this.oldCloseMs = b.oldCloseMs;
            this.sentry = b.sentry;
            this.mainForeground = b.mainForeground;
            this.importance = b.importance;
            this.sinceCloseMs = b.sinceCloseMs;
            this.closeMs = b.closeMs;
            this.heldMs = b.heldMs;
            this.releasedAgoMs = b.releasedAgoMs;
            this.wordAgoMs = b.wordAgoMs;
            this.wordOurs = b.wordOurs;
            this.sinceIgnitionMs = b.sinceIgnitionMs;
            this.sinceDoorMs = b.sinceDoorMs;
            this.sinceScreenMs = b.sinceScreenMs;
            this.surround = b.surround;
            this.surroundGapMs = b.surroundGapMs;
            this.surroundChanged = b.surroundChanged;
            this.closeKind = b.closeKind;
            this.lineage = b.lineage;
            this.lineageReset = b.lineageReset;
            this.closedKeys = b.closedKeys;
            this.closeWhy = b.closeWhy;
            this.lastResultMs = b.lastResultMs;
            this.deliveredAfter = b.deliveredAfter;
            this.ours = b.ours;
            this.oursAtMs = b.oursAtMs;
            this.ignition = b.ignition;
            this.surroundFirstMs = b.surroundFirstMs;
            this.surroundFirstCabinMs = b.surroundFirstCabinMs;
        }

        public boolean afterSurroundFirst() {
            return surroundFirstMs >= 0;
        }

        public long surroundFirstGapMs() {
            return afterSurroundFirst() && result == Result.FRAMED && ms >= 0 ? surroundFirstMs + ms : -1;
        }

        public String kind() {
            if (counts == null || "NOT_CONFIGURED".equals(counts)) {
                return counts;
            }
            if (starts < 0 || results < 0 || failures < 0 || lost < 0) {
                return counts;
            }
            return SessionCounts.classify(true, starts, results, failures, lost).name();
        }

        public boolean opens() {
            return move == Move.OPEN || move == Move.REOPEN;
        }

        public String encode() {
            StringBuilder sb = new StringBuilder(VERSION);
            put(sb, "t", at);
            put(sb, "k", key);
            put(sb, "c", cameraId);
            put(sb, "m", move == null ? null : move.name());
            put(sb, "r", result == null ? null : result.name());
            put(sb, "ms", ms);
            put(sb, "cfg", configuredMs);
            put(sb, "err", error);
            put(sb, "cnt", counts);
            if (counts != null) {
                put(sb, "st", starts);
                put(sb, "res", results);
                put(sb, "fail", failures);
                put(sb, "lost", lost);
            }
            put(sb, "oc", oldCloseMs);
            put(sb, "sen", sentry);
            put(sb, "fg", mainForeground);
            put(sb, "imp", importance);
            put(sb, "lc", sinceCloseMs);
            put(sb, "lcd", closeMs);
            put(sb, "hu", heldMs);
            put(sb, "hua", releasedAgoMs);
            put(sb, "w", wordAgoMs);
            put(sb, "wo", wordOurs);
            put(sb, "ig", sinceIgnitionMs);
            put(sb, "dr", sinceDoorMs);
            put(sb, "sp", sinceScreenMs);
            put(sb, "sur", surround);
            put(sb, "sg", surroundGapMs);
            put(sb, "sc", surroundChanged);
            put(sb, "ck", closeKind == null ? null : closeKind.name());
            put(sb, "sl", lineage);
            put(sb, "slr", lineageReset);
            put(sb, "cc", closedKeys);
            put(sb, "cw", closeWhy);
            if (lastResultMs != Long.MIN_VALUE) {
                sb.append(" lr=").append(lastResultMs);
            }
            put(sb, "a1", deliveredAfter);
            put(sb, "our", ours);
            put(sb, "ourms", oursAtMs);
            put(sb, "ign", ignition);
            put(sb, "sfs", surroundFirstMs);
            put(sb, "sfc", surroundFirstCabinMs);
            return sb.toString();
        }

        private static void put(StringBuilder sb, String name, long value) {
            if (value != -1) {
                sb.append(' ').append(name).append('=').append(value);
            }
        }

        private static void put(StringBuilder sb, String name, String value) {
            if (value != null && !value.isEmpty()) {
                sb.append(' ').append(name).append('=').append(token(value));
            }
        }
    }

    public static final class Builder {
        long at = -1;
        String key;
        String cameraId;
        Move move;
        Result result;
        long ms = -1;
        long configuredMs = -1;
        String error;
        String counts;
        long starts = -1;
        long results = -1;
        long failures = -1;
        long lost = -1;
        long oldCloseMs = -1;
        int sentry = -1;
        int mainForeground = -1;
        int importance = -1;
        long sinceCloseMs = -1;
        long closeMs = -1;
        long heldMs = -1;
        long releasedAgoMs = -1;
        long wordAgoMs = -1;
        int wordOurs = -1;
        long sinceIgnitionMs = -1;
        long sinceDoorMs = -1;
        long sinceScreenMs = -1;
        String surround;
        long surroundGapMs = -1;
        int surroundChanged = -1;
        CloseKind closeKind;
        int lineage = -1;
        String lineageReset;
        String closedKeys;
        String closeWhy;
        long lastResultMs = Long.MIN_VALUE;
        int deliveredAfter = -1;
        String ours;
        long oursAtMs = -1;
        String ignition;
        long surroundFirstMs = -1;
        long surroundFirstCabinMs = -1;

        public Builder step(long at, String key, String cameraId, Move move, Result result, long ms) {
            this.at = at;
            this.key = key;
            this.cameraId = cameraId;
            this.move = move;
            this.result = result;
            this.ms = ms;
            return this;
        }

        public Builder configured(long configuredMs) {
            this.configuredMs = configuredMs;
            return this;
        }

        public Builder error(String error) {
            this.error = error;
            return this;
        }

        public Builder counts(SessionCounts.Snapshot c) {
            if (c != null) {
                counts = c.kind().name();
                starts = c.starts;
                results = c.results;
                failures = c.failures;
                lost = c.lostTotal();
            }
            return this;
        }

        public Builder oldClose(long ms) {
            this.oldCloseMs = ms;
            return this;
        }

        public Builder vehicle(Integer sentry, long sinceIgnitionMs, long sinceDoorMs, long sinceScreenMs,
                               int importance) {
            this.sentry = sentry == null ? -1 : sentry;
            this.sinceIgnitionMs = sinceIgnitionMs;
            this.sinceDoorMs = sinceDoorMs;
            this.sinceScreenMs = sinceScreenMs;
            this.importance = importance;
            return this;
        }

        public Builder main(boolean foreground) {
            this.mainForeground = foreground ? 1 : 0;
            return this;
        }

        public Builder lastClose(long sinceCloseMs, long closeMs) {
            this.sinceCloseMs = sinceCloseMs;
            this.closeMs = closeMs;
            return this;
        }

        public Builder released(long heldMs, long releasedAgoMs) {
            this.heldMs = heldMs;
            this.releasedAgoMs = releasedAgoMs;
            return this;
        }

        public Builder word(long agoMs, Boolean ours) {
            this.wordAgoMs = agoMs;
            this.wordOurs = ours == null ? -1 : ours ? 1 : 0;
            return this;
        }

        public Builder surround(String state, long gapMs, Boolean changed) {
            this.surround = state;
            this.surroundGapMs = gapMs;
            this.surroundChanged = changed == null ? -1 : changed ? 1 : 0;
            return this;
        }

        public Builder closeKind(CloseKind kind) {
            this.closeKind = kind;
            return this;
        }

        public Builder lineage(int ordinal, String reset) {
            this.lineage = ordinal > 0 ? ordinal : -1;
            this.lineageReset = ordinal > 0 ? reset : null;
            return this;
        }

        public Builder coupling(List<String> closed, String why, long lastResultMs, int deliveredAfter, String ours,
                                long oursAtMs) {
            this.closedKeys = closed == null || closed.isEmpty() ? null : String.join(",", closed);
            this.closeWhy = why;
            this.lastResultMs = lastResultMs;
            this.deliveredAfter = deliveredAfter;
            this.ours = ours;
            this.oursAtMs = ours == null ? -1 : oursAtMs;
            return this;
        }

        public Builder ignition(String ignition) {
            this.ignition = ignition;
            return this;
        }

        public Builder surroundFirst(long startMs, long cabinMs) {
            this.surroundFirstMs = startMs >= 0 ? startMs : -1;
            this.surroundFirstCabinMs = startMs >= 0 && cabinMs >= 0 ? cabinMs : -1;
            return this;
        }

        public Entry build() {
            return new Entry(this);
        }
    }

    public static Entry parse(String line) {
        if (line == null) {
            return null;
        }
        String[] parts = line.trim().split(" ");
        if (parts.length < 2 || !VERSION.equals(parts[0])) {
            return null;
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 1; i < parts.length; i++) {
            int eq = parts[i].indexOf('=');
            if (eq > 0) {
                values.put(parts[i].substring(0, eq), parts[i].substring(eq + 1));
            }
        }
        Builder b = new Builder();
        try {
            b.at = number(values, "t");
            b.key = values.get("k");
            b.cameraId = values.get("c");
            String move = values.get("m");
            String result = values.get("r");
            if (b.key == null || move == null || result == null) {
                return null;
            }
            b.move = Move.valueOf(move);
            b.result = Result.valueOf(result);
            b.ms = number(values, "ms");
            b.configuredMs = number(values, "cfg");
            b.error = values.get("err");
            b.counts = values.get("cnt");
            b.starts = number(values, "st");
            b.results = number(values, "res");
            b.failures = number(values, "fail");
            b.lost = number(values, "lost");
            b.oldCloseMs = number(values, "oc");
            b.sentry = (int) number(values, "sen");
            b.mainForeground = (int) number(values, "fg");
            b.importance = (int) number(values, "imp");
            b.sinceCloseMs = number(values, "lc");
            b.closeMs = number(values, "lcd");
            b.heldMs = number(values, "hu");
            b.releasedAgoMs = number(values, "hua");
            b.wordAgoMs = number(values, "w");
            b.wordOurs = (int) number(values, "wo");
            b.sinceIgnitionMs = number(values, "ig");
            b.sinceDoorMs = number(values, "dr");
            b.sinceScreenMs = number(values, "sp");
            b.surround = values.get("sur");
            b.surroundGapMs = number(values, "sg");
            b.surroundChanged = (int) number(values, "sc");
            String closeKind = values.get("ck");
            b.closeKind = closeKind == null ? null : CloseKind.valueOf(closeKind);
            b.lineage = (int) number(values, "sl");
            b.lineageReset = values.get("slr");
            b.closedKeys = values.get("cc");
            b.closeWhy = values.get("cw");
            String lastResult = values.get("lr");
            b.lastResultMs = lastResult == null ? Long.MIN_VALUE : Long.parseLong(lastResult);
            b.deliveredAfter = (int) number(values, "a1");
            b.ours = values.get("our");
            b.oursAtMs = number(values, "ourms");
            b.ignition = values.get("ign");
            b.surroundFirstMs = number(values, "sfs");
            b.surroundFirstCabinMs = number(values, "sfc");
        } catch (IllegalArgumentException e) {
            return null;
        }
        return b.build();
    }

    public static List<Entry> parseAll(List<String> lines) {
        List<Entry> entries = new ArrayList<>();
        for (String line : lines) {
            Entry e = parse(line);
            if (e != null) {
                entries.add(e);
            }
        }
        return entries.size() <= MAX ? entries : new ArrayList<>(entries.subList(entries.size() - MAX, entries.size()));
    }

    public static final class Tally {
        public int count;
        public int framed;
        public int noFrames;
        public int errors;
        public int closes;
        public int slowCloses;
        public int closeTimedOut;
        public long closeMedianMs = -1;
        public long closeMaxMs = -1;
    }

    public static Tally tally(List<Entry> entries) {
        Tally t = new Tally();
        List<Long> closeMs = new ArrayList<>();
        for (Entry e : entries) {
            t.count++;
            switch (e.result) {
                case FRAMED:
                    t.framed++;
                    break;
                case NO_FRAMES:
                    t.noFrames++;
                    break;
                case ERROR:
                    t.errors++;
                    break;
                case CLOSED:
                    t.closes++;
                    closeMs.add(e.ms);
                    if (e.ms > SLOW_CLOSE_MS) {
                        t.slowCloses++;
                    }
                    break;
                case CLOSE_TIMED_OUT:
                    t.closes++;
                    t.closeTimedOut++;
                    t.slowCloses++;
                    break;
                default:
                    break;
            }
        }
        if (!closeMs.isEmpty()) {
            Collections.sort(closeMs);
            t.closeMaxMs = closeMs.get(closeMs.size() - 1);
            t.closeMedianMs = closeMs.get((closeMs.size() - 1) / 2);
        }
        return t;
    }

    public static Map<String, List<Entry>> groupBy(List<Entry> entries, Function<Entry, String> by) {
        Map<String, List<Entry>> groups = new LinkedHashMap<>();
        for (Entry e : entries) {
            String group = by.apply(e);
            if (group == null) {
                continue;
            }
            List<Entry> list = groups.get(group);
            if (list == null) {
                list = new ArrayList<>();
                groups.put(group, list);
            }
            list.add(e);
        }
        return groups;
    }

    public static String laneMove(Entry e) {
        return e.key + " " + e.move.name() + (e.closeKind == null ? "" : ":" + e.closeKind.name());
    }

    public static boolean isStep(Entry e) {
        return e.move != Move.COUPLE;
    }

    public static String lineageBucket(Entry e) {
        if (e.lineage <= 0) {
            return null;
        }
        if (e.lineageReset == null) {
            return "lineage:?";
        }
        return e.lineage == 1 ? "lineage:first" : "lineage:later";
    }

    public static String sentryBucket(Entry e) {
        return "sentry:" + (e.sentry < 0 ? "?" : String.valueOf(e.sentry));
    }

    public static String mainBucket(Entry e) {
        return "main:" + (e.mainForeground < 0 ? "?" : e.mainForeground == 1 ? "yes" : "no");
    }

    public static String sinceCloseBucket(Entry e) {
        long ms = e.sinceCloseMs;
        if (ms < 0) {
            return "close:none";
        }
        if (ms < 3_000L) {
            return "close:<3";
        }
        if (ms < 6_000L) {
            return "close:3-6";
        }
        if (ms <= 30_000L) {
            return "close:6-30";
        }
        return "close:>30";
    }

    public static String releaseBucket(Entry e) {
        boolean after = e.releasedAgoMs >= 0 && (e.sinceCloseMs < 0 || e.releasedAgoMs <= e.sinceCloseMs);
        return after ? "release:yes" : "release:no";
    }

    public static int laneRank(Entry e) {
        if (CameraSlots.KEY_SURROUND.equals(e.key)) {
            return 0;
        }
        if (CameraSlots.KEY_CABIN_REAR.equals(e.key)) {
            return 1;
        }
        return CameraSlots.KEY_CABIN_FRONT.equals(e.key) ? 2 : 3;
    }

    public static final class CloseComparison {
        public final List<Entry> closes = new ArrayList<>();
        public int nextOpens;
        public int nextNoFrames;
    }

    public static Map<String, CloseComparison> cabinClosesBySurround(List<Entry> entries) {
        Map<String, CloseComparison> groups = new LinkedHashMap<>();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.move != Move.CLOSE || e.closeKind != null || CameraSlots.KEY_SURROUND.equals(e.key)) {
                continue;
            }
            String group = e.surround == null ? "?" : e.surround;
            CloseComparison c = groups.get(group);
            if (c == null) {
                c = new CloseComparison();
                groups.put(group, c);
            }
            c.closes.add(e);
            for (int j = i + 1; j < entries.size(); j++) {
                Entry next = entries.get(j);
                if (!next.key.equals(e.key)) {
                    continue;
                }
                if (next.move == Move.CLOSE) {
                    break;
                }
                if (next.opens()) {
                    c.nextOpens++;
                    if (next.result == Result.NO_FRAMES) {
                        c.nextNoFrames++;
                    }
                    break;
                }
            }
        }
        return groups;
    }

    public static final class SurroundAfterClose {
        public int closes;
        public int stalled;
        public long longestMs = -1;
    }

    public static SurroundAfterClose surroundAfterCloses(List<Entry> entries) {
        SurroundAfterClose t = new SurroundAfterClose();
        for (Entry e : entries) {
            if (e.move != Move.COUPLE) {
                continue;
            }
            t.closes++;
            if (e.result == Result.STALLED) {
                t.stalled++;
                t.longestMs = Math.max(t.longestMs, e.ms);
            }
        }
        return t;
    }

    public static final class SurroundFirstReopens {
        public int count;
        public int framed;
        public int noFrames;
        public int errors;
        public long frameMedianMs = -1;
        public long frameMaxMs = -1;
        public long gapMedianMs = -1;
        public long gapMaxMs = -1;
        public int slowCabins;
        public int slowCabinsDark;
    }

    public static SurroundFirstReopens surroundFirstReopens(List<Entry> entries) {
        SurroundFirstReopens t = new SurroundFirstReopens();
        List<Long> frames = new ArrayList<>();
        List<Long> gaps = new ArrayList<>();
        for (Entry e : entries) {
            if (!e.afterSurroundFirst()) {
                continue;
            }
            t.count++;
            boolean framed = e.result == Result.FRAMED;
            if (framed) {
                t.framed++;
                frames.add(e.ms);
                gaps.add(e.surroundFirstGapMs());
            } else if (e.result == Result.NO_FRAMES) {
                t.noFrames++;
            } else if (e.result == Result.ERROR) {
                t.errors++;
            }
            if (e.surroundFirstCabinMs > SLOW_CLOSE_MS) {
                t.slowCabins++;
                if (!framed) {
                    t.slowCabinsDark++;
                }
            }
        }
        if (!frames.isEmpty()) {
            Collections.sort(frames);
            Collections.sort(gaps);
            t.frameMedianMs = frames.get((frames.size() - 1) / 2);
            t.frameMaxMs = frames.get(frames.size() - 1);
            t.gapMedianMs = gaps.get((gaps.size() - 1) / 2);
            t.gapMaxMs = gaps.get(gaps.size() - 1);
        }
        return t;
    }

    static String token(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            sb.append(c <= ' ' || c == '=' ? '_' : c);
        }
        return sb.toString();
    }

    private static long number(Map<String, String> values, String name) {
        String v = values.get(name);
        return v == null ? -1 : Long.parseLong(v);
    }
}
