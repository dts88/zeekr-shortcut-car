/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.annotation.SuppressLint;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTimestamp;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;

import com.kooo.evcam.AppLog;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;

public final class FootageAudio {

    private static final String TAG = "FootageAudio";

    static final String SOURCE_RAW = com.kooo.evcam.AppConfig.FOOTAGE_AUDIO_RAW;
    static final String SOURCE_CALL = com.kooo.evcam.AppConfig.FOOTAGE_AUDIO_CALL;

    public static final int BIT_RATE = 64_000;
    private static final int[] RATES = {48_000, 44_100, 16_000};
    private static final int CHUNK_FRAMES = 1024;
    private static final long ZERO_NOTE_MS = 3_000L;
    private static final long DRAIN_MS = 300L;
    private static final long JOIN_MS = 1_000L;

    interface Sink {
        void onAudioFormat(MediaFormat format);

        void onAudioSample(long captureBootUs, byte[] data);
    }

    static int audioSourceFor(String source) {
        return SOURCE_CALL.equals(source) ? MediaRecorder.AudioSource.VOICE_COMMUNICATION
                : MediaRecorder.AudioSource.VOICE_RECOGNITION;
    }

    private static volatile FootageAudio latest;

    public static String sourceFor(android.content.Context context, com.kooo.evcam.AppConfig config) {
        if (!config.isFootageAudioEnabled() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null;
        }
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        return config.getFootageAudioSource();
    }

    public static String latestStatus() {
        FootageAudio audio = latest;
        return audio == null ? null : audio.status();
    }

    private final String source;
    private final String cameraId;
    private final Sink sink;
    private volatile boolean running;
    private Thread thread;

    private volatile String phase = "starting";
    private volatile int sampleRate;
    private volatile String routed = "";
    private volatile String timing = "";
    private volatile long chunks;
    private volatile long encoded;
    private volatile long droppedChunks;
    private volatile int levelDb = FootageAudioMath.SILENT_DB;
    private volatile int peakDb = FootageAudioMath.SILENT_DB;
    private volatile long zeroRunMs;
    private volatile long longestZeroMs;
    private volatile String trouble = "";
    private boolean zeroNoted;

    FootageAudio(String source, String cameraId, Sink sink) {
        this.source = source;
        this.cameraId = cameraId;
        this.sink = sink;
    }

    void start() {
        if (running) {
            return;
        }
        running = true;
        latest = this;
        thread = new Thread(this::loop, "FootageAudio-" + cameraId);
        thread.start();
    }

    void stop() {
        running = false;
    }

