/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

public enum QualityPreset {

    SAVE_SPACE("space", "10", StreamSpec.BITRATE_LOW),

    BALANCED("balanced", "20", StreamSpec.BITRATE_MEDIUM),

    SHARPEST("sharp", StreamSpec.FPS_UNLIMITED, StreamSpec.BITRATE_HIGH);

    public final String key;
    public final String fps;
    public final String bitrate;

    QualityPreset(String key, String fps, String bitrate) {
        this.key = key;
        this.fps = fps;
        this.bitrate = bitrate;
    }

    public static QualityPreset fromKey(String key) {
        for (QualityPreset preset : values()) {
            if (preset.key.equals(key)) {
                return preset;
            }
        }
        return BALANCED;
    }

    public boolean matches(StreamSpec record) {
        if (record == null) {
            return false;
        }
        return fps.equals(record.fps) && bitrate.equals(record.bitrate);
    }

    public void applyTo(StreamSpec record) {
        if (record != null) {
            record.fps = fps;
            record.bitrate = bitrate;
        }
    }

    public void applyTo(Profile profile) {
        if (profile == null) {
            return;
        }
        profile.quality = this;
        for (CameraProfile camera : profile.cameras) {
            applyTo(camera.record);
        }
    }

    static QualityPreset inferredFrom(Profile profile) {
        QualityPreset best = BALANCED;
        int bestCount = enabledMatching(profile, BALANCED);
        for (QualityPreset preset : values()) {
            int count = enabledMatching(profile, preset);
            if (count > bestCount) {
                best = preset;
                bestCount = count;
            }
        }
        return best;
    }

    private static int enabledMatching(Profile profile, QualityPreset preset) {
        int count = 0;
        for (CameraProfile camera : profile.cameras) {
            if (camera.enabled && preset.matches(camera.record)) {
                count++;
            }
        }
        return count;
    }
}
