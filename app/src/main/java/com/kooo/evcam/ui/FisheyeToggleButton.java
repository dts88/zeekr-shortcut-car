/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.util.AttributeSet;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;

public class FisheyeToggleButton extends MaterialButton {

    private static final String TAG = "FisheyeToggle";

    private final AppConfig config;
    private SharedPreferences.OnSharedPreferenceChangeListener listener;

    public FisheyeToggleButton(Context context) {
        this(context, null);
    }

    public FisheyeToggleButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        config = new AppConfig(context);
        setOnClickListener(v -> {
            boolean on = !config.isFisheyeCorrection();
            config.setFisheyeCorrection(on);
            AppLog.i(TAG, "鱼眼校正 " + (on ? "开" : "关"));
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refresh();
        listener = config.onFisheyeChanged(this::refresh);
    }

    @Override
    protected void onDetachedFromWindow() {
        config.removeFisheyeListener(listener);
        listener = null;
        super.onDetachedFromWindow();
    }

    private void refresh() {
        boolean on = config.isFisheyeCorrection();
        setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(getContext(), on ? R.color.energy : R.color.sunken)));
        setTextColor(ContextCompat.getColor(getContext(),
                on ? R.color.on_energy : R.color.text_primary));
        setSelected(on);
    }
}
