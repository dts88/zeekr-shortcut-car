/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.util.AttributeSet;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;
import com.kooo.evcam.telemetry.Telemetry;

public class SentryStatusView extends TelemetryTextView {

    public SentryStatusView(Context context) {
        this(context, null);
    }

    public SentryStatusView(Context context, AttributeSet attrs) {
        super(context, attrs, "sentry-status");
    }

    @Override
    protected void show() {
        Integer sentry = Telemetry.get().latest().sentry;
        int text;
        boolean on = false;
        if (sentry == null) {
            text = Telemetry.get().readings().version > 0
                    ? R.string.sentry_status_unknown : R.string.sentry_status_reading;
        } else if (sentry == com.kooo.evcam.telemetry.Sentry.ALARM) {
            text = R.string.sentry_status_alarm;
            on = true;
        } else if (sentry == com.kooo.evcam.telemetry.Sentry.ALERT) {
            text = R.string.sentry_status_alert;
            on = true;
        } else if (sentry == 2) {
            text = R.string.sentry_status_armed;
            on = true;
        } else if (sentry == 1) {
            text = R.string.sentry_status_on;
            on = true;
        } else {
            text = R.string.sentry_status_off;
        }
        setText(text);
        setTextColor(ContextCompat.getColor(getContext(), on ? R.color.energy : R.color.text_secondary));
    }
}
