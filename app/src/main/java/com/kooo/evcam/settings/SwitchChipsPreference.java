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

public class SwitchChipsPreference extends SwitchPreferenceCompat implements PreferenceRows.OwnLayout {

    public interface OptionListener {
        void onChanged(boolean checked);
    }

    private final RowOptions options = new RowOptions();
    private CharSequence value;

    public SwitchChipsPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.pref_row_switch_chips);
        setWidgetLayoutResource(R.layout.pref_widget_switch);
    }

    public void setValue(CharSequence value) {
        if (!TextUtils.equals(this.value, value)) {
            this.value = value;
            notifyChanged();
        }
    }

    public void setOptionsLabel(CharSequence label) {
        if (options.setLabel(label)) {
            notifyChanged();
        }
    }

    public void setOptionsNote(CharSequence note) {
        if (options.setNote(note)) {
            notifyChanged();
        }
    }

    public void addOption(CharSequence label, boolean checked, OptionListener listener) {
        options.add(label, checked, listener);
        notifyChanged();
    }

    public void addUnavailableOption(CharSequence label) {
        options.add(label, false, null);
        notifyChanged();
    }

    public void setOptionChecked(int index, boolean checked) {
        if (options.setChecked(index, checked)) {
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
        options.bind(holder, isChecked(), isEnabled());
    }
}
