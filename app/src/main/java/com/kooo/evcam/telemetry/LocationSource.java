/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.HandlerThread;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.kooo.evcam.AppLog;

final class LocationSource implements LocationListener {

    private static final String TAG = "LocationSource";
    private static final long MIN_INTERVAL_MS = 500L;

    private final Telemetry telemetry;
    private LocationManager manager;
    private HandlerThread thread;
    private volatile String status = "not started";
    private volatile Telemetry.LocationLink link = Telemetry.LocationLink.OFF;

    LocationSource(Telemetry telemetry) {
        this.telemetry = telemetry;
    }

    void start(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            status = "no permission";
            link = Telemetry.LocationLink.NO_PERMISSION;
            telemetry.locationReported(this, status);
            return;
        }
        manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            status = "no service";
            link = Telemetry.LocationLink.OFF;
            telemetry.locationReported(this, status);
            return;
        }
        thread = new HandlerThread("Telemetry-Location");
        thread.start();
        StringBuilder subscribed = new StringBuilder();
        StringBuilder failed = new StringBuilder();
        boolean denied = false;
        for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (!manager.isProviderEnabled(provider)) {
                    failed.append(provider).append("=off ");
                    continue;
                }
                manager.requestLocationUpdates(provider, MIN_INTERVAL_MS, 0f, this, thread.getLooper());
                subscribed.append(provider).append(' ');
                Location last = manager.getLastKnownLocation(provider);
                if (last != null) {
                    onLocationChanged(last);
                }
            } catch (Exception e) {
                denied |= e instanceof SecurityException;
                failed.append(provider).append('=').append(e.getClass().getSimpleName()).append(' ');
                AppLog.w(TAG, "订阅 " + provider + " 失败: " + e);
            }
        }
        status = subscribed.length() > 0 ? "subscribed " + subscribed.toString().trim()
                : "no provider";
        if (failed.length() > 0) {
            status += " (" + failed.toString().trim() + ")";
        }
        link = subscribed.length() > 0 ? Telemetry.LocationLink.ON
                : denied ? Telemetry.LocationLink.NO_PERMISSION : Telemetry.LocationLink.OFF;
        telemetry.locationReported(this, status);
    }

    void stop() {
        LocationManager m = manager;
        manager = null;
        if (m != null) {
            try {
                m.removeUpdates(this);
            } catch (Exception e) {
                AppLog.w(TAG, "取消定位订阅失败: " + e);
            }
        }
        HandlerThread t = thread;
        thread = null;
        if (t != null) {
            t.quitSafely();
        }
        status = "stopped";
    }

    Telemetry.LocationLink link() {
        return link;
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        final double lat = location.getLatitude();
        final double lon = location.getLongitude();
        final Float accuracy = location.hasAccuracy() ? location.getAccuracy() : null;
        final Float bearing = location.hasBearing() ? location.getBearing() : null;
        final long at = location.getElapsedRealtimeNanos() > 0L
                ? location.getElapsedRealtimeNanos() / 1_000_000L : android.os.SystemClock.elapsedRealtime();
        final boolean hasSpeed = location.hasSpeed() && !telemetry.hasCarSpeed();
        final float kmh = location.getSpeed() * 3.6f;
        telemetry.edit(this, b -> {
            b.position(lat, lon, accuracy, at, bearing);
            if (hasSpeed) {
                b.speedKmh(kmh);
            }
        });
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(@NonNull String provider) {
    }

    @Override
    public void onProviderDisabled(@NonNull String provider) {
    }
}
