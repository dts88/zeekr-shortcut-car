/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.speedlimit;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Telemetry;
import com.kooo.evcam.telemetry.VehicleState;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class LimitDisplay implements Telemetry.Listener {

    public interface Sink {
        void show(LimitMatcher.Match match);
    }

    private static final String TAG = "LimitDisplay";
    private static final String USER = "speed-limit";
    private static final long STALE_MS = 5000L;

    private static volatile LimitDisplay current;

    private final Context app;
    private final Sink sink;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LimitMatcher.Tracker tracker = new LimitMatcher.Tracker();
    private HandlerThread thread;
    private Handler worker;
    private LimitAtlas atlas;
    private LimitMatcher.Match lastShown;
    private Long lastFixAt;
    private boolean running;

    public LimitDisplay(Context context, Sink sink) {
        this.app = context.getApplicationContext();
        this.sink = sink;
    }

    public static void packagesChanged() {
        LimitDisplay d = current;
        if (d != null) {
            d.reload();
        }
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        current = this;
        thread = new HandlerThread("SpeedLimit");
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(this::openAtlas);
        Telemetry.get().addListener(this);
        Telemetry.get().acquire(app, USER);
    }

    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        if (current == this) {
            current = null;
        }
        Telemetry.get().removeListener(this);
        Telemetry.get().release(USER);
        Handler w = worker;
        HandlerThread t = thread;
        worker = null;
        thread = null;
        if (w != null) {
            w.post(() -> {
                closeAtlas();
                tracker.reset();
                lastShown = null;
            });
        }
        if (t != null) {
            t.quitSafely();
        }
        lastFixAt = null;
        sink.show(null);
    }

    private void reload() {
        Handler w = worker;
        if (w != null) {
            w.post(() -> {
                closeAtlas();
                tracker.reset();
                openAtlas();
                publish(null);
            });
        }
    }

    @Override
    public void onReadingsChanged(Readings readings) {
        Handler w = worker;
        if (w == null) {
            return;
        }
        VehicleState v = Telemetry.get().latest();
        Long at = v.latitude == null || v.longitude == null ? null : v.positionAt;
        if (at != null && at.equals(lastFixAt)) {
            return;
        }
        if (at == null && lastFixAt == null) {
            return;
        }
        lastFixAt = at;
        w.post(() -> handle(at == null ? null : v));
    }

    private void handle(VehicleState v) {
        LimitMatcher.Match match = null;
        if (v != null && atlas != null && !atlas.isEmpty() && v.positionAt != null
                && SystemClock.elapsedRealtime() - v.positionAt <= STALE_MS) {
            try {
                match = LimitMatcher.match(atlas, v.latitude, v.longitude, v.positionAccuracy,
                        v.positionBearing, v.speedKmh);
            } catch (IOException e) {
                AppLog.w(TAG, "读限速数据出错: " + e.getClass().getSimpleName());
            }
        }
        publish(tracker.update(match));
    }

    private void publish(LimitMatcher.Match shown) {
        if (Objects.equals(shown, lastShown)) {
            return;
        }
        lastShown = shown;
        main.post(() -> {
            if (running) {
                sink.show(shown);
            }
        });
    }

    private void openAtlas() {
        List<String> skipped = new ArrayList<>();
        atlas = LimitAtlas.open(new LimitStore(app).files(), skipped);
        if (!skipped.isEmpty()) {
            AppLog.w(TAG, "打不开的限速包: " + skipped);
        }
    }

    private void closeAtlas() {
        if (atlas != null) {
            atlas.close();
            atlas = null;
        }
    }
}
