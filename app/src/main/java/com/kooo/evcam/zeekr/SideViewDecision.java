/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.camera.ChannelRules;

public final class SideViewDecision {

    public static final int NONE = -1;

    private SideViewDecision() {
    }

    public enum Mode {
        MINIMAL(AppConfig.SIDE_VIEW_MODE_MINIMAL),
        STANDARD(AppConfig.SIDE_VIEW_MODE_STANDARD),
        FULL(AppConfig.SIDE_VIEW_MODE_FULL);

        public final String value;

        Mode(String value) {
            this.value = value;
        }

        public static Mode of(String value) {
            for (Mode mode : values()) {
                if (mode.value.equals(value)) {
                    return mode;
                }
            }
            return STANDARD;
        }

        public static Mode fromAddOns(boolean blindSpotAlert) {
            return blindSpotAlert ? FULL : STANDARD;
        }

        boolean showsTurnSignal() {
            return this != MINIMAL;
        }

        boolean showsBlindSpot() {
            return this == FULL;
        }
    }

    public static final class Input {
        public Integer turnSignal;
        public Boolean hazard;
        public String gear;
        public Boolean stock360Shown;
        public Boolean stockPopupShown;
        public Boolean parkAssistOn;
        public Float speedKmh;
        public int minSpeedKmh;
        public int showing = NONE;
        public Boolean blindSpotLeft;
        public Boolean blindSpotRight;
        public Boolean doorWarningLeft;
        public Boolean doorWarningRight;
        public Mode mode = Mode.STANDARD;
        public boolean fade;
    }

    static int turnLane(Input in) {
        if (factoryViewActive(in)) {
            return NONE;
        }
        if (Boolean.TRUE.equals(in.hazard) || in.turnSignal == null) {
            return NONE;
        }
        int lane;
        if (in.turnSignal == 1) {
            lane = LaneCycle.LEFT;
        } else if (in.turnSignal == 2) {
            lane = LaneCycle.RIGHT;
        } else {
            return NONE;
        }
        if (in.showing == lane) {
            return lane;
        }
        if (in.minSpeedKmh > 0 && in.speedKmh != null && in.speedKmh < in.minSpeedKmh) {
            return NONE;
        }
        return lane;
    }

    static boolean lit(Input in, int lane) {
        return blindSpotLit(in, lane) || doorWarningLit(in, lane);
    }

    static boolean blindSpotLit(Input in, int lane) {
        return Boolean.TRUE.equals(lane == LaneCycle.LEFT ? in.blindSpotLeft : in.blindSpotRight);
    }

    static boolean doorWarningLit(Input in, int lane) {
        return Boolean.TRUE.equals(lane == LaneCycle.LEFT ? in.doorWarningLeft : in.doorWarningRight);
    }

    static boolean signalsToward(Input in, int lane) {
        if (Boolean.TRUE.equals(in.hazard) || in.turnSignal == null) {
            return false;
        }
        return lane == LaneCycle.LEFT ? in.turnSignal == 1 : in.turnSignal == 2;
    }

    public static boolean shouldStayReady(Input in) {
        return "D".equals(in.gear) && !factoryViewActive(in);
    }

    public static boolean surroundCanShow(ChannelRules.Condition surround) {
        return surround == null
                || surround == ChannelRules.Condition.STREAMING
                || surround == ChannelRules.Condition.BRINGING_UP;
    }

    public static boolean factoryViewActive(Input in) {
        return "R".equals(in.gear)
                || Boolean.TRUE.equals(in.stock360Shown)
                || Boolean.TRUE.equals(in.stockPopupShown)
                || Boolean.TRUE.equals(in.parkAssistOn);
    }
}
