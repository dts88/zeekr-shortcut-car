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
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.kooo.evcam.R;

public class SegmentedPreference extends Preference implements PreferenceRows.OwnLayout {

    private CharSequence[] entries = new CharSequence[0];
    private String[] values = new String[0];
    private String value;
    private String offValue;
    private CharSequence note;
    private java.util.Set<String> unusable = java.util.Collections.emptySet();

    public SegmentedPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.pref_row_segmented);
        setPersistent(false);
        setSelectable(false);
    }

    void setOptions(CharSequence[] entries, String[] values) {
        if (entries == null || values == null || entries.length != values.length) {
            throw new IllegalArgumentException(getKey() + ": 名字和取值对不上");
        }
        this.entries = entries;
        this.values = values;
        notifyChanged();
    }

    void setValue(String value) {
        boolean wasOff = shouldDisableDependents();
        this.value = value;
        dependentsFollow(wasOff);
        notifyChanged();
    }

    void setOffValue(String offValue) {
        boolean wasOff = shouldDisableDependents();
        this.offValue = offValue;
        dependentsFollow(wasOff);
    }

    void setUnusable(String... values) {
        unusable = new java.util.HashSet<>(java.util.Arrays.asList(values));
        notifyChanged();
    }

    void setNote(CharSequence note) {
        if (!TextUtils.equals(this.note, note)) {
            this.note = note;
            notifyChanged();
        }
    }

    @Override
    public boolean shouldDisableDependents() {
        return (offValue != null && offValue.equals(value)) || super.shouldDisableDependents();
    }

    private void dependentsFollow(boolean wasOff) {
        boolean off = shouldDisableDependents();
        if (off != wasOff) {
            notifyDependencyChange(off);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        if (holder.findViewById(android.R.id.title) instanceof TextView) {
            ((TextView) holder.findViewById(android.R.id.title)).setTextColor(
                    androidx.core.content.ContextCompat.getColorStateList(getContext(), R.color.pref_title));
        }
        if (holder.findViewById(R.id.pref_segment_note) instanceof TextView) {
            TextView noteView = (TextView) holder.findViewById(R.id.pref_segment_note);
            noteView.setText(note);
            noteView.setVisibility(TextUtils.isEmpty(note) ? View.GONE : View.VISIBLE);
        }
        if (!(holder.findViewById(R.id.segments) instanceof ViewGroup)) {
            return;
        }
        boolean[] usable = new boolean[values.length];
        for (int i = 0; i < values.length; i++) {
            usable[i] = !unusable.contains(values[i]);
        }
        Segments.fill((ViewGroup) holder.findViewById(R.id.segments), entries, indexOf(value), isEnabled(), usable,
                index -> pick(values[index]));
    }

    private int indexOf(String target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(target)) {
                return i;
            }
        }
        return -1;
    }

    private void pick(String target) {
        if (callChangeListener(target)) {
            setValue(target);
        }
    }
}
