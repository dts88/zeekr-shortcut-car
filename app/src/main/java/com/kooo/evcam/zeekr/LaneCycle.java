/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class LaneCycle {

    public static final int FRONT = 0;
    public static final int REAR = 1;
    public static final int LEFT = 2;
    public static final int RIGHT = 3;
    public static final int CABIN_REAR = 4;

    private static final int[] CLOCKWISE = {REAR, LEFT, FRONT, RIGHT};

    private static final int[] FRONT_REAR = {REAR, FRONT};

    private static final int[] REAR_CABIN = {REAR, CABIN_REAR};

    private LaneCycle() {
    }

    public static int next(int current, boolean clockwise, MirrorViews views) {
        int[] ring = ring(views);
        int position = indexIn(ring, current);
        if (position < 0) {
            return REAR;
        }
        int step = clockwise ? 1 : -1;
        int next = (position + step + ring.length) % ring.length;
        return ring[next];
    }

    public static boolean isOnRing(int lane, MirrorViews views) {
        return indexIn(ring(views), lane) >= 0;
    }

    public static boolean isMirrored(int lane) {
        return lane == REAR || lane == CABIN_REAR;
    }

    public static String labelOf(int lane) {
        switch (lane) {
            case FRONT: return "前";
            case REAR: return "后";
            case LEFT: return "左";
            case RIGHT: return "右";
            case CABIN_REAR: return "后座舱";
            default: return "?";
        }
    }

    private static int[] ring(MirrorViews views) {
        switch (views) {
            case FRONT_REAR:
                return FRONT_REAR;
            case REAR_CABIN:
                return REAR_CABIN;
            case FOUR:
            default:
                return CLOCKWISE;
        }
    }

    private static int indexIn(int[] ring, int lane) {
        for (int i = 0; i < ring.length; i++) {
            if (ring[i] == lane) {
                return i;
            }
        }
        return -1;
    }
}
