/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import android.content.Context;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;

import com.kooo.evcam.blackbox.BlackBox;

public final class PlaybackAudioFocus {

    public interface Listener {
        void onFocusLost(boolean transientLoss);

        void onFocusRegained();
    }

    private final AudioManager audioManager;
    private final AudioFocusRequest request;
    private final Listener listener;
    private boolean held;

    public PlaybackAudioFocus(Context context, Listener listener) {
        this.audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        this.listener = listener;
        this.request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(ManagedVideoPlayer.SOUND_ATTRIBUTES)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(this::onChange, new Handler(Looper.getMainLooper()))
                .build();
    }

    public void request() {
        if (held || audioManager == null) {
            return;
        }
        int result = audioManager.requestAudioFocus(request);
        held = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if (held) {
            BlackBox.note("录像回放：申请音频焦点，拿到了");
        } else {
            BlackBox.note("录像回放：申请音频焦点没拿到（结果 " + result + "），照常放");
        }
    }

    public void abandon() {
        if (!held || audioManager == null) {
            return;
        }
        held = false;
        audioManager.abandonAudioFocusRequest(request);
        BlackBox.note("录像回放：放掉音频焦点");
    }

    private void onChange(int change) {
        switch (change) {
            case AudioManager.AUDIOFOCUS_LOSS:
                held = false;
                BlackBox.note("录像回放：音频焦点被别的应用拿走，暂停");
                listener.onFocusLost(false);
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                BlackBox.note("录像回放：音频焦点被临时拿走，暂停，还回来再接着放");
                listener.onFocusLost(true);
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                BlackBox.note("录像回放：音频焦点被临时拿走、可以压低，照常放");
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                held = true;
                BlackBox.note("录像回放：音频焦点还回来了");
                listener.onFocusRegained();
                break;
            default:
                break;
        }
    }
}
