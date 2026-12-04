/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.SystemClock;
import android.view.KeyEvent;

import com.kooo.evcam.AppLog;

enum MediaMove {
    VOICE,
    PLAY_PAUSE,
    PREVIOUS,
    NEXT,
    MUTE;

    private static final String TAG = "MediaMove";

    boolean perform(Context app) {
        try {
            switch (this) {
                case VOICE:
                    return voice(app);
                case PLAY_PAUSE:
                    return key(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                case PREVIOUS:
                    return key(app, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
                case NEXT:
                    return key(app, KeyEvent.KEYCODE_MEDIA_NEXT);
                case MUTE:
                default:
                    AudioManager audio = app.getSystemService(AudioManager.class);
                    if (audio == null) {
                        return false;
                    }
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0);
                    return true;
            }
        } catch (RuntimeException e) {
            AppLog.w(TAG, this + " failed: " + e);
            return false;
        }
    }

    private static boolean voice(Context app) {
        Intent intent = new Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            app.startActivity(intent);
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            return false;
        }
    }

    private static boolean key(Context app, int code) {
        AudioManager audio = app.getSystemService(AudioManager.class);
        if (audio == null) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
        return true;
    }
}
