/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.provider.Settings;

import com.kooo.evcam.AppConfig;

public final class MotionPolicy {

    private static volatile boolean recording;

    private MotionPolicy() {
    }

    public static void setRecording(boolean value) {
        recording = value;
    }

    public static int overlayWindowAnimations(Context context) {
        return decorative(context) ? com.kooo.evcam.R.style.Animation_Cam_Fade
                : com.kooo.evcam.R.style.Animation_Cam_None;
    }

    public static boolean decorative(Context context) {
        if (context == null) {
            return true;
        }
        float scale = 1f;
        try {
            scale = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) {
        }
        return allows(recording, new AppConfig(context).isReduceMotionWhileRecording(), scale);
    }

    static boolean allows(boolean recording, boolean reduceWhileRecording, float animatorScale) {
        if (animatorScale <= 0f) {
            return false;
        }
        return !(recording && reduceWhileRecording);
    }
}
