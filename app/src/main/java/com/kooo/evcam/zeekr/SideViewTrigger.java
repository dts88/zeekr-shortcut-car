/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

final class SideViewTrigger {

    static final long HOLD_AFTER_SIGNAL_MS = 1000L;
    static final long FADE_MS = 1000L;
    static final long READY_GRACE_MS = 30_000L;

    enum Cause {
        TURN,
        TURN_TOWARD_CAR,
        BLIND_SPOT,
        DOOR_WARNING;

        boolean signalled() {
            return this == TURN || this == TURN_TOWARD_CAR;
        }
    }

    static final class Side {
        final int lane;
        final boolean shown;
        final Cause cause;
        final long fadeMs;

        Side(int lane, boolean shown, Cause cause, long fadeMs) {
            this.lane = lane;
            this.shown = shown;
            this.cause = cause;
            this.fadeMs = fadeMs;
        }
    }

    static final class Result {
        final boolean attached;
        final Side left;
        final Side right;
        final int lane;
        final boolean shown;
        final Cause cause;
        final long fadeMs;
        final long wakeAt;
        final boolean graceEnded;

        Result(boolean attached, Side left, Side right, int lane, boolean shown, Cause cause, long fadeMs,
               long wakeAt, boolean graceEnded) {
            this.attached = attached;
            this.left = left;
            this.right = right;
            this.lane = lane;
            this.shown = shown;
            this.cause = cause;
            this.fadeMs = fadeMs;
            this.wakeAt = wakeAt;
            this.graceEnded = graceEnded;
        }

        Side side(int lane) {
            return lane == LaneCycle.RIGHT ? right : left;
        }
    }

    private static final class Track {
        final int lane;
        boolean showing;
        long since;
        long holdUntil;
        long fadeUntil;
        Cause cause;

        Track(int lane) {
            this.lane = lane;
        }

        void step(long now, Cause want, boolean fade) {
            if (want != null) {
                if (!showing) {
                    since = now;
                }
                showing = true;
                holdUntil = 0;
                fadeUntil = 0;
                cause = want;
                return;
            }
            cause = null;
            if (!showing) {
                return;
            }
            if (holdUntil == 0) {
                holdUntil = now + HOLD_AFTER_SIGNAL_MS;
            }
            if (now >= holdUntil && fadeUntil == 0) {
                fadeUntil = fade ? holdUntil + FADE_MS : holdUntil;
            }
            if (fadeUntil != 0 && now >= fadeUntil) {
                clear();
            }
        }

        void clear() {
            showing = false;
            since = 0;
            holdUntil = 0;
            fadeUntil = 0;
            cause = null;
        }

        long wakeAt() {
            return !showing ? 0 : fadeUntil != 0 ? fadeUntil : holdUntil;
        }

        Side snapshot(long now) {
            return new Side(lane, showing, cause, showing && fadeUntil != 0 ? fadeUntil - now : 0);
        }
    }

    private SideViewDismissal dismissal = new SideViewDismissal();
    private final Track left = new Track(LaneCycle.LEFT);
    private final Track right = new Track(LaneCycle.RIGHT);
    private int lastLane = LaneCycle.LEFT;
    private boolean driving;
    private long readyUntil;
    private boolean leftLit;
    private boolean rightLit;

