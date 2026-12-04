/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

final class PersonEvidence {

    private volatile long doorAtMs;
    private volatile String doorWhich;
    private volatile long touchAtMs;
    private boolean doorHeld;

    void doors(String open, long now) {
        if (open == null) {
            doorHeld = false;
        } else if (!doorHeld) {
            doorWhich = open;
            doorAtMs = now;
        }
    }

    void touched(long now) {
        touchAtMs = now;
    }

    void wentDark(boolean doorOpenNow) {
        doorAtMs = 0;
        doorWhich = null;
        touchAtMs = 0;
        doorHeld = doorOpenNow;
    }

    boolean door(long now) {
        return fresh(doorAtMs, now);
    }

    boolean touch(long now) {
        return fresh(touchAtMs, now);
    }

    long touchAtMs() {
        return touchAtMs;
    }

    String doorWhich() {
        return doorAtMs > 0 ? doorWhich : null;
    }

    long doorAgoMs(long now) {
        long at = doorAtMs;
        return at > 0 ? now - at : -1;
    }

    long touchAgoMs(long now) {
        long at = touchAtMs;
        return at > 0 ? now - at : -1;
    }

    private static boolean fresh(long atMs, long now) {
        return atMs > 0 && now - atMs <= ScreenTransitions.EVIDENCE_FRESH_MS;
    }
}
