/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;


import com.kooo.evcam.AppLog;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Size;
import android.view.Surface;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class VideoRecorder {
    private static final String TAG = "VideoRecorder";

    public interface SegmentTimestampProvider {
        String getSegmentTimestamp();
    }

    public interface SegmentOutputs {
        void onNextSegment(Surface next, Surface leaving);
    }

    public static final long CALL_WAIT_MS = 5_000L;
    private static final long FIRST_CHECK_DELAY_MS = 500L;
    private static final long CHECK_INTERVAL_MS = 3_000L;
    private static final long NO_WRITE_MS = 9_000L;
    private static final long FIRST_WRITE_TIMEOUT_MS = 10_000L;
    private static final long FIRST_DATA_BYTES = 16 * 1024L;
    private static final long MIN_VALID_FILE_SIZE = 1024L;

    private static final int MAX_ENCODE_WIDTH = 4096;
    private static final int MAX_ENCODE_HEIGHT = 4096;

    private final String cameraId;
    private final String suffix;
    private final HandlerThread thread;
    private final Handler handler;
    private volatile RecordCallback callback;
    private volatile SegmentOutputs outputs;
    private volatile SegmentTimestampProvider timestampProvider;
    private volatile boolean released;
    private volatile String currentPath;
    private final java.util.Set<Surface> handedOut = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private File dir;
    private int encodeWidth;
    private int encodeHeight;
    private int frameRate;
    private int bitrate;
    private long segmentMs;
    private Segment cur;
    private Segment leaving;
    private boolean stopped = true;
    private boolean everWrote;
    private long lastGrewAt;
    private boolean stallReported;
    private int segmentIndex;

    private final Runnable check = this::checkFile;
    private final Runnable segmentTick = () -> beginSwitch("segment");

    private static final class Segment {
        final MediaRecorder recorder;
        final Surface surface;
        final String path;
        final boolean shared;
        boolean started;
        long startedAt;
        long size;
        boolean wrote;
        long grewAt;

        Segment(MediaRecorder recorder, Surface surface, String path, boolean shared) {
            this.recorder = recorder;
            this.surface = surface;
            this.path = path;
            this.shared = shared;
        }
    }

    public static final class Prepared {
        public final Surface surface;
        public final String file;
        public final int width;
        public final int height;
        public final String failure;
        public final boolean stuck;

        Prepared(Surface surface, String file, int width, int height, String failure, boolean stuck) {
            this.surface = surface;
            this.file = file;
            this.width = width;
            this.height = height;
            this.failure = failure;
            this.stuck = stuck;
        }

        static Prepared failed(String why) {
            return new Prepared(null, null, 0, 0, why, false);
        }
    }

    public static final class Stopped {
        static final Stopped NOTHING = new Stopped(true, Collections.emptyList(), null);

        public final boolean finished;
        public final List<String> files;
        public final String held;

        Stopped(boolean finished, List<String> files, String held) {
            this.finished = finished;
            this.files = Collections.unmodifiableList(new ArrayList<>(files));
            this.held = held;
        }
    }

    public static final class Stopping {
        private final CountDownLatch done = new CountDownLatch(1);
        private final AtomicReference<Stopped> result = new AtomicReference<>();
        private final String writing;

        Stopping(String writing) {
            this.writing = writing;
        }

        void deliver(Stopped stopped) {
            if (result.compareAndSet(null, stopped)) {
                done.countDown();
            }
        }

        public Stopped await(long deadlineUptime) {
            long left = deadlineUptime - SystemClock.uptimeMillis();
            try {
                if (left > 0) {
                    done.await(left, TimeUnit.MILLISECONDS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            Stopped got = result.get();
            return got != null ? got : new Stopped(false, Collections.emptyList(), writing);
        }
    }

    public VideoRecorder(String cameraId, String cameraKey) {
        this.cameraId = cameraId;
        this.suffix = CameraSlots.suffixFor(cameraKey);
        thread = new HandlerThread("VideoRecorder-" + cameraId);
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    public void setCallback(RecordCallback callback) {
        this.callback = callback;
    }

    public void setSegmentOutputs(SegmentOutputs outputs) {
        this.outputs = outputs;
    }

    public void setTimestampProvider(SegmentTimestampProvider provider) {
        this.timestampProvider = provider;
    }

    public String currentFile() {
        return currentPath;
    }

    public String cameraId() {
        return cameraId;
    }

    public Prepared prepare(File dir, Size size, int frameRate, int bitrate, long segmentMs) {
        return call("prepare", () -> {
            if (released) {
                return Prepared.failed("recorder released");
            }
            if (cur != null || leaving != null) {
                return Prepared.failed("previous run not stopped");
            }
            stopped = true;
            String path;
            try {
                if (dir == null || !dir.isDirectory() && !dir.mkdirs()) {
                    return Prepared.failed("no directory " + dir);
                }
                this.dir = dir;
                int[] encode = encodeSize(size.getWidth(), size.getHeight());
                this.encodeWidth = encode[0];
                this.encodeHeight = encode[1];
                this.frameRate = frameRate;
                this.bitrate = bitrate;
                this.segmentMs = segmentMs;
                path = pathNamedAt(System.currentTimeMillis());
                cur = openSegment(path, false);
            } catch (IOException | RuntimeException e) {
                AppLog.e(TAG, "Camera " + cameraId + " MediaRecorder prepare failed", e);
                return Prepared.failed(String.valueOf(e));
            }
            stopped = false;
            everWrote = false;
            stallReported = false;
            segmentIndex = 0;
            lastGrewAt = 0;
            AppLog.d(TAG, "Camera " + cameraId + " prepared " + encodeWidth + "x" + encodeHeight + " @ " + frameRate
                    + "fps, " + (bitrate / 1000) + " Kbps, segment " + (segmentMs / 1000) + " s: " + path);
            return new Prepared(cur.surface, path, encodeWidth, encodeHeight, null, false);
        }, prepared -> {
            if (prepared.surface != null && cur != null && cur.surface == prepared.surface) {
                discard(cur);
                cur = null;
                stopped = true;
            }
        }, new Prepared(null, null, 0, 0, "prepare did not finish in " + CALL_WAIT_MS + " ms", true));
    }

    public boolean start() {
        Boolean started = call("start", () -> {
            Segment seg = cur;
            if (stopped || seg == null || seg.started || leaving != null) {
                return false;
            }
            return startSegment(seg);
        }, null, Boolean.FALSE);
        return started != null && started;
    }

    public Stopping stop() {
        for (Surface surface : handedOut) {
            releaseQuietly(surface);
        }
        Stopping stopping = new Stopping(currentPath);
        if (!post(() -> stopping.deliver(stopRun()))) {
            stopping.deliver(Stopped.NOTHING);
        }
        return stopping;
    }

    public void segmentLeft(Surface surface) {
        post(() -> {
            Segment seg = leaving;
            if (seg == null || seg.surface != surface) {
                return;
            }
            leaving = null;
            List<String> deleted = new ArrayList<>();
            String completed = finish(seg, deleted);
            reportDeleted(deleted);
            AppLog.d(TAG, "Camera " + cameraId + " segment " + (segmentIndex - 1) + " left the session, sealed: "
                    + completed);
            RecordCallback cb = callback;
            if (cb != null) {
                cb.onSegmentSwitch(cameraId, segmentIndex, completed);
            }
        });
    }

    public void segmentCarried(Surface surface) {
        post(() -> {
            Segment seg = cur;
            if (stopped || seg == null || seg.surface != surface || seg.started) {
                return;
            }
            if (!startSegment(seg)) {
                reportStall(SystemClock.uptimeMillis());
            }
        });
    }

    public void switchNow() {
        post(() -> {
            Segment seg = cur;
            boolean recording = seg != null && seg.started && seg.wrote && leaving == null;
            if (RecordingLanes.alignsNow(seg != null && !seg.shared, recording, stopped)) {
                AppLog.d(TAG, "Camera " + cameraId + " joined off-cycle, switching to the shared segment name");
                beginSwitch("align");
            }
        });
    }

    public void release() {
        released = true;
        post(this::stopRun);
        thread.quitSafely();
        try {
            thread.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            AppLog.w(TAG, "Camera " + cameraId + " recorder thread join interrupted");
        }
    }

    private Stopped stopRun() {
        stopped = true;
        handler.removeCallbacks(check);
        handler.removeCallbacks(segmentTick);
        List<String> files = new ArrayList<>();
        List<String> deleted = new ArrayList<>();
        for (Segment seg : new Segment[]{leaving, cur}) {
            if (seg == null) {
                continue;
            }
            if (seg.started) {
                String done = finish(seg, deleted);
                if (done != null) {
                    files.add(done);
                }
            } else {
                discard(seg);
            }
        }
        boolean hadRun = leaving != null || cur != null;
        leaving = null;
        cur = null;
        currentPath = null;
        reportDeleted(deleted);
        if (hadRun) {
            AppLog.d(TAG, "Camera " + cameraId + " run stopped after " + segmentIndex + " segment switch(es), sealed "
                    + files);
            RecordCallback cb = callback;
            if (cb != null) {
                cb.onRecordStop(cameraId);
            }
        }
        return new Stopped(true, files, null);
    }

    private boolean startSegment(Segment seg) {
        try {
            seg.recorder.start();
        } catch (RuntimeException e) {
            AppLog.e(TAG, "Camera " + cameraId + " MediaRecorder start failed: " + seg.path, e);
            if (cur == seg) {
                cur = null;
            }
            discard(seg);
            RecordCallback cb = callback;
            if (cb != null) {
                cb.onRecordError(cameraId, "MediaRecorder start failed: " + e.getMessage());
            }
            return false;
        }
        long now = SystemClock.uptimeMillis();
        seg.started = true;
        seg.startedAt = now;
        seg.grewAt = now;
        seg.size = sizeOf(seg.path);
        if (lastGrewAt == 0) {
            lastGrewAt = now;
        }
        currentPath = seg.path;
        AppLog.d(TAG, "Camera " + cameraId + " started segment " + segmentIndex + ": " + seg.path);
        if (segmentIndex == 0) {
            RecordCallback cb = callback;
            if (cb != null) {
                cb.onRecordStart(cameraId);
            }
        }
        scheduleCheck(FIRST_CHECK_DELAY_MS);
        return true;
    }

    private void beginSwitch(String why) {
        Segment from = cur;
        if (stopped || from == null || !from.started || leaving != null) {
            return;
        }
        String path = sharedPath();
        Segment next;
        try {
            next = openSegment(path, true);
        } catch (IOException | RuntimeException e) {
            AppLog.e(TAG, "Camera " + cameraId + " next segment could not be prepared (" + why
                    + "), keeps recording " + from.path, e);
            RecordCallback cb = callback;
            if (cb != null) {
                cb.onRecordError(cameraId, "next segment could not be prepared: " + e.getMessage());
            }
            scheduleSegment();
            return;
        }
        leaving = from;
        cur = next;
        segmentIndex++;
        AppLog.d(TAG, "Camera " + cameraId + " segment " + segmentIndex + " prepared (" + why + "): " + path
                + ", waiting for the channel to swap the record output");
        SegmentOutputs host = outputs;
        if (host != null) {
            host.onNextSegment(next.surface, from.surface);
        }
    }

    private void checkFile() {
        if (stopped || stallReported) {
            return;
        }
        Segment seg = watched();
        if (seg == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        long size = sizeOf(seg.path);
        if (size > seg.size) {
            seg.size = size;
            seg.grewAt = now;
            lastGrewAt = now;
        }
        if (!seg.wrote && size >= FIRST_DATA_BYTES) {
            seg.wrote = true;
            if (seg == cur) {
                scheduleSegment();
            }
            if (!everWrote) {
                everWrote = true;
                AppLog.d(TAG, "Camera " + cameraId + " first data written: " + size + " bytes");
                RecordCallback cb = callback;
                if (cb != null) {
                    cb.onFirstDataWritten(cameraId);
                }
            }
        }
        boolean stalled = seg.wrote ? now - seg.grewAt >= NO_WRITE_MS : now - seg.startedAt >= FIRST_WRITE_TIMEOUT_MS;
        if (stalled) {
            AppLog.e(TAG, "Camera " + cameraId + " file not growing: " + seg.path + " (" + size + " bytes, wrote="
                    + seg.wrote + ")");
            reportStall(now);
            return;
        }
        handler.postDelayed(check, seg.wrote ? CHECK_INTERVAL_MS : FIRST_CHECK_DELAY_MS);
    }

    private Segment watched() {
        if (cur != null && cur.started) {
            return cur;
        }
        return leaving != null && leaving.started ? leaving : null;
    }

    private void reportStall(long now) {
        if (stallReported || stopped) {
            return;
        }
        stallReported = true;
        handler.removeCallbacks(check);
        long stalledMs = lastGrewAt == 0 ? 0 : now - lastGrewAt;
        RecordCallback cb = callback;
        if (cb != null) {
            cb.onWriteStalled(cameraId, stalledMs, everWrote);
        }
    }

    private void scheduleCheck(long delayMs) {
        handler.removeCallbacks(check);
        handler.postDelayed(check, delayMs);
    }

    private void scheduleSegment() {
        handler.removeCallbacks(segmentTick);
        handler.postDelayed(segmentTick, segmentMs);
    }

    private Segment openSegment(String path, boolean shared) throws IOException {
        MediaRecorder recorder = new MediaRecorder();
        try {
            recorder.setOnInfoListener((mr, what, extra) ->
                    AppLog.d(TAG, "Camera " + cameraId + " MediaRecorder info what=" + what + ", extra=" + extra));
            recorder.setOnErrorListener((mr, what, extra) ->
                    AppLog.e(TAG, "Camera " + cameraId + " MediaRecorder error what=" + what + ", extra=" + extra));
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setOutputFile(path);
            recorder.setVideoEncodingBitRate(bitrate);
            recorder.setVideoFrameRate(frameRate);
            recorder.setVideoSize(encodeWidth, encodeHeight);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.prepare();
            Surface surface = recorder.getSurface();
            if (surface == null || !surface.isValid()) {
                throw new IOException("MediaRecorder has no input surface after prepare");
            }
            handedOut.add(surface);
            return new Segment(recorder, surface, path, shared);
        } catch (IOException | RuntimeException e) {
            releaseQuietly(recorder);
            deleteQuietly(path);
            throw e;
        }
    }

    private String finish(Segment seg, List<String> deleted) {
        boolean sealed = true;
        try {
            seg.recorder.stop();
        } catch (RuntimeException e) {
            sealed = false;
            AppLog.w(TAG, "Camera " + cameraId + " MediaRecorder stop failed (no frames?): " + e.getMessage());
        }
        releaseSegment(seg);
        File file = new File(seg.path);
        if (!file.exists()) {
            return null;
        }
        long size = file.length();
        if (!sealed || size < MIN_VALID_FILE_SIZE) {
            if (file.delete()) {
                deleted.add(file.getName());
            }
            AppLog.w(TAG, "Camera " + cameraId + " deleted unusable file " + seg.path + " (" + size + " bytes, sealed="
                    + sealed + ")");
            return null;
        }
        return seg.path;
    }

    private void discard(Segment seg) {
        releaseSegment(seg);
        deleteQuietly(seg.path);
    }

    private void releaseSegment(Segment seg) {
        releaseQuietly(seg.recorder);
        releaseQuietly(seg.surface);
        handedOut.remove(seg.surface);
    }

    private static void releaseQuietly(Surface surface) {
        try {
            surface.release();
        } catch (RuntimeException ignored) {
        }
    }

    private void releaseQuietly(MediaRecorder recorder) {
        try {
            recorder.reset();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "Camera " + cameraId + " MediaRecorder.reset() failed: " + e.getMessage());
        }
        try {
            recorder.release();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "Camera " + cameraId + " MediaRecorder.release() failed: " + e.getMessage());
        }
    }

    private void reportDeleted(List<String> deleted) {
        RecordCallback cb = callback;
        if (!deleted.isEmpty() && cb != null) {
            cb.onCorruptedFilesDeleted(cameraId, deleted);
        }
    }

    private String sharedPath() {
        SegmentTimestampProvider provider = timestampProvider;
        if (provider == null) {
            return pathNamedAt(System.currentTimeMillis());
        }
        File file = new File(dir, provider.getSegmentTimestamp() + "_" + suffix + ".mp4");
        return file.exists() ? pathNamedAt(System.currentTimeMillis()) : file.getAbsolutePath();
    }

    private String pathNamedAt(long wallMs) {
        SimpleDateFormat format = SharedSegmentName.fileTime();
        String tail = "_" + suffix + ".mp4";
        for (int i = 0; ; i++) {
            File file = new File(dir, format.format(new Date(wallMs + i * 1000L)) + tail);
            if (!file.exists()) {
                return file.getAbsolutePath();
            }
        }
    }

    private int[] encodeSize(int width, int height) {
        int outWidth = width;
        int outHeight = height;
        if (width > MAX_ENCODE_WIDTH || height > MAX_ENCODE_HEIGHT) {
            float scale = Math.min((float) MAX_ENCODE_WIDTH / width, (float) MAX_ENCODE_HEIGHT / height);
            outWidth = (int) (width * scale);
            outHeight = (int) (height * scale);
            AppLog.w(TAG, "Camera " + cameraId + " resolution exceeds encoder limit: " + width + "x" + height
                    + " -> " + outWidth + "x" + outHeight);
        }
        outWidth = Math.max(2, outWidth / 2 * 2);
        outHeight = Math.max(2, outHeight / 2 * 2);
        return new int[]{outWidth, outHeight};
    }

    private static long sizeOf(String path) {
        File file = new File(path);
        return file.exists() ? file.length() : 0;
    }

    private static void deleteQuietly(String path) {
        File file = new File(path);
        if (file.exists() && !file.delete()) {
            AppLog.w(TAG, "Could not delete " + path);
        }
    }

    private boolean post(Runnable task) {
        return handler.post(task);
    }

    private interface Task<T> {
        T run();
    }

    private interface Undo<T> {
        void undo(T value);
    }

    private <T> T call(String what, Task<T> task, Undo<T> undo, T fallback) {
        final AtomicBoolean claimed = new AtomicBoolean();
        final AtomicReference<T> value = new AtomicReference<>();
        final CountDownLatch done = new CountDownLatch(1);
        boolean posted = post(() -> {
            T result;
            try {
                result = task.run();
            } catch (RuntimeException e) {
                AppLog.e(TAG, "Camera " + cameraId + " " + what + " failed", e);
                result = fallback;
            }
            value.set(result);
            if (claimed.compareAndSet(false, true)) {
                done.countDown();
            } else if (undo != null && result != null) {
                AppLog.w(TAG, "Camera " + cameraId + " " + what + " finished after the caller gave up, undone");
                undo.undo(result);
            }
        });
        if (!posted) {
            return fallback;
        }
        try {
            if (done.await(CALL_WAIT_MS, TimeUnit.MILLISECONDS)) {
                return value.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (claimed.compareAndSet(false, true)) {
            AppLog.w(TAG, "Camera " + cameraId + " " + what + " did not finish in " + CALL_WAIT_MS + " ms");
            return fallback;
        }
        return value.get();
    }
}