    Result update(long now, SideViewDecision.Input in, boolean blocked) {
        if (blocked || SideViewDecision.factoryViewActive(in)) {
            left.clear();
            right.clear();
            driving = false;
            readyUntil = 0;
            return result(now, false, false, false);
        }
        int signalled = in.turnSignal == null ? SideViewDecision.NONE
                : in.turnSignal == 1 ? LaneCycle.LEFT : in.turnSignal == 2 ? LaneCycle.RIGHT : SideViewDecision.NONE;
        in.showing = signalled != SideViewDecision.NONE && track(signalled).showing ? signalled : SideViewDecision.NONE;
        boolean turnSuppressed = dismissal.suppress(in.turnSignal, in.hazard);
        int turn = turnSuppressed ? SideViewDecision.NONE : SideViewDecision.turnLane(in);
        leftLit = SideViewDecision.lit(in, LaneCycle.LEFT);
        rightLit = SideViewDecision.lit(in, LaneCycle.RIGHT);
        boolean leftOk = !dismissal.suppressLight(LaneCycle.LEFT, leftLit) && leftLit;
        boolean rightOk = !dismissal.suppressLight(LaneCycle.RIGHT, rightLit) && rightLit;
        left.step(now, want(in, LaneCycle.LEFT, turn, leftOk), in.fade);
        right.step(now, want(in, LaneCycle.RIGHT, turn, rightOk), in.fade);

        boolean drivingNow = SideViewDecision.shouldStayReady(in);
        boolean graceEnded = false;
        if (drivingNow) {
            readyUntil = 0;
        } else if (driving) {
            readyUntil = now + READY_GRACE_MS;
        } else if (readyUntil != 0 && now >= readyUntil) {
            readyUntil = 0;
            graceEnded = true;
        }
        driving = drivingNow;
        return result(now, true, drivingNow || readyUntil != 0, graceEnded);
    }

    private static Cause want(SideViewDecision.Input in, int lane, int turn, boolean lightOk) {
        boolean blindSpot = lightOk && SideViewDecision.blindSpotLit(in, lane);
        if (blindSpot && SideViewDecision.signalsToward(in, lane)) {
            return Cause.TURN_TOWARD_CAR;
        }
        if (turn == lane && in.mode.showsTurnSignal()) {
            return Cause.TURN;
        }
        if (lightOk && SideViewDecision.doorWarningLit(in, lane)) {
            return Cause.DOOR_WARNING;
        }
        return blindSpot && in.mode.showsBlindSpot() ? Cause.BLIND_SPOT : null;
    }

    private Result result(long now, boolean open, boolean ready, boolean graceEnded) {
        int first = first();
        if (first != SideViewDecision.NONE) {
            lastLane = first;
        }
        Side l = left.snapshot(now);
        Side r = right.snapshot(now);
        Side p = first == LaneCycle.RIGHT ? r : first == LaneCycle.LEFT ? l : null;
        boolean attached = open && (p != null || ready);
        long wakeAt = earliest(earliest(left.wakeAt(), right.wakeAt()), readyUntil);
        return new Result(attached, l, r, p != null ? first : lastLane, p != null, p != null ? p.cause : null,
                p != null ? p.fadeMs : 0, wakeAt, graceEnded);
    }

    private int first() {
        if (left.cause != null && left.cause.signalled()) {
            return LaneCycle.LEFT;
        }
        if (right.cause != null && right.cause.signalled()) {
            return LaneCycle.RIGHT;
        }
        int wanted = earlier(left, right, true);
        return wanted != SideViewDecision.NONE ? wanted : earlier(left, right, false);
    }

    private static int earlier(Track a, Track b, boolean wanted) {
        boolean aIn = a.showing && (a.cause != null) == wanted;
        boolean bIn = b.showing && (b.cause != null) == wanted;
        if (aIn && bIn) {
            return a.since <= b.since ? a.lane : b.lane;
        }
        return aIn ? a.lane : bIn ? b.lane : SideViewDecision.NONE;
    }

    private static long earliest(long a, long b) {
        if (a == 0) {
            return b;
        }
        return b == 0 ? a : Math.min(a, b);
    }

    private Track track(int lane) {
        return lane == LaneCycle.RIGHT ? right : left;
    }

    void dismiss(int lane) {
        Track t = track(lane);
        if (t.showing) {
            dismissal.dismiss(lane == LaneCycle.LEFT ? 1 : 2);
            if (lane == LaneCycle.LEFT ? leftLit : rightLit) {
                dismissal.dismissLight(lane);
            }
        }
        t.clear();
    }

    void reset() {
        left.clear();
        right.clear();
        driving = false;
        readyUntil = 0;
        leftLit = false;
        rightLit = false;
        dismissal = new SideViewDismissal();
    }
}
