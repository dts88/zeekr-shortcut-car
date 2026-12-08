/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.sound;

import com.kooo.evcam.AppConfig;

enum SoundStyle {
    AMERICAN(AppConfig.DRIVE_SOUND_STYLE_AMERICAN),
    PROTOTYPE(AppConfig.DRIVE_SOUND_STYLE_PROTOTYPE),
    JET(AppConfig.DRIVE_SOUND_STYLE_JET),
    JET_OLD(AppConfig.DRIVE_SOUND_STYLE_JET_OLD),
    TURBO4(AppConfig.DRIVE_SOUND_STYLE_TURBO4),
    ELECTRIC(AppConfig.DRIVE_SOUND_STYLE_ELECTRIC);

    final String key;

    SoundStyle(String key) {
        this.key = key;
    }

    static SoundStyle of(String key) {
        for (SoundStyle s : values()) {
            if (s.key.equals(key)) {
                return s;
            }
        }
        return AMERICAN;
    }

    boolean cranks() {
        return this == PROTOTYPE;
    }

    boolean hasViews() {
        return this == AMERICAN;
    }

    boolean choosesGearbox() {
        return this == AMERICAN || this == PROTOTYPE;
    }

    Gearbox gearbox(Gearbox chosen) {
        return choosesGearbox() ? chosen : Gearbox.AUTO8;
    }

    boolean pseudoGears() {
        return this == AMERICAN || this == PROTOTYPE;
    }

    boolean realNeutral() {
        return this == AMERICAN;
    }

    Voice voice(float sampleRate, boolean cabin) {
        switch (this) {
            case PROTOTYPE:
                return new EngineVoice(SoundProfile.V8, sampleRate);
            case JET:
                return new JetVoice(sampleRate);
            case JET_OLD:
                return new JetOldVoice(sampleRate);
            case TURBO4:
                return new TurboFourVoice(sampleRate);
            case ELECTRIC:
                return new ElectricVoice(sampleRate);
            default:
                return new PulseVoice(PulseProfile.SUPERCHARGED_V8, sampleRate, cabin);
        }
    }
}
