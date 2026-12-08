/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.recording;

import com.kooo.evcam.R;
import com.kooo.evcam.camera.ChannelRules;

public enum ScreenOffPlan {

    CONTINUE(R.string.record_screen_off_continue),
    PAUSE(R.string.record_screen_off_pause),
    STOP(R.string.record_screen_off_stop);

    public final int text;

    ScreenOffPlan(int text) {
        this.text = text;
    }

    public static ScreenOffPlan of(ChannelRules.DarkOutlook outlook) {
        switch (outlook) {
            case CONTINUE:
                return CONTINUE;
            case PAUSE:
                return PAUSE;
            default:
                return STOP;
        }
    }
}
