/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

final class TurnSignalHold {

    static final long HOLD_MS = 1500L;

    static final class Result {
        final Integer turn;
        final Boolean hazard;

        Result(Integer turn, Boolean hazard) {
            this.turn = turn;
            this.hazard = hazard;
        }
    }

    private boolean everLeft;
    private boolean everRight;
    private long lastLeftOnMs;
    private long lastRightOnMs;

    Result update(long nowMs, Boolean leftOn, Boolean rightOn) {
        if (leftOn == null && rightOn == null) {
            return new Result(null, null);
        }
        if (Boolean.TRUE.equals(leftOn)) {
            everLeft = true;
            lastLeftOnMs = nowMs;
        }
        if (Boolean.TRUE.equals(rightOn)) {
            everRight = true;
            lastRightOnMs = nowMs;
        }
        boolean left = everLeft && nowMs - lastLeftOnMs < HOLD_MS;
        boolean right = everRight && nowMs - lastRightOnMs < HOLD_MS;
        if (left && right) {
            return new Result(VehicleState.TURN_NONE, true);
        }
        if (left) {
            return new Result(VehicleState.TURN_LEFT, false);
        }
        if (right) {
            return new Result(VehicleState.TURN_RIGHT, false);
        }
        return new Result(VehicleState.TURN_NONE, false);
    }
}
