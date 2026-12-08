/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.widget.TextView;

import androidx.preference.PreferenceViewHolder;
import androidx.preference.SwitchPreferenceCompat;

import com.kooo.evcam.R;

public class SwitchNavPreference extends SwitchPreferenceCompat implements PreferenceRows.OwnLayout {

    private CharSequence value;

    public SwitchNavPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.pref_row_switch_nav);
        setWidgetLayoutResource(R.layout.pref_widget_switch);
    }

    public void showSentryStatus() {
        setLayoutResource(R.layout.pref_row_switch_nav_sentry);
    }

    public CharSequence getValue() {
        return value;
    }

    public void setValue(CharSequence value) {
        if (!TextUtils.equals(this.value, value)) {
            this.value = value;
            notifyChanged();
        }
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        TextView valueView = (TextView) holder.findViewById(R.id.pref_value);
        if (valueView != null) {
            valueView.setText(value);
            valueView.setVisibility(TextUtils.isEmpty(value) ? View.GONE : View.VISIBLE);
        }
        View toggle = holder.findViewById(android.R.id.widget_frame);
        if (toggle != null) {
            toggle.setEnabled(isEnabled());
            toggle.setContentDescription(getTitle());
            toggle.setOnClickListener(v -> {
                if (!isEnabled()) {
                    return;
                }
                boolean next = !isChecked();
                if (callChangeListener(next)) {
                    setChecked(next);
                }
            });
        }
    }

    @Override
    protected void onClick() {
    }
}
