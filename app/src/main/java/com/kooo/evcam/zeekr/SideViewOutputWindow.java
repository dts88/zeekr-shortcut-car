/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.util.Size;
import android.view.TextureView;

interface SideViewOutputWindow {

    TextureView getTextureView();

    void setSourceSize(Size size);

    boolean hasGeometry();

    boolean isAttached();

    boolean isShowing();

    boolean isShowing(int side);

    void attachHidden(int side);

    void show(int side);

    void conceal(int side);

    void fadeOut(int side, long durationMs);

    boolean isFading(int side);

    void detach();

    void syncCanvas();

    void noteFrame();

    void applyAim();

    void setAlert(int side, int level);

    String describe();
}
