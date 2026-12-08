/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import com.kooo.evcam.button.DeviceLabel;

import java.util.Objects;

public final class Place {

    public static final int RADIUS_MIN = 50;
    public static final int RADIUS_MAX = 5000;
    public static final int RADIUS_DEFAULT = 600;
    public static final int[] RADIUS_STEPS = {200, 400, 600, 1000};

    public final String id;
    public final String name;
    public final double latitude;
    public final double longitude;
    public final int radius;

    private Place(String id, String name, double latitude, double longitude, int radius) {
        this.id = id;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.radius = radius;
    }

    public static Place of(String id, String name, double latitude, double longitude, int radius) {
        if (id == null || id.isEmpty() || !validLatitude(latitude) || !validLongitude(longitude)
                || radius < RADIUS_MIN || radius > RADIUS_MAX) {
            return null;
        }
        return new Place(id, name == null ? "" : DeviceLabel.clean(name), latitude, longitude, radius);
    }

    public static boolean validLatitude(double v) {
        return !Double.isNaN(v) && v >= -90d && v <= 90d;
    }

    public static boolean validLongitude(double v) {
        return !Double.isNaN(v) && v >= -180d && v <= 180d;
    }

    public Place withName(String name) {
        return new Place(id, name == null ? "" : DeviceLabel.clean(name), latitude, longitude, radius);
    }

    public Place withCenter(double lat, double lon) {
        return validLatitude(lat) && validLongitude(lon) ? new Place(id, name, lat, lon, radius) : this;
    }

    public Place withRadius(int meters) {
        return new Place(id, name, latitude, longitude, Math.max(RADIUS_MIN, Math.min(RADIUS_MAX, meters)));
    }

    public boolean stepRadius() {
        for (int step : RADIUS_STEPS) {
            if (step == radius) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Place)) {
            return false;
        }
        Place p = (Place) o;
        return id.equals(p.id) && name.equals(p.name) && Double.compare(latitude, p.latitude) == 0
                && Double.compare(longitude, p.longitude) == 0 && radius == p.radius;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, latitude, longitude, radius);
    }
}
