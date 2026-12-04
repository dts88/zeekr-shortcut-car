/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RecordingLanes {

    public static final long FRESH_FRAMES_MS = 2_000L;

    public enum State {
        WAITING,
        STARTING,
        LIVE
    }

    public enum Recorder {
        NONE,
        BUILDING,
        READY,
        BUSY,
        FAILED
    }

    public enum View {
        PREPARING,
        RECORDING,
        WAITING
    }

    public static final class Facts {
        public final String key;
        public final State state;
        public final ChannelRules.Condition condition;
        public final boolean cannotOpen;
        public final boolean heldByClose;
        public final boolean releasedByDark;
        public final Recorder recorder;

        public Facts(String key, State state, ChannelRules.Condition condition, boolean cannotOpen,
                     boolean heldByClose, boolean releasedByDark, Recorder recorder) {
            this.key = key;
            this.state = state;
            this.condition = condition;
            this.cannotOpen = cannotOpen;
            this.heldByClose = heldByClose;
            this.releasedByDark = releasedByDark;
            this.recorder = recorder;
        }
    }

    public static final class Hint {
        public enum Kind {
            NONE,
            LANE_TAKEN,
            LANES_TAKEN,
            LANE_UNAVAILABLE,
            ALL_GAVE_UP
        }

        static final Hint NONE = new Hint(Kind.NONE, null);

        public final Kind kind;
        public final String key;

        Hint(Kind kind, String key) {
            this.kind = kind;
            this.key = key;
        }

        boolean sameAs(Hint other) {
            return other != null && kind == other.kind && (key == null ? other.key == null : key.equals(other.key));
        }
    }

    public static final class Summary {
        public static final Summary NONE = new Summary(View.PREPARING, Collections.<String>emptyList(),
                Collections.<String>emptyList(), false, Hint.NONE);

        public final View view;
        public final List<String> planned;
        public final List<String> liveKeys;
        public final boolean settled;
        public final Hint hint;

        Summary(View view, List<String> planned, List<String> liveKeys, boolean settled, Hint hint) {
            this.view = view;
            this.planned = Collections.unmodifiableList(new ArrayList<>(planned));
            this.liveKeys = Collections.unmodifiableList(new ArrayList<>(liveKeys));
            this.settled = settled;
            this.hint = hint;
        }

        public boolean sameAs(Summary other) {
            return other != null && view == other.view && settled == other.settled && planned.equals(other.planned)
                    && liveKeys.equals(other.liveKeys) && hint.sameAs(other.hint);
        }
    }

    private static final class Lane {
        State state = State.WAITING;
        long sinceMs;
        int token;
    }

    private final Map<String, Lane> lanes = new LinkedHashMap<>();
    private boolean leftPreparing;
    private boolean settled;

    public static boolean joins(State state, Recorder recorder, boolean streaming, boolean carried) {
        return state == State.WAITING && recorder == Recorder.READY && streaming && carried;
    }

    public static boolean stallIsCamera(boolean streaming, boolean carried, boolean freshFrames) {
        return !(streaming && carried && freshFrames);
    }

    public static boolean keepsNamedRecorder(ChannelRules.Condition condition, boolean cannotOpen,
                                             boolean releasedByDark) {
        return !releasedByDark && (condition == ChannelRules.Condition.STREAMING
                || (condition == ChannelRules.Condition.BRINGING_UP && !cannotOpen));
    }

    static boolean alignsNow(boolean offCycleName, boolean recording, boolean stopRequested) {
        return offCycleName && recording && !stopRequested;
    }

    static boolean bringingUp(Facts lane) {
        if (lane.state == State.STARTING) {
            return true;
        }
        return lane.state == State.WAITING && lane.recorder != Recorder.FAILED && !lane.releasedByDark
                && ((lane.condition == ChannelRules.Condition.BRINGING_UP && !lane.cannotOpen)
                || lane.condition == ChannelRules.Condition.STREAMING);
    }

    private static boolean unavailable(Facts lane) {
        return lane.state != State.LIVE
                && (lane.condition == ChannelRules.Condition.GAVE_UP || lane.recorder == Recorder.FAILED);
    }

    private static boolean cannotRecord(Facts lane) {
        return unavailable(lane) || lane.state != State.LIVE && lane.heldByClose;
    }

    public static Hint hint(List<Facts> lanes) {
        boolean anyLive = false;
        for (Facts lane : lanes) {
            anyLive |= lane.state == State.LIVE;
        }
        if (!anyLive) {
            return allGaveUp(lanes) ? new Hint(Hint.Kind.ALL_GAVE_UP, null) : Hint.NONE;
        }
        for (Facts lane : lanes) {
            if (cannotRecord(lane)) {
                return new Hint(Hint.Kind.LANE_UNAVAILABLE, lane.key);
            }
        }
        String taken = null;
        int takenCount = 0;
        for (Facts lane : lanes) {
            if (lane.state != State.LIVE && lane.condition == ChannelRules.Condition.TAKEN && !lane.releasedByDark) {
                takenCount++;
                if (taken == null) {
                    taken = lane.key;
                }
            }
        }
        if (takenCount >= 2) {
            return new Hint(Hint.Kind.LANES_TAKEN, null);
        }
        return takenCount == 1 ? new Hint(Hint.Kind.LANE_TAKEN, taken) : Hint.NONE;
    }

    public static boolean allGaveUp(List<Facts> lanes) {
        if (lanes.isEmpty()) {
            return false;
        }
        for (Facts lane : lanes) {
            if (!unavailable(lane)) {
                return false;
            }
        }
        return true;
    }

    void begin(Collection<String> planned, long nowMs) {
        lanes.clear();
        for (String key : planned) {
            Lane lane = new Lane();
            lane.sinceMs = nowMs;
            lanes.put(key, lane);
        }
        leftPreparing = false;
        settled = false;
    }

    void drop(String key) {
        lanes.remove(key);
    }

    void clear() {
        lanes.clear();
        leftPreparing = false;
        settled = false;
    }

    List<String> keys() {
        return new ArrayList<>(lanes.keySet());
    }

    State state(String key) {
        Lane lane = lanes.get(key);
        return lane == null ? null : lane.state;
    }

    long sinceMs(String key) {
        Lane lane = lanes.get(key);
        return lane == null ? 0 : lane.sinceMs;
    }

    int token(String key) {
        Lane lane = lanes.get(key);
        return lane == null ? 0 : lane.token;
    }

    boolean current(String key, int token) {
        Lane lane = lanes.get(key);
        return lane != null && lane.token == token;
    }

    int starting(String key, long nowMs) {
        return move(key, State.STARTING, nowMs);
    }

    void live(String key, long nowMs) {
        Lane lane = lanes.get(key);
        if (lane != null) {
            lane.state = State.LIVE;
            lane.sinceMs = nowMs;
        }
    }

    int waiting(String key, long nowMs) {
        return move(key, State.WAITING, nowMs);
    }

    private int move(String key, State state, long nowMs) {
        Lane lane = lanes.get(key);
        if (lane == null) {
            return 0;
        }
        lane.state = state;
        lane.sinceMs = nowMs;
        return ++lane.token;
    }

    Summary summarize(List<Facts> facts) {
        List<String> live = new ArrayList<>();
        boolean anyBringingUp = false;
        for (Facts lane : facts) {
            if (lane.state == State.LIVE) {
                live.add(lane.key);
            } else if (bringingUp(lane)) {
                anyBringingUp = true;
            }
        }
        View view;
        if (!live.isEmpty()) {
            view = View.RECORDING;
        } else if (anyBringingUp && !leftPreparing) {
            view = View.PREPARING;
        } else {
            view = View.WAITING;
        }
        if (view != View.PREPARING) {
            leftPreparing = true;
        }
        if (!settled && !facts.isEmpty() && !anyBringingUp) {
            settled = true;
        }
        return new Summary(view, keys(), live, settled, hint(facts));
    }
}
