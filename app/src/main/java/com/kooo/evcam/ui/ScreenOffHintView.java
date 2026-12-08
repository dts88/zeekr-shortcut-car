/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatTextView;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.camera.ChannelRules;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.recording.ScreenOffPlan;
import com.kooo.evcam.screen.ScreenState;
import com.kooo.evcam.telemetry.Telemetry;
import com.kooo.evcam.telemetry.VehicleState;

import java.util.Objects;

public class ScreenOffHintView extends AppCompatTextView {

    private boolean ready;
    private AppConfig config;
    private SharedPreferences.OnSharedPreferenceChangeListener configListener;
    private final Telemetry.Listener vehicleListener = readings -> vehicleChanged();
    private ScreenOffPlan shown;
    private boolean judged;
    private Integer judgedSentry;
    private boolean judgedDriving;
    private boolean judgedVehicleJudges;
    private Runnable onJudged;

    public ScreenOffHintView(Context context) {
        this(context, null);
    }

    public ScreenOffHintView(Context context, AttributeSet attrs) {
        super(context, attrs);
        ready = true;
    }

    public void setOnJudged(Runnable listener) {
        onJudged = listener;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refresh();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        refresh();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        refresh();
    }

    private void refresh() {
        if (!ready) {
            return;
        }
        if (!isShown() || getWindowVisibility() != VISIBLE) {
            stop();
            return;
        }
        if (configListener == null) {
            config = new AppConfig(getContext());
            configListener = config.onScreenOffPlanChanged(this::show);
            Telemetry.get().addListener(vehicleListener);
        }
        show();
    }

    private void stop() {
        if (configListener == null) {
            return;
        }
        config.removeChangeListener(configListener);
        configListener = null;
        Telemetry.get().removeListener(vehicleListener);
    }

    private void vehicleChanged() {
        if (judged && judgedWith(Telemetry.get().latest(), ScreenState.vehicleJudges())) {
            return;
        }
        show();
    }

    private boolean judgedWith(VehicleState vehicle, boolean vehicleJudges) {
        return Objects.equals(vehicle.sentry, judgedSentry)
                && ChannelRules.driving(vehicle.gear, vehicle.speedKmh) == judgedDriving
                && vehicleJudges == judgedVehicleJudges;
    }

    private void show() {
        if (configListener == null) {
            return;
        }
        Context context = getContext();
        VehicleState vehicle = Telemetry.get().latest();
        boolean vehicleJudges = ScreenState.vehicleJudges();
        judged = true;
        judgedSentry = vehicle.sentry;
        judgedDriving = ChannelRules.driving(vehicle.gear, vehicle.speedKmh);
        judgedVehicleJudges = vehicleJudges;
        ScreenOffPlan plan = ScreenOffPlan.of(CameraKeeper.get(context).darkOutlook());
        if (plan != shown) {
            shown = plan;
            setText(plan.text);
        }
        if (onJudged != null) {
            onJudged.run();
        }
    }
}
