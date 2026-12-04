/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import java.util.List;

public final class Whereabouts {

    private static final double EARTH_M = 6_371_008.8d;

    public enum Side {
        IN, OUT, UNSURE
    }

    private Whereabouts() {
    }

    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_M * Math.asin(Math.min(1d, Math.sqrt(a)));
    }

    static double margin(int radius) {
        return Math.max(25d, Math.min(100d, radius / 10d));
    }

    public static Side side(Place place, double lat, double lon, double uncertainty, Boolean wasIn) {
        if (Double.isNaN(uncertainty) || Double.isInfinite(uncertainty)) {
            return Side.UNSURE;
        }
        double d = distance(lat, lon, place.latitude, place.longitude);
        if (Boolean.TRUE.equals(wasIn)) {
            return d - uncertainty > place.radius + margin(place.radius) ? Side.OUT : Side.IN;
        }
        if (d + uncertainty <= place.radius) {
            return Side.IN;
        }
        return d - uncertainty > place.radius ? Side.OUT : Side.UNSURE;
    }

    public static Place where(List<Place> places, double lat, double lon, double uncertainty) {
        Place nearest = null;
        double nearestD = Double.MAX_VALUE;
        boolean unsure = false;
        for (Place p : places) {
            Side s = side(p, lat, lon, uncertainty, null);
            if (s == Side.IN) {
                double d = distance(lat, lon, p.latitude, p.longitude);
                if (d < nearestD) {
                    nearestD = d;
                    nearest = p;
                }
            } else if (s == Side.UNSURE) {
                unsure = true;
            }
        }
        if (nearest != null) {
            return nearest;
        }
        return unsure ? null : ELSEWHERE;
    }

    public static final Place ELSEWHERE = Place.of("elsewhere", "", 0d, 0d, Place.RADIUS_MIN);
}
