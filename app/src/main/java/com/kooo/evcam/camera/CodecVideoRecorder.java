/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.view.Surface;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.StorageHelper;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class CodecVideoRecorder {
    private static final String TAG = "CodecVideoRecorder";

    private static final String MIME_TYPE_H264 = MediaFormat.MIMETYPE_VIDEO_AVC;
    private static final String MIME_TYPE_HEVC = MediaFormat.MIMETYPE_VIDEO_HEVC;
    private String mimeType = MIME_TYPE_H264;
    
    private static final int I_FRAME_INTERVAL = 3;
    
    private int frameRate = 20;
    
    private boolean forceH264 = false;
    
    private int qualityLevel = 2;

    private int frameRateCap;
    private volatile int darkFps;
    private volatile int encoderDarkFps;
    
    private volatile long currentDrainIntervalMs = 20;
    private static final long DRAIN_INTERVAL_MIN_MS = 10;
    private static final long DRAIN_INTERVAL_MAX_MS = 50;
    private static final int DRAIN_BATCH_SIZE = 8;
    private long lastDrainTimeMs = 0;
    private int framesSinceLastDrain = 0;

    private final String cameraId;
    private final Heartbeat encoderBeat;
    private final int width;
    private final int height;

    private MediaCodec encoder;
    private Surface encoderInputSurface;
    private MediaCodec.BufferInfo bufferInfo;

    private final SampleRing ring = new SampleRing();
    private volatile boolean formatSeen;
    private volatile int framesThisEncoder;
    private boolean csdInFormat;
    private boolean fileQueued;
    private volatile boolean everStarted;
    private volatile boolean stopRequested;
    private final RecorderRun run = new RecorderRun();
    private final Object lifecycle = new Object();
    private volatile int runSerial;
    private int openSerial;
    private String queuedFileName = "";

    private volatile EglSurfaceEncoder eglEncoder;
    private SurfaceTexture inputSurfaceTexture;
    private int textureId;

    private HandlerThread encoderThread;
    private Handler encoderHandler;

    private final AtomicBoolean isRecording = new AtomicBoolean(false);
    private volatile boolean isReleased = false;
    private volatile String currentFilePath;

    private volatile Surface recordSurface;
    private SurfaceTexture placeholderTexture;
    private Surface placeholderSurface;

    private volatile long firstFrameTimestampNs = -1;

    private long lastWrittenPtsUs = -1L;
    private boolean watermarkSpecEnabled = true;
    private String encoderSpecLine = "";
    private String specSizeText = "";
    private String specCodecText = "";
    private volatile int nominalFrameRate;
    private int measuredFrameRate;

    private void rebuildSpecLine() {
        String fps = measuredFrameRate > 0
                ? measuredFrameRate + "fps"
                : "~" + nominalFrameRate + "fps";
        encoderSpecLine = specSizeText + "  " + fps + "  " + specCodecText;
        applyWatermarkInfoLine();
    }
    private long segmentBasePtsUs = -1L;

    private long segmentDurationMs = 60000;
    private static final long MIN_VALID_FILE_SIZE = 1 * 1024;
    
    private HandlerThread segmentThread;
    private Handler segmentHandler;
    
    private Runnable segmentRunnable;
    private int segmentIndex = 0;
    private volatile String saveDirectory;
    private String cameraPosition;
    private VideoRecorder.SegmentTimestampProvider timestampProvider;
    private long recordedFrameCount = 0;
    private final List<String> recordedFilePaths = Collections.synchronizedList(new ArrayList<>());
    private volatile List<String> stoppedFiles = Collections.emptyList();
    private volatile boolean offCycleName;
    
    private volatile boolean hasFirstWrite = false;

    private static final long RECOVERY_RETRY_INTERVAL_MS = 5000;
    private int recoveryAttempts = 0;
    private Runnable recoveryRunnable;

    private static final long ENCODER_HEALTH_CHECK_INTERVAL_MS = 3000;
    private static final int MUXER_START_GRACE_FRAMES = 30;
    private volatile boolean encoderHealthy = true;

    private static final long WRITE_STALL_MS = 15_000L;
    private static final long WRITE_CHECK_MS = 5_000L;
    private long startedUptimeMs;
    private Runnable writeStallCheck;

    private volatile long lastWriteUptimeMs;
    private volatile boolean everWrote;
    private volatile String lastTrouble = "";
    private Runnable healthCheckRunnable;

    private volatile RecordCallback callback;

    private volatile String footageAudioSource;
    private volatile FootageAudio footageAudio;
    private volatile MediaFormat audioFormat;
    private volatile boolean cameraClockMonotonic;
    private volatile long lastPictureQueuedMs = -1L;
    private static final long AUDIO_NEEDS_PICTURE_MS = 1_000L;

    private boolean watermarkEnabled = false;

    private int sourceWidth;
    private int sourceHeight;
    private com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan fourLanePlan;
    private int[] fourLaneOrder;

    public void setFourLaneSource(int srcWidth, int srcHeight,
                                  com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan plan,
                                  int[] order) {
        if (srcWidth > 0 && srcHeight > 0) {
            this.sourceWidth = srcWidth;
            this.sourceHeight = srcHeight;
        }
        this.fourLanePlan = plan;
        this.fourLaneOrder = order;
        AppLog.i(TAG, "Camera " + cameraId + " 四宫格录制: 源 " + srcWidth + "x" + srcHeight
                + " -> 编码 " + width + "x" + height);
    }

    public void setFootageAudio(String source) {
        this.footageAudioSource = source;
        if (source != null) {
            AppLog.i(TAG, "Camera " + cameraId + " 录像带声音，来源 " + source);
        }
    }

    private void startFootageAudio() {
        String source = footageAudioSource;
        if (source == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return;
        }
        FootageAudio audio = new FootageAudio(source, cameraId, audioSink);
        footageAudio = audio;
        audio.start();
    }

    private void stopFootageAudio() {
        FootageAudio audio = footageAudio;
        footageAudio = null;
        if (audio != null) {
            audio.stop();
        }
    }

    private final FootageAudio.Sink audioSink = new FootageAudio.Sink() {
        @Override
        public void onAudioFormat(MediaFormat format) {
            audioFormat = format;
        }

        @Override
        public void onAudioSample(long captureBootUs, byte[] data) {
            queueAudio(captureBootUs, data);
        }
    };

    private void queueAudio(long captureBootUs, byte[] data) {
        long base = firstFrameTimestampNs;
        long lastPicture = lastPictureQueuedMs;
        long now = SystemClock.elapsedRealtime();
        if (base < 0 || stopRequested || isReleased || !ring.hasRoom()
                || lastPicture < 0 || now - lastPicture > AUDIO_NEEDS_PICTURE_MS) {
            return;
        }
        long cameraNs = FootageAudioMath.toCameraClock(captureBootUs * 1000L, cameraClockMonotonic,
                SystemClock.elapsedRealtimeNanos(), System.nanoTime());
        long ptsUs = (cameraNs - base) / 1000L;
        if (ptsUs < 0) {
            return;
        }
        ring.offerAudio(ptsUs, data, now);
        kickWriter();
    }

    public CodecVideoRecorder(String cameraId, int width, int height) {
        this.cameraId = cameraId;
        this.encoderBeat = new Heartbeat();
        this.writerBeat = new Heartbeat();
        this.width = width;
        this.height = height;
        this.sourceWidth = width;
        this.sourceHeight = height;
        segmentThread = new HandlerThread("CodecRecorder-Segment-" + cameraId) {
            @Override
            protected void onLooperPrepared() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            }
        };
        segmentThread.start();
        this.segmentHandler = new Handler(segmentThread.getLooper());
    }

    public void setWatermarkEnabled(boolean enabled) {
        this.watermarkEnabled = enabled;
        if (eglEncoder != null) {
            eglEncoder.setWatermarkEnabled(enabled);
        }
        applyWatermarkInfoLine();
        AppLog.d(TAG, "Camera " + cameraId + " Watermark " + (enabled ? "enabled" : "disabled"));
    }

    public void setWatermarkSpecEnabled(boolean enabled) {
        this.watermarkSpecEnabled = enabled;
        applyWatermarkInfoLine();
    }

    private long bytesThisSecond;
    private long bitrateWindowStartMs;
    private String liveBitrateText = "";

    private void noteEncodedBytes(int size) {
        if (size <= 0) {
            return;
        }
        bytesThisSecond += size;
        framesThisSecond++;
        long now = android.os.SystemClock.elapsedRealtime();
        if (bitrateWindowStartMs == 0) {
            bitrateWindowStartMs = now;
            return;
        }
        long elapsed = now - bitrateWindowStartMs;
        if (elapsed < BITRATE_WINDOW_MS) {
            return;
        }
        float mbps = bytesThisSecond * 8f / elapsed / 1000f;
        liveBitrateText = String.format(java.util.Locale.US, "%.1f Mbps", mbps);

        int measured = Math.round(framesThisSecond * 1000f / elapsed);
        if (measured > 0 && measured != measuredFrameRate) {
            measuredFrameRate = measured;
            rebuildSpecLine();
        }
        framesThisSecond = 0;

        bytesThisSecond = 0;
        bitrateWindowStartMs = now;
        applyWatermarkInfoLine();
    }

    private int framesThisSecond;

    private static final long BITRATE_WINDOW_MS = 1000L;

    public void setBrandLine(String line) {
        this.brandLine = line == null ? "" : line;
    }

    private String brandLine = "";

    private com.kooo.evcam.telemetry.InfoBarRenderer infoBar;

    public void setInfoBar(com.kooo.evcam.telemetry.InfoBarRenderer bar) {
        this.infoBar = bar;
    }

    private void applyWatermarkInfoLine() {
        if (eglEncoder == null) {
            return;
        }
        String line = "";
        if (watermarkEnabled && watermarkSpecEnabled) {
            line = encoderSpecLine;
            if (!liveBitrateText.isEmpty()) {
                line = line + "  " + liveBitrateText;
            }
        }
        eglEncoder.setWatermarkInfoLine(line);
    }

    public void setCallback(RecordCallback callback) {
        this.callback = callback;
    }

    public void setTimestampProvider(VideoRecorder.SegmentTimestampProvider provider) {
        this.timestampProvider = provider;
    }

    public void setSegmentDuration(long durationMs) {
        this.segmentDurationMs = durationMs;
        AppLog.d(TAG, "Camera " + cameraId + " segment duration set to " + (durationMs / 1000) + " seconds");
    }

    public void setFrameRate(int nominalFps, int capFps) {
        this.frameRate = Math.max(1, nominalFps);
        this.frameRateCap = Math.max(0, capFps);
        applyEncoderFrameRate();
        AppLog.d(TAG, "Camera " + cameraId + " 帧率：标称 " + this.frameRate
                + " fps，节流上限 "
                + (this.frameRateCap == 0 ? "不限制" : this.frameRateCap + " fps"));
    }

    public void setDarkFps(int fps, boolean cutNow) {
        darkFps = Math.max(0, fps);
        Handler encoderLooper = encoderHandler;
        if (!cutNow || encoderLooper == null) {
            return;
        }
        encoderLooper.post(() -> {
            if (isRecording.get() && encoderDarkFps != darkFps) {
                AppLog.d(TAG, "Camera " + cameraId + " frame rate changes now, switching to a new segment");
                StallWatch.runTask(encoderBeat, cameraId, "frame-rate-switch", this::switchToNextSegment);
            }
        });
    }

    private long ptsStepUs() {
        int fps = nominalFrameRate > 0 ? nominalFrameRate : frameRate;
        if (fps <= 0) {
            fps = 25;
        }
        return 1_000_000L / fps;
    }

    private long nextPtsUs(long encoderPtsUs, boolean config) {
        if (config) {
            return Math.max(0L, lastWrittenPtsUs);
        }
        if (segmentBasePtsUs < 0) {
            segmentBasePtsUs = encoderPtsUs;
        }
        long pts = encoderPtsUs - segmentBasePtsUs;
        if (pts <= lastWrittenPtsUs) {
            pts = lastWrittenPtsUs + ptsStepUs();
        }
        lastWrittenPtsUs = pts;
        return pts;
    }

    private void applyEncoderFrameRate() {
        EglSurfaceEncoder encoder = eglEncoder;
        if (encoder == null) {
            return;
        }
        encoder.setFrameRate(com.kooo.evcam.profile.RecordSpecs.limitedCap(frameRateCap, encoderDarkFps));
    }

    public void setQualityLevel(int level) {
        this.qualityLevel = Math.max(0, Math.min(3, level));
        AppLog.d(TAG, "Camera " + cameraId + " quality level set to " + this.qualityLevel);
    }

    public void setForceH264(boolean force) {
        this.forceH264 = force;
        AppLog.d(TAG, "Camera " + cameraId + " forceH264 = " + force);
    }

    public SurfaceTexture prepareWithoutFile(File dir, String cameraKey) {
        return prepare(dir.getAbsolutePath(), CameraSlots.suffixFor(cameraKey));
    }

    private SurfaceTexture prepare(String dir, String position) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            AppLog.w(TAG, "Camera " + cameraId + " WARNING: prepareWithoutFile() called on MAIN THREAD! " +
                    "This may cause ANR due to blocking operations.");
        }
        synchronized (lifecycle) {
            return prepareLocked(dir, position);
        }
    }

    private SurfaceTexture prepareLocked(String dir, String position) {
        if (run.phase() != RecorderRun.Phase.NEW) {
            AppLog.w(TAG, "Camera " + cameraId + " already prepared (" + run + ")");
            return inputSurfaceTexture;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Preparing codec recording: " + width + "x" + height);

        this.firstFrameTimestampNs = -1;
        this.cameraPosition = position;
        this.saveDirectory = dir;
        resetRun();

        try {
            encoderThread = new HandlerThread("Encoder-" + cameraId) {
                @Override
                protected void onLooperPrepared() {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                    AppLog.d(TAG, "Camera " + cameraId + " 编码线程优先级设置为 BACKGROUND");
                }
            };
            encoderThread.start();
            encoderHandler = new Handler(encoderThread.getLooper());
            StallWatch.watchLooper("Encoder-" + cameraId, encoderHandler);
            StallWatch.watchEncoder(cameraId, encoderBeat);

            startWriterThread();

            createEncoder();

            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            final int[] resultTextureId = {0};
            final Exception[] initException = {null};

            encoderHandler.post(() -> {
                try {
                    eglEncoder = new EglSurfaceEncoder(cameraId, width, height);
                    eglEncoder.setBrandLine(brandLine);
                    eglEncoder.setInfoBar(infoBar);
                    applyEncoderFrameRate();
                    resultTextureId[0] = eglEncoder.initialize(encoderInputSurface);
                    textureId = resultTextureId[0];

                    inputSurfaceTexture = new SurfaceTexture(textureId);
                    inputSurfaceTexture.setDefaultBufferSize(sourceWidth, sourceHeight);

                    inputSurfaceTexture.setOnFrameAvailableListener(surfaceTexture -> {
                        if (isReleased) {
                            return;
                        }
                        encoderBeat.beat(StallWatch.now());

                        try {
                            if (!isRecording.get()) {
                                if (eglEncoder != null && eglEncoder.isInitialized()) {
                                    eglEncoder.consumeFrame();
                                }
                                return;
                            }

                            if (!encoderHealthy) {
                                if (eglEncoder != null && eglEncoder.isInitialized()) {
                                    eglEncoder.consumeFrame();
                                }
                                return;
                            }

                            if (!admitFrame()) {
                                if (eglEncoder != null && eglEncoder.isInitialized()) {
                                    eglEncoder.consumeFrame();
                                }
                                return;
                            }

                            long absoluteTimestampNs = surfaceTexture.getTimestamp();
                            
                            if (firstFrameTimestampNs < 0) {
                                long bootNs = SystemClock.elapsedRealtimeNanos();
                                long monoNs = System.nanoTime();
                                cameraClockMonotonic = FootageAudioMath.cameraUsesMonotonic(absoluteTimestampNs, bootNs, monoNs);
                                firstFrameTimestampNs = absoluteTimestampNs;
                                AppLog.d(TAG, "Camera " + cameraId + " First frame timestamp: " + absoluteTimestampNs + " ns ("
                                        + (cameraClockMonotonic ? "MONOTONIC" : "BOOTTIME") + ", boot - mono "
                                        + (bootNs - monoNs) / 1_000_000L + " ms)");
                            }
                            long relativeTimestampNs = absoluteTimestampNs - firstFrameTimestampNs;

                            if (eglEncoder != null && eglEncoder.isInitialized()) {
                                long drawStart = StallWatch.now();
                                eglEncoder.drawFrame(relativeTimestampNs);
                                StallWatch.noteOp(encoderBeat, cameraId, "draw", drawStart);
                                recordedFrameCount++;
                                framesThisEncoder++;
                                framesSinceLastDrain++;
                            }

                            long currentTimeMs = SystemClock.elapsedRealtime();
                            if (currentTimeMs - lastDrainTimeMs >= currentDrainIntervalMs || framesSinceLastDrain >= 10) {
                                long drainStart = StallWatch.now();
                                boolean hadOutput = drainEncoderWithResult(false);
                                StallWatch.noteOp(encoderBeat, cameraId, "drain", drainStart);
                                lastDrainTimeMs = currentTimeMs;
                                framesSinceLastDrain = 0;
                                
                                if (hadOutput) {
                                    currentDrainIntervalMs = Math.max(DRAIN_INTERVAL_MIN_MS, currentDrainIntervalMs - 1);
                                } else {
                                    currentDrainIntervalMs = Math.min(DRAIN_INTERVAL_MAX_MS, currentDrainIntervalMs + 2);
                                }
                            }

                        } catch (Exception e) {
                            if (encoderHealthy) {
                                AppLog.e(TAG, "Camera " + cameraId + " Error processing frame", e);
                                noteTrouble("frame", e);
                            }
                            encoderHealthy = false;
                        }
                    }, encoderHandler);

                    eglEncoder.setInputSurfaceTexture(inputSurfaceTexture);
                    if (fourLanePlan != null) {
                        eglEncoder.setFourLanePlan(fourLanePlan, fourLaneOrder);
                    }

                    if (watermarkEnabled) {
                        eglEncoder.setWatermarkEnabled(true);
                        applyWatermarkInfoLine();
                    }

                    AppLog.d(TAG, "Camera " + cameraId + " EGL/SurfaceTexture initialized on encoder thread, textureId=" + textureId + ", watermark=" + watermarkEnabled);

                } catch (Exception e) {
                    AppLog.e(TAG, "Camera " + cameraId + " Failed to initialize EGL on encoder thread", e);
                    initException[0] = e;
                } finally {
                    latch.countDown();
                }
            });

            if (!latch.await(ENCODER_WAIT_MS, TimeUnit.MILLISECONDS)) {
                throw new RuntimeException("Timeout waiting for EGL initialization");
            }

            if (initException[0] != null) {
                throw initException[0];
            }

            recordSurface = new Surface(inputSurfaceTexture);
            run.prepared();

            AppLog.d(TAG, "Camera " + cameraId + " Codec recording prepared, textureId=" + textureId);

            return inputSurfaceTexture;

        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to prepare codec recording", e);
            release();
            RecordCallback cb = callback;
            if (cb != null) {
                cb.onRecordError(cameraId, e.getMessage());
            }
            return null;
        }
    }

    public boolean startRecording(File dir) {
        if (!run.start()) {
            AppLog.w(TAG, "Camera " + cameraId + " not ready to start recording (" + run + ")");
            return false;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Starting codec recording");

        openFirstFileNow(dir.getAbsolutePath());

        hasFirstWrite = false;
        startedUptimeMs = android.os.SystemClock.uptimeMillis();

        everStarted = true;
        isRecording.set(true);
        encoderBeat.arm(StallWatch.now(), StallRules.ARM_GRACE_MS);
        writerBeat.arm(StallWatch.now(), 0L);
        startFootageAudio();

        scheduleWriteStallCheck();

        scheduleEncoderHealthCheck();

        RecordCallback cb = callback;
        if (cb != null) {
            cb.onRecordStart(cameraId);
        }

        AppLog.d(TAG, "Camera " + cameraId + " Codec recording started");
        return true;
    }

    public void beginStop() {
        if (!run.beginStop()) {
            return;
        }
        if (!beginStopNow()) {
            run.stopped();
        }
    }

    private boolean beginStopNow() {
        stopRequested = true;
        isRecording.set(false);
        encoderBeat.disarm();
        stopFootageAudio();

        Handler segment = segmentHandler;
        if (segment != null) {
            if (segmentRunnable != null) {
                segment.removeCallbacks(segmentRunnable);
            }
            if (recoveryRunnable != null) {
                segment.removeCallbacks(recoveryRunnable);
            }
            if (healthCheckRunnable != null) {
                segment.removeCallbacks(healthCheckRunnable);
            }
        }
        segmentRunnable = null;
        recoveryRunnable = null;
        healthCheckRunnable = null;
        recoveryAttempts = 0;
        cancelWriteStallCheck();

        if (!everStarted) {
            return false;
        }
        AppLog.d(TAG, "Camera " + cameraId + " Stopping codec recording");

        final CloseFile close = new CloseFile("stop", -1);
        final CountDownLatch drained = new CountDownLatch(1);
        stopDrained = drained;
        stopClose.set(close);
        Runnable drain = () -> {
            try {
                isRecording.set(false);
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }

                if (encoder != null) {
                    try {
                        encoder.signalEndOfInputStream();
                        drainEncoder(true);
                    } catch (Exception e) {
                        AppLog.e(TAG, "Camera " + cameraId + " Error signaling end of stream", e);
                    }
                }
                noteBackpressure(backpressure.flush(SystemClock.elapsedRealtime()));
            } catch (Exception e) {
                AppLog.e(TAG, "Camera " + cameraId + " Error in stopRecording on encoder thread", e);
            } finally {
                queueClose(close);
                drained.countDown();
            }
        };
        Handler encoderLooper = encoderHandler;
        if (encoderLooper == null || !encoderLooper.post(drain)) {
            queueClose(close);
            drained.countDown();
        }
        return true;
    }

    public void awaitDrain(long deadlineMs) {
        CloseFile close = stopClose.get();
        CountDownLatch drained = stopDrained;
        if (close == null || drained == null) {
            return;
        }
        stopDrained = null;
        if (!awaitUntil(drained, deadlineMs)) {
            drainLate = true;
            AppLog.w(TAG, "Camera " + cameraId + " encoder thread did not finish draining by the stop deadline,"
                    + " closing the file without the last frames");
        }
        queueClose(close);
    }

    public void finishStop(long deadlineMs) {
        if (finishStopNow(deadlineMs)) {
            run.stopped();
        }
    }

    private boolean finishStopNow(long deadlineMs) {
        CloseFile close = stopClose.get();
        if (close == null) {
            return false;
        }
        awaitDrain(deadlineMs);

        long closeDeadlineMs = drainLate && !writerStuck() ? deadlineMs + STOP_GRACE_MS : deadlineMs;
        boolean finished = awaitUntil(close.done, closeDeadlineMs);
        if (!stopClose.compareAndSet(close, null)) {
            return false;
        }
        if (!finished) {
            abandonWriter("stop");
        }
        writerBeat.disarm();

        List<String> deletedFiles = validateAndCleanupAllFiles(finished ? null : heldFilePath);

        AppLog.d(TAG, "Camera " + cameraId + " Codec recording stopped, frames recorded: " + recordedFrameCount);

        RecordCallback cb = callback;
        if (cb != null) {
            cb.onRecordStop(cameraId);
            if (!deletedFiles.isEmpty()) {
                cb.onCorruptedFilesDeleted(cameraId, deletedFiles);
            }
        }

        synchronized (recordedFilePaths) {
            stoppedFiles = new ArrayList<>(recordedFilePaths);
            recordedFilePaths.clear();
        }
        return true;
    }

    public List<String> stoppedFiles() {
        return stoppedFiles;
    }

    public boolean drainLate() {
        return drainLate;
    }

    public String heldFile() {
        return writerAbandoned ? heldFilePath : null;
    }

    public void release() {
        synchronized (lifecycle) {
            releaseLocked();
        }
    }

    private void releaseLocked() {
        RecorderRun.Phase was = run.release();
        if (was == RecorderRun.Phase.RELEASED) {
            return;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Releasing CodecVideoRecorder (was " + was + ")");

        isReleased = true;
        encoderBeat.disarm();
        stopFootageAudio();

        long stopDeadlineMs = SystemClock.uptimeMillis() + STOP_BUDGET_MS;
        if (was == RecorderRun.Phase.RECORDING || was == RecorderRun.Phase.PREPARED) {
            if (beginStopNow()) {
                finishStopNow(stopDeadlineMs);
            }
        } else if (was == RecorderRun.Phase.STOPPING) {
            finishStopNow(stopDeadlineMs);
        }

        releaseOnEncoderThread();
        if (infoBar != null) {
            infoBar.recycle();
            infoBar = null;
        }

        Surface output = recordSurface;
        recordSurface = null;
        if (output != null) {
            output.release();
        }

        if (inputSurfaceTexture != null) {
            inputSurfaceTexture.release();
            inputSurfaceTexture = null;
        }

        stopWriter();

        StallWatch.unwatchEncoder(cameraId, encoderBeat);
        if (encoderThread != null) {
            StallWatch.unwatchLooper("Encoder-" + cameraId, encoderHandler);
            encoderThread.quitSafely();
            try {
                encoderThread.join(1000);
            } catch (InterruptedException e) {
            }
            encoderThread = null;
            encoderHandler = null;
        }

        if (segmentHandler != null) {
            segmentHandler.removeCallbacksAndMessages(null);
        }
        if (segmentThread != null) {
            segmentThread.quitSafely();
            try {
                segmentThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                AppLog.w(TAG, "Camera " + cameraId + " segment thread join interrupted");
            }
            segmentThread = null;
        }
        segmentHandler = null;

        AppLog.d(TAG, "Camera " + cameraId + " CodecVideoRecorder released");
    }

    private static final long GL_TEARDOWN_WAIT_MS = 1000L;

    private void releaseOnEncoderThread() {
        Handler handler = encoderHandler;
        if (handler == null) {
            return;
        }
        final CountDownLatch done = new CountDownLatch(1);
        handler.post(() -> {
            try {
                EglSurfaceEncoder egl = eglEncoder;
                eglEncoder = null;
                if (egl != null) {
                    egl.release();
                }
                releaseEncoder();
                releasePlaceholder();
            } finally {
                done.countDown();
            }
        });
        if (!awaitUntil(done, SystemClock.uptimeMillis() + GL_TEARDOWN_WAIT_MS)) {
            AppLog.w(TAG, "Camera " + cameraId + " encoder thread busy for " + GL_TEARDOWN_WAIT_MS
                    + "ms, GL and encoder teardown stays queued on it");
        }
    }

    private static final long ENCODER_WAIT_MS = 5_000L;

    public boolean park() {
        synchronized (lifecycle) {
            if (!run.beginPark()) {
                AppLog.w(TAG, "Camera " + cameraId + " cannot park (" + run + ")");
                return false;
            }
            Handler encoderLooper = encoderHandler;
            final CountDownLatch done = new CountDownLatch(1);
            long start = SystemClock.uptimeMillis();
            Runnable step = () -> {
                try {
                    StallWatch.runTask(encoderBeat, cameraId, "park", this::parkOnEncoderThread);
                } finally {
                    done.countDown();
                }
            };
            if (encoderLooper == null || !encoderLooper.post(step)) {
                AppLog.w(TAG, "Camera " + cameraId + " has no encoder thread to park on");
                return false;
            }
            if (!awaitUntil(done, start + ENCODER_WAIT_MS)) {
                noteTrouble("park", new TimeoutException("encoder thread busy for " + ENCODER_WAIT_MS
                        + "ms; parks when it gets there"));
                return false;
            }
            return run.phase() == RecorderRun.Phase.PARKED;
        }
    }

    private void parkOnEncoderThread() {
        if (isReleased) {
            return;
        }
        parkEncoder();
        run.parked();
    }

    public boolean rearm() {
        synchronized (lifecycle) {
            if (!run.beginRearm()) {
                AppLog.w(TAG, "Camera " + cameraId + " cannot rearm (" + run + ")");
                return false;
            }
            Handler encoderLooper = encoderHandler;
            final Rearm attempt = new Rearm();
            long start = SystemClock.uptimeMillis();
            if (encoderLooper == null || !encoderLooper.post(() ->
                    StallWatch.runTask(encoderBeat, cameraId, "rearm", () -> rearmOnEncoderThread(attempt)))) {
                AppLog.w(TAG, "Camera " + cameraId + " has no encoder thread to rearm on");
                run.rearmFailed();
                return false;
            }
            boolean finished = awaitUntil(attempt.done, start + ENCODER_WAIT_MS);
            if (!finished && attempt.decided.compareAndSet(false, true)) {
                noteTrouble("rearm", new TimeoutException("encoder thread busy for " + ENCODER_WAIT_MS + "ms"));
                return false;
            }
            if (!finished) {
                awaitUntil(attempt.done, SystemClock.uptimeMillis() + GL_TEARDOWN_WAIT_MS);
            }
            AppLog.i(TAG, "Camera " + cameraId + " rearm " + (attempt.ok ? "done" : "failed") + " in "
                    + (SystemClock.uptimeMillis() - start) + "ms");
            return attempt.ok;
        }
    }

    private static final class Rearm {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean decided = new AtomicBoolean();
        volatile boolean ok;
    }

    private void rearmOnEncoderThread(Rearm attempt) {
        boolean built = false;
        if (!isReleased) {
            try {
                EglSurfaceEncoder egl = eglEncoder;
                if (egl == null || !egl.isInitialized()) {
                    throw new IllegalStateException("EGL renderer is gone");
                }
                releaseEncoder();
                startNewEncoder();
                built = true;
            } catch (Exception e) {
                AppLog.e(TAG, "Camera " + cameraId + " cannot rearm the encoder", e);
                noteTrouble("rearm", e);
            }
        }
        try {
            boolean owner = attempt.decided.compareAndSet(false, true);
            if (built && owner) {
                resetRun();
                attempt.ok = run.rearmed();
                return;
            }
            if (built) {
                AppLog.w(TAG, "Camera " + cameraId + " rearm finished after the caller gave up, parking again");
            }
            if (!isReleased) {
                parkEncoder();
            }
            run.rearmFailed();
        } finally {
            attempt.done.countDown();
        }
    }

    private void parkEncoder() {
        if (aimAtPlaceholder()) {
            releaseEncoder();
            return;
        }
        EglSurfaceEncoder egl = eglEncoder;
        Surface input = encoderInputSurface;
        if (egl != null && egl.isInitialized() && input != null) {
            try {
                egl.updateOutputSurface(input);
            } catch (RuntimeException e) {
                AppLog.e(TAG, "Camera " + cameraId + " cannot put EGL back on the encoder input either", e);
            }
        }
    }

    private boolean aimAtPlaceholder() {
        EglSurfaceEncoder egl = eglEncoder;
        if (egl == null || !egl.isInitialized()) {
            return false;
        }
        try {
            if (placeholderSurface == null) {
                SurfaceTexture texture = new SurfaceTexture(false);
                texture.setDefaultBufferSize(1, 1);
                try {
                    placeholderSurface = new Surface(texture);
                } catch (RuntimeException e) {
                    texture.release();
                    throw e;
                }
                placeholderTexture = texture;
            }
            egl.updateOutputSurface(placeholderSurface);
            return true;
        } catch (RuntimeException e) {
            AppLog.e(TAG, "Camera " + cameraId + " cannot move EGL onto the placeholder output", e);
            noteTrouble("park", e);
            return false;
        }
    }

    private void releasePlaceholder() {
        Surface surface = placeholderSurface;
        SurfaceTexture texture = placeholderTexture;
        placeholderSurface = null;
        placeholderTexture = null;
        if (surface != null) {
            surface.release();
        }
        if (texture != null) {
            texture.release();
        }
    }

    private void resetRun() {
        runSerial = runSerial + 1;
        segmentIndex = 0;
        recordedFrameCount = 0;
        encoderHealthy = true;
        recoveryAttempts = 0;
        lastTrouble = "";
        everStarted = false;
        stopRequested = false;
        hasFirstWrite = false;
        everWrote = false;
        drainLate = false;
        fileQueued = false;
        offCycleName = false;
        ring.clear();
        backpressure.reset();
        deadVolumes.clear();
        goneVolumes.clear();
        relocations = 0;
        recordedFilePaths.clear();
        stoppedFiles = Collections.emptyList();
        bytesThisSecond = 0;
        framesThisSecond = 0;
        bitrateWindowStartMs = 0;
    }

    private void postForThisRun(Runnable task) {
        Handler segment = segmentHandler;
        if (segment == null) {
            return;
        }
        final int serial = runSerial;
        segment.post(() -> {
            if (serial == runSerial && !stopRequested && !isReleased) {
                task.run();
            }
        });
    }

    public RecorderRun.Phase phase() {
        return run.phase();
    }

    public Surface getRecordSurface() {
        return recordSurface;
    }

    public boolean isLive() {
        return run.phase() == RecorderRun.Phase.RECORDING;
    }

    public String currentFile() {
        return currentFilePath;
    }

    public void switchNow() {
        Handler encoderLooper = encoderHandler;
        if (!offCycleName || encoderLooper == null) {
            return;
        }
        encoderLooper.post(() -> {
            if (RecordingLanes.alignsNow(offCycleName, isRecording.get(), stopRequested)) {
                AppLog.d(TAG, "Camera " + cameraId + " joined off-cycle, switching to the shared segment name");
                StallWatch.runTask(encoderBeat, cameraId, "segment-align", this::switchToNextSegment);
            }
        });
    }

    public String describeWriteState() {
        String writerTask = writerBeat.task();
        String file = currentFilePath;
        return "run=" + run + " recording=" + isRecording.get() + " encoderHealthy=" + encoderHealthy
                + " muxerStarted=" + muxerStarted + " recoveryAttempts=" + recoveryAttempts
                + " segment=" + segmentIndex
                + " file=" + (file == null ? "none" : new File(file).getName())
                + " dir=" + saveDirectory + " relocations=" + relocations
                + " queue=" + ring.queuedSamples() + "/" + ring.queuedMs() + "ms/" + megabytes(ring.queuedBytes()) + "MB"
                + " queueHigh=" + ring.highMs() + "ms/" + megabytes(ring.highBytes()) + "MB"
                + " queueCap=" + SampleRing.QUEUE_MS + "ms/" + megabytes(ring.queueCapBytes()) + "MB"
                + " queueFull=" + backpressure.totalEpisodes() + "x/" + backpressure.totalDropped() + "frames"
                + " writer=" + (writerTask == null ? "idle"
                        : writerTask + " " + writerBeat.taskAgeMs(StallWatch.now()) + "ms")
                + " ring=" + (ring.keptMs() / 1000) + "s/" + (ring.keptBytes() >> 20) + "MB"
                + (lastTrouble.isEmpty() ? "" : " lastTrouble=" + lastTrouble);
    }

    private static String megabytes(long bytes) {
        return String.format(Locale.US, "%.1f", bytes / (1024f * 1024f));
    }

    private static String seconds(long ms) {
        return String.format(Locale.US, "%.1f", ms / 1000f);
    }

    private void noteTrouble(String step, Throwable t) {
        String what = describe(t);
        lastTrouble = step + ": " + what;
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像出错（相机 " + cameraId + "，" + step + "）：" + what);
    }

    static String describe(Throwable t) {
        if (t == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(t.getClass().getSimpleName());
        if (t.getMessage() != null) {
            sb.append(": ").append(t.getMessage());
        }
        if (t instanceof MediaCodec.CodecException) {
            MediaCodec.CodecException ce = (MediaCodec.CodecException) t;
            sb.append(" [code=").append(ce.getErrorCode())
                    .append(" transient=").append(ce.isTransient())
                    .append(" recoverable=").append(ce.isRecoverable())
                    .append(' ').append(ce.getDiagnosticInfo()).append(']');
        }
        Throwable cause = t.getCause();
        if (cause != null && cause != t) {
            sb.append(" <- ").append(cause.getClass().getSimpleName());
            if (cause.getMessage() != null) {
                sb.append(": ").append(cause.getMessage());
            }
        }
        for (StackTraceElement frame : t.getStackTrace()) {
            if (frame.getClassName().startsWith("com.kooo")) {
                sb.append(" @").append(frame.getMethodName()).append(':').append(frame.getLineNumber());
                break;
            }
        }
        String text = sb.toString().replace('\n', ' ');
        return text.length() > 400 ? text.substring(0, 400) + "..." : text;
    }

    private void createEncoder() throws IOException {
        formatSeen = false;
        framesThisEncoder = 0;
        csdInFormat = false;
        mimeType = selectBestEncoder();

        int dark = darkFps;
        int effectiveFrameRate = com.kooo.evcam.profile.RecordSpecs.limitedFps(frameRate, dark);

        int effectiveBitrate = calculateOptimalBitrate(effectiveFrameRate);
        ring.setQueueCapBytes(SampleRing.queueBytesFor(effectiveBitrate));

        MediaFormat format = MediaFormat.createVideoFormat(mimeType, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, effectiveBitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, effectiveFrameRate);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL);

        if (!forceH264) {
            if (mimeType.equals(MIME_TYPE_HEVC)) {
                format.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain);
            } else {
                format.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh);
            }
        }

        if (forceH264) {
            encoder = MediaCodec.createEncoderByType(mimeType);
        } else {
            encoder = createHardwareEncoder(mimeType);
        }
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);

        encoderInputSurface = encoder.createInputSurface();
        encoder.start();

        bufferInfo = new MediaCodec.BufferInfo();

        AppLog.d(TAG, "Camera " + cameraId + " Encoder created: " + width + "x" + height +
                " @ " + effectiveFrameRate + "fps" +
                ", " + (effectiveBitrate / 1000) + " Kbps, " +
                (mimeType.equals(MIME_TYPE_HEVC) ? "HEVC" : "H.264") +
                (forceH264 ? " [兼容模式]" : ""));

        specSizeText = width + "x" + height;
        specCodecText = mimeType.equals(MIME_TYPE_HEVC) ? "H.265" : "H.264";
        if (effectiveFrameRate != nominalFrameRate) {
            measuredFrameRate = 0;
        }
        nominalFrameRate = effectiveFrameRate;
        rebuildSpecLine();
        int previousDark = encoderDarkFps;
        encoderDarkFps = dark;
        if (dark != previousDark) {
            applyEncoderFrameRate();
            com.kooo.evcam.blackbox.BlackBox.note("录像（相机 " + cameraId + "）：这一段起"
                    + (dark > 0 ? "按熄屏后的帧率录：" : "恢复视频流配置的帧率：")
                    + effectiveFrameRate + " fps、" + TargetBitrate.format(effectiveBitrate));
        }
    }

    private void startNewEncoder() throws IOException {
        createEncoder();
        EglSurfaceEncoder egl = eglEncoder;
        if (egl != null && encoderInputSurface != null) {
            egl.updateOutputSurface(encoderInputSurface);
        }
    }

    private void releaseEncoder() {
        MediaCodec codec = encoder;
        encoder = null;
        if (codec != null) {
            try {
                codec.stop();
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " Error stopping encoder: " + e.getMessage());
            }
            try {
                codec.release();
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " Error releasing encoder: " + e.getMessage());
            }
        }
        Surface input = encoderInputSurface;
        encoderInputSurface = null;
        if (input != null) {
            try {
                input.release();
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " Error releasing encoder surface: " + e.getMessage());
            }
        }
    }

    private String selectBestEncoder() {
        if (forceH264) {
            AppLog.i(TAG, "Camera " + cameraId + " force H.264 encoder (user setting)");
            return MIME_TYPE_H264;
        }
        try {
            MediaCodec hevcEncoder = MediaCodec.createEncoderByType(MIME_TYPE_HEVC);
            hevcEncoder.release();
            AppLog.d(TAG, "HEVC encoder available, using H.265 for better efficiency");
            return MIME_TYPE_HEVC;
        } catch (Exception e) {
            AppLog.w(TAG, "HEVC encoder not available, falling back to H.264");
            return MIME_TYPE_H264;
        }
    }
    
    private MediaCodec createHardwareEncoder(String mimeType) throws IOException {
        MediaCodecList codecList = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
        MediaCodecInfo[] codecInfos = codecList.getCodecInfos();
        
        MediaCodecInfo bestEncoder = null;
        String bestEncoderName = null;
        
        for (MediaCodecInfo codecInfo : codecInfos) {
            if (!codecInfo.isEncoder()) {
                continue;
            }
            
            String[] supportedTypes = codecInfo.getSupportedTypes();
            boolean supportsMimeType = false;
            for (String type : supportedTypes) {
                if (type.equalsIgnoreCase(mimeType)) {
                    supportsMimeType = true;
                    break;
                }
            }
            
            if (!supportsMimeType) {
                continue;
            }
            
            String name = codecInfo.getName();
            
            if (name.contains("c2.android") || name.contains("OMX.google")) {
                if (bestEncoder == null) {
                    bestEncoder = codecInfo;
                    bestEncoderName = name;
                }
                continue;
            }
            
            bestEncoder = codecInfo;
            bestEncoderName = name;
            AppLog.i(TAG, "Camera " + cameraId + " Selected hardware encoder: " + name);
            break;
        }
        
        if (bestEncoder != null) {
            return MediaCodec.createByCodecName(bestEncoderName);
        }
        
        return MediaCodec.createEncoderByType(mimeType);
    }

    private int calculateOptimalBitrate(int fps) {
        return TargetBitrate.compute(qualityLevel, width, height, fps,
                mimeType.equals(MIME_TYPE_HEVC));
    }

    private void createMuxer(String filePath) throws IOException {
        closeMuxerFile();
        RandomAccessFile file = new RandomAccessFile(filePath, "rw");
        try {
            file.setLength(0);
            muxer = new MediaMuxer(file.getFD(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        } catch (IOException | RuntimeException e) {
            try {
                file.close();
            } catch (IOException ignored) {
            }
            new File(filePath).delete();
            throw e;
        }
        muxerFile = file;
        videoTrackIndex = -1;
        audioTrackIndex = -1;
        muxerStarted = false;
        lastWrittenPtsUs = -1L;
        lastAudioPtsUs = -1L;
        segmentBasePtsUs = -1L;

        AppLog.d(TAG, "Camera " + cameraId + " Muxer created: " + filePath);
    }

    private void drainEncoder(boolean endOfStream) {
        if (encoder == null) {
            return;
        }

        final int TIMEOUT_USEC = endOfStream ? 10000 : 0;
        final long eosDeadlineMs = SystemClock.uptimeMillis() + EOS_DRAIN_MS;
        int processedFrames = 0;

        try {
            while (endOfStream || processedFrames < DRAIN_BATCH_SIZE) {
                if (endOfStream && SystemClock.uptimeMillis() >= eosDeadlineMs) {
                    AppLog.w(TAG, "Camera " + cameraId + " encoder gave no end of stream within "
                            + EOS_DRAIN_MS + "ms, " + processedFrames + " frames drained");
                    break;
                }
                int outputBufferIndex;
                try {
                    outputBufferIndex = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_USEC);
                } catch (IllegalStateException e) {
                    if (encoderHealthy) {
                        AppLog.e(TAG, "Camera " + cameraId + " Encoder in invalid state during dequeueOutputBuffer", e);
                        noteTrouble("dequeue", e);
                    }
                    encoderHealthy = false;
                    return;
                }

                if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) {
                        break;
                    }
                } else if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (formatSeen) {
                        AppLog.w(TAG, "Camera " + cameraId + " Format changed twice");
                    } else {
                        onEncoderFormat(encoder.getOutputFormat());
                    }
                } else if (outputBufferIndex >= 0) {
                    ByteBuffer encodedData = encoder.getOutputBuffer(outputBufferIndex);

                    if (encodedData == null) {
                        AppLog.e(TAG, "Camera " + cameraId + " Encoder output buffer " + outputBufferIndex + " was null");
                    } else if (skipAsSample(bufferInfo.flags)) {
                        bufferInfo.size = 0;
                    }

                    if (bufferInfo.size != 0) {
                        if (!formatSeen) {
                            AppLog.e(TAG, "Camera " + cameraId + " Encoder gave data before its output format");
                        } else {
                            queueSample(encodedData, bufferInfo);

                            processedFrames++;
                        }
                    }

                    try {
                        encoder.releaseOutputBuffer(outputBufferIndex, false);
                    } catch (IllegalStateException e) {
                        if (encoderHealthy) {
                            AppLog.e(TAG, "Camera " + cameraId + " Encoder in invalid state during releaseOutputBuffer", e);
                            noteTrouble("release-output", e);
                        }
                        encoderHealthy = false;
                        return;
                    }

                    if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            if (encoderHealthy) {
                AppLog.e(TAG, "Camera " + cameraId + " Unexpected error in drainEncoder", e);
                noteTrouble("drain", e);
            }
            encoderHealthy = false;
        }
    }

    private boolean drainEncoderWithResult(boolean endOfStream) {
        if (encoder == null) {
            return false;
        }

        final int TIMEOUT_USEC = 10000;
        boolean gotOutput = false;

        try {
            while (true) {
                int outputBufferIndex;
                try {
                    outputBufferIndex = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_USEC);
                } catch (IllegalStateException e) {
                    if (encoderHealthy) {
                        AppLog.e(TAG, "Camera " + cameraId + " Encoder in invalid state during dequeueOutputBuffer", e);
                        noteTrouble("dequeue", e);
                    }
                    encoderHealthy = false;
                    return false;
                }

                if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) {
                        break;
                    }
                } else if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!formatSeen) {
                        onEncoderFormat(encoder.getOutputFormat());
                    }
                    gotOutput = true;
                } else if (outputBufferIndex >= 0) {
                    ByteBuffer encodedData = encoder.getOutputBuffer(outputBufferIndex);

                    if (encodedData != null && bufferInfo.size != 0) {
                        if (formatSeen) {
                            queueSample(encodedData, bufferInfo);

                            gotOutput = true;
                        }
                    }

                    try {
                        encoder.releaseOutputBuffer(outputBufferIndex, false);
                    } catch (IllegalStateException e) {
                        if (encoderHealthy) {
                            AppLog.e(TAG, "Camera " + cameraId + " Encoder in invalid state during releaseOutputBuffer", e);
                            noteTrouble("release-output", e);
                        }
                        encoderHealthy = false;
                        return gotOutput;
                    }

                    if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            if (encoderHealthy) {
                AppLog.e(TAG, "Camera " + cameraId + " Error in drainEncoderWithResult", e);
                noteTrouble("drain", e);
            }
            encoderHealthy = false;
        }

        return gotOutput;
    }

    private void scheduleNextSegment() {
        if (stopRequested || segmentHandler == null) {
            return;
        }
        if (segmentRunnable != null) {
            segmentHandler.removeCallbacks(segmentRunnable);
        }

        final int serial = runSerial;
        segmentRunnable = () -> {
            if (serial == runSerial && isRecording.get() && !stopRequested && encoderHandler != null) {
                AppLog.d(TAG, "Camera " + cameraId + " Scheduling segment switch on encoder thread");
                encoderHandler.post(() -> StallWatch.runTask(encoderBeat, cameraId, "segment-switch", this::switchToNextSegment));
            }
        };

        long actualDelayMs = segmentDurationMs;
        segmentHandler.postDelayed(segmentRunnable, actualDelayMs);
        AppLog.d(TAG, "Camera " + cameraId + " Scheduled next segment in " + (segmentDurationMs / 1000) + " seconds (actual delay: " + actualDelayMs + "ms)");
    }

    private void switchToNextSegment() {
        if (!isRecording.get() || isReleased || stopRequested) {
            AppLog.w(TAG, "Camera " + cameraId + " Skipping segment switch (not recording, stopping or released)");
            return;
        }
        
        AppLog.d(TAG, "Camera " + cameraId + " Starting segment switch on encoder thread");
        
        boolean switchSuccess = false;
        
        try {
            stopRecordingForSegmentSwitch();

            if (stopRequested) {
                AppLog.d(TAG, "Camera " + cameraId + " stop requested during segment switch, no next file");
                return;
            }

            openNextFile();

            isRecording.set(true);
            switchSuccess = true;
            
            recoveryAttempts = 0;

            AppLog.d(TAG, "Camera " + cameraId + " Switched to segment " + segmentIndex + ": " + queuedFileName);

        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to switch segment (attempt " + (recoveryAttempts + 1) + ")", e);
            if (recoveryAttempts == 0) {
                noteTrouble("segment-switch", e);
            }
            
            isRecording.set(false);

            RecordCallback cb = callback;
            Handler segment = segmentHandler;
            if (cb != null && segment != null) {
                final String errorMsg = e.getMessage();
                segment.post(() -> cb.onRecordError(cameraId, "Failed to switch segment: " + errorMsg));
            }
        }

        if (switchSuccess) {
            postForThisRun(this::scheduleNextSegment);
        } else {
            recoveryAttempts++;
            AppLog.w(TAG, "Camera " + cameraId + " Segment switch failed, quick retry in "
                + (RECOVERY_RETRY_INTERVAL_MS / 1000) + "s (attempt " + recoveryAttempts + ")");
            scheduleRecoveryRetry();
        }
    }
    
    private void scheduleRecoveryRetry() {
        if (recoveryRunnable != null) {
            segmentHandler.removeCallbacks(recoveryRunnable);
        }
        
        final int serial = runSerial;
        recoveryRunnable = () -> {
            if (serial == runSerial && !isReleased && !stopRequested && encoderHandler != null) {
                AppLog.d(TAG, "Camera " + cameraId + " Recovery retry triggered");
                encoderHandler.post(() -> StallWatch.runTask(encoderBeat, cameraId, "recovery", this::attemptRecovery));
            }
        };
        
        segmentHandler.postDelayed(recoveryRunnable, RECOVERY_RETRY_INTERVAL_MS);
    }
    
    private void attemptRecovery() {
        if (stopRequested || isReleased) {
            return;
        }
        AppLog.d(TAG, "Camera " + cameraId + " Attempting recovery (attempt " + recoveryAttempts + ")");
        
        boolean recoverySuccess = false;
        
        try {
            if (encoder == null) {
                startNewEncoder();
            }
            if (stopRequested) {
                return;
            }

            if (!fileQueued) {
                openNextFile();
            }
            
            isRecording.set(true);
            recoverySuccess = true;
            
            recoveryAttempts = 0;
            
            AppLog.d(TAG, "Camera " + cameraId + " Recovery successful, recording resumed: " + queuedFileName);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像恢复了（相机 " + cameraId + "），新文件 "
                    + queuedFileName);
            
            postForThisRun(this::scheduleNextSegment);
            postForThisRun(this::scheduleEncoderHealthCheck);
            
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Recovery attempt failed", e);
            if (recoveryAttempts <= 1 || recoveryAttempts % 12 == 0) {
                noteTrouble("recovery#" + recoveryAttempts, e);
            }
            isRecording.set(false);
            
            recoveryAttempts++;
            AppLog.w(TAG, "Camera " + cameraId + " Recovery failed, quick retry in "
                + (RECOVERY_RETRY_INTERVAL_MS / 1000) + "s (attempt " + recoveryAttempts + ")");
            scheduleRecoveryRetry();
        }
    }
    
    private void stopRecordingForSegmentSwitch() {
        AppLog.d(TAG, "Camera " + cameraId + " Stopping recording for segment switch");
        
        isRecording.set(false);
        
        if (encoder != null) {
            try {
                drainEncoder(false);
            } catch (Exception e) {
                AppLog.e(TAG, "Camera " + cameraId + " Error draining encoder during segment switch", e);
            }
        }
        
        segmentIndex++;
        if (fileQueued) {
            closeCurrentFile("segment-switch", segmentIndex);
        }

        releaseEncoder();

        try {
            startNewEncoder();

            AppLog.d(TAG, "Camera " + cameraId + " Encoder recreated for new segment");
            
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to recreate encoder", e);
            throw new RuntimeException("Failed to recreate encoder for segment switch", e);
        }
    }

    private String segmentFileName() {
        String timestamp;
        if (timestampProvider != null) {
            timestamp = timestampProvider.getSegmentTimestamp();
            offCycleName = false;
            AppLog.d(TAG, "Camera " + cameraId + " using provider timestamp: " + timestamp);
        } else {
            timestamp = SharedSegmentName.fileTime().format(new Date());
            AppLog.d(TAG, "Camera " + cameraId + " using local timestamp: " + timestamp);
        }
        return timestamp + "_" + cameraPosition + ".mp4";
    }

    public interface FallbackDirs {
        List<File> candidates(Set<String> deadVolumes);

        File home(List<File> mounted);
    }

    public void setFallbackDirs(FallbackDirs dirs) {
        this.fallbackDirs = dirs;
    }

    private FallbackDirs fallbackDirs;

    private static final long SYNC_INTERVAL_MS = 5_000L;
    private static final long WRITER_SLICE_MS = 200L;
    private static final long ADMIT_WAIT_MS = 50L;
    private static final long EOS_DRAIN_MS = 2_000L;
    public static final long STOP_BUDGET_MS = 9_000L;
    private static final long WRITER_JOIN_MS = 1_000L;
    public static final long STOP_GRACE_MS = WRITER_JOIN_MS;
    public static final long MAX_FILE_LAG_MS = SampleRing.QUEUE_MS + StallRules.WRITER_STALL_MS;

    private HandlerThread writerThread;
    private volatile Handler writerHandler;
    private final Heartbeat writerBeat;
    private volatile boolean writerQuit;
    private volatile boolean writerAbandoned;
    private volatile String heldFilePath;
    private volatile boolean writerRelocating;
    private volatile String writerTargetDir;
    private final AtomicReference<CloseFile> stopClose = new AtomicReference<>();
    private volatile CountDownLatch stopDrained;
    private volatile boolean drainLate;
    private final AtomicBoolean pumpPosted = new AtomicBoolean();
    private final MediaCodec.BufferInfo writerInfo = new MediaCodec.BufferInfo();

    private MediaMuxer muxer;
    private int videoTrackIndex = -1;
    private int audioTrackIndex = -1;
    private volatile MediaFormat fileAudioFormat;
    private long lastAudioPtsUs = -1L;
    private volatile boolean muxerStarted;
    private RandomAccessFile muxerFile;
    private String writerFileName;
    private volatile MediaFormat fileFormat;
    private boolean fileStarted;
    private boolean fileFailed;
    private int fileSerial;
    private final Set<String> deadVolumes = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<String> goneVolumes = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile int relocations;

    private final SampleRing.Backpressure backpressure = new SampleRing.Backpressure();

    private static final class OpenFile {
        final String name;
        final String dir;
        final int serial;

        OpenFile(String name, String dir, int serial) {
            this.name = name;
            this.dir = dir;
            this.serial = serial;
        }

        @Override
        public String toString() {
            return "open " + name;
        }
    }

    private static final class StartTrack {
        final MediaFormat format;

        StartTrack(MediaFormat format) {
            this.format = format;
        }

        @Override
        public String toString() {
            return "track";
        }
    }

    private static final class CloseFile {
        final String stage;
        final int nextSegmentIndex;
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean queued = new AtomicBoolean();

        CloseFile(String stage, int nextSegmentIndex) {
            this.stage = stage;
            this.nextSegmentIndex = nextSegmentIndex;
        }

        @Override
        public String toString() {
            return "close " + stage;
        }
    }

    private static final Object QUIT_WRITER = new Object() {
        @Override
        public String toString() {
            return "quit";
        }
    };

    private void startWriterThread() {
        writerQuit = false;
        writerAbandoned = false;
        writerThread = new HandlerThread("CodecRecorder-Writer-" + cameraId) {
            @Override
            protected void onLooperPrepared() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            }
        };
        writerThread.start();
        Handler handler = new Handler(writerThread.getLooper());
        writerHandler = handler;
        StallWatch.watchLooper("Writer-" + cameraId, handler);
        StallWatch.watchWriter(cameraId, writerBeat);
        handler.postDelayed(syncTick, SYNC_INTERVAL_MS);
    }

    private void openFirstFileNow(String dir) {
        queuedFileName = SharedSegmentName.fileTime().format(new Date())
                + "_" + cameraPosition + ".mp4";
        offCycleName = true;
        fileQueued = true;
        queueCommand(new OpenFile(queuedFileName, dir, ++openSerial));
    }

    private void openNextFile() {
        queuedFileName = segmentFileName();
        fileQueued = true;
        queueCommand(new OpenFile(queuedFileName, null, ++openSerial));
    }

    private void closeCurrentFile(String stage, int nextSegmentIndex) {
        fileQueued = false;
        queueClose(new CloseFile(stage, nextSegmentIndex));
    }

    private void queueClose(CloseFile close) {
        if (close.queued.compareAndSet(false, true)) {
            queueCommand(close);
        }
    }

    private void queueCommand(Object command) {
        ring.offerCommand(command);
        kickWriter();
    }

    private void onEncoderFormat(MediaFormat format) {
        formatSeen = true;
        encoderHealthy = true;
        boolean avc = MIME_TYPE_H264.equals(mimeType);
        boolean csd0 = format.containsKey("csd-0");
        boolean csd1 = format.containsKey("csd-1");
        csdInFormat = csd0 && (!avc || csd1);
        AppLog.i(TAG, "Camera " + cameraId + " encoder output format " + mimeType
                + ": csd-0=" + csd0 + (avc ? " csd-1=" + csd1 : ""));
        if (!csdInFormat) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像编码器的输出格式里没有参数集（相机 " + cameraId
                    + "，" + mimeType + "，csd-0=" + csd0 + (avc ? "，csd-1=" + csd1 : "")
                    + "）：参数集照旧当样本写进文件");
        }
        queueCommand(new StartTrack(format));
    }

    private boolean skipAsSample(int flags) {
        return csdInFormat
                && (flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                && (flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) == 0;
    }

    private void queueSample(ByteBuffer encodedData, MediaCodec.BufferInfo info) {
        if (skipAsSample(info.flags)) {
            return;
        }
        byte[] data = new byte[info.size];
        encodedData.position(info.offset);
        encodedData.limit(info.offset + info.size);
        encodedData.get(data);
        long now = SystemClock.elapsedRealtime();
        ring.offerSample(info.presentationTimeUs, info.flags, data, now);
        lastPictureQueuedMs = now;
        kickWriter();
        noteEncodedBytes(info.size);
    }

    private void kickWriter() {
        Handler handler = writerHandler;
        if (handler != null && pumpPosted.compareAndSet(false, true) && !handler.post(writerPump)) {
            pumpPosted.set(false);
        }
    }

    private boolean admitFrame() {
        boolean room = ring.hasRoom();
        if (!room) {
            long start = StallWatch.now();
            try {
                room = ring.awaitRoom(ADMIT_WAIT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            StallWatch.noteOp(encoderBeat, cameraId, "queue-wait", start);
        }
        long now = SystemClock.elapsedRealtime();
        if (room) {
            if (backpressure.isFull()) {
                noteBackpressure(backpressure.admitted(now, ring.isDrained()));
            }
            return true;
        }
        long queuedMs = ring.queuedMs();
        long queuedBytes = ring.queuedBytes();
        if (backpressure.dropped(now, queuedMs, queuedBytes)) {
            AppLog.w(TAG, "Camera " + cameraId + " write queue full (" + queuedMs + "ms, "
                    + megabytes(queuedBytes) + "MB): dropping camera frames until the writer catches up");
            boolean slowDrive = isOnUsbDrive(saveDirectory) && !writerRelocating;
            RecordCallback cb = callback;
            Handler segment = segmentHandler;
            if (slowDrive && cb != null && segment != null) {
                segment.post(() -> cb.onWriteBacklog(cameraId));
            }
        }
        return false;
    }

    private static boolean isOnUsbDrive(String dir) {
        if (dir == null || !dir.startsWith("/storage/")) {
            return false;
        }
        String volume = StorageHelper.volumeOf(dir);
        return !volume.isEmpty() && !"emulated".equals(volume) && !"self".equals(volume);
    }

    private void noteBackpressure(SampleRing.Backpressure.Summary summary) {
        if (summary == null) {
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("U 盘写入跟不上（相机 " + cameraId + "）：写入排队满过 "
                + summary.episodes + " 次，共 " + seconds(summary.fullMs) + " 秒，至少 " + summary.droppedFrames
                + " 帧没编（丢在相机这一侧）；排得最深 " + seconds(summary.deepestMs) + " 秒 / "
                + megabytes(summary.deepestBytes) + " MB（上限 " + seconds(SampleRing.QUEUE_MS) + " 秒 / "
                + megabytes(ring.queueCapBytes()) + " MB），这次录像最深 " + seconds(ring.highMs()) + " 秒");
    }

    private static boolean awaitUntil(CountDownLatch latch, long deadlineMs) {
        long leftMs = deadlineMs - SystemClock.uptimeMillis();
        try {
            return latch.await(Math.max(0L, leftMs), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return latch.getCount() == 0;
        }
    }

    private boolean writerStuck() {
        return writerBeat.task() != null
                && writerBeat.taskAgeMs(StallWatch.now()) > StallRules.WRITER_STALL_MS;
    }

    private void abandonWriter(String stage) {
        if (writerAbandoned) {
            return;
        }
        writerAbandoned = true;
        run.noteWriterAbandoned();
        heldFilePath = currentFilePath;
        List<Object> unsynced = ring.abandon();
        int samples = 0;
        for (Object entry : unsynced) {
            if (entry instanceof SampleRing.Sample) {
                samples++;
            }
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("写入线程到点还没做完（相机 " + cameraId + "，" + stage
                + "）：不再等它，内存里 " + samples + " 个没确认落盘的样本交给抢救线程；" + describeWriteState());
        startRescueThread(unsynced, stage);
    }

    private static final class RescueRun {
        final MediaFormat format;
        final MediaFormat audioFormat;
        final List<SampleRing.Sample> samples;

        RescueRun(MediaFormat format, MediaFormat audioFormat, List<SampleRing.Sample> samples) {
            this.format = format;
            this.audioFormat = audioFormat;
            this.samples = samples;
        }
    }

    private List<RescueRun> rescueRuns(List<Object> entries) {
        List<RescueRun> runs = new ArrayList<>();
        MediaFormat format = fileFormat;
        MediaFormat sound = fileAudioFormat;
        List<SampleRing.Sample> current = new ArrayList<>();
        for (Object entry : entries) {
            if (entry instanceof SampleRing.Sample) {
                SampleRing.Sample sample = (SampleRing.Sample) entry;
                if (format != null && (!current.isEmpty() || sample.keyframe)) {
                    current.add(sample);
                }
            } else if (entry instanceof CloseFile || entry instanceof StartTrack) {
                if (format != null && !current.isEmpty()) {
                    runs.add(new RescueRun(format, sound, current));
                }
                current = new ArrayList<>();
                format = entry instanceof StartTrack ? ((StartTrack) entry).format : null;
                sound = entry instanceof StartTrack && footageAudioSource != null ? audioFormat : null;
            }
        }
        if (format != null && !current.isEmpty()) {
            runs.add(new RescueRun(format, sound, current));
        }
        return runs;
    }

    private void startRescueThread(List<Object> entries, String stage) {
        final List<RescueRun> runs = rescueRuns(entries);
        if (runs.isEmpty()) {
            return;
        }
        final String stuckDir = saveDirectory;
        final String touchedDir = writerTargetDir;
        final Set<String> skip = new HashSet<>(deadVolumes);
        skip.add(StorageHelper.volumeOf(stuckDir));
        if (touchedDir != null) {
            skip.add(StorageHelper.volumeOf(touchedDir));
        }
        Thread rescue = new Thread(() -> {
            List<File> dirs = new ArrayList<>();
            try {
                if (fallbackDirs != null) {
                    for (File dir : fallbackDirs.candidates(skip)) {
                        String path = dir.getAbsolutePath();
                        if (!path.equals(stuckDir) && !path.equals(touchedDir)) {
                            dirs.add(dir);
                        }
                    }
                }
            } catch (RuntimeException e) {
                AppLog.w(TAG, "Camera " + cameraId + " cannot list fallback dirs for the rescue: " + e);
            }
            for (RescueRun run : runs) {
                String saved = null;
                for (File dir : dirs) {
                    try {
                        saved = writeRescueFile(dir, run.samples, run.format, run.audioFormat);
                        break;
                    } catch (Exception e) {
                        AppLog.w(TAG, "Camera " + cameraId + " rescue to " + dir + " failed: " + e);
                    }
                }
                long spanMs = spanMs(run.samples);
                if (saved != null) {
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("写入线程卡住（相机 " + cameraId + "，" + stage
                            + "）：内存里的 " + (spanMs / 1000) + " 秒抢救到 " + saved);
                } else {
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("写入线程卡住（相机 " + cameraId + "，" + stage
                            + "）：内存里的 " + (spanMs / 1000) + " 秒没地方抢救；此刻挂着的盘："
                            + StorageHelper.describeMounts());
                }
            }
        }, "CodecRecorder-Rescue-" + cameraId);
        rescue.start();
    }

    private void stopWriter() {
        HandlerThread thread = writerThread;
        if (thread == null) {
            return;
        }
        writerThread = null;
        boolean abandoned = writerAbandoned;
        CloseFile close = new CloseFile("release", -1);
        queueClose(close);
        queueCommand(QUIT_WRITER);
        boolean finished = !abandoned && awaitUntil(close.done, SystemClock.uptimeMillis() + WRITER_JOIN_MS);
        if (finished) {
            try {
                thread.join(WRITER_JOIN_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        StallWatch.unwatchLooper("Writer-" + cameraId, writerHandler);
        StallWatch.unwatchWriter(cameraId, writerBeat);
        writerBeat.disarm();
        if (finished && !thread.isAlive()) {
            ring.clear();
        } else if (!abandoned) {
            abandonWriter("release");
        }
    }

    private final Runnable writerPump = this::pumpWriter;

    private void pumpWriter() {
        pumpPosted.set(false);
        long until = StallWatch.now() + WRITER_SLICE_MS;
        while (!writerQuit) {
            Object next = ring.peek();
            if (next == null) {
                return;
            }
            if (next instanceof SampleRing.Sample) {
                SampleRing.Sample sample = (SampleRing.Sample) next;
                try {
                    writeQueued(sample);
                } catch (RuntimeException e) {
                    writerBeat.endTask();
                    AppLog.e(TAG, "Camera " + cameraId + " writer failed on a sample", e);
                    failFile("writer-sample", e);
                    ring.discard(sample);
                }
            } else {
                runCommand(next);
            }
            if (StallWatch.now() >= until && yieldWriter()) {
                return;
            }
        }
    }

    private boolean yieldWriter() {
        Handler handler = writerHandler;
        if (handler == null || writerQuit) {
            return false;
        }
        if (!pumpPosted.compareAndSet(false, true)) {
            return true;
        }
        if (handler.post(writerPump)) {
            return true;
        }
        pumpPosted.set(false);
        return false;
    }

    private void runCommand(Object command) {
        try {
            if (command instanceof OpenFile) {
                openFile((OpenFile) command);
            } else if (command instanceof StartTrack) {
                startTrack((StartTrack) command);
            } else if (command instanceof CloseFile) {
                closeFile((CloseFile) command);
            } else if (command == QUIT_WRITER) {
                quitWriter();
            }
        } catch (RuntimeException e) {
            writerBeat.endTask();
            AppLog.e(TAG, "Camera " + cameraId + " writer failed on " + command, e);
            if (command instanceof OpenFile || command instanceof StartTrack) {
                failFile("writer " + command, e);
            } else {
                noteTrouble("writer " + command, e);
            }
        } finally {
            ring.done(command);
        }
    }

    private void openFile(OpenFile open) {
        if (muxer != null || muxerFile != null) {
            AppLog.w(TAG, "Camera " + cameraId + " previous file still open when opening " + open.name);
            settleRing(closeMuxer("reopen"), "reopen");
        }
        writerFileName = open.name;
        fileSerial = open.serial;
        fileFormat = null;
        fileAudioFormat = null;
        fileStarted = false;
        fileFailed = false;
        currentFilePath = null;
        if (writerAbandoned) {
            fileFailed = true;
            return;
        }
        if (open.dir != null) {
            saveDirectory = open.dir;
        } else {
            returnHomeIfBack();
        }
        writerTargetDir = saveDirectory;
        String path = freshPath(new File(saveDirectory), open.name);
        long start = StallWatch.now();
        writerBeat.beginTask("open", start);
        try {
            createMuxer(path);
        } catch (IOException | RuntimeException e) {
            writerBeat.endTask();
            if (!relocate("open", e)) {
                failFile("open", e);
            }
            return;
        }
        writerBeat.endTask();
        StallWatch.noteOp(writerBeat, cameraId, "open", start);
        currentFilePath = path;
        recordedFilePaths.add(path);
    }

    private void returnHomeIfBack() {
        FallbackDirs dirs = fallbackDirs;
        if (dirs == null) {
            return;
        }
        List<File> mounted = StorageHelper.mountedVolumes();
        reviveRemounted(mounted);
        File home = dirs.home(mounted);
        if (home == null || home.getAbsolutePath().equals(saveDirectory)) {
            return;
        }
        String volume = StorageHelper.volumeOf(home.getAbsolutePath());
        if (deadVolumes.contains(volume)) {
            return;
        }
        String from = saveDirectory;
        saveDirectory = home.getAbsolutePath();
        com.kooo.evcam.blackbox.BlackBox.noteImportant("存储位置选的盘 " + volume + " 挂着（相机 " + cameraId
                + "），这个文件起写回 " + saveDirectory + "；之前写在 " + from);
        RecordCallback cb = callback;
        Handler segment = segmentHandler;
        if (cb != null && segment != null) {
            segment.post(() -> cb.onRecordingRelocated(cameraId, home, "back", 0L));
        }
    }

    private void reviveRemounted(List<File> mounted) {
        if (deadVolumes.isEmpty()) {
            return;
        }
        Set<String> present = new HashSet<>();
        for (File root : mounted) {
            present.add(root.getName());
        }
        for (String volume : deadVolumes) {
            if (!present.contains(volume)) {
                goneVolumes.add(volume);
            } else if (goneVolumes.remove(volume)) {
                deadVolumes.remove(volume);
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录像盘 " + volume + " 掉下来又挂上了（相机 " + cameraId
                        + "），这次录像里可以再试");
            }
        }
    }

    private void startTrack(StartTrack track) {
        if (muxerStarted) {
            AppLog.w(TAG, "Camera " + cameraId + " Format changed twice");
            return;
        }
        fileFormat = track.format;
        if (fileFailed || muxer == null) {
            return;
        }
        if (writerAbandoned) {
            return;
        }
        long start = StallWatch.now();
        writerBeat.beginTask("track", start);
        try {
            videoTrackIndex = muxer.addTrack(track.format);
            MediaFormat sound = footageAudioSource != null ? audioFormat : null;
            audioTrackIndex = addAudioTrack(muxer, sound);
            fileAudioFormat = audioTrackIndex >= 0 ? sound : null;
            muxer.start();
            muxerStarted = true;
            fileStarted = true;
        } catch (RuntimeException e) {
            writerBeat.endTask();
            if (!relocate("start", e)) {
                failFile("start", e);
            }
            return;
        }
        writerBeat.endTask();
        StallWatch.noteOp(writerBeat, cameraId, "track", start);
        AppLog.d(TAG, "Camera " + cameraId + " Muxer started, track=" + videoTrackIndex
                + (audioTrackIndex >= 0 ? ", sound track=" + audioTrackIndex : ""));
    }

    private int addAudioTrack(MediaMuxer target, MediaFormat format) {
        if (format == null) {
            return -1;
        }
        try {
            return target.addTrack(format);
        } catch (RuntimeException e) {
            AppLog.w(TAG, "Camera " + cameraId + " cannot add the sound track, pictures only: " + e);
            return -1;
        }
    }

    private void writeQueued(SampleRing.Sample sample) {
        if (fileFailed || muxer == null || !muxerStarted) {
            ring.discard(sample);
            return;
        }
        if (sample.audio) {
            writeAudio(sample);
            return;
        }
        while (true) {
            writerInfo.set(0, sample.data.length, nextPtsUs(sample.ptsUs, sample.config), sample.flags);
            long start = StallWatch.now();
            writerBeat.beginTask("write", start);
            try {
                muxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(sample.data), writerInfo);
            } catch (RuntimeException e) {
                writerBeat.endTask();
                if (!relocate("write", e)) {
                    failFile("write", e);
                    ring.discard(sample);
                    return;
                }
                continue;
            }
            writerBeat.endTask();
            StallWatch.noteOp(writerBeat, cameraId, "write", start);
            break;
        }
        writerBeat.beat(StallWatch.now());
        ring.written(sample, SystemClock.elapsedRealtime());
        markWritten();
    }

    private void writeAudio(SampleRing.Sample sample) {
        while (true) {
            if (audioTrackIndex < 0 || segmentBasePtsUs < 0) {
                ring.discard(sample);
                return;
            }
            long pts = sample.ptsUs - segmentBasePtsUs;
            if (pts < 0 || pts <= lastAudioPtsUs) {
                ring.discard(sample);
                return;
            }
            writerInfo.set(0, sample.data.length, pts, 0);
            long start = StallWatch.now();
            writerBeat.beginTask("write", start);
            try {
                muxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(sample.data), writerInfo);
            } catch (RuntimeException e) {
                writerBeat.endTask();
                if (!relocate("write", e)) {
                    failFile("write", e);
                    ring.discard(sample);
                    return;
                }
                continue;
            }
            writerBeat.endTask();
            StallWatch.noteOp(writerBeat, cameraId, "write", start);
            lastAudioPtsUs = pts;
            ring.written(sample, SystemClock.elapsedRealtime());
            return;
        }
    }

    private void failFile(String stage, Throwable cause) {
        discardMuxer();
        fileFailed = true;
        noteTrouble(stage, cause);
        final int serial = fileSerial;
        Handler encoderLooper = encoderHandler;
        if (encoderLooper != null) {
            encoderLooper.post(() -> onWriterFailed(serial, stage));
        }
    }

    private void onWriterFailed(int serial, String stage) {
        if (serial != openSerial || isReleased || stopRequested) {
            return;
        }
        AppLog.e(TAG, "Camera " + cameraId + " writer gave up on file #" + serial + " (" + stage
                + "), encoder marked unhealthy so the health check rebuilds it");
        encoderHealthy = false;
    }

    private void closeFile(CloseFile close) {
        try {
            final String completed = currentFilePath;
            final boolean hadFile = muxer != null || muxerFile != null || fileFailed || completed != null;
            final boolean started = fileStarted;
            final boolean failed = fileFailed;
            final boolean[] confirmed = {true};
            if (hadFile) {
                StallWatch.runTask(writerBeat, cameraId, "close-" + close.stage, () -> {
                    confirmed[0] = closeMuxer(close.stage) && !failed;
                    settleRing(confirmed[0], close.stage);
                });
            } else {
                ring.clearKept();
            }
            fileFormat = null;
            fileAudioFormat = null;
            fileStarted = false;
            fileFailed = false;
            currentFilePath = null;
            if (completed == null) {
                return;
            }
            if (!started) {
                if (new File(completed).delete()) {
                    recordedFilePaths.remove(completed);
                    AppLog.d(TAG, "Camera " + cameraId + " removed never-started file " + completed);
                }
                return;
            }
            AppLog.d(TAG, "Camera " + cameraId + " file closed (" + close.stage + ", "
                    + (confirmed[0] ? "on disk" : "not confirmed") + "): " + completed);
            if (writerAbandoned) {
                validateAndCleanupFile(completed);
                return;
            }
            Handler segment = segmentHandler;
            if (close.nextSegmentIndex >= 0 && segment != null) {
                final int nextIndex = close.nextSegmentIndex;
                recordedFilePaths.remove(completed);
                segment.post(() -> validateAndCleanupFile(completed));
                RecordCallback cb = callback;
                if (cb != null) {
                    segment.post(() -> cb.onSegmentSwitch(cameraId, nextIndex, completed));
                }
            }
        } finally {
            close.done.countDown();
        }
    }

    private void quitWriter() {
        writerQuit = true;
        Handler handler = writerHandler;
        if (handler != null) {
            handler.removeCallbacks(syncTick);
        }
        Looper looper = Looper.myLooper();
        if (looper != null) {
            looper.quitSafely();
        }
    }

    private final Runnable syncTick = new Runnable() {
        @Override
        public void run() {
            if (writerQuit) {
                return;
            }
            try {
                syncNow();
            } catch (RuntimeException e) {
                writerBeat.endTask();
                AppLog.e(TAG, "Camera " + cameraId + " fsync tick failed", e);
                failFile("fsync-tick", e);
            }
            Handler handler = writerHandler;
            if (handler != null && !writerQuit) {
                handler.postDelayed(this, SYNC_INTERVAL_MS);
            }
        }
    };

    private void syncNow() {
        RandomAccessFile file = muxerFile;
        if (file == null || !muxerStarted) {
            return;
        }
        long point = ring.syncPoint(SystemClock.elapsedRealtime());
        long start = StallWatch.now();
        writerBeat.beginTask("sync", start);
        try {
            file.getFD().sync();
        } catch (IOException e) {
            writerBeat.endTask();
            if (!relocate("fsync", e)) {
                failFile("fsync", e);
            }
            return;
        }
        writerBeat.endTask();
        StallWatch.noteOp(writerBeat, cameraId, "sync", start);
        ring.markSynced(point);
    }

    private boolean closeMuxer(String stage) {
        boolean confirmed = true;
        if (muxer != null) {
            try {
                if (muxerStarted) {
                    muxer.stop();
                    RandomAccessFile file = muxerFile;
                    if (file != null) {
                        file.getFD().sync();
                    }
                }
            } catch (Exception e) {
                confirmed = false;
                AppLog.e(TAG, "Camera " + cameraId + " Error closing muxer (" + stage + ")", e);
                noteTrouble(stage + "-close", e);
            }
            try {
                muxer.release();
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " Error releasing muxer: " + e.getMessage());
            }
            muxer = null;
            muxerStarted = false;
            videoTrackIndex = -1;
            audioTrackIndex = -1;
        }
        closeMuxerFile();
        return confirmed;
    }

    private void discardMuxer() {
        if (muxer != null) {
            try {
                if (muxerStarted) {
                    muxer.stop();
                }
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " Discarded muxer would not stop: " + e.getMessage());
            }
            try {
                muxer.release();
            } catch (Exception ignored) {
            }
            muxer = null;
            muxerStarted = false;
            videoTrackIndex = -1;
            audioTrackIndex = -1;
        }
        closeMuxerFile();
    }

    private void closeMuxerFile() {
        RandomAccessFile file = muxerFile;
        muxerFile = null;
        if (file != null) {
            try {
                file.close();
            } catch (IOException e) {
                AppLog.w(TAG, "Camera " + cameraId + " Error closing muxer file: " + e.getMessage());
            }
        }
    }

    private void settleRing(boolean confirmed, String stage) {
        try {
            if (!confirmed && !ring.keptIsEmpty()) {
                rescueRing(stage);
            }
        } finally {
            ring.clearKept();
        }
    }

    private void rescueRing(String stage) {
        List<SampleRing.Sample> pending = ring.keptSnapshot();
        MediaFormat format = fileFormat;
        if (pending.isEmpty() || format == null) {
            return;
        }
        long spanMs = spanMs(pending);
        List<File> dirs = new ArrayList<>();
        dirs.add(new File(saveDirectory));
        for (int i = 0; i < dirs.size(); i++) {
            if (writerAbandoned) {
                return;
            }
            File dir = dirs.get(i);
            writerTargetDir = dir.getAbsolutePath();
            try {
                String path = writeRescueFile(dir, pending, format, fileAudioFormat);
                com.kooo.evcam.blackbox.BlackBox.noteImportant("上一个文件没确认落盘（相机 " + cameraId + "，"
                        + stage + "），把内存里的 " + (spanMs / 1000) + " 秒抢救到 " + path);
                return;
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " rescue to " + dir + " failed: " + e);
                deadVolumes.add(StorageHelper.volumeOf(dir.getAbsolutePath()));
                if (i == 0) {
                    try {
                        dirs.addAll(candidateDirs());
                    } catch (RuntimeException listing) {
                        AppLog.w(TAG, "Camera " + cameraId + " cannot list fallback dirs: " + listing);
                    }
                }
            }
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("上一个文件没确认落盘（相机 " + cameraId + "，"
                + stage + "），内存里的 " + (spanMs / 1000) + " 秒没地方抢救；此刻挂着的盘："
                + StorageHelper.describeMounts());
    }

    private String writeRescueFile(File dir, List<SampleRing.Sample> samples, MediaFormat format,
                                   MediaFormat audio) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir);
        }
        String path = pathNamedAt(dir, wallClockOf(samples.get(0)));
        RandomAccessFile file = new RandomAccessFile(path, "rw");
        MediaMuxer rescue = null;
        boolean ok = false;
        try {
            file.setLength(0);
            rescue = new MediaMuxer(file.getFD(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int track = rescue.addTrack(format);
            int audioTrack = addAudioTrack(rescue, audio);
            rescue.start();
            writeSamples(rescue, track, audioTrack, samples);
            rescue.stop();
            file.getFD().sync();
            ok = true;
        } finally {
            if (rescue != null) {
                try {
                    rescue.release();
                } catch (RuntimeException ignored) {
                }
            }
            try {
                file.close();
            } catch (IOException ignored) {
            }
            if (!ok) {
                new File(path).delete();
            }
        }
        recordedFilePaths.add(path);
        return path;
    }

    private long[] writeSamples(MediaMuxer target, int track, int audioTrack, List<SampleRing.Sample> samples) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long base = firstPictureUs(samples);
        long last = -1L;
        long lastAudio = -1L;
        for (SampleRing.Sample s : samples) {
            if (s.audio) {
                long pts = s.ptsUs - base;
                if (audioTrack >= 0 && pts >= 0 && pts > lastAudio) {
                    info.set(0, s.data.length, pts, 0);
                    target.writeSampleData(audioTrack, ByteBuffer.wrap(s.data), info);
                    lastAudio = pts;
                }
                continue;
            }
            long pts = s.ptsUs - base;
            if (pts <= last) {
                pts = last + ptsStepUs();
            }
            last = pts;
            info.set(0, s.data.length, pts, s.keyframe ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
            target.writeSampleData(track, ByteBuffer.wrap(s.data), info);
            markWritten();
        }
        return new long[]{last, lastAudio};
    }

    private static long firstPictureUs(List<SampleRing.Sample> samples) {
        for (SampleRing.Sample s : samples) {
            if (!s.audio) {
                return s.ptsUs;
            }
        }
        return samples.isEmpty() ? 0L : samples.get(0).ptsUs;
    }

    private static long spanMs(List<SampleRing.Sample> samples) {
        return SampleRing.pictureSpanMs(samples);
    }

    private static long wallClockOf(SampleRing.Sample sample) {
        return System.currentTimeMillis() - (SystemClock.elapsedRealtime() - sample.queuedAtMs);
    }

    private boolean relocate(String why, Throwable cause) {
        if (writerAbandoned) {
            return false;
        }
        final boolean[] ok = {false};
        writerRelocating = true;
        try {
            StallWatch.runTask(writerBeat, cameraId, "relocate", () -> ok[0] = relocateNow(why, cause));
        } finally {
            writerRelocating = false;
        }
        return ok[0];
    }

    private boolean relocateNow(String why, Throwable cause) {
        String failed = saveDirectory;
        String failedVolume = StorageHelper.volumeOf(failed);
        deadVolumes.add(failedVolume);
        discardMuxer();
        String trouble = describe(cause);
        List<File> dirs;
        try {
            dirs = candidateDirs();
        } catch (RuntimeException e) {
            AppLog.e(TAG, "Camera " + cameraId + " cannot list fallback dirs", e);
            noteTrouble("relocate-candidates", e);
            dirs = new ArrayList<>();
        }
        for (File dir : dirs) {
            if (writerAbandoned) {
                return false;
            }
            writerTargetDir = dir.getAbsolutePath();
            try {
                long rescuedMs = openContinuationAt(dir);
                if (rescuedMs < 0) {
                    return false;
                }
                saveDirectory = dir.getAbsolutePath();
                relocations++;
                lastTrouble = why + ": " + trouble;
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录像盘 " + failedVolume + " 写不进了（相机 " + cameraId
                        + "，" + why + "：" + trouble + "），改写到 " + dir + "，补写了内存里的 "
                        + (rescuedMs / 1000) + " 秒；此刻挂着的盘：" + StorageHelper.describeMounts());
                RecordCallback cb = callback;
                Handler segment = segmentHandler;
                if (cb != null && segment != null) {
                    final File newDir = dir;
                    segment.post(() -> cb.onRecordingRelocated(cameraId, newDir, why, rescuedMs));
                }
                return true;
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " cannot relocate to " + dir + ": " + e);
                deadVolumes.add(StorageHelper.volumeOf(dir.getAbsolutePath()));
                discardMuxer();
            }
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像盘 " + failedVolume + " 写不进了（相机 " + cameraId
                + "，" + why + "：" + trouble + "），没有别的盘可换；此刻挂着的盘：" + StorageHelper.describeMounts());
        return false;
    }

    private List<File> candidateDirs() {
        List<File> out = new ArrayList<>();
        if (fallbackDirs == null) {
            return out;
        }
        for (File dir : fallbackDirs.candidates(new HashSet<>(deadVolumes))) {
            if (!dir.getAbsolutePath().equals(saveDirectory)) {
                out.add(dir);
            }
        }
        return out;
    }

    private long openContinuationAt(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("cannot create " + dir);
        }
        List<SampleRing.Sample> kept = ring.keptSnapshot();
        long rescuedMs = spanMs(kept);
        String name = writerFileName != null ? writerFileName : segmentFileName();
        String path = kept.isEmpty()
                ? freshPath(dir, name)
                : pathNamedAt(dir, wallClockOf(kept.get(0)));
        createMuxer(path);
        currentFilePath = path;
        recordedFilePaths.add(path);
        if (writerAbandoned) {
            return -1L;
        }
        if (fileFormat != null) {
            videoTrackIndex = muxer.addTrack(fileFormat);
            audioTrackIndex = addAudioTrack(muxer, fileAudioFormat);
            if (audioTrackIndex < 0) {
                fileAudioFormat = null;
            }
            muxer.start();
            muxerStarted = true;
            fileStarted = true;
            if (!kept.isEmpty()) {
                segmentBasePtsUs = firstPictureUs(kept);
                long[] last = writeSamples(muxer, videoTrackIndex, audioTrackIndex, kept);
                lastWrittenPtsUs = last[0];
                lastAudioPtsUs = last[1];
                ring.rewritten(SystemClock.elapsedRealtime());
            }
        }
        return rescuedMs;
    }

    private String freshPath(File dir, String name) {
        File file = new File(dir, name);
        return file.exists() ? pathNamedAt(dir, System.currentTimeMillis()) : file.getAbsolutePath();
    }

    private String pathNamedAt(File dir, long wallMs) {
        SimpleDateFormat format = SharedSegmentName.fileTime();
        String suffix = "_" + cameraPosition + ".mp4";
        for (int i = 0; ; i++) {
            File file = new File(dir, format.format(new Date(wallMs + i * 1000L)) + suffix);
            if (!file.exists()) {
                return file.getAbsolutePath();
            }
        }
    }

    private void scheduleEncoderHealthCheck() {
        if (stopRequested || segmentHandler == null) {
            return;
        }
        if (healthCheckRunnable != null) {
            segmentHandler.removeCallbacks(healthCheckRunnable);
        }

        final int serial = runSerial;
        healthCheckRunnable = () -> {
            if (serial != runSerial || stopRequested || isReleased) {
                return;
            }
            if (!isRecording.get()) {
                scheduleEncoderHealthCheck();
                return;
            }

            boolean needsRecovery = false;
            String reason = "";

            int frames = framesThisEncoder;
            if (!encoderHealthy) {
                needsRecovery = true;
                reason = "encoder marked unhealthy";
            } else if (!formatSeen && frames > MUXER_START_GRACE_FRAMES) {
                needsRecovery = true;
                reason = "encoder gave no output format after " + frames + " frames";
            }

            if (needsRecovery) {
                AppLog.w(TAG, "Camera " + cameraId + " Encoder health check FAILED: " + reason);
                AppLog.w(TAG, "Camera " + cameraId + " Attempting to rebuild encoder...");
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录像编码器不正常（相机 " + cameraId + "）："
                        + reason + "，重建");

                if (encoderHandler != null) {
                    encoderHandler.post(() -> StallWatch.runTask(encoderBeat, cameraId, "rebuild-encoder", this::rebuildEncoder));
                }
            } else {
                scheduleEncoderHealthCheck();
            }
        };

        segmentHandler.postDelayed(healthCheckRunnable, ENCODER_HEALTH_CHECK_INTERVAL_MS);
    }

    private void rebuildEncoder() {
        if (stopRequested || isReleased) {
            return;
        }
        AppLog.d(TAG, "Camera " + cameraId + " Rebuilding encoder due to health check failure");

        isRecording.set(false);

        try {
            if (fileQueued) {
                closeCurrentFile("rebuild", -1);
            }

            releaseEncoder();

            Thread.sleep(100);

            startNewEncoder();

            if (stopRequested) {
                AppLog.d(TAG, "Camera " + cameraId + " stop requested during encoder rebuild, no new file");
                return;
            }

            segmentIndex++;
            openNextFile();

            encoderHealthy = true;

            isRecording.set(true);

            AppLog.d(TAG, "Camera " + cameraId + " Encoder rebuilt successfully, new file: " + queuedFileName);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像编码器重建好了（相机 " + cameraId + "），新文件 "
                    + queuedFileName);

            postForThisRun(this::scheduleEncoderHealthCheck);

            postForThisRun(this::scheduleNextSegment);

        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to rebuild encoder", e);
            noteTrouble("rebuild", e);

            recoveryAttempts++;
            AppLog.w(TAG, "Camera " + cameraId + " Will retry encoder rebuild in "
                + (RECOVERY_RETRY_INTERVAL_MS / 1000) + "s (attempt " + recoveryAttempts + ")");
            scheduleRecoveryRetry();
        }
    }

    private void markWritten() {
        lastWriteUptimeMs = android.os.SystemClock.uptimeMillis();
        everWrote = true;
        if (hasFirstWrite) {
            return;
        }
        hasFirstWrite = true;
        AppLog.d(TAG, "Camera " + cameraId + " first data written");
        final RecordCallback cb = callback;
        postForThisRun(() -> {
            scheduleNextSegment();
            if (cb != null) {
                cb.onFirstDataWritten(cameraId);
            }
        });
    }

    private void scheduleWriteStallCheck() {
        cancelWriteStallCheck();
        writeStallCheck = new Runnable() {
            @Override
            public void run() {
                if (isReleased || writeStallCheck != this) {
                    return;
                }
                long now = android.os.SystemClock.uptimeMillis();
                long since = everWrote ? now - lastWriteUptimeMs : now - startedUptimeMs;
                if (since >= WRITE_STALL_MS) {
                    writeStallCheck = null;
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("录像写不进文件：相机 " + cameraId + " 已 "
                            + (since / 1000) + " 秒没有新数据（" + describeWriteState()
                            + "）；此刻挂着的盘：" + com.kooo.evcam.storage.StorageState.current().mounts);
                    RecordCallback cb = callback;
                    if (cb != null) {
                        cb.onWriteStalled(cameraId, since, everWrote);
                    }
                    return;
                }
                Handler segment = segmentHandler;
                if (segment != null) {
                    segment.postDelayed(this, WRITE_CHECK_MS);
                }
            }
        };
        segmentHandler.postDelayed(writeStallCheck, WRITE_CHECK_MS);
    }

    private void cancelWriteStallCheck() {
        if (writeStallCheck != null && segmentHandler != null) {
            segmentHandler.removeCallbacks(writeStallCheck);
        }
        writeStallCheck = null;
    }

    private List<String> validateAndCleanupAllFiles(String skip) {
        List<String> deletedFiles = new ArrayList<>();
        List<String> files;
        synchronized (recordedFilePaths) {
            files = new ArrayList<>(recordedFilePaths);
        }

        AppLog.d(TAG, "Camera " + cameraId + " validating " + files.size() + " recorded files");

        for (String filePath : files) {
            if (filePath.equals(skip)) {
                continue;
            }
            String deletedFileName = validateAndCleanupFile(filePath);
            if (deletedFileName != null) {
                deletedFiles.add(deletedFileName);
            }
        }
        
        if (!deletedFiles.isEmpty()) {
            AppLog.w(TAG, "Camera " + cameraId + " deleted " + deletedFiles.size() + " corrupted files: " + deletedFiles);
        }
        
        return deletedFiles;
    }

    private String validateAndCleanupFile(String filePath) {
        if (filePath == null) {
            return null;
        }

        File file = new File(filePath);
        if (!file.exists()) {
            return null;
        }

        long fileSize = file.length();

        if (fileSize < MIN_VALID_FILE_SIZE) {
            AppLog.w(TAG, "Camera " + cameraId + " Video file too small: " + filePath + " (" + fileSize + " bytes). Deleting...");
            file.delete();
            return file.getName();
        } else {
            AppLog.d(TAG, "Camera " + cameraId + " Video file validated: " + filePath + " (" + (fileSize / 1024) + " KB)");
            return null;
        }
    }
}
