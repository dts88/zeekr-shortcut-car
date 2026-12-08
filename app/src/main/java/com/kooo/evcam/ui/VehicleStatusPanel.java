/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;
import com.kooo.evcam.telemetry.InfoBar;
import com.kooo.evcam.telemetry.InfoBarLayout;
import com.kooo.evcam.telemetry.InfoBarRenderer;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Telemetry;

public class VehicleStatusPanel extends View implements Telemetry.Listener {

    private static final String USER = "vehicle-status";

    private final AppConfig config;
    private final InfoBarLayout.Arrangement arrangement = InfoBarLayout.panel();
    private InfoBarRenderer renderer;
    private boolean active;
    private SharedPreferences.OnSharedPreferenceChangeListener listener;

    public VehicleStatusPanel(Context context) {
        this(context, null);
    }

    public VehicleStatusPanel(Context context, AttributeSet attrs) {
        super(context, attrs);
        config = new AppConfig(context);
        final float radius = context.getResources().getDimension(R.dimen.corner_radius);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        listener = config.onVehicleStatusChanged(this::refresh);
        refresh();
    }

    @Override
    protected void onDetachedFromWindow() {
        config.removeChangeListener(listener);
        listener = null;
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        refresh();
    }

    private void refresh() {
        boolean enabled = config.isVehicleStatusEnabled();
        setVisibility(enabled ? VISIBLE : GONE);
        boolean shouldRun = enabled && isAttachedToWindow() && getWindowVisibility() == VISIBLE;
        if (shouldRun && !active) {
            active = true;
            Telemetry.get().addListener(this);
            Telemetry.get().acquire(getContext(), USER);
        } else if (!shouldRun && active) {
            stop();
        }
        renderer = null;
        invalidate();
    }

    private void stop() {
        if (!active) {
            return;
        }
        active = false;
        Telemetry.get().removeListener(this);
        Telemetry.get().release(USER);
    }

    @Override
    public void onReadingsChanged(Readings readings) {
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float ratio = (float) arrangement.height / arrangement.width;
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Math.round(width * ratio);
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            int room = MeasureSpec.getSize(heightMeasureSpec);
            if (height > room) {
                height = room;
                width = Math.round(room / ratio);
            }
        }
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        renderer = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        if (renderer == null || renderer.width() != getWidth()) {
            if (renderer != null) {
                renderer.recycle();
            }
            float scale = getWidth() / (float) arrangement.width;
            renderer = new InfoBarRenderer(getContext(), arrangement, scale);
        }
        renderer.renderIfDue(Telemetry.get().latest());
        canvas.drawBitmap(renderer.bitmap(), 0, 0, null);
    }
}
