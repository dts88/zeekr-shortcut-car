/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class SideViewDismissal {
    private Integer dismissedTurn;
    private boolean dismissedLeftLight;
    private boolean dismissedRightLight;

    public void dismiss(int turn) {
        if (turn == 1 || turn == 2) {
            dismissedTurn = turn;
        }
    }

    public boolean suppress(Integer turn, Boolean hazard) {
        if (dismissedTurn == null) {
            return false;
        }
        if (Boolean.TRUE.equals(hazard) || (turn != null && !dismissedTurn.equals(turn))) {
            dismissedTurn = null;
            return false;
        }
        return true;
    }

    public void dismissLight(int lane) {
        if (lane == LaneCycle.LEFT) {
            dismissedLeftLight = true;
        } else if (lane == LaneCycle.RIGHT) {
            dismissedRightLight = true;
        }
    }

    public boolean suppressLight(int lane, boolean lit) {
        boolean left = lane == LaneCycle.LEFT;
        if (!(left ? dismissedLeftLight : lane == LaneCycle.RIGHT && dismissedRightLight)) {
            return false;
        }
        if (!lit) {
            if (left) {
                dismissedLeftLight = false;
            } else {
                dismissedRightLight = false;
            }
            return false;
        }
        return true;
    }
}
