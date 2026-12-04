/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

final class FootageAudioMath {

    private FootageAudioMath() {
    }

    static long captureNs(long anchorNs, long anchorFrame, long frameIndex, int sampleRate) {
        return anchorNs + (frameIndex - anchorFrame) * 1_000_000_000L / sampleRate;
    }

    static boolean cameraUsesMonotonic(long frameNs, long bootNowNs, long monoNowNs) {
        return Math.abs(monoNowNs - frameNs) < Math.abs(bootNowNs - frameNs);
    }

    static long toCameraClock(long bootNs, boolean cameraMonotonic, long bootNowNs, long monoNowNs) {
        return cameraMonotonic ? bootNs - (bootNowNs - monoNowNs) : bootNs;
    }

    static int dbfs(double sumSquares, int count) {
        if (count <= 0 || sumSquares <= 0) {
            return SILENT_DB;
        }
        double rms = Math.sqrt(sumSquares / count);
        return (int) Math.round(20.0 * Math.log10(rms / 32768.0));
    }

    static final int SILENT_DB = -120;

    static int sample16(byte[] pcm, int at) {
        return (short) ((pcm[at] & 0xFF) | (pcm[at + 1] << 8));
    }
}
