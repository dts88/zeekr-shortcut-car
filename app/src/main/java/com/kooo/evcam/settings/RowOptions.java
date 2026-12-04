/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.preference.PreferenceViewHolder;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.kooo.evcam.R;

import java.util.ArrayList;
import java.util.List;

final class RowOptions {

    private static final class Option {
        final CharSequence label;
        boolean checked;
        final SwitchChipsPreference.OptionListener listener;

        Option(CharSequence label, boolean checked, SwitchChipsPreference.OptionListener listener) {
            this.label = label;
            this.checked = checked;
            this.listener = listener;
        }
    }

    private final List<Option> options = new ArrayList<>();
    private CharSequence label;
    private CharSequence note;

    void add(CharSequence text, boolean checked, SwitchChipsPreference.OptionListener listener) {
        options.add(new Option(text, checked, listener));
    }

    boolean setLabel(CharSequence value) {
        if (TextUtils.equals(label, value)) {
            return false;
        }
        label = value;
        return true;
    }

    boolean setNote(CharSequence value) {
        if (TextUtils.equals(note, value)) {
            return false;
        }
        note = value;
        return true;
    }

    boolean setChecked(int index, boolean checked) {
        if (index < 0 || index >= options.size() || options.get(index).checked == checked) {
            return false;
        }
        options.get(index).checked = checked;
        return true;
    }

    void bind(PreferenceViewHolder holder, boolean switchOn, boolean enabled) {
        View row = holder.findViewById(R.id.pref_options);
        ChipGroup chips = (ChipGroup) holder.findViewById(R.id.pref_option_chips);
        if (row == null || chips == null) {
            return;
        }
        boolean show = switchOn && !options.isEmpty();
        row.setVisibility(show ? View.VISIBLE : View.GONE);
        TextView labelView = (TextView) holder.findViewById(R.id.pref_options_label);
        if (labelView != null) {
            labelView.setText(label);
            labelView.setVisibility(TextUtils.isEmpty(label) ? View.GONE : View.VISIBLE);
        }
        TextView noteView = (TextView) holder.findViewById(R.id.pref_options_note);
        if (noteView != null) {
            noteView.setText(note);
            noteView.setVisibility(TextUtils.isEmpty(note) ? View.GONE : View.VISIBLE);
        }
        chips.removeAllViews();
        if (show) {
            bindChips(chips, enabled);
        }
    }

    private void bindChips(ChipGroup chips, boolean enabled) {
        LayoutInflater inflater = LayoutInflater.from(chips.getContext());
        for (Option option : options) {
            Chip chip = (Chip) inflater.inflate(R.layout.pref_option_chip, chips, false);
            chip.setText(option.label);
            chip.setChecked(option.checked);
            chip.setEnabled(enabled && option.listener != null);
            if (option.listener != null) {
                chip.setOnCheckedChangeListener((button, checked) -> {
                    option.checked = checked;
                    option.listener.onChanged(checked);
                });
            }
            chips.addView(chip);
        }
    }
}
