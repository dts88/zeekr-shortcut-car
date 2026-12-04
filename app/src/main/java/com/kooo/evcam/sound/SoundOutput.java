/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.sound;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioTimestamp;
import android.media.AudioTrack;

import java.util.Locale;

final class SoundOutput {

    static final int RATE = 48_000;
    static final int START_BUFFER_MS = 30;
    static final int GROW_MS = 10;
    static final int MAX_BUFFER_MS = 120;
    static final int FRAME_BYTES = 8;

    private final AudioTrack track;
    private final String address;
    private final int capacityFrames;
    private final AudioTimestamp stamp = new AudioTimestamp();
    private int bufferFrames;
    private int underruns;
    private long written;
    private volatile float latencyMs = -1f;
    private volatile String grew = "";

    private SoundOutput(AudioTrack track, String address, int capacityFrames) {
        this.track = track;
        this.address = address;
        this.capacityFrames = capacityFrames;
    }

    static SoundOutput open(Context context, String address) {
        AudioDeviceInfo device = CarSpeakers.find(context, address);
        if (device == null) {
            throw new IllegalStateException("no output " + address);
        }
        int maxFrames = RATE * MAX_BUFFER_MS / 1000;
        int minBytes = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
        int bytes = Math.max(minBytes > 0 ? minBytes : 0, maxFrames * FRAME_BYTES);
        AudioTrack track;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .setBufferSizeInBytes(bytes)
                    .build();
        } catch (RuntimeException e) {
            throw new IllegalStateException("AudioTrack build failed: " + e, e);
        }
        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            track.release();
            throw new IllegalStateException("AudioTrack not initialized");
        }
        if (!track.setPreferredDevice(device)) {
            track.release();
            throw new IllegalStateException("setPreferredDevice refused " + address);
        }
        SoundOutput out = new SoundOutput(track, address, bytes / FRAME_BYTES);
        out.bufferFrames = track.setBufferSizeInFrames(Math.min(out.capacityFrames, RATE * START_BUFFER_MS / 1000));
        try {
            track.play();
        } catch (IllegalStateException e) {
            track.release();
            throw new IllegalStateException("play failed: " + e, e);
        }
        return out;
    }

    boolean write(float[] lr, int frames) {
        int done = track.write(lr, 0, 2 * frames, AudioTrack.WRITE_BLOCKING);
        if (done < 0) {
            return false;
        }
        written += done / 2;
        return true;
    }

    boolean watch() {
        boolean grown = false;
        int count = track.getUnderrunCount();
        if (count > underruns) {
            underruns = count;
            int limit = Math.min(capacityFrames, RATE * MAX_BUFFER_MS / 1000);
            if (bufferFrames < limit) {
                int before = bufferFrames;
                bufferFrames = track.setBufferSizeInFrames(Math.min(limit, bufferFrames + RATE * GROW_MS / 1000));
                grown = bufferFrames > before;
                grew = before + "->" + bufferFrames;
            }
        }
        if (track.getTimestamp(stamp)) {
            long ageNs = System.nanoTime() - stamp.nanoTime;
            latencyMs = (written - stamp.framePosition) * 1000f / RATE - ageNs / 1_000_000f;
        }
        return grown;
    }

    void close() {
        try {
            track.pause();
            track.flush();
            track.stop();
        } catch (IllegalStateException ignored) {
        }
        track.release();
    }

    String address() {
        return address;
    }

    int underruns() {
        return underruns;
    }

    String describe() {
        return String.format(Locale.US, "%s %d Hz stereo float, %s, buffer %d frames (%.0f ms, cap %d), underruns %d%s, latency %s",
                address, RATE, performance(), bufferFrames, bufferFrames * 1000f / RATE, capacityFrames, underruns,
                grew.isEmpty() ? "" : " (grew " + grew + ")",
                latencyMs < 0f ? "?" : String.format(Locale.US, "%.0f ms", latencyMs));
    }

    private String performance() {
        try {
            switch (track.getPerformanceMode()) {
                case AudioTrack.PERFORMANCE_MODE_LOW_LATENCY:
                    return "low-latency";
                case AudioTrack.PERFORMANCE_MODE_POWER_SAVING:
                    return "power-saving";
                default:
                    return "normal (no low-latency)";
            }
        } catch (IllegalStateException e) {
            return "released";
        }
    }

    float latencyMs() {
        return latencyMs;
    }
}
