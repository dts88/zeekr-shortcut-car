/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceViewHolder;

import com.kooo.evcam.R;

public class ClauseItemPreference extends CardItemPreference {

    private CharSequence label;
    private boolean add;

    public ClauseItemPreference(Context context) {
        super(context);
        setLayoutResource(R.layout.pref_row_clause);
    }

    void setLabel(CharSequence label) {
        if (!android.text.TextUtils.equals(this.label, label)) {
            this.label = label;
            notifyChanged();
        }
    }

    CharSequence getLabel() {
        return label;
    }

    void setAdd(boolean add) {
        if (this.add != add) {
            this.add = add;
            notifyChanged();
        }
    }

    boolean isAdd() {
        return add;
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        Context context = holder.itemView.getContext();
        TextView labelView = (TextView) holder.findViewById(R.id.pref_label);
        if (labelView != null) {
            labelView.setText(label);
        }
        TextView title = (TextView) holder.findViewById(android.R.id.title);
        if (title != null) {
            Drawable plus = add ? ContextCompat.getDrawable(context, R.drawable.ic_add) : null;
            title.setCompoundDrawablesRelativeWithIntrinsicBounds(plus, null, null, null);
            title.setTextColor(ContextCompat.getColorStateList(context, add ? R.color.energy_text : R.color.pref_title));
        }
    }
}
