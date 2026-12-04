/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.AppCompatTextView;

import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Telemetry;

public abstract class TelemetryTextView extends AppCompatTextView implements Telemetry.Listener {

    private final String user;
    private boolean active;

    protected TelemetryTextView(Context context, AttributeSet attrs, String user) {
        super(context, attrs);
        this.user = user;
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
        if (user == null) {
            return;
        }
        if (!isShown() || getWindowVisibility() != VISIBLE) {
            stop();
            return;
        }
        if (!active) {
            active = true;
            onStart();
            Telemetry.get().addListener(this);
            Telemetry.get().acquire(getContext(), user);
        }
        show();
    }

    private void stop() {
        if (!active) {
            return;
        }
        active = false;
        Telemetry.get().removeListener(this);
        Telemetry.get().release(user);
        onStop();
    }

    @Override
    public final void onReadingsChanged(Readings readings) {
        show();
    }

    protected void onStart() {
    }

    protected void onStop() {
    }

    protected abstract void show();
}
