/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import com.kooo.evcam.telemetry.Telemetry;

final class ScreenTransitions {

    static final long EVIDENCE_FRESH_MS = 60_000L;
    static final long LOST_MAX_MS = 2 * Telemetry.RETRY_MS + 60_000L;

    enum Edge {
        DARK,
        HEAD_UNIT_SLEEPS,
        WOKE_WHILE_DARK,
        LIT
    }

    static final class State {
        final boolean androidOff;
        final Boolean vehicle;
        final long unknownSinceMs;

        State(boolean androidOff, Boolean vehicle, long unknownSinceMs) {
            this.androidOff = androidOff;
            this.vehicle = vehicle;
            this.unknownSinceMs = unknownSinceMs;
        }

        boolean dark() {
            return androidOff || Boolean.TRUE.equals(vehicle);
        }

        @Override
        public String toString() {
            return "androidOff=" + androidOff + " vehicle=" + vehicle + " unknownSince=" + unknownSinceMs;
        }
    }

    private ScreenTransitions() {
    }

    static boolean litNeedsEvidence(State s) {
        return s.vehicle != null && s.dark();
    }

    static State initial(boolean androidOff) {
        return new State(androidOff, Boolean.TRUE, 0);
    }

    static State verdict(State s, Telemetry.CarLink link, Boolean event, Integer ignition, boolean door, boolean touch,
                         boolean seat, long touchAtMs, long now) {
        if (link == Telemetry.CarLink.UNAVAILABLE) {
            return new State(s.androidOff, null, 0);
        }
        boolean connected = link == Telemetry.CarLink.CONNECTED;
        Boolean e = connected ? event : null;
        Integer i = connected ? ignition : null;
        if (s.androidOff) {
            return new State(true, Boolean.TRUE, 0);
        }
        Boolean plain = VehicleScreen.whileLit(e, i);
        if (Boolean.FALSE.equals(s.vehicle)) {
            if (plain != null) {
                return new State(false, plain, 0);
            }
            long since = s.unknownSinceMs != 0 ? s.unknownSinceMs : now;
            if (now - Math.max(since, touchAtMs) >= LOST_MAX_MS) {
                return new State(false, Boolean.TRUE, 0);
            }
            return new State(false, Boolean.FALSE, since);
        }
        if (!VehicleScreen.becomesLit(e, i, door, touch, connected && seat)) {
            return new State(false, Boolean.TRUE, 0);
        }
        return new State(false, Boolean.FALSE, plain == null ? now : 0);
    }

    static State androidOff(State s) {
        return new State(true, s.vehicle == null ? null : Boolean.TRUE, 0);
    }

    static State androidOn(State s) {
        return new State(false, s.vehicle, 0);
    }

    static boolean linkSettled(Telemetry.CarLink link, Boolean fresh, int knownCount) {
        if (fresh != null) {
            return true;
        }
        if (link == null || link == Telemetry.CarLink.CONNECTING) {
            return false;
        }
        return link != Telemetry.CarLink.CONNECTED || knownCount > 0;
    }

    static Edge edge(State before, State after) {
        boolean wasDark = before.dark();
        boolean isDark = after.dark();
        if (!wasDark) {
            return isDark ? Edge.DARK : null;
        }
        if (!isDark) {
            return Edge.LIT;
        }
        if (!before.androidOff && after.androidOff) {
            return Edge.HEAD_UNIT_SLEEPS;
        }
        if (before.androidOff && !after.androidOff) {
            return Edge.WOKE_WHILE_DARK;
        }
        return null;
    }
}
