/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.Locale;

public final class FrameRateMeter {

    public static final long DEFAULT_WINDOW_MS = 2000L;

    private final long windowMs;
    private long windowStartMs;
    private int framesInWindow;
    private float lastFps;
    private long totalFrames;

    public FrameRateMeter() {
        this(DEFAULT_WINDOW_MS);
    }

    public FrameRateMeter(long windowMs) {
        this.windowMs = windowMs > 0 ? windowMs : DEFAULT_WINDOW_MS;
    }

    public synchronized boolean onFrame(long nowMs) {
        totalFrames++;
        framesInWindow++;
        if (windowStartMs == 0) {
            windowStartMs = nowMs;
            return false;
        }
        long elapsed = nowMs - windowStartMs;
        if (elapsed < windowMs) {
            return false;
        }
        lastFps = framesInWindow * 1000f / elapsed;
        framesInWindow = 0;
        windowStartMs = nowMs;
        return true;
    }

    public synchronized float fps() {
        return lastFps;
    }

    public synchronized long totalFrames() {
        return totalFrames;
    }

    public synchronized boolean hasReading() {
        return lastFps > 0f;
    }

    public synchronized void reset() {
        windowStartMs = 0;
        framesInWindow = 0;
        lastFps = 0f;
        totalFrames = 0;
    }

    @Override
    public synchronized String toString() {
        return hasReading()
                ? String.format(Locale.US, "%.1f fps", lastFps)
                : "尚未测出";
    }
}