    void stopAndWait() {
        stop();
        Thread t = thread;
        if (t == null || t == Thread.currentThread()) {
            return;
        }
        try {
            t.join(JOIN_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void loop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        AudioRecord record = null;
        MediaCodec codec = null;
        try {
            record = openRecord();
            if (record == null) {
                return;
            }
            codec = openEncoder(record.getSampleRate());
            if (codec == null) {
                return;
            }
            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                fail("start", null);
                return;
            }
            routed = describe(record.getRoutedDevice());
            phase = "recording";
            AppLog.i(TAG, "录音开始（相机 " + cameraId + "）：来源 " + sourceName() + "，" + sampleRate
                    + " Hz，走 " + routed);
            pump(record, codec);
        } catch (RuntimeException e) {
            fail("loop", e);
        } finally {
            release(record, codec);
            if (!"failed".equals(phase)) {
                phase = "stopped";
            }
            if (zeroRunMs > 0) {
                longestZeroMs = Math.max(longestZeroMs, zeroRunMs);
            }
            AppLog.i(TAG, "录音结束（相机 " + cameraId + "）：" + status());
        }
    }

    @SuppressLint("MissingPermission")
    private AudioRecord openRecord() {
        int audioSource = audioSourceFor(source);
        for (int rate : RATES) {
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) {
                continue;
            }
            AudioRecord record;
            try {
                AudioRecord.Builder builder = new AudioRecord.Builder()
                        .setAudioSource(audioSource)
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(rate)
                                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                                .build())
                        .setBufferSizeInBytes(Math.max(min, CHUNK_FRAMES * 2 * 4));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setPrivacySensitive(false);
                }
                record = builder.build();
            } catch (RuntimeException e) {
                trouble = "open " + rate + ": " + e;
                continue;
            }
            if (record.getState() == AudioRecord.STATE_INITIALIZED) {
                sampleRate = rate;
                return record;
            }
            record.release();
        }
        fail("open", null);
        return null;
    }

    private MediaCodec openEncoder(int rate) {
        MediaFormat format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1);
        format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        format.setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE);
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_FRAMES * 2);
        MediaCodec codec = null;
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            return codec;
        } catch (IOException | RuntimeException e) {
            if (codec != null) {
                try {
                    codec.release();
                } catch (RuntimeException ignored) {
                }
            }
            fail("encoder", e);
            return null;
        }
    }

    private void pump(AudioRecord record, MediaCodec codec) {
        byte[] pcm = new byte[CHUNK_FRAMES * 2];
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        AudioTimestamp stamp = new AudioTimestamp();
        long framesRead = 0;
        long lastPtsUs = -1L;
        while (running) {
            int n = record.read(pcm, 0, pcm.length);
            if (n < 0) {
                fail("read " + n, null);
                return;
            }
            if (n < 2) {
                continue;
            }
            int frames = n / 2;
            long captureNs;
            if (record.getTimestamp(stamp, AudioTimestamp.TIMEBASE_BOOTTIME) == AudioRecord.SUCCESS
                    && stamp.nanoTime > 0) {
                captureNs = FootageAudioMath.captureNs(stamp.nanoTime, stamp.framePosition, framesRead, sampleRate);
                timing = "timestamp";
            } else {
                captureNs = SystemClock.elapsedRealtimeNanos() - frames * 1_000_000_000L / sampleRate;
                timing = "estimated";
            }
            framesRead += frames;
            long ptsUs = captureNs / 1000L;
            if (ptsUs <= lastPtsUs) {
                ptsUs = lastPtsUs + 1;
            }
            lastPtsUs = ptsUs;
            chunks++;
            noteLevels(pcm, n, frames);
            feed(codec, pcm, n, ptsUs);
            drain(codec, info, 0L);
        }
        try {
            int index = codec.dequeueInputBuffer(10_000);
            if (index >= 0) {
                codec.queueInputBuffer(index, 0, 0, lastPtsUs + 1, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                drain(codec, info, SystemClock.uptimeMillis() + DRAIN_MS);
            }
        } catch (RuntimeException e) {
            trouble = "end: " + e;
        }
    }

    private void feed(MediaCodec codec, byte[] pcm, int length, long ptsUs) {
        int offset = 0;
        while (offset < length) {
            int index = codec.dequeueInputBuffer(10_000);
            if (index < 0) {
                droppedChunks++;
                return;
            }
            ByteBuffer buffer = codec.getInputBuffer(index);
            if (buffer == null) {
                droppedChunks++;
                return;
            }
            buffer.clear();
            int part = Math.min(buffer.remaining(), length - offset);
            buffer.put(pcm, offset, part);
            long partPtsUs = ptsUs + (offset / 2) * 1_000_000L / sampleRate;
            codec.queueInputBuffer(index, 0, part, partPtsUs, 0);
            offset += part;
        }
    }

    private void drain(MediaCodec codec, MediaCodec.BufferInfo info, long untilMs) {
        while (true) {
            int index = codec.dequeueOutputBuffer(info, untilMs > 0 ? 10_000 : 0);
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (untilMs <= 0 || SystemClock.uptimeMillis() >= untilMs) {
                    return;
                }
                continue;
            }
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat format = codec.getOutputFormat();
                AppLog.i(TAG, "录音编码器输出格式（相机 " + cameraId + "）：" + format);
                sink.onAudioFormat(format);
                continue;
            }
            if (index < 0) {
                continue;
            }
            ByteBuffer out = codec.getOutputBuffer(index);
            boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
            boolean end = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
            if (out != null && info.size > 0 && !config) {
                byte[] data = new byte[info.size];
                out.position(info.offset);
                out.limit(info.offset + info.size);
                out.get(data);
                encoded++;
                sink.onAudioSample(info.presentationTimeUs, data);
            }
            codec.releaseOutputBuffer(index, false);
            if (end) {
                return;
            }
        }
    }

    private void noteLevels(byte[] pcm, int length, int frames) {
        double sum = 0;
        int peak = 0;
        boolean silent = true;
        for (int i = 0; i + 1 < length; i += 2) {
            int v = FootageAudioMath.sample16(pcm, i);
            if (v != 0) {
                silent = false;
            }
            int a = Math.abs(v);
            if (a > peak) {
                peak = a;
            }
            sum += (double) v * v;
        }
        if (silent) {
            zeroRunMs += frames * 1000L / sampleRate;
            if (!zeroNoted && zeroRunMs >= ZERO_NOTE_MS) {
                zeroNoted = true;
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录音（相机 " + cameraId + "，来源 " + sourceName()
                        + "）连着 " + (zeroRunMs / 1000) + " 秒全是 0：多半是系统在后台挡住了麦克风");
            }
            return;
        }
        if (zeroRunMs > 0) {
            longestZeroMs = Math.max(longestZeroMs, zeroRunMs);
            if (zeroNoted) {
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录音（相机 " + cameraId + "）声音回来了：之前连着 "
                        + String.format(Locale.US, "%.1f", zeroRunMs / 1000f) + " 秒全是 0");
            }
            zeroRunMs = 0;
            zeroNoted = false;
        }
        levelDb = FootageAudioMath.dbfs(sum, length / 2);
        peakDb = FootageAudioMath.dbfs((double) peak * peak, 1);
    }

    private void release(AudioRecord record, MediaCodec codec) {
        if (record != null) {
            try {
                if (record.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    record.stop();
                }
            } catch (RuntimeException e) {
                trouble = "stop: " + e;
            }
            record.release();
        }
        if (codec != null) {
            try {
                codec.stop();
            } catch (RuntimeException e) {
                trouble = "codec stop: " + e;
            }
            try {
                codec.release();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void fail(String stage, Throwable cause) {
        phase = "failed";
        trouble = stage + (cause != null ? ": " + cause : (trouble.isEmpty() ? "" : " (" + trouble + ")"));
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录音没开起来（相机 " + cameraId + "，来源 " + sourceName()
                + "）：" + trouble + "；录像照常，只是没有声音");
    }

    private String sourceName() {
        return SOURCE_CALL.equals(source) ? "VOICE_COMMUNICATION" : "VOICE_RECOGNITION";
    }

    private static String describe(AudioDeviceInfo device) {
        if (device == null) {
            return "unknown";
        }
        String address;
        try {
            address = device.getAddress();
        } catch (RuntimeException e) {
            address = "";
        }
        return "type " + device.getType() + " #" + device.getId()
                + (address == null || address.isEmpty() ? "" : " " + address);
    }

    String status() {
        return String.format(Locale.US,
                "%s · source %s · %d Hz · routed %s · timing %s · chunks %d · encoded %d · dropped %d"
                        + " · level %d dBFS (peak %d) · zero now %.1f s, longest %.1f s%s",
                phase, sourceName(), sampleRate, routed.isEmpty() ? "-" : routed, timing.isEmpty() ? "-" : timing,
                chunks, encoded, droppedChunks, levelDb, peakDb, zeroRunMs / 1000f,
                Math.max(longestZeroMs, zeroRunMs) / 1000f,
                trouble.isEmpty() ? "" : " · trouble " + trouble);
    }
}
