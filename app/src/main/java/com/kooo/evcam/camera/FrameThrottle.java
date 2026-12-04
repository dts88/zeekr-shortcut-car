/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class FrameThrottle {

    public static final float EARLY_TOLERANCE = 0.75f;

    private volatile long minIntervalNs;
    private volatile long lastRenderedNs;

    public FrameThrottle(long minIntervalNs) {
        this.minIntervalNs = minIntervalNs;
    }

    public void setMinIntervalNs(long value) {
        this.minIntervalNs = value;
    }

    public long minIntervalNs() {
        return minIntervalNs;
    }

    public boolean shouldRender(long nowNs) {
        if (minIntervalNs <= 0) {
            lastRenderedNs = nowNs;
            return true;
        }
        if (lastRenderedNs == 0) {
            lastRenderedNs = nowNs;
            return true;
        }
        long since = nowNs - lastRenderedNs;
        if (since < (long) (minIntervalNs * EARLY_TOLERANCE)) {
            return false;
        }
        lastRenderedNs = nowNs;
        return true;
    }

    public void reset() {
        lastRenderedNs = 0;
    }
}
