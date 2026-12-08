/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.speedlimit;

public final class LimitRoad {

    public static final int UNKNOWN = 0;
    public static final int MAX_LIMIT = 250;
    public static final int NO_LIMIT = 255;

    public static final int TWO_WAY = 0;
    public static final int FORWARD_ONLY = 1;
    public static final int BACKWARD_ONLY = 2;

    public final int roadClass;
    public final int oneway;
    public final boolean mph;
    public final int forward;
    public final int backward;
    public final int level;
    final int[] lat;
    final int[] lon;

    LimitRoad(int roadClass, int oneway, boolean mph, int forward, int backward, int level, int[] lat, int[] lon) {
        this.roadClass = roadClass;
        this.oneway = oneway;
        this.mph = mph;
        this.forward = forward;
        this.backward = backward;
        this.level = level;
        this.lat = lat;
        this.lon = lon;
    }

    public int points() {
        return lat.length;
    }

    public int latE5(int i) {
        return lat[i];
    }

    public int lonE5(int i) {
        return lon[i];
    }
}
