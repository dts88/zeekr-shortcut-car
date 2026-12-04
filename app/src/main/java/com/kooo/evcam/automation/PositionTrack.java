/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

public final class PositionTrack {

    static final long STALE_MS = 30_000L;
    static final float ACCURACY_UNKNOWN_M = 100f;

    private boolean has;
    private double lat;
    private double lon;
    private float accuracy;
    private long fixAt;
    private double travelled;
    private Float speedKmh;
    private long speedAt;

    public void update(Double latitude, Double longitude, Float accuracyM, Long fixAtMs, Float speed, long now) {
        advance(now);
        if (latitude != null && longitude != null) {
            long at = fixAtMs != null ? fixAtMs : now;
            boolean fresh = !has || at != fixAt || latitude != lat || longitude != lon;
            if (fresh) {
                has = true;
                lat = latitude;
                lon = longitude;
                accuracy = accuracyM != null && accuracyM >= 0f ? accuracyM : ACCURACY_UNKNOWN_M;
                fixAt = at;
                travelled = Math.max(0d, travelledSince(at, now));
            }
        }
        speedKmh = speed;
        speedAt = now;
    }

    private double travelledSince(long at, long now) {
        if (speedKmh == null || now <= at) {
            return 0d;
        }
        return Math.abs(speedKmh) / 3.6d * (now - at) / 1000d;
    }

    private void advance(long now) {
        if (has && speedKmh != null && now > speedAt) {
            travelled += Math.abs(speedKmh) / 3.6d * (now - speedAt) / 1000d;
        }
        speedAt = Math.max(speedAt, now);
    }

    public boolean hasFix() {
        return has;
    }

    public double latitude() {
        return lat;
    }

    public double longitude() {
        return lon;
    }

    public double uncertainty(long now) {
        if (!has) {
            return Double.POSITIVE_INFINITY;
        }
        if (speedKmh == null && now - fixAt > STALE_MS) {
            return Double.POSITIVE_INFINITY;
        }
        double moved = travelled;
        if (speedKmh != null && now > speedAt) {
            moved += Math.abs(speedKmh) / 3.6d * (now - speedAt) / 1000d;
        }
        return accuracy + moved;
    }

    public void clear() {
        has = false;
        travelled = 0d;
        speedKmh = null;
    }
}
