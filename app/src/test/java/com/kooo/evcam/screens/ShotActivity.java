/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screens;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.LocaleList;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;

import com.kooo.evcam.R;
import com.kooo.evcam.settings.Languages;

public class ShotActivity extends FragmentActivity {

    @Override
    protected void attachBaseContext(Context base) {
        Configuration config = base.getResources().getConfiguration();
        String tags = Languages.digits0to9(config.getLocales().get(0));
        if (!tags.isEmpty()) {
            Configuration override = new Configuration(config);
            override.setLocales(LocaleList.forLanguageTags(tags));
            base = base.createConfigurationContext(override);
        }
        super.attachBaseContext(base);
    }

    public int container;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(R.style.Theme_Cam);
        super.onCreate(savedInstanceState);
        FrameLayout frame = new FrameLayout(this);
        container = View.generateViewId();
        frame.setId(container);
        setContentView(frame);
    }
}
