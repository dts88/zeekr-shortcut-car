/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.overlay;

public enum FloatingAction {

    OPEN_APP("open_app"),
    TOGGLE_RECORDING("toggle_recording"),
    TAKE_PHOTO("take_photo"),
    TAKE_SCREENSHOT("take_screenshot"),
    TOGGLE_MIRROR("toggle_mirror"),
    LOCK_FOOTAGE("lock_footage"),
    TOGGLE_DRIVE_SOUND("toggle_drive_sound"),
    PLAY_OUTSIDE_VOICE("play_outside_voice");

    public final String key;

    FloatingAction(String key) {
        this.key = key;
    }

    public int labelRes() {
        switch (this) {
            case TOGGLE_RECORDING:
                return com.kooo.evcam.R.string.floating_action_toggle_recording;
            case TAKE_PHOTO:
                return com.kooo.evcam.R.string.floating_action_take_photo;
            case TAKE_SCREENSHOT:
                return com.kooo.evcam.R.string.floating_action_take_screenshot;
            case TOGGLE_MIRROR:
                return com.kooo.evcam.R.string.floating_action_toggle_mirror;
            case LOCK_FOOTAGE:
                return com.kooo.evcam.R.string.floating_action_lock_footage;
            case TOGGLE_DRIVE_SOUND:
                return com.kooo.evcam.R.string.floating_action_toggle_drive_sound;
            case PLAY_OUTSIDE_VOICE:
                return com.kooo.evcam.R.string.floating_action_play_outside_voice;
            case OPEN_APP:
            default:
                return com.kooo.evcam.R.string.floating_action_open_app;
        }
    }

    public static FloatingAction fromKey(String key) {
        if (key != null) {
            for (FloatingAction action : values()) {
                if (action.key.equals(key)) {
                    return action;
                }
            }
        }
        return OPEN_APP;
    }
}
