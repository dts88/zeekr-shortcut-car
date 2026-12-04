/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

public final class Motion {

    public static final long FAST = 150;
    public static final long MEDIUM = 250;
    public static final long SLOW = 300;

    public static final long LEAVE = 100;
    public static final long COLLAPSE = 200;
    public static final long FLASH = 270;

    public static final float ARRIVE_SCALE = 1.03f;

    private static final Interpolator ENTER = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    private static final Interpolator EXIT = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    private static final Interpolator STANDARD = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private Motion() {
    }

    public static Interpolator enter() {
        return ENTER;
    }

    public static Interpolator exit() {
        return EXIT;
    }

    public static Interpolator standard() {
        return STANDARD;
    }
}
