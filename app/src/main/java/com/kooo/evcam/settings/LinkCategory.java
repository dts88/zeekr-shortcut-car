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

import androidx.annotation.NonNull;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceViewHolder;

import com.kooo.evcam.R;

public class LinkCategory extends PreferenceCategory implements PreferenceRows.OwnLayout {

    private CharSequence link;
    private Runnable onLink;

    public LinkCategory(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.pref_category_link);
    }

    void setLink(CharSequence text, Runnable action) {
        link = text;
        onLink = action;
        notifyChanged();
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        View view = holder.findViewById(R.id.pref_category_link);
        if (!(view instanceof TextView)) {
            return;
        }
        TextView button = (TextView) view;
        button.setText(link);
        button.setVisibility(TextUtils.isEmpty(link) ? View.GONE : View.VISIBLE);
        button.setOnClickListener(v -> {
            if (onLink != null) {
                onLink.run();
            }
        });
    }
}
