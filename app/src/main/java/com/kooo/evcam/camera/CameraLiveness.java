/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class CameraLiveness {

    public static final long STUCK_MS = 8000L;

    public static final long RETRY_GAP_MS = 12000L;

    public static final int MAX_ATTEMPTS = 3;

    public static final long COOL_OFF_MS = 60000L;

    public static final int MAX_CYCLES = 3;

    private CameraLiveness() {
    }

    public enum Action {
        NONE,
        RESET,
        GIVE_UP,
        STOP
    }

    public static final class State {
        private int attempts;
        private long lastResetMs;
        private boolean gaveUp;
        private long gaveUpAtMs;
        private int cycles;
        private boolean stopped;

        public int attempts() {
            return attempts;
        }

        public boolean gaveUp() {
            return gaveUp;
        }

        public boolean stopped() {
            return stopped;
        }

        public int cycles() {
            return cycles;
        }

        private void clear() {
            attempts = 0;
            lastResetMs = 0;
            gaveUp = false;
            gaveUpAtMs = 0;
            cycles = 0;
            stopped = false;
        }

        public void released() {
            clear();
        }

        public boolean liftStop() {
            if (!stopped) {
                return false;
            }
            clear();
            return true;
        }

        public boolean registerChanged() {
            return liftStop();
        }
    }

    public static Action step(State state, boolean wantsFrames, long frameAgeMs, long now) {
        if (!wantsFrames || frameAgeMs < STUCK_MS) {
            state.clear();
            return Action.NONE;
        }
        if (state.stopped) {
            return Action.NONE;
        }
        if (state.gaveUp) {
            if (now - state.gaveUpAtMs < COOL_OFF_MS) {
                return Action.NONE;
            }
            int cycles = state.cycles;
            state.clear();
            state.cycles = cycles;
        }
        if (state.lastResetMs != 0 && now - state.lastResetMs < RETRY_GAP_MS) {
            return Action.NONE;
        }
        if (state.attempts >= MAX_ATTEMPTS) {
            state.gaveUp = true;
            state.gaveUpAtMs = now;
            state.cycles++;
            if (state.cycles >= MAX_CYCLES) {
                state.stopped = true;
                return Action.STOP;
            }
            return Action.GIVE_UP;
        }
        state.attempts++;
        state.lastResetMs = now;
        return Action.RESET;
    }
}
