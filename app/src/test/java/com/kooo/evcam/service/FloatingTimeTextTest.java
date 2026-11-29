/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.service;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.widget.TextView;

import com.kooo.evcam.screens.Shots;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * 悬浮按钮旁边时长那一格（ui-spec §八，项目所有者 2026-11-29）：车机切换白天黑夜时服务不重建，
 * 那一下再上一次色，字和底就是此刻日夜的正文色、卡片色。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class FloatingTimeTextTest {

    @Test
    public void followsDayNightSwitch() {
        RuntimeEnvironment.setQualifiers(Shots.NIGHT);
        Context context = RuntimeEnvironment.getApplication();
        TextView label = new TextView(context);
        RecordingFloatingService.paintTimeText(label);
        assertEquals(0xFFF0F1F2, label.getCurrentTextColor());
        assertEquals(0xFF2A2C30, ((ColorDrawable) label.getBackground()).getColor());

        RuntimeEnvironment.setQualifiers(Shots.DAY);
        RecordingFloatingService.paintTimeText(label);
        assertEquals(0xFF2A2B2E, label.getCurrentTextColor());
        assertEquals(0xFFFAFAFB, ((ColorDrawable) label.getBackground()).getColor());
    }
}
