/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.Set;

public final class PreviewSlots {

    public static final String[] KEYS = {CameraSlots.KEY_SURROUND, CameraSlots.KEY_CABIN_FRONT, CameraSlots.KEY_CABIN_REAR};

    private PreviewSlots() {
    }

    public static boolean singleLayout(Set<String> enabled) {
        return enabled.size() == 1 && enabled.contains(CameraSlots.KEY_SURROUND);
    }

    public static boolean canStartCamera(int readyCount, Set<String> enabled) {
        return readyCount >= enabled.size();
    }
}
