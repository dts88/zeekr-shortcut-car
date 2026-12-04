/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.speedlimit;

final class Tiles {

    static final int ZOOM = 14;
    static final int SIZE = 1 << ZOOM;
    private static final double EARTH_M = 40075016.686;

    private Tiles() {
    }

    static double fx(double lonDeg) {
        return (lonDeg + 180.0) / 360.0 * SIZE;
    }

    static double fy(double latDeg) {
        double lat = Math.toRadians(latDeg);
        return (1.0 - Math.log(Math.tan(lat) + 1.0 / Math.cos(lat)) / Math.PI) / 2.0 * SIZE;
    }

    static int clamp(double v) {
        int i = (int) Math.floor(v);
        return Math.max(0, Math.min(SIZE - 1, i));
    }

    static double tileMetres(double latDeg) {
        return EARTH_M * Math.cos(Math.toRadians(latDeg)) / SIZE;
    }

    static long key(int x, int y) {
        return ((long) x << 16) | (y & 0xFFFF);
    }
}
