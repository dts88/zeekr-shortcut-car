/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;


import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.StorageHelper;
import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.Range;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.SystemClock;
import android.os.HandlerThread;
import android.util.Size;
import android.hardware.camera2.params.OutputConfiguration;
import android.os.Build;
import android.view.Surface;
import android.view.TextureView;

import androidx.annotation.NonNull;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

public class SingleCamera {
    private static final String TAG = "SingleCamera";

    private final Context context;
    private final String cameraId;
    private Heartbeat captureBeat;
    private TextureView textureView;
    private CameraCallback callback;
    private String cameraPosition;
    private volatile String laneTransformNote = "还没试过";
    private android.view.View.OnLayoutChangeListener laneLayoutWatch;
    private java.lang.ref.WeakReference<TextureView> laneWatchedView;
    private volatile String fitOverride;

    private CameraManager cameraManager;
    private volatile CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private volatile HandlerThread backgroundThread;
    private volatile Handler backgroundHandler;

    private Size previewSize;
    private Size preferredSize;

    private ImageReader jpegReader;

    private boolean jpegDropped;

    private Size jpegSize;

    private volatile JpegCallback pendingJpeg;

    interface JpegCallback {
        void onJpeg(byte[] data);

        void onFailed(String reason);
    }

    public interface PhotoDone {
        void onDone(File saved);
    }

    private ImageReader frameSink;

    private CaptureRequest.Builder currentRequestBuilder;
    private CameraCharacteristics cameraCharacteristics;
    private Boolean sourceMirrored;
    private boolean imageAdjustEnabled = false;

    private long frameCount = 0;
    private long lastFrameLogTime = 0;
    private static final long FRAME_LOG_INTERVAL_MS = 60_000;

    private float currentFps = 0f;
    private long fpsWindowFrameCount = 0;
    private long fpsWindowStartTime = 0;

    private long lastFrameTimestampMs = 0;
    private volatile long lastProgressUptimeMs = 0;
    private volatile long lastCaptureUptimeMs = 0;
    private final java.util.concurrent.atomic.AtomicLong failuresTotal = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong lostTotal = new java.util.concurrent.atomic.AtomicLong();
    static final long NOTABLE_GAP_MS = 200L;
    private static final int GAP_HISTORY = 16;
    private final long[] gapEndedAt = new long[GAP_HISTORY];
    private final long[] gapLength = new long[GAP_HISTORY];
    private int gapNext;
    private final Object gapLock = new Object();
    private volatile String lastErrorName;

    private volatile boolean deviceLost;
    private volatile long inFlightSinceMs;
    private final Object deviceLock = new Object();

    private volatile Round round;

    private static final CameraRounds ROUNDS = CameraRounds.process();

    public enum OpenKind {
        PLAIN,
        RESCUE
    }

    private static final class Round {
        final CameraRound state;
        final HandlerThread thread;
        final Handler handler;
        final OpenKind kind;
        volatile String watchName;
        String closeWhy;
        long closeRequestedAt;
        SessionCounts.Snapshot closeCounts;
        boolean closedOwed;
        boolean closedDevice;
        boolean lossOwed;
        int lossCode;
        long lostAt;
        long lossCloseMs;

        Round(CameraRound state, HandlerThread thread, Handler handler, OpenKind kind, String watchName) {
            this.state = state;
            this.thread = thread;
            this.handler = handler;
            this.kind = kind;
            this.watchName = watchName;
        }
    }

    public static final class LastClose {
        public final long endedAt;
        public final long ms;
        public final String why;

        LastClose(long endedAt, long ms, String why) {
            this.endedAt = endedAt;
            this.ms = ms;
            this.why = why;
        }
    }
    static final long IN_FLIGHT_MAX_MS = 60_000L;
    private static final int LOST_DISCONNECTED = -4;
    private boolean isConfiguring = false;
    private boolean isSessionClosing = false;
    private boolean rebuildQueued = false;
    private int sessionGeneration;
    private static final long REBUILD_DEBOUNCE_MS = 100L;
    private static final long REBUILD_AFTER_CLOSE_MS = 50L;
    private static final long CLOSE_FALLBACK_MS = 300L;
    private int configFailRetryCount = 0;
    private final Object sessionLock = new Object();

    private final AtomicReference<Set<ChannelRules.Out>> requested =
            new AtomicReference<>(Collections.emptySet());

    private final Object outputLock = new Object();
    private Declared declaredPreview;
    private Declared declaredMirror;
    private Declared declaredSide;
    private Declared declaredHud;
    private Declared declaredSideSecond;
    private Declared declaredRecord;
    private final Map<ChannelRules.Out, Surface> owned = new LinkedHashMap<>();
    private final Map<ChannelRules.Out, Surface> carried = new LinkedHashMap<>();
    private volatile SessionOutputs sessionSnapshot = SessionOutputs.NONE;
    private volatile Map<ChannelRules.Out, ChannelScheduler.OutputState> outputStates = Collections.emptyMap();
    private volatile long firstFrameAt;
    private final SessionCounts counts = new SessionCounts();
    private volatile Size resolved;
    private volatile int[] latestAdjust;

    private static final ChannelRules.Kind[] SESSION_ORDER = {
            ChannelRules.Kind.PREVIEW, ChannelRules.Kind.MIRROR, ChannelRules.Kind.SIDE, ChannelRules.Kind.HUD,
            ChannelRules.Kind.SIDE_SECOND, ChannelRules.Kind.SINK, ChannelRules.Kind.RECORD};
    private static volatile int sharedSurfaceLimitNoted;

    public static final class SessionOutputs {
        public static final SessionOutputs NONE = new SessionOutputs(0, Collections.emptySet(), 0L);

        public final int generation;
        public final Set<ChannelRules.Out> outputs;
        public final long since;

        SessionOutputs(int generation, Set<ChannelRules.Out> outputs, long since) {
            this.generation = generation;
            this.outputs = Collections.unmodifiableSet(new LinkedHashSet<>(outputs));
            this.since = since;
        }

        public boolean exists() {
            return since != 0;
        }

        public boolean carries(ChannelRules.Out out) {
            return outputs.contains(out);
        }

        @Override
        public String toString() {
            return since == 0 ? "none" : "gen=" + generation + " " + outputs;
        }
    }

    public enum Drop {
        RELEASED,
        CONFIG_FAILED,
        REMOVED,
        CLOSED
    }

    public interface RecordDropped {
        void onDropped(Drop why);
    }

    private static final class Declared {
        final ChannelRules.Out out;
        final TextureView view;
        final Surface surface;
        final RecordDropped onDropped;

        Declared(ChannelRules.Out out, TextureView view, Surface surface, RecordDropped onDropped) {
            this.out = out;
            this.view = view;
            this.surface = surface;
            this.onDropped = onDropped;
        }
    }

    private static final class Target {
        final ChannelRules.Out out;
        final Surface surface;

        Target(ChannelRules.Out out, Surface surface) {
            this.out = out;
            this.surface = surface;
        }
    }


    public SingleCamera(Context context, String cameraId) {
        this.context = context;
        this.cameraId = cameraId;
        this.captureBeat = StallWatch.capture(cameraId);
        StallWatch.registerCamera(this);
        this.cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
    }

    public void setCallback(CameraCallback callback) {
        this.callback = callback;
    }

    public void setCameraPosition(String position) {
        this.cameraPosition = position;
    }

    private boolean autoMirrorBack() {
        return "back".equals(cameraPosition) && laneForThisCamera() == null;
    }

    private void applyLaneTransform() {
        final TextureView view = textureView;
        if (view == null) {
            laneTransformNote = "没有 TextureView";
            return;
        }
        final com.kooo.evcam.profile.LaneLayout lane = laneForThisCamera();
        if (lane == null) {
            laneTransformNote = "配置里没有这一路";
            return;
        }
        view.post(() -> {
            if (view == textureView) {
                watchLaneLayout(view);
            }
            int width = view.getWidth();
            int height = view.getHeight();
            if (width <= 0 || height <= 0) {
                laneTransformNote = "视图还没有尺寸，等下一帧";
                view.postDelayed(this::applyLaneTransform, 100);
                return;
            }
            android.graphics.Matrix matrix = new android.graphics.Matrix();
            android.util.Size buffer = previewSize;
            boolean shaped = LaneSurfaceMatrix.build(matrix, width, height,
                    buffer == null ? 0 : buffer.getWidth(),
                    buffer == null ? 0 : buffer.getHeight(),
                    lane.rotation, lane.mirrored,
                    lane.cropTop, lane.cropBottom, lane.cropLeft, lane.cropRight,
                    lane.scaleX, lane.scaleY, lane.translateX, lane.translateY,
                    fitOverride != null ? fitOverride : lane.fit);
            if (sourceMirrored()) {
                matrix.preScale(-1f, 1f, width / 2f, height / 2f);
                shaped = true;
            }
            view.setTransform(matrix);
            laneTransformNote = (shaped ? "已应用 " + lane : "这一格没有任何变换")
                    + "，视图 " + width + "x" + height;
            AppLog.i(TAG, "Camera " + cameraId + " (" + cameraPosition + ") 按配置摆位: "
                    + laneTransformNote);
        });
    }

    private void watchLaneLayout(TextureView view) {
        TextureView watched = laneWatchedView == null ? null : laneWatchedView.get();
        if (watched == view) {
            return;
        }
        if (laneLayoutWatch == null) {
            laneLayoutWatch = (v, l, t, r, b, ol, ot, or2, ob) -> {
                if (v == textureView && (r - l != or2 - ol || b - t != ob - ot)) {
                    applyLaneTransform();
                }
            };
        }
        if (watched != null) {
            watched.removeOnLayoutChangeListener(laneLayoutWatch);
        }
        view.addOnLayoutChangeListener(laneLayoutWatch);
        laneWatchedView = new java.lang.ref.WeakReference<>(view);
    }

    public void setFitOverride(String fit) {
        fitOverride = fit;
        applyLaneTransform();
    }

    public String getLaneTransformNote() {
        return laneTransformNote;
    }

    private com.kooo.evcam.profile.LaneLayout laneForThisCamera() {
        try {
            String role = com.kooo.evcam.profile.ProfileSizes.roleForCameraKey(cameraPosition);
            if (role == null) {
                return null;
            }
            com.kooo.evcam.profile.CameraProfile camera =
                    com.kooo.evcam.profile.RecordSpecs.effectiveProfile(context).camera(role);
            if (camera == null || camera.lanes.isEmpty()) {
                return null;
            }
            return camera.lanes.get(0);
        } catch (Exception e) {
            AppLog.w(TAG, "Camera " + cameraId + " 取配置那一格失败: " + e);
            return null;
        }
    }

    public int laneRotation() {
        com.kooo.evcam.profile.LaneLayout lane = laneForThisCamera();
        return lane == null ? 0 : lane.rotation;
    }

    private void applyMirrorTransform() {
        final TextureView view = textureView;
        if (view == null) {
            return;
        }

        view.post(() -> {
            android.graphics.Matrix matrix = new android.graphics.Matrix();

            float centerX = view.getWidth() / 2f;
            float centerY = view.getHeight() / 2f;

            matrix.setScale(-1f, 1f, centerX, centerY);

            view.setTransform(matrix);
            AppLog.d(TAG, "Camera " + cameraId + " (back) applied mirror transform");
        });
    }


    public String getCameraId() {
        return cameraId;
    }

    public boolean holdsOrIsOpening() {
        return ROUNDS.live(cameraId) != null;
    }

    public boolean ownRoundLive() {
        return owns(ROUNDS.live(cameraId));
    }

    public boolean holdsInService() {
        CameraRound live = ROUNDS.live(cameraId);
        return live != null && live.holdsInService();
    }

    public boolean isBusy() {
        boolean inFlight = ownRoundOutstanding();
        if (!inFlight) {
            synchronized (sessionLock) {
                inFlight = isConfiguring || isSessionClosing || rebuildQueued;
            }
        }
        return inFlight && inFlightFresh();
    }

    private boolean inFlightFresh() {
        long since = inFlightSinceMs;
        return since != 0 && SystemClock.uptimeMillis() - since < IN_FLIGHT_MAX_MS;
    }

    private boolean ownRoundOutstanding() {
        CameraRound live = ROUNDS.live(cameraId);
        return live != null && live.owner == this && live.phase() != CameraRound.Phase.OPEN;
    }

    public String describeBusy() {
        long since = inFlightSinceMs;
        return busyKinds() + (since == 0 ? "" : " " + (SystemClock.uptimeMillis() - since) + "ms");
    }

    public String busyKinds() {
        StringBuilder sb = new StringBuilder();
        CameraRound live = ROUNDS.live(cameraId);
        if (live != null) {
            String kinds = live.status().kinds();
            if (!kinds.isEmpty()) {
                sb.append(live.owner == this ? "" : "held ").append(kinds).append(' ');
            }
        }
        synchronized (sessionLock) {
            if (isConfiguring) sb.append("configuring ");
            if (isSessionClosing) sb.append("session-closing ");
            if (rebuildQueued) sb.append("rebuild-queued ");
        }
        return sb.toString().trim();
    }

    private void markInFlight() {
        long now = SystemClock.uptimeMillis();
        inFlightSinceMs = now;
        lastProgressUptimeMs = now;
    }

    private void closeDeviceTimed(CameraDevice device, String why) {
        if (device == null) {
            return;
        }
        long start = SystemClock.elapsedRealtime();
        try {
            device.close();
        } catch (Exception e) {
            AppLog.d(TAG, "Camera " + cameraId + " ignored exception while closing (" + why + "): "
                    + e.getMessage());
        }
        long ms = SystemClock.elapsedRealtime() - start;
        if (ms >= 500) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + cameraId + " 关闭卡了 " + ms + "ms（"
                    + why + "，线程 " + Thread.currentThread().getName() + "）");
        }
    }

    public LastClose lastClose() {
        CameraHistory.Camera history = StepLog.history().camera(cameraId);
        if (history == null || history.closedElapsed < 0) {
            return null;
        }
        long ago = Math.max(0, SystemClock.elapsedRealtime() - history.closedElapsed);
        return new LastClose(SystemClock.uptimeMillis() - ago, history.closeMs, history.closeWhy);
    }

    public long lastResultAt() {
        return lastCaptureUptimeMs;
    }

    public long captureFailures() {
        return failuresTotal.get();
    }

    public long lostBuffers() {
        return lostTotal.get();
    }

    public SessionCounts.Snapshot sessionCounts() {
        return counts.snapshot();
    }

    private boolean stepInFlight() {
        synchronized (sessionLock) {
            if (isConfiguring || isSessionClosing || rebuildQueued) {
                return true;
            }
        }
        return ownRoundOutstanding();
    }

    private void noteClosedWithoutFrames(SessionCounts.Snapshot c, String why, long ms) {
        if (c == null || c.results > 0) {
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + who() + " 关了一份没出过画面的会话（" + why + "，关了 "
                + ms + "ms）：" + countsText(c));
    }

    static String countsText(SessionCounts.Snapshot c) {
        if (c.configuredAt == 0) {
            return "会话没配好 → " + kindText(c.kind().name(), c.failures, c.lostTotal());
        }
        long wallOffset = System.currentTimeMillis() - SystemClock.uptimeMillis();
        StringBuilder sb = new StringBuilder("配好于 ")
                .append(new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(c.configuredAt + wallOffset)))
                .append(c.repeatingAt == 0 ? "，没发出重复请求"
                        : "，配好后 " + secondsText(c.repeatingAt - c.configuredAt) + "发重复请求")
                .append("；开始 ").append(c.starts).append("、结果 ").append(c.results).append("、失败 ").append(c.failures);
        if (c.failures > 0) {
            sb.append("（第一次原因 ").append(c.firstFailReason).append("，配好后 ")
                    .append(secondsText(c.firstFailAt - c.configuredAt)).append("，第 ").append(c.firstFailFrame).append(" 帧）");
        }
        sb.append("、丢缓冲 ");
        if (c.lost.isEmpty()) {
            sb.append('0');
        } else {
            boolean first = true;
            for (Map.Entry<String, Long> entry : c.lost.entrySet()) {
                sb.append(first ? "" : "、").append(entry.getKey()).append(' ').append(entry.getValue());
                first = false;
            }
        }
        return sb.append(" → ").append(kindText(c.kind().name(), c.failures, c.lostTotal())).toString();
    }

    public static String kindText(String kind, long failures, long lost) {
        String text = kindText(kind);
        if ("HAL_FAILING".equals(kind) || "FAILING".equals(kind)) {
            return text + "（失败 " + Math.max(0, failures) + "、丢缓冲 " + Math.max(0, lost) + "）";
        }
        return text;
    }

    public static String kindText(String kind) {
        if (kind == null) {
            return "?";
        }
        switch (kind) {
            case "NOT_CONFIGURED":
                return "没配好";
            case "FRAMED":
                return "出过画面";
            case "HAL_HOLDING":
                return "一个都没回（相机 HAL 收了请求不回）";
            case "STARVING":
                return "我们的输出接不住（丢缓冲）";
            case "LATE_START":
                return "开始了、没有结果";
            case "HAL_FAILING":
            case "FAILING":
                return "相机 HAL 没出过一帧，只回了错误";
            default:
                return kind;
        }
    }

    private static String secondsText(long ms) {
        return String.format(Locale.US, "%.1f 秒", Math.max(0, ms) / 1000f);
    }

    public boolean isCameraOpened() {
        return cameraDevice != null;
    }

    private void applyTargetFpsRange(CaptureRequest.Builder builder) {
        int target = com.kooo.evcam.profile.RecordSpecs.nominal(
                com.kooo.evcam.profile.RecordSpecs.forCameraKey(context, cameraPosition).fps,
                CameraCapabilities.declaredMaxFps() > 0
                        ? CameraCapabilities.declaredMaxFps()
                        : AppConfig.RECORDER_MAX_FPS);
        FpsRangePicker.Choice choice =
                FpsRangePicker.pick(CameraCapabilities.fpsRanges(cameraId), target);
        if (choice == null) {
            AppLog.i(TAG, "Camera " + cameraId + " 未声明帧率区间，不请求 —— 跑多少是多少");
            return;
        }
        try {
            builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    new android.util.Range<>(choice.lower, choice.upper));
            AppLog.i(TAG, "Camera " + cameraId + " 请求帧率区间 " + choice
                    + "（目标 " + target + " fps）"
                    + (choice.isFixed() ? "" : "  << 可变区间，自动曝光仍可能下滑到下限"));
        } catch (Exception e) {
            AppLog.w(TAG, "Camera " + cameraId + " 设置帧率区间失败: " + e);
        }
    }

    public Size getPreviewSize() {
        return previewSize;
    }

    public void setPreferredSize(Size size) {
        this.preferredSize = size;
        AppLog.d(TAG, "Camera " + cameraId + " 指定目标分辨率: " + size);
    }

    public Size getPreviewBufferSize() {
        return previewSize;
    }

    private boolean switchToPreviewOnlyMode(Set<ChannelRules.Out> wanted) {
        final CameraCaptureSession session = captureSession;
        final CameraDevice device = cameraDevice;
        List<Surface> keep = new ArrayList<>();
        synchronized (outputLock) {
            for (Map.Entry<ChannelRules.Out, Surface> entry : carried.entrySet()) {
                ChannelRules.Out out = entry.getKey();
                boolean leavingRecord = out.kind == ChannelRules.Kind.RECORD && !wanted.contains(out);
                if (!leavingRecord && alive(out.consumer) && entry.getValue().isValid()) {
                    keep.add(entry.getValue());
                }
            }
        }
        if (session == null || device == null || keep.isEmpty()) {
            AppLog.d(TAG, "Camera " + cameraId + " no other live output to keep while the record output leaves;"
                    + " the reconfigure closes the old session");
            return false;
        }
        try {
            CaptureRequest.Builder builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            for (Surface surface : keep) {
                builder.addTarget(surface);
            }
            if (imageAdjustEnabled && currentRequestBuilder != null) {
                try {
                    Integer exposure = currentRequestBuilder.get(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
                    if (exposure != null) {
                        builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, exposure);
                    }
                    Integer awbMode = currentRequestBuilder.get(CaptureRequest.CONTROL_AWB_MODE);
                    if (awbMode != null) {
                        builder.set(CaptureRequest.CONTROL_AWB_MODE, awbMode);
                    }
                } catch (Exception e) {
                }
            }
            session.setRepeatingRequest(builder.build(), activeCaptureCallback, backgroundHandler);
            AppLog.d(TAG, "Camera " + cameraId + " stopped frames to the leaving record output, " + keep.size()
                    + " output(s) keep streaming");
            return true;
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException e) {
            AppLog.w(TAG, "Camera " + cameraId + " could not stop frames to the leaving record output: " + e);
            return false;
        }
    }

    private Size chooseOptimalSize(Size[] sizes) {
        Size preferred = preferredSize;
        if (preferred != null) {
            for (Size size : sizes) {
                if (size.getWidth() == preferred.getWidth()
                        && size.getHeight() == preferred.getHeight()) {
                    AppLog.d(TAG, "Camera " + cameraId + " 使用指定分辨率: " + preferred);
                    return size;
                }
            }
            AppLog.w(TAG, "Camera " + cameraId + " 指定分辨率 " + preferred
                    + " 未被声明，回退到全局配置");
        }

        int targetWidth = 1280;
        int targetHeight = 800;

        for (Size size : sizes) {
            if (size.getWidth() == targetWidth && size.getHeight() == targetHeight) {
                AppLog.d(TAG, "Camera " + cameraId + " found exact match: " + targetWidth + "x" + targetHeight);
                return size;
            }
        }

        Size bestSize = null;
        int minDiff = Integer.MAX_VALUE;

        for (Size size : sizes) {
            int width = size.getWidth();
            int height = size.getHeight();

            int diff = Math.abs(targetWidth - width) + Math.abs(targetHeight - height);
            if (diff < minDiff) {
                minDiff = diff;
                bestSize = size;
            }
        }

        if (bestSize == null) {
            bestSize = sizes[0];
            AppLog.d(TAG, "Camera " + cameraId + " using first available size: " + bestSize.getWidth() + "x" + bestSize.getHeight());
        } else {
            AppLog.d(TAG, "Camera " + cameraId + " selected closest match: " + bestSize.getWidth() + "x" + bestSize.getHeight() + 
                    " (target was " + targetWidth + "x" + targetHeight + ")");
        }

        return bestSize;
    }

    public String describeForStall() {
        long last = lastFrameTimestampMs;
        return "camera " + cameraId + " (" + cameraPosition + " @"
                + Integer.toHexString(System.identityHashCode(this)) + ")"
                + " device=" + (cameraDevice != null)
                + " session=" + (captureSession != null)
                + " round=" + roundText()
                + " configuring=" + isConfiguring
                + " closing=" + isSessionClosing
                + " lost=" + deviceLost
                + " jpeg=" + (jpegReader != null)
                + " channel[requested=" + requested.get() + " session=" + describeSessionOutputs() + "]"
                + " fps=" + String.format(java.util.Locale.US, "%.1f", currentFps)
                + " lastResult=" + (last > 0 ? (System.currentTimeMillis() - last) + "ms ago" : "never");
    }

    private String roundText() {
        CameraRound live = ROUNDS.live(cameraId);
        if (live == null) {
            return "none";
        }
        CameraRound.Status status = live.status();
        Round r = round;
        return live.number + " " + status.phase + (status.kinds().isEmpty() ? "" : " " + status.kinds())
                + (live.owner != this ? " held" : r == null || r.state != live ? " detached" : "");
    }

    private String describeSessionOutputs() {
        SessionOutputs session = sessionSnapshot;
        if (!session.exists()) {
            return session.toString();
        }
        Map<ChannelRules.Out, ChannelScheduler.OutputState> states = outputStates;
        long now = SystemClock.uptimeMillis();
        StringBuilder sb = new StringBuilder("gen=").append(session.generation).append(" [");
        boolean first = true;
        for (ChannelRules.Out out : session.outputs) {
            sb.append(first ? "" : ", ").append(out.kind);
            first = false;
            ChannelScheduler.OutputState state = states.get(out);
            if (state == null) {
                continue;
            }
            long seconds = Math.max(0, now - state.since) / 1000;
            switch (state.state) {
                case WANTED:
                    sb.append(" 要");
                    break;
                case KEPT:
                    sb.append(" 留着 ").append(seconds).append(" 秒");
                    break;
                default:
                    sb.append(" 死 ").append(seconds).append(" 秒");
                    break;
            }
        }
        return sb.append(']').toString();
    }

    void noteOutputStates(Map<ChannelRules.Out, ChannelScheduler.OutputState> states) {
        outputStates = states == null ? Collections.emptyMap() : states;
    }

    private String describeTarget(Surface target) {
        if (target == null) {
            return "null";
        }
        if (jpegReader != null && target == jpegReader.getSurface()) {
            return "jpeg";
        }
        synchronized (outputLock) {
            for (Map.Entry<ChannelRules.Out, Surface> entry : carried.entrySet()) {
                if (entry.getValue() == target) {
                    switch (entry.getKey().kind) {
                        case PREVIEW:
                            return "main-preview";
                        case MIRROR:
                            return "mirror";
                        case SIDE:
                            return "side";
                        case SIDE_SECOND:
                            return "side-second";
                        case HUD:
                            return "hud";
                        case RECORD:
                            return "record";
                        default:
                            return "sink";
                    }
                }
            }
        }
        return "other";
    }

    public boolean hasFramesWithin(long ms) {
        long last = lastCaptureUptimeMs;
        return last != 0 && SystemClock.uptimeMillis() - last < ms;
    }

    private void noteFrameGap(long endedAt, long length) {
        synchronized (gapLock) {
            gapEndedAt[gapNext] = endedAt;
            gapLength[gapNext] = length;
            gapNext = (gapNext + 1) % GAP_HISTORY;
        }
    }

    public long longestFrameGapSince(long sinceUptimeMs) {
        long longest = 0;
        synchronized (gapLock) {
            for (int i = 0; i < GAP_HISTORY; i++) {
                if (gapEndedAt[i] > sinceUptimeMs) {
                    longest = Math.max(longest, Math.min(gapLength[i], gapEndedAt[i] - sinceUptimeMs));
                }
            }
        }
        long last = lastCaptureUptimeMs;
        return Math.max(longest, SystemClock.uptimeMillis() - Math.max(last, sinceUptimeMs));
    }

    public int sessionGeneration() {
        synchronized (sessionLock) {
            return sessionGeneration;
        }
    }

    public long progressAgeMs() {
        long last = lastProgressUptimeMs;
        return last == 0 ? 0 : Math.max(0, SystemClock.uptimeMillis() - last);
    }

    public boolean readyForPhoto(long freshMs) {
        return cameraDevice != null && captureSession != null && hasFramesWithin(freshMs);
    }

    public String lastErrorName() {
        return lastErrorName;
    }

    public float getCurrentFps() {
        return currentFps;
    }

    private boolean beginRound(Set<ChannelRules.Out> wanted, OpenKind kind) {
        CameraRound state = ROUNDS.issue(cameraId, this, cameraPosition, now());
        if (state == null) {
            heldByAnotherRound();
            return false;
        }
        String watchName = "Camera-" + cameraId;
        HandlerThread thread = new HandlerThread(watchName);
        thread.start();
        Round r = new Round(state, thread, new Handler(thread.getLooper()), kind, watchName);
        synchronized (deviceLock) {
            requested.set(wanted);
            deviceLost = false;
            round = r;
            backgroundThread = thread;
            backgroundHandler = r.handler;
        }
        markInFlight();
        AppLog.d(TAG, "openCamera: Starting for camera " + cameraId + " (channel, round " + state.number
                + (kind == OpenKind.RESCUE ? ", rescue reopen" : "") + ") outputs " + wanted);
        StallWatch.watchLooper(watchName, r.handler);
        if (!r.handler.post(() -> openOnCameraThread(r))) {
            AppLog.e(TAG, "Camera " + cameraId + " has no camera thread, cannot open");
            failOpen(r, CameraTaken.Reason.ofException("NoCameraThread"), false, 0, null);
            return false;
        }
        return true;
    }

    private int refusedRound;

    private boolean heldByAnotherRound() {
        CameraRound live = ROUNDS.live(cameraId);
        if (live == null) {
            return false;
        }
        if (live.number != refusedRound) {
            refusedRound = live.number;
            CameraRound.Status status = live.status();
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + who() + " 不开：账本上它的第 " + live.number
                    + " 轮还没结束（" + (live.owner == this ? "这一份上一次开的" : "另一份相机对象开的") + "，" + status.kinds()
                    + (status.outstandingSince == 0 ? "" : "，" + secondsText(now() - status.outstandingSince) + "没返回")
                    + "）—— 调度照账本本来就不该这时开它（这一轮只记这一次）");
        }
        return true;
    }

    boolean open(Set<ChannelRules.Out> outputs, OpenKind kind) {
        if (cameraDevice != null) {
            AppLog.d(TAG, "Camera " + cameraId + " already open, channel open skipped");
            return false;
        }
        if (round != null) {
            AppLog.d(TAG, "Camera " + cameraId + " round in flight (" + describeBusy() + "), channel open merged");
            return false;
        }
        if (heldByAnotherRound()) {
            return false;
        }
        return beginRound(frozen(outputs), kind);
    }

    boolean applyOutputs(Set<ChannelRules.Out> outputs) {
        return reconfigure(outputs, true, "apply");
    }

    boolean rebuildSession(Set<ChannelRules.Out> outputs) {
        return reconfigure(outputs, false, "rescue-rebuild");
    }

    private boolean reconfigure(Set<ChannelRules.Out> outputs, boolean swapRecordFirst, String why) {
        final Handler handler = backgroundHandler;
        if (cameraDevice == null || handler == null) {
            AppLog.w(TAG, "Camera " + cameraId + " " + why + " skipped: device not open");
            return false;
        }
        final Set<ChannelRules.Out> wanted = frozen(outputs);
        requested.set(wanted);
        markInFlight();
        AppLog.d(TAG, "Camera " + cameraId + " " + why + ": outputs " + wanted);
        return handler.post(() -> {
            if (handler != backgroundHandler || cameraDevice == null) {
                return;
            }
            configFailRetryCount = 0;
            if (swapRecordFirst && replacesRecord(wanted)) {
                switchToPreviewOnlyMode(wanted);
            }
            handler.removeCallbacks(recreateSessionRunnable);
            synchronized (sessionLock) {
                rebuildQueued = false;
            }
            createCameraPreviewSession();
        });
    }

    private boolean replacesRecord(Set<ChannelRules.Out> wanted) {
        if (captureSession == null) {
            return false;
        }
        Set<ChannelRules.Out> now = sessionSnapshot.outputs;
        boolean leaving = false;
        boolean coming = false;
        for (ChannelRules.Out out : now) {
            if (out.kind == ChannelRules.Kind.RECORD && !wanted.contains(out)) {
                leaving = true;
            }
        }
        for (ChannelRules.Out out : wanted) {
            if (out.kind == ChannelRules.Kind.RECORD && !now.contains(out)) {
                coming = true;
            }
        }
        return leaving && coming;
    }

    public boolean declarePreview(TextureView view, SurfaceTexture texture) {
        if (view == null || texture == null) {
            return false;
        }
        ChannelRules.Out out = new ChannelRules.Out(ChannelRules.Kind.PREVIEW, texture);
        boolean changed;
        synchronized (outputLock) {
            Declared current = declaredPreview;
            changed = current == null || !current.out.equals(out);
            if (changed || current.view != view) {
                declaredPreview = new Declared(out, view, null, null);
            }
        }
        if (textureView != view) {
            textureView = view;
            if (autoMirrorBack()) {
                applyMirrorTransform();
            }
            applyLaneTransform();
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " preview declared: " + texture);
            tidyLater();
        }
        return changed;
    }

    public boolean withdrawPreview(SurfaceTexture texture) {
        boolean changed;
        TextureView view = null;
        synchronized (outputLock) {
            changed = texture != null && declaredPreview != null && declaredPreview.out.consumer == texture;
            if (changed) {
                view = declaredPreview.view;
                declaredPreview = null;
            }
        }
        if (changed) {
            if (view != null && textureView == view) {
                textureView = null;
            }
            AppLog.d(TAG, "Camera " + cameraId + " preview withdrawn: " + texture);
            tidyLater();
        }
        return changed;
    }

    public boolean declareMirror(SurfaceTexture texture, RecordDropped onDropped) {
        if (texture == null) {
            return false;
        }
        ChannelRules.Out out = new ChannelRules.Out(ChannelRules.Kind.MIRROR, texture);
        boolean changed;
        synchronized (outputLock) {
            changed = declaredMirror == null || !declaredMirror.out.equals(out);
            if (changed) {
                declaredMirror = new Declared(out, null, null, onDropped);
            }
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " mirror declared: " + texture);
            tidyLater();
        }
        return changed;
    }

    public boolean withdrawMirror(SurfaceTexture texture) {
        boolean changed;
        synchronized (outputLock) {
            changed = texture != null && declaredMirror != null && declaredMirror.out.consumer == texture;
            if (changed) {
                declaredMirror = null;
            }
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " mirror withdrawn: " + texture);
            tidyLater();
        }
        return changed;
    }

    public boolean declareSide(ChannelRules.Kind kind, SurfaceTexture texture, RecordDropped onDropped) {
        if (texture == null || !ChannelRules.sideView(kind)) {
            return false;
        }
        ChannelRules.Out out = new ChannelRules.Out(kind, texture);
        boolean changed;
        synchronized (outputLock) {
            Declared current = sideSlot(kind);
            changed = current == null || !current.out.equals(out);
            if (changed) {
                setSideSlot(kind, new Declared(out, null, null, onDropped));
            }
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " side view " + kind + " declared: " + texture);
            tidyLater();
        }
        return changed;
    }

    public boolean withdrawSide(ChannelRules.Kind kind, SurfaceTexture texture) {
        if (!ChannelRules.sideView(kind)) {
            return false;
        }
        boolean changed;
        synchronized (outputLock) {
            Declared current = sideSlot(kind);
            changed = texture != null && current != null && current.out.consumer == texture;
            if (changed) {
                setSideSlot(kind, null);
            }
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " side view " + kind + " withdrawn: " + texture);
            tidyLater();
        }
        return changed;
    }

    private Declared sideSlot(ChannelRules.Kind kind) {
        switch (kind) {
            case SIDE:
                return declaredSide;
            case SIDE_SECOND:
                return declaredSideSecond;
            case HUD:
                return declaredHud;
            default:
                return null;
        }
    }

    private void setSideSlot(ChannelRules.Kind kind, Declared declared) {
        switch (kind) {
            case SIDE:
                declaredSide = declared;
                break;
            case SIDE_SECOND:
                declaredSideSecond = declared;
                break;
            case HUD:
                declaredHud = declared;
                break;
            default:
                break;
        }
    }

    public boolean declareRecord(Object consumer, Surface surface, RecordDropped onDropped) {
        if (consumer == null || surface == null) {
            return false;
        }
        ChannelRules.Out out = new ChannelRules.Out(ChannelRules.Kind.RECORD, consumer);
        boolean changed;
        synchronized (outputLock) {
            changed = declaredRecord == null || !declaredRecord.out.equals(out);
            declaredRecord = new Declared(out, null, surface, onDropped);
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " record output declared: " + consumer);
        }
        return changed;
    }

    public boolean withdrawRecord(Object consumer) {
        boolean changed;
        synchronized (outputLock) {
            changed = consumer != null && declaredRecord != null && declaredRecord.out.consumer == consumer;
            if (changed) {
                declaredRecord = null;
            }
        }
        if (changed) {
            AppLog.d(TAG, "Camera " + cameraId + " record output withdrawn: " + consumer);
        }
        return changed;
    }

    public RecordDropped dropListener(ChannelRules.Out out) {
        synchronized (outputLock) {
            for (Declared current : new Declared[]{declaredRecord, declaredSide, declaredHud, declaredSideSecond,
                    declaredMirror}) {
                if (current != null && current.out.equals(out)) {
                    return current.onDropped;
                }
            }
            return null;
        }
    }

    public SessionOutputs sessionOutputs() {
        return sessionSnapshot;
    }

    public Set<ChannelRules.Out> declaredOutputs() {
        Set<ChannelRules.Out> result = new LinkedHashSet<>();
        synchronized (outputLock) {
            for (Declared declared : new Declared[]{declaredPreview, declaredMirror, declaredSide, declaredHud,
                    declaredSideSecond, declaredRecord}) {
                if (declared != null && alive(declared.out.consumer)
                        && (declared.surface == null || declared.surface.isValid())) {
                    result.add(declared.out);
                }
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public Set<ChannelRules.Out> deadInSession() {
        Set<ChannelRules.Out> dead = new LinkedHashSet<>();
        for (ChannelRules.Out out : sessionSnapshot.outputs) {
            if (out.kind != ChannelRules.Kind.SINK && !alive(out.consumer)) {
                dead.add(out);
            }
        }
        return Collections.unmodifiableSet(dead);
    }

    public long firstFrameOfSessionAt() {
        return firstFrameAt;
    }

    public Size resolvedSize() {
        return resolved;
    }

    public long busySince() {
        return isBusy() ? inFlightSinceMs : 0L;
    }

    CameraRound currentRound() {
        Round r = round;
        return r == null ? null : r.state;
    }

    boolean owns(CameraRound r) {
        return r != null && r.owner == this;
    }

    public void resolveSize() {
        final String watchName = "Camera-" + cameraId + " size";
        final HandlerThread thread = new HandlerThread(watchName);
        thread.start();
        final Handler handler = new Handler(thread.getLooper());
        StallWatch.watchLooper(watchName, handler);
        boolean posted = handler.post(() -> {
            try {
                resolveSizeNow();
            } finally {
                StallWatch.unwatchLooper(watchName);
                thread.quitSafely();
            }
        });
        if (!posted) {
            StallWatch.unwatchLooper(watchName);
            thread.quitSafely();
        }
    }

    private void resolveSizeNow() {
        try {
            if (!listedNow()) {
                AppLog.i(TAG, "Camera " + cameraId + " 不在相机列表里，画面尺寸等它回来再算");
                return;
            }
            CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
            noteCharacteristics(characteristics);
            Size size = sizeFrom(characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP));
            if (size == null) {
                AppLog.w(TAG, "Camera " + cameraId + " 没有声明可用的输出尺寸，画面尺寸算不出来");
                return;
            }
            previewSize = size;
            resolved = size;
            AppLog.i(TAG, "Camera " + cameraId + " 不开设备先算出画面尺寸: " + size);
            CameraCallback cb = callback;
            if (cb != null) {
                cb.onPreviewSizeChosen(cameraId, size);
            }
        } catch (CameraAccessException | RuntimeException e) {
            AppLog.w(TAG, "Camera " + cameraId + " 算画面尺寸失败（开相机时再算）: " + e);
        }
    }

    private boolean listedNow() throws CameraAccessException {
        for (String id : cameraManager.getCameraIdList()) {
            if (id.equals(cameraId)) {
                return true;
            }
        }
        return false;
    }

    private void noteCharacteristics(CameraCharacteristics characteristics) {
        CameraCapabilities.record(cameraId, characteristics);
        cameraCharacteristics = characteristics;
        Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
        sourceMirrored = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT;
    }

    public boolean isSourceMirrored() {
        return sourceMirrored();
    }

    private Size sizeFrom(StreamConfigurationMap map) {
        if (map == null) {
            return null;
        }
        Size[] sizes = map.getOutputSizes(ImageFormat.PRIVATE);
        if (sizes == null || sizes.length == 0) {
            sizes = map.getOutputSizes(SurfaceTexture.class);
            if (sizes != null && sizes.length > 0) {
                AppLog.w(TAG, "Camera " + cameraId + " no PRIVATE sizes, fallback to SurfaceTexture sizes");
            }
        }
        if (sizes == null || sizes.length == 0) {
            return null;
        }
        AppLog.d(TAG, "Camera " + cameraId + " available sizes:");
        for (int i = 0; i < Math.min(sizes.length, 10); i++) {
            AppLog.d(TAG, "  [" + i + "] " + sizes[i].getWidth() + "x" + sizes[i].getHeight());
        }
        return chooseOptimalSize(sizes);
    }

    private void reportOpenFailed(CameraTaken.Reason reason) {
        AppLog.w(TAG, "Camera " + cameraId + " open failed: " + reason);
        CameraCallback cb = callback;
        if (cb != null) {
            cb.onOpenFailed(cameraId, reason);
        }
    }

    private static CameraTaken.Reason reasonOf(Exception e) {
        return e instanceof CameraAccessException
                ? CameraTaken.Reason.ofAccess(((CameraAccessException) e).getReason())
                : CameraTaken.Reason.ofException(e.getClass().getSimpleName());
    }

    private static boolean alive(Object consumer) {
        if (consumer instanceof SurfaceTexture) {
            return !((SurfaceTexture) consumer).isReleased();
        }
        if (consumer instanceof Surface) {
            return ((Surface) consumer).isValid();
        }
        return true;
    }

    private static Set<ChannelRules.Out> frozen(Set<ChannelRules.Out> outputs) {
        Set<ChannelRules.Out> copy = new LinkedHashSet<>();
        if (outputs != null) {
            for (ChannelRules.Out out : outputs) {
                if (out != null) {
                    copy.add(out);
                }
            }
        }
        return Collections.unmodifiableSet(copy);
    }

    private static Set<ChannelRules.Out> without(Set<ChannelRules.Out> outputs, ChannelRules.Out out) {
        Set<ChannelRules.Out> copy = new LinkedHashSet<>(outputs);
        copy.remove(out);
        return Collections.unmodifiableSet(copy);
    }

    private Declared declaredFor(ChannelRules.Out out) {
        for (Declared declared : new Declared[]{declaredPreview, declaredMirror, declaredSide, declaredHud,
                declaredSideSecond, declaredRecord}) {
            if (declared != null && declared.out.equals(out)) {
                return declared;
            }
        }
        return null;
    }

    private void openOnCameraThread(Round r) {
        final boolean rescue = r.kind == OpenKind.RESCUE;
        if (r.state.cancelled()) {
            abandonOpen(r);
            return;
        }
        configFailRetryCount = 0;
        try {
            String[] availableCameraIds = cameraManager.getCameraIdList();
            boolean cameraExists = false;
            for (String id : availableCameraIds) {
                if (id.equals(cameraId)) {
                    cameraExists = true;
                    break;
                }
            }

            if (!cameraExists) {
                AppLog.e(TAG, "Camera ID " + cameraId + (rescue ? " does not exist anymore" : " does not exist on this device")
                        + ". Available IDs: " + java.util.Arrays.toString(availableCameraIds));
                failOpen(r, CameraTaken.Reason.ofNotListed(), rescue,
                        uiError(r, CameraDevice.StateCallback.ERROR_CAMERA_DEVICE), null);
                return;
            }

            CameraCharacteristics characteristics;
            try {
                characteristics = cameraManager.getCameraCharacteristics(cameraId);
                noteCharacteristics(characteristics);
            } catch (Exception e) {
                AppLog.e(TAG, "Camera " + cameraId + " failed to get characteristics - camera may be "
                        + (rescue ? "invalid" : "virtual/invalid"), e);
                failOpen(r, reasonOf(e), true, uiError(r, CameraDevice.StateCallback.ERROR_CAMERA_DEVICE), null);
                return;
            }

            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (rescue) {
                if (map != null) {
                    prepareJpegReader(map);
                }
                callOpenCamera(r);
                return;
            }
            if (map != null) {
                Size chosen = sizeFrom(map);
                if (chosen == null) {
                    AppLog.e(TAG, "Camera " + cameraId + " has no output sizes for PRIVATE/SurfaceTexture - camera may be virtual/invalid");
                    failOpen(r, CameraTaken.Reason.ofException("NoOutputSizes"), true,
                            CameraDevice.StateCallback.ERROR_CAMERA_DEVICE, null);
                    return;
                }

                previewSize = chosen;
                resolved = chosen;
                AppLog.d(TAG, "Camera " + cameraId + " selected preview size: " + previewSize);

                jpegDropped = false;
                prepareJpegReader(map);
                closeFrameSink();

                if (callback != null && previewSize != null) {
                    callback.onPreviewSizeChosen(cameraId, previewSize);
                }
            } else {
                AppLog.e(TAG, "Camera " + cameraId + " StreamConfigurationMap is null - camera may be virtual/invalid!");
                failOpen(r, CameraTaken.Reason.ofException("NoStreamConfigurationMap"), true,
                        CameraDevice.StateCallback.ERROR_CAMERA_DEVICE, null);
                return;
            }

            boolean textureAvailable = textureView != null && textureView.isAvailable();
            AppLog.d(TAG, "Camera " + cameraId + " TextureView available: " + textureAvailable);
            if (textureView != null && textureView.getSurfaceTexture() != null) {
                AppLog.d(TAG, "Camera " + cameraId + " SurfaceTexture exists");
            }

            AppLog.d(TAG, "Camera " + cameraId + " calling openCamera...");
            callOpenCamera(r);

        } catch (CameraAccessException | RuntimeException e) {
            AppLog.e(TAG, "Failed to " + (rescue ? "reopen" : "open") + " camera " + cameraId, e);
            failOpen(r, reasonOf(e), true, uiError(r, openErrorCode(e)), e.getClass().getSimpleName());
        }
    }

    private static int openErrorCode(Exception e) {
        return e instanceof SecurityException ? -2
                : e instanceof CameraAccessException ? -1 : CameraDevice.StateCallback.ERROR_CAMERA_DEVICE;
    }

    private static int uiError(Round r, int code) {
        return r.kind == OpenKind.RESCUE ? 0 : code;
    }

    private void callOpenCamera(Round r) {
        final boolean rescue = r.kind == OpenKind.RESCUE;
        CameraRound.Call call;
        boolean ended = false;
        boolean owed = false;
        synchronized (deviceLock) {
            call = r.state.beginCall(now());
            if (call == null) {
                ended = takeEnd(r);
                owed = ended && r.closedOwed;
            } else {
                markInFlight();
            }
        }
        if (call == null) {
            if (ended) {
                finishRound(r, owed);
            }
            return;
        }
        try {
            cameraManager.openCamera(cameraId, new RoundCallback(r, call), r.handler);
        } catch (CameraAccessException | RuntimeException e) {
            AppLog.e(TAG, "Failed to " + (rescue ? "reopen" : "open") + " camera " + cameraId, e);
            boolean current;
            synchronized (deviceLock) {
                current = round == r;
                r.state.threw(call, now());
                if (current) {
                    deviceLost = true;
                    lastErrorName = e.getClass().getSimpleName();
                }
                ended = takeEnd(r);
                owed = ended && r.closedOwed;
            }
            if (ended) {
                finishRound(r, owed);
            }
            if (current) {
                int uiError = uiError(r, openErrorCode(e));
                if (uiError != 0 && callback != null) {
                    callback.onCameraError(cameraId, uiError);
                }
                reportOpenFailed(reasonOf(e));
            }
            return;
        }
        synchronized (deviceLock) {
            r.state.returned(call, now());
        }
        if (rescue) {
            AppLog.d(TAG, "Camera " + cameraId + " reopen initiated");
        }
    }

    private final class RoundCallback extends CameraDevice.StateCallback {
        private final Round r;
        private final CameraRound.Call call;

        RoundCallback(Round r, CameraRound.Call call) {
            this.r = r;
            this.call = call;
        }

        @Override
        public void onOpened(@NonNull CameraDevice camera) {
            deviceOpened(r, call, camera);
        }

        @Override
        public void onDisconnected(@NonNull CameraDevice camera) {
            deviceGone(r, call, camera, LOST_DISCONNECTED, "DISCONNECTED", "onDisconnected");
        }

        @Override
        public void onError(@NonNull CameraDevice camera, int error) {
            String errorMsg;
            switch (error) {
                case CameraDevice.StateCallback.ERROR_CAMERA_IN_USE:
                    errorMsg = "ERROR_CAMERA_IN_USE (1) - Camera is being used by another app";
                    break;
                case CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE:
                    errorMsg = "ERROR_MAX_CAMERAS_IN_USE (2) - Too many cameras open";
                    break;
                case CameraDevice.StateCallback.ERROR_CAMERA_DISABLED:
                    errorMsg = "ERROR_CAMERA_DISABLED (3) - Camera disabled by policy (likely background restriction)";
                    break;
                case CameraDevice.StateCallback.ERROR_CAMERA_DEVICE:
                    errorMsg = "ERROR_CAMERA_DEVICE (4) - Device error (may be temporary due to resource contention)";
                    break;
                case CameraDevice.StateCallback.ERROR_CAMERA_SERVICE:
                    errorMsg = "ERROR_CAMERA_SERVICE (5) - Camera service error";
                    break;
                default:
                    errorMsg = "UNKNOWN (" + error + ")";
                    break;
            }
            deviceGone(r, call, camera, error, errorMsg, "onError");
        }
    }

    private void deviceOpened(Round r, CameraRound.Call call, CameraDevice camera) {
        StepLog.deviceOpened(cameraId);
        CameraRound.Action action;
        synchronized (deviceLock) {
            action = r.state.opened(call, camera, now());
            if (action == CameraRound.Action.ADOPT) {
                cameraDevice = camera;
                lastErrorName = null;
                deviceLost = false;
                counts.clear();
                CameraContention.ourCameraOpened(cameraId);
                AppLog.d(TAG, "Camera " + cameraId + " opened (round " + r.state.number + ")");
                if (callback != null) {
                    callback.onCameraOpened(cameraId);
                }
            }
        }
        if (action == CameraRound.Action.ADOPT) {
            createCameraPreviewSession();
        } else if (action == CameraRound.Action.CLOSE_LATE) {
            closeLate(r, camera, "opened after close");
        } else {
            AppLog.w(TAG, "Camera " + cameraId + " unexpected onOpened (" + action + ", round " + r.state.number
                    + "), closing it");
            closeDeviceTimed(camera, "stray onOpened");
        }
    }

    private void deviceGone(Round r, CameraRound.Call call, CameraDevice camera, int code, String errorName,
                            String why) {
        final boolean maybeTaken = code == LOST_DISCONNECTED
                || code == CameraDevice.StateCallback.ERROR_CAMERA_IN_USE
                || code == CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE;
        final long lostAt = SystemClock.elapsedRealtime();
        CameraRound.Action action;
        SessionCounts.Snapshot lastCounts = null;
        synchronized (deviceLock) {
            action = r.state.failed(call, camera, maybeTaken, now());
            if (action == CameraRound.Action.LOST || action == CameraRound.Action.OPEN_FAILED) {
                lastErrorName = errorName;
                deviceLost = true;
                markInFlight();
            }
            if (action == CameraRound.Action.LOST) {
                lastCounts = counts.snapshot();
                cameraDevice = null;
                captureSession = null;
                voidSessionWork();
                sessionGone();
            }
        }
        switch (action) {
            case LOST:
            case OPEN_FAILED:
                noteDeviceGone(code, errorName);
                if (maybeTaken && callback != null) {
                    callback.onCameraError(cameraId, code);
                }
                if (action == CameraRound.Action.LOST) {
                    lose(r, camera, code, maybeTaken, lostAt, lastCounts, why);
                } else {
                    failOpenedCall(r, camera, code, maybeTaken, why);
                }
                break;
            case CLOSE_LATE:
                closeLate(r, camera, "stale " + why);
                break;
            case IGNORE:
                AppLog.d(TAG, "Camera " + cameraId + " " + why + " on a device already being closed (round "
                        + r.state.number + ")");
                break;
            default:
                closeDeviceTimed(camera, "stray " + why);
                break;
        }
    }

    private void noteDeviceGone(int code, String errorName) {
        if (code == LOST_DISCONNECTED) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + who() + " 被相机服务断开（onDisconnected）：先报、再关");
            CameraContention.ourCameraDisconnected(cameraId);
            AppLog.w(TAG, "Camera " + cameraId + " DISCONNECTED");
        } else {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + who() + " 出错 error=" + code);
            AppLog.e(TAG, "Camera " + cameraId + " error: " + errorName);
            CameraContention.ourOpenFailed(cameraId, errorName);
        }
    }

    private void lose(Round r, CameraDevice camera, int code, boolean maybeTaken, long lostAt,
                      SessionCounts.Snapshot lastCounts, String why) {
        final CameraCallback channel = callback;
        if (channel != null) {
            channel.onLossStarted(cameraId, code);
        }
        closeDeviceTimed(camera, why);
        final long closeMs = SystemClock.elapsedRealtime() - lostAt;
        StepLog.deviceClosed(cameraId, closeMs, why);
        boolean current;
        boolean ended;
        boolean owed;
        synchronized (deviceLock) {
            current = round == r;
            r.state.closed(camera, now());
            r.lossOwed = true;
            r.lossCode = code;
            r.lostAt = lostAt;
            r.lossCloseMs = closeMs;
            ended = takeEnd(r);
            owed = ended && r.closedOwed;
        }
        noteClosedWithoutFrames(lastCounts, why, closeMs);
        forgetCarried();
        if (ended) {
            finishRound(r, owed);
        }
        if (!maybeTaken && current && callback != null) {
            callback.onCameraError(cameraId, code);
        }
    }

    private void failOpenedCall(Round r, CameraDevice camera, int code, boolean maybeTaken, String why) {
        long start = SystemClock.elapsedRealtime();
        closeDeviceTimed(camera, why);
        StepLog.deviceClosed(cameraId, SystemClock.elapsedRealtime() - start, why);
        boolean current;
        boolean ended;
        boolean owed;
        synchronized (deviceLock) {
            current = round == r;
            r.state.closed(camera, now());
            ended = takeEnd(r);
            owed = ended && r.closedOwed;
        }
        if (ended) {
            finishRound(r, owed);
        }
        if (current) {
            reportOpenFailed(CameraTaken.Reason.ofLoss(code));
            if (!maybeTaken && callback != null) {
                callback.onCameraError(cameraId, code);
            }
        }
    }

    private void closeLate(Round r, CameraDevice camera, String why) {
        long start = SystemClock.elapsedRealtime();
        closeDeviceTimed(camera, why);
        StepLog.deviceClosed(cameraId, SystemClock.elapsedRealtime() - start, why);
        boolean ended;
        boolean owed;
        synchronized (deviceLock) {
            r.state.closed(camera, now());
            r.closedDevice = true;
            ended = takeEnd(r);
            owed = ended && r.closedOwed;
        }
        AppLog.d(TAG, "Camera " + cameraId + " late device closed (" + why + ", round " + r.state.number + ")");
        if (ended) {
            finishRound(r, owed);
        }
    }

    private String who() {
        return cameraPosition == null ? cameraId
                : cameraId + "（" + MultiCameraManager.roleName(cameraPosition) + "）";
    }

    private void createCameraPreviewSession() {
        if (cameraDevice == null) {
            AppLog.e(TAG, "createCameraPreviewSession: cameraDevice is null for camera " + cameraId);
            return;
        }

        final int generation;
        synchronized (sessionLock) {
            if (isSessionClosing) {
                return;
            }
            if (isConfiguring) {
                sessionGeneration++;
                AppLog.d(TAG, "Camera " + cameraId + " configure in flight superseded, gen=" + sessionGeneration);
                return;
            }
            generation = ++sessionGeneration;
            isConfiguring = true;
        }
        markInFlight();

        List<Target> targets = Collections.emptyList();
        try {
            AppLog.d(TAG, "createCameraPreviewSession: Starting for camera " + cameraId + " gen=" + generation);

            if (captureSession != null) {
                final CameraCaptureSession oldSession = captureSession;
                captureSession = null;
                sessionGone();
                closeSessionForRebuild(oldSession, "rebuild");
                return;
            }

            targets = requestedTargets(requested.get());
            int template = carriesKind(targets, ChannelRules.Kind.RECORD)
                    ? CameraDevice.TEMPLATE_RECORD : CameraDevice.TEMPLATE_PREVIEW;

            if (targets.isEmpty()) {
                AppLog.d(TAG, "Camera " + cameraId + " no available surfaces, skipping session creation (waiting for surface)");
                synchronized (sessionLock) {
                    isConfiguring = false;
                }
                return;
            }

            configureSession(generation, targets, template);

        } catch (CameraAccessException e) {
            synchronized (sessionLock) { isConfiguring = false; isSessionClosing = false; }
            AppLog.e(TAG, "Failed to create preview session for camera " + cameraId, e);
            AppLog.e(TAG, "Exception details: " + e.getMessage());
            e.printStackTrace();
        } catch (IllegalArgumentException e) {
            synchronized (sessionLock) { isConfiguring = false; isSessionClosing = false; }
            String message = e.getMessage();
            if (message != null && message.contains("abandoned") && dropAbandoned(targets)) {
                requestSessionRebuild("abandoned-surface", 100);
                return;
            }
            AppLog.e(TAG, "Unexpected IllegalArgumentException creating session for camera " + cameraId, e);
            e.printStackTrace();
        } catch (Exception e) {
            synchronized (sessionLock) { isConfiguring = false; isSessionClosing = false; }
            AppLog.e(TAG, "Unexpected exception creating session for camera " + cameraId, e);
            AppLog.e(TAG, "Exception details: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private List<Target> requestedTargets(Set<ChannelRules.Out> wanted) {
        List<Target> targets = new ArrayList<>();
        List<ChannelRules.Out> dead = new ArrayList<>();
        for (ChannelRules.Kind kind : SESSION_ORDER) {
            for (ChannelRules.Out out : wanted) {
                if (out.kind != kind) {
                    continue;
                }
                if (kind == ChannelRules.Kind.SINK) {
                    Surface sink = frameSinkSurface();
                    if (sink != null) {
                        targets.add(new Target(out, sink));
                    }
                    continue;
                }
                if (!alive(out.consumer)) {
                    dead.add(out);
                    continue;
                }
                Surface surface = surfaceFor(out);
                if (surface == null && alive(out.consumer)) {
                    AppLog.d(TAG, "Camera " + cameraId + " output " + out + " withdrawn and not in the session, skipped");
                    continue;
                }
                if (surface == null || !surface.isValid()) {
                    dead.add(out);
                    continue;
                }
                targets.add(new Target(out, surface));
            }
        }
        for (ChannelRules.Out out : dead) {
            AppLog.w(TAG, "Camera " + cameraId + " output " + out + " was released before the session was built, dropped");
            dropOutput(out, Drop.RELEASED);
        }
        if (targets.isEmpty()) {
            Surface sink = frameSinkSurface();
            if (sink != null) {
                AppLog.i(TAG, "Camera " + cameraId + " 要的输出一样都不在了，补不显示的出帧口");
                targets.add(new Target(ChannelRules.Out.SINK, sink));
            }
        }
        if (carriesKind(targets, ChannelRules.Kind.PREVIEW)) {
            if (autoMirrorBack()) {
                applyMirrorTransform();
            }
            applyLaneTransform();
        }
        return targets;
    }

    private Surface surfaceFor(ChannelRules.Out out) {
        Declared declared;
        Surface existing;
        synchronized (outputLock) {
            declared = declaredFor(out);
            if (out.kind == ChannelRules.Kind.RECORD) {
                return declared != null ? declared.surface : carried.get(out);
            }
            existing = owned.get(out);
            if (existing == null && declared == null) {
                existing = carried.get(out);
            }
        }
        Size buffer = getPreviewBufferSize();
        Surface created;
        try {
            if (out.consumer instanceof SurfaceTexture && buffer != null) {
                ((SurfaceTexture) out.consumer).setDefaultBufferSize(buffer.getWidth(), buffer.getHeight());
            }
            if (existing != null && existing.isValid()) {
                return existing;
            }
            if (declared == null || !(out.consumer instanceof SurfaceTexture)) {
                return existing;
            }
            SurfaceTexture texture = (SurfaceTexture) out.consumer;
            created = out.kind == ChannelRules.Kind.PREVIEW
                    ? com.kooo.evcam.zeekr.PreviewDewarp.surfaceFor(cameraId, declared.view, texture, buffer)
                    : new Surface(texture);
        } catch (RuntimeException e) {
            AppLog.w(TAG, "Camera " + cameraId + " could not make a surface for " + out + ": " + e);
            return null;
        }
        Surface stale;
        synchronized (outputLock) {
            stale = owned.put(out, created);
        }
        if (stale != null && stale != created) {
            releaseQuietly(stale);
        }
        AppLog.d(TAG, "Camera " + cameraId + " created " + out + " surface: " + created);
        return created;
    }

    private void configureSession(final int generation, final List<Target> targets, int template)
            throws CameraAccessException {
        AppLog.d(TAG, "Camera " + cameraId + " Creating capture request...");
        final CaptureRequest.Builder previewRequestBuilder = cameraDevice.createCaptureRequest(template);

        currentRequestBuilder = previewRequestBuilder;

        if (imageAdjustEnabled) {
            applyImageAdjustParamsFromConfig(previewRequestBuilder);
        }

        applyTargetFpsRange(previewRequestBuilder);

        List<Surface> surfaces = new ArrayList<>();
        List<OutputConfiguration> outputConfigs = new ArrayList<>();

        OutputConfiguration previewSharedConfig = null;
        Set<ChannelRules.Out> overflow = Collections.emptySet();
        int sharedLimit = 0;
        final Map<ChannelRules.Out, Surface> built = new LinkedHashMap<>();
        for (Target target : targets) {
            ChannelRules.Kind kind = target.out.kind;
            boolean sideView = ChannelRules.sideView(kind);
            if (kind == ChannelRules.Kind.PREVIEW || kind == ChannelRules.Kind.MIRROR || sideView) {
                if (previewSharedConfig == null) {
                    previewSharedConfig = new OutputConfiguration(target.surface);
                    previewSharedConfig.enableSurfaceSharing();
                    outputConfigs.add(previewSharedConfig);
                    sharedLimit = previewSharedConfig.getMaxSharedSurfaceCount();
                    noteSharedSurfaceLimit(sharedLimit);
                    overflow = new java.util.HashSet<>(ChannelRules.sharedOverflow(sharedOuts(targets), sharedLimit));
                } else if (overflow.contains(target.out)) {
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + cameraId + " 共享预览流已挂 " + sharedLimit
                            + " 块画布（上限 " + sharedLimit + "）：这一份会话不带盲区画面"
                            + (kind == ChannelRules.Kind.HUD ? "（HUD）"
                            : kind == ChannelRules.Kind.SIDE_SECOND ? "（中控屏第二块）" : "（中控屏）"));
                    dropOutput(target.out, Drop.CONFIG_FAILED);
                    continue;
                } else {
                    previewSharedConfig.addSurface(target.surface);
                }
            } else {
                outputConfigs.add(new OutputConfiguration(target.surface));
            }
            surfaces.add(target.surface);
            previewRequestBuilder.addTarget(target.surface);
            built.put(target.out, target.surface);
            AppLog.d(TAG, "Camera " + cameraId + " output " + kind + " added: " + target.surface);
        }

        if (jpegReader != null) {
            Surface jpegSurface = jpegReader.getSurface();
            if (jpegSurface != null && jpegSurface.isValid()) {
                outputConfigs.add(new OutputConfiguration(jpegSurface));
                surfaces.add(jpegSurface);
                AppLog.d(TAG, "Camera " + cameraId + " 拍照通道已挂入会话: " + jpegSize);
            }
        }

        if (outputConfigs.isEmpty()) {
            AppLog.w(TAG, "Camera " + cameraId + " No valid surfaces for session, skipping configuration");
            synchronized (sessionLock) {
                isConfiguring = false;
            }
            return;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Total physical streams (OutputConfigs): " + outputConfigs.size() +
                ", Total Surfaces: " + surfaces.size());

        for (int i = 0; i < surfaces.size(); i++) {
            Surface s = surfaces.get(i);
            AppLog.d(TAG, "Camera " + cameraId + " Surface[" + i + "]: " + s + ", isValid=" + s.isValid());
        }

        final List<ChannelRules.Out> sessionOuts = new ArrayList<>(built.keySet());

        AppLog.d(TAG, "Camera " + cameraId + " Creating capture session with " + outputConfigs.size() + " streams...");

        CameraCaptureSession.StateCallback sessionCallback = new CameraCaptureSession.StateCallback() {
            @Override
            public void onConfigured(@NonNull CameraCaptureSession session) {
                if (isStale()) {
                    closeSessionQuietly(session);
                    return;
                }
                boolean superseded;
                synchronized (sessionLock) {
                    superseded = generation != sessionGeneration;
                    isConfiguring = false;
                    isSessionClosing = false;
                }
                if (superseded) {
                    closeSessionForRebuild(session, "superseded gen=" + generation);
                    return;
                }
                AppLog.d(TAG, "Camera " + cameraId + " Session configured! gen=" + generation);
                configFailRetryCount = 0;

                if (cameraDevice == null) {
                    AppLog.e(TAG, "Camera " + cameraId + " cameraDevice is null in onConfigured");
                    return;
                }

                if (captureSession != null && captureSession != session) {
                    AppLog.w(TAG, "Camera " + cameraId + " Session already replaced by newer session, ignoring this callback");
                    try { session.close(); } catch (Exception e) {}
                    return;
                }

                firstFrameAt = 0;
                captureSession = session;
                carry(built);
                sessionSnapshot = new SessionOutputs(generation, built.keySet(), SystemClock.uptimeMillis());
                counts.reset(sessionSnapshot.since);
                try {
                    frameCount = 0;
                    lastFrameLogTime = System.currentTimeMillis();

                    if (captureSession != session) return;
                    overlayLatestAdjust(previewRequestBuilder);
                    captureSession.setRepeatingRequest(previewRequestBuilder.build(), activeCaptureCallback, backgroundHandler);
                    counts.repeating(SystemClock.uptimeMillis());
                    AppLog.d(TAG, "Camera " + cameraId + " preview started!");
                    lastFrameTimestampMs = System.currentTimeMillis();
                    lastProgressUptimeMs = SystemClock.uptimeMillis();
                    if (callback != null) callback.onCameraConfigured(cameraId);
                } catch (CameraAccessException e) {
                    AppLog.e(TAG, "Failed to start preview", e);
                } catch (IllegalStateException e) {
                    AppLog.w(TAG, "Session closed: " + e.getMessage());
                }
            }

            @Override
            public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                if (isStale()) {
                    closeSessionQuietly(session);
                    return;
                }
                AppLog.e(TAG, "Failed to configure camera " + cameraId + " session!");
                try {
                    session.close();
                } catch (Exception ignored) {}
                boolean superseded;
                synchronized (sessionLock) {
                    superseded = generation != sessionGeneration;
                    isConfiguring = false;
                    isSessionClosing = false;
                }
                if (superseded) {
                    requestSessionRebuild("superseded-after-failure", REBUILD_DEBOUNCE_MS);
                    return;
                }

                int sameRetries = configFailRetryCount;
                ChannelRules.ConfigRetry next = ChannelRules.onConfigFailed(sessionOuts, jpegReader != null && !jpegDropped,
                        sameRetries);
                configFailRetryCount = next.sameRetries;
                if (next.dropJpeg) {
                    jpegDropped = true;
                    closeJpegReader();
                    AppLog.w(TAG, "Camera " + cameraId
                            + " 会话配不上，先丢掉拍照通道再试（拍照将回退到抓预览）");
                    requestSessionRebuild("config-failed-drop-jpeg", next.delayMs);
                    return;
                }
                if (!next.drop.isEmpty()) {
                    noteConfigDrop(next.drop);
                    for (ChannelRules.Out out : next.drop) {
                        dropOutput(out, Drop.CONFIG_FAILED);
                    }
                    requestSessionRebuild(ChannelRules.sideView(next.drop.get(0).kind)
                            ? "config-failed-drop-side" : "config-failed-recording", next.delayMs);
                    return;
                }
                if (next.delayMs > 0) {
                    AppLog.w(TAG, "Camera " + cameraId + " session config failed, retry " + configFailRetryCount + "/"
                            + ChannelRules.CONFIG_FAIL_RETRIES + " in " + next.delayMs + "ms...");
                    requestSessionRebuild("config-failed-retry", next.delayMs);
                    return;
                }
                AppLog.e(TAG, "Camera " + cameraId + " config retries exhausted (" + (sameRetries + 1) + ")");
                if (callback != null) {
                    callback.onCameraError(cameraId, -3);
                }
            }
            @Override
            public void onClosed(@NonNull CameraCaptureSession session) {
                AppLog.d(TAG, "Camera " + cameraId + " Session CLOSED callback received gen=" + generation);
                if (isStale()) {
                    return;
                }
                boolean rebuild;
                synchronized (sessionLock) {
                    rebuild = isSessionClosing;
                    isSessionClosing = false;
                }
                if (rebuild) {
                    requestSessionRebuild("closed", REBUILD_AFTER_CLOSE_MS);
                }
            }
        };

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cameraDevice.createCaptureSessionByOutputConfigurations(outputConfigs, sessionCallback, backgroundHandler);
        } else {
            cameraDevice.createCaptureSession(surfaces, sessionCallback, backgroundHandler);
        }
    }

    private boolean dropAbandoned(List<Target> targets) {
        List<ChannelRules.Out> dead = new ArrayList<>();
        for (Target target : targets) {
            if (target.out.kind != ChannelRules.Kind.SINK
                    && (!alive(target.out.consumer) || !target.surface.isValid())) {
                dead.add(target.out);
            }
        }
        if (dead.isEmpty()) {
            AppLog.e(TAG, "Camera " + cameraId + " Surface abandoned, but every output still looks alive: not guessing, not retrying");
            return false;
        }
        AppLog.e(TAG, "Camera " + cameraId + " detected abandoned Surface " + dead + ", dropping only those and retrying");
        for (ChannelRules.Out out : dead) {
            dropOutput(out, Drop.RELEASED);
        }
        return true;
    }

    private void dropOutput(ChannelRules.Out out, Drop why) {
        requested.updateAndGet(set -> without(set, out));
        CameraCallback cb = callback;
        if (cb != null) {
            cb.onOutputDropped(cameraId, out, why);
        }
    }

    private static List<ChannelRules.Out> sharedOuts(List<Target> targets) {
        List<ChannelRules.Out> shared = new ArrayList<>();
        for (Target target : targets) {
            ChannelRules.Kind kind = target.out.kind;
            if (kind == ChannelRules.Kind.PREVIEW || kind == ChannelRules.Kind.MIRROR || ChannelRules.sideView(kind)) {
                shared.add(target.out);
            }
        }
        return shared;
    }

    private void noteConfigDrop(List<ChannelRules.Out> drop) {
        ChannelRules.Out first = drop.get(0);
        if (ChannelRules.sideView(first.kind)) {
            boolean side = firstOfKind(drop, ChannelRules.Kind.SIDE) != null;
            boolean second = firstOfKind(drop, ChannelRules.Kind.SIDE_SECOND) != null;
            boolean hud = firstOfKind(drop, ChannelRules.Kind.HUD) != null;
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + cameraId
                    + " 会话配置失败：先丢掉盲区画面再试（"
                    + (side ? "中控屏" : "") + (second ? "、中控屏第二块" : "")
                    + (hud ? "、HUD" : "") + "）");
        } else if (first.kind == ChannelRules.Kind.MIRROR) {
            AppLog.w(TAG, "Retrying without main floating surface...");
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + cameraId
                    + " 录像中会话配置失败：丢掉后视镜输出重试");
        } else {
            AppLog.w(TAG, "Retrying without recording surface...");
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + who()
                    + " 录像中会话配置失败：丢掉录像输出重试（已报给录像那一侧，这一路退出录像）");
        }
    }

    private static boolean carriesKind(List<Target> targets, ChannelRules.Kind kind) {
        return firstOfKind(targets, kind) != null;
    }

    private static ChannelRules.Out firstOfKind(List<Target> targets, ChannelRules.Kind kind) {
        for (Target target : targets) {
            if (target.out.kind == kind) {
                return target.out;
            }
        }
        return null;
    }

    private static ChannelRules.Out firstOfKind(java.util.Collection<ChannelRules.Out> outs, ChannelRules.Kind kind) {
        for (ChannelRules.Out out : outs) {
            if (out.kind == kind) {
                return out;
            }
        }
        return null;
    }

    private void noteSharedSurfaceLimit(int limit) {
        if (sharedSurfaceLimitNoted != limit) {
            sharedSurfaceLimitNoted = limit;
            com.kooo.evcam.blackbox.BlackBox.note("相机 " + cameraId + "：共享预览流最多能挂 " + limit
                    + " 块画布（预览、超级镜子、盲区画面的中控屏和 HUD 共用）");
        }
    }

    private final Runnable recreateSessionRunnable = () -> {
        synchronized (sessionLock) {
            rebuildQueued = false;
        }
        createCameraPreviewSession();
    };

    private void voidSessionWork() {
        Handler handler = backgroundHandler;
        if (handler != null) {
            handler.removeCallbacks(recreateSessionRunnable);
        }
        synchronized (sessionLock) {
            isConfiguring = false;
            isSessionClosing = false;
            rebuildQueued = false;
            sessionGeneration++;
        }
    }

    public boolean stillCarries(ChannelRules.Out out) {
        if (out == null) {
            return false;
        }
        if (sessionSnapshot.carries(out)) {
            return true;
        }
        synchronized (outputLock) {
            return carried.containsKey(out);
        }
    }

    private void sessionGone() {
        sessionSnapshot = SessionOutputs.NONE;
        firstFrameAt = 0;
    }

    private void carry(Map<ChannelRules.Out, Surface> built) {
        synchronized (outputLock) {
            carried.clear();
            carried.putAll(built);
        }
        tidySurfaces();
    }

    private void forgetCarried() {
        synchronized (outputLock) {
            carried.clear();
        }
        tidySurfaces();
    }

    private void tidyLater() {
        Handler handler = backgroundHandler;
        if (handler == null || !handler.post(this::tidySurfaces)) {
            tidySurfaces();
        }
    }

    private void tidySurfaces() {
        synchronized (sessionLock) {
            if (isConfiguring || isSessionClosing) {
                return;
            }
        }
        List<Surface> unused = new ArrayList<>();
        synchronized (outputLock) {
            Iterator<Map.Entry<ChannelRules.Out, Surface>> it = owned.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ChannelRules.Out, Surface> entry = it.next();
                if (declaredFor(entry.getKey()) == null && !carried.containsKey(entry.getKey())) {
                    unused.add(entry.getValue());
                    it.remove();
                }
            }
        }
        for (Surface surface : unused) {
            releaseQuietly(surface);
        }
        if (!unused.isEmpty()) {
            AppLog.d(TAG, "Camera " + cameraId + " released " + unused.size() + " unused output surface(s)");
        }
    }

    private static void releaseQuietly(Surface surface) {
        try {
            surface.release();
        } catch (Exception ignored) {
        }
    }

    private void closeSessionForRebuild(CameraCaptureSession old, String why) {
        final int generation;
        synchronized (sessionLock) {
            isConfiguring = false;
            isSessionClosing = true;
            generation = sessionGeneration;
        }
        markInFlight();
        try {
            old.stopRepeating();
        } catch (Exception ignored) {
        }
        try {
            old.close();
            AppLog.d(TAG, "Camera " + cameraId + " closing session before rebuild (" + why + ")");
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " error closing old session: " + e.getMessage());
            synchronized (sessionLock) {
                isSessionClosing = false;
            }
            requestSessionRebuild("close-failed", REBUILD_AFTER_CLOSE_MS);
            return;
        }
        Handler handler = backgroundHandler;
        if (handler == null) {
            return;
        }
        handler.postDelayed(() -> {
            boolean stillClosing;
            synchronized (sessionLock) {
                stillClosing = isSessionClosing && generation == sessionGeneration;
                if (stillClosing) {
                    isSessionClosing = false;
                }
            }
            if (stillClosing) {
                AppLog.w(TAG, "Camera " + cameraId + " session close callback missing, rebuilding anyway");
                requestSessionRebuild("close-fallback", 0);
            }
        }, CLOSE_FALLBACK_MS);
    }

    private void requestSessionRebuild(String why, long delayMs) {
        Handler handler = backgroundHandler;
        if (handler == null || cameraDevice == null) {
            return;
        }
        handler.removeCallbacks(recreateSessionRunnable);
        synchronized (sessionLock) {
            rebuildQueued = true;
        }
        boolean posted = delayMs <= 0 ? handler.post(recreateSessionRunnable)
                : handler.postDelayed(recreateSessionRunnable, delayMs);
        if (!posted) {
            synchronized (sessionLock) {
                rebuildQueued = false;
            }
        }
        AppLog.d(TAG, "Camera " + cameraId + " session rebuild requested (" + why + ", " + delayMs + "ms)");
    }

    private final CameraCaptureSession.CaptureCallback activeCaptureCallback = new CameraCaptureSession.CaptureCallback() {
        @Override
        public void onCaptureStarted(@NonNull CameraCaptureSession session,
                                     @NonNull CaptureRequest request, long timestamp, long frameNumber) {
            if (session == captureSession) {
                counts.started();
            }
        }

        @Override
        public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                      @NonNull CaptureRequest request,
                                      @NonNull TotalCaptureResult result) {
            if (session == captureSession) {
                counts.completed();
            }
            captureBeat.beat(StallWatch.now());
            long previousCapture = lastCaptureUptimeMs;
            lastProgressUptimeMs = SystemClock.uptimeMillis();
            lastCaptureUptimeMs = lastProgressUptimeMs;
            if (previousCapture != 0 && lastCaptureUptimeMs - previousCapture >= NOTABLE_GAP_MS) {
                noteFrameGap(lastCaptureUptimeMs, lastCaptureUptimeMs - previousCapture);
            }
            if (firstFrameAt == 0 && session == captureSession) {
                firstFrameAt = lastCaptureUptimeMs;
                CameraCallback cb = callback;
                if (cb != null) {
                    cb.onFirstFrame(cameraId);
                }
            }
            frameCount++;
            long now = System.currentTimeMillis();
            lastFrameTimestampMs = now;
            fpsWindowFrameCount++;
            if (fpsWindowStartTime == 0) fpsWindowStartTime = now;
            long fpsElapsed = now - fpsWindowStartTime;
            if (fpsElapsed >= 1000) {
                currentFps = fpsWindowFrameCount * 1000f / fpsElapsed;
                fpsWindowFrameCount = 0;
                fpsWindowStartTime = now;
            }
            if (now - lastFrameLogTime >= FRAME_LOG_INTERVAL_MS) {
                long elapsed = now - lastFrameLogTime;
                float fps = frameCount * 1000f / elapsed;
                AppLog.d(TAG, "Camera " + cameraId + " FPS: " + String.format("%.1f", fps));
                frameCount = 0;
                lastFrameLogTime = now;
            }
        }

        @Override
        public void onCaptureFailed(@NonNull CameraCaptureSession session,
                                    @NonNull CaptureRequest request,
                                    @NonNull android.hardware.camera2.CaptureFailure failure) {
            StallWatch.captureFailed(cameraId, failure.getReason());
            failuresTotal.incrementAndGet();
            if (session == captureSession) {
                counts.failed(SystemClock.uptimeMillis(), failure.getReason(), failure.getFrameNumber());
            }
        }

        @Override
        public void onCaptureBufferLost(@NonNull CameraCaptureSession session,
                                        @NonNull CaptureRequest request,
                                        @NonNull Surface target, long frameNumber) {
            String which = describeTarget(target);
            StallWatch.bufferLost(cameraId, which);
            lostTotal.incrementAndGet();
            if (session == captureSession) {
                counts.lost(which);
            }
        }
    };

    private void prepareJpegReader(StreamConfigurationMap map) {
        closeJpegReader();
        if (jpegDropped) {
            AppLog.d(TAG, "Camera " + cameraId + " 拍照通道本次已被丢弃，不再重建");
            return;
        }
        if (!new AppConfig(context).isPhotoViaJpegEnabled()) {
            AppLog.d(TAG, "Camera " + cameraId + " 拍照仍走预览抓图（图片通道未开启）");
            return;
        }
        Size[] sizes = map.getOutputSizes(android.graphics.ImageFormat.JPEG);
        if (sizes == null || sizes.length == 0) {
            AppLog.w(TAG, "Camera " + cameraId + " 没有声明 JPEG 尺寸，拍照回退到预览抓图");
            return;
        }
        Size largest = sizes[0];
        for (Size size : sizes) {
            if ((long) size.getWidth() * size.getHeight()
                    > (long) largest.getWidth() * largest.getHeight()) {
                largest = size;
            }
        }
        String role = com.kooo.evcam.profile.ProfileSizes.roleForCameraKey(cameraPosition);
        Size configured = role == null ? null
                : com.kooo.evcam.profile.ProfileSizes.photo(context, role, previewSize);
        jpegSize = configured != null ? configured : largest;
        jpegReader = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(),
                android.graphics.ImageFormat.JPEG, 2);
        jpegReader.setOnImageAvailableListener(this::onJpegAvailable, backgroundHandler);
        AppLog.i(TAG, "Camera " + cameraId + " 拍照通道就绪: " + jpegSize
                + (configured != null ? "（配置指定）" : "（这一路的最大值）"));
    }

    private void onJpegAvailable(ImageReader reader) {
        JpegCallback callback = pendingJpeg;
        pendingJpeg = null;
        byte[] data = null;
        try (android.media.Image image = reader.acquireNextImage()) {
            if (image != null) {
                java.nio.ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                data = new byte[buffer.remaining()];
                buffer.get(data);
            }
        } catch (Exception e) {
            AppLog.w(TAG, "Camera " + cameraId + " 读取 JPEG 失败: " + e);
        }
        if (callback == null) {
            return;
        }
        if (data == null) {
            callback.onFailed("没有拿到图像数据");
        } else {
            callback.onJpeg(data);
        }
    }

    private boolean requestJpeg(JpegCallback callback) {
        ImageReader reader = jpegReader;
        CameraCaptureSession currentSession = captureSession;
        CameraDevice device = cameraDevice;
        Handler handler = backgroundHandler;
        if (reader == null || currentSession == null || device == null || handler == null) {
            return false;
        }
        pendingJpeg = callback;
        handler.post(() -> {
            if (stepInFlight() || captureSession != currentSession) {
                pendingJpeg = null;
                callback.onFailed("a channel step is in flight");
                return;
            }
            try {
                CaptureRequest.Builder builder = device.createCaptureRequest(
                        CameraDevice.TEMPLATE_STILL_CAPTURE);
                builder.addTarget(reader.getSurface());
                builder.set(CaptureRequest.JPEG_QUALITY, (byte) 95);
                currentSession.capture(builder.build(), null, handler);
            } catch (Exception e) {
                pendingJpeg = null;
                AppLog.w(TAG, "Camera " + cameraId + " 拍照请求失败: " + e);
                callback.onFailed("capture: " + e.getMessage());
            }
        });
        return true;
    }

    private void closeJpegReader() {
        if (jpegReader != null) {
            jpegReader.close();
            jpegReader = null;
        }
        jpegSize = null;
        pendingJpeg = null;
    }

    private Surface frameSinkSurface() {
        if (frameSink == null) {
            Size size = previewSize;
            Handler handler = backgroundHandler;
            if (size == null || handler == null) {
                return null;
            }
            try {
                frameSink = ImageReader.newInstance(size.getWidth(), size.getHeight(),
                        ImageFormat.PRIVATE, 2);
                frameSink.setOnImageAvailableListener(reader -> {
                    try {
                        Image image = reader.acquireLatestImage();
                        if (image != null) {
                            image.close();
                        }
                    } catch (Exception e) {
                        AppLog.d(TAG, "Camera " + cameraId + " frame sink: " + e.getMessage());
                    }
                }, handler);
            } catch (Exception e) {
                AppLog.w(TAG, "Camera " + cameraId + " 建不出不显示的出帧口: " + e);
                frameSink = null;
                return null;
            }
        }
        Surface surface = frameSink.getSurface();
        return surface != null && surface.isValid() ? surface : null;
    }

    private void closeFrameSink() {
        if (frameSink != null) {
            frameSink.close();
            frameSink = null;
        }
    }

    public void takePicture(String timestamp, PhotoDone done) {
        if (previewSize == null) {
            AppLog.e(TAG, "Camera " + cameraId + " preview size not available");
            done.onDone(null);
            return;
        }

        if (requestJpeg(new JpegCallback() {
            @Override
            public void onJpeg(byte[] data) {
                saveJpeg(data, timestamp, done);
            }

            @Override
            public void onFailed(String reason) {
                AppLog.w(TAG, "Camera " + cameraId + " 图片通道没出图（" + reason + "），改抓预览");
                grabPreview(timestamp, done);
            }
        })) {
            return;
        }
        grabPreview(timestamp, done);
    }

    private void saveJpeg(byte[] data, String timestamp, PhotoDone done) {
        Handler handler = backgroundHandler;
        if (handler == null) {
            done.onDone(null);
            return;
        }
        handler.post(() -> {
            android.graphics.Bitmap bitmap = null;
            try {
                bitmap = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bitmap == null) {
                    AppLog.e(TAG, "Camera " + cameraId + " JPEG 解不开，改抓预览");
                    grabPreview(timestamp, done);
                    return;
                }
                AppLog.d(TAG, "Camera " + cameraId + " 图片通道拍到 "
                        + bitmap.getWidth() + "x" + bitmap.getHeight());
                done.onDone(saveBitmapAsJPEG(bitmap, timestamp));
            } catch (Exception e) {
                AppLog.e(TAG, "Camera " + cameraId + " 保存 JPEG 失败", e);
                done.onDone(null);
            } finally {
                if (bitmap != null) {
                    bitmap.recycle();
                }
            }
        });
    }

    private void grabPreview(String timestamp, PhotoDone done) {
        Handler handler = backgroundHandler;
        TextureView view = textureView;
        Size size = previewSize;
        if (handler == null || view == null || !view.isAvailable() || size == null) {
            AppLog.w(TAG, "Camera " + cameraId + " 没有预览画面可抓，这一路没拍成");
            done.onDone(null);
            return;
        }
        handler.post(() -> {
            try {
                android.graphics.Bitmap bitmap = view.getBitmap(size.getWidth(), size.getHeight());
                if (bitmap == null) {
                    AppLog.e(TAG, "Camera " + cameraId + " failed to get bitmap from TextureView");
                    done.onDone(null);
                    return;
                }
                bitmap = toNormalView(bitmap);
                AppLog.d(TAG, "Camera " + cameraId + " picture captured ("
                        + bitmap.getWidth() + "x" + bitmap.getHeight() + ")");
                File saved = saveBitmapAsJPEG(bitmap, timestamp);
                bitmap.recycle();
                done.onDone(saved);
            } catch (Exception e) {
                AppLog.e(TAG, "Camera " + cameraId + " error capturing picture", e);
                done.onDone(null);
            }
        });
    }

    private File saveBitmapAsJPEG(android.graphics.Bitmap bitmap, String timestamp) {
        boolean saved = false;
        File photoDir = StorageHelper.getPhotoDir(context);
        if (photoDir == null) {
            AppLog.w(TAG, "Camera " + cameraId + " 没有地方存照片（没有 U 盘），这一路没存");
            return null;
        }
        if (!photoDir.exists()) {
            photoDir.mkdirs();
        }

        long availableSpace = StorageHelper.getAvailableSpace(photoDir);
        if (availableSpace >= 0 && availableSpace < 5 * 1024 * 1024) {
            AppLog.w(TAG, "Camera " + cameraId + " 存储空间不足，剩余: " + StorageHelper.formatSize(availableSpace));
        }

        String position = (cameraPosition != null) ? cameraPosition : cameraId;
        File photoFile = new File(photoDir,
                timestamp + "_" + CameraSlots.suffixFor(position) + ".jpg");

        AppConfig appConfig = new AppConfig(context);

        if (appConfig.isRawFrameDumpEnabled()) {
            com.kooo.evcam.zeekr.RawFrameDump.save(
                    context, bitmap, photoDir, timestamp, cameraId, position);
        }

        android.graphics.Bitmap sourceBitmap = bitmap;
        android.graphics.Bitmap gridBitmap = null;
        if (com.kooo.evcam.profile.RecordSpecs.storedAsGrid(context, cameraPosition)) {
            gridBitmap = com.kooo.evcam.zeekr.CompositeBitmapComposer.toGrid(
                    cameraId, bitmap, null);
            if (gridBitmap != bitmap) {
                sourceBitmap = gridBitmap;
            } else {
                gridBitmap = null;
            }
        }

        android.graphics.Bitmap finalBitmap =
                addWatermark(sourceBitmap, timestamp, appConfig.isTimestampWatermarkEnabled());

        FileOutputStream output = null;
        try {
            output = new FileOutputStream(photoFile);
            finalBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, output);
            output.flush();
            output.close();
            output = null;
            saved = true;
            writeExif(photoFile, timestamp, finalBitmap.getWidth(), finalBitmap.getHeight());
            AppLog.i(TAG, "Photo saved: " + photoFile.getAbsolutePath());
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().contains("ENOSPC")) {
                AppLog.e(TAG, "Camera " + cameraId + " 保存照片失败：存储空间已满");
            } else {
                AppLog.e(TAG, "Failed to save photo", e);
            }
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (IOException e) {
                    if (e.getMessage() != null && e.getMessage().contains("ENOSPC")) {
                        AppLog.w(TAG, "Camera " + cameraId + " 存储空间已满，请清理存储");
                    } else {
                        AppLog.e(TAG, "Failed to close output stream", e);
                    }
                }
            }
            if (finalBitmap != bitmap && finalBitmap != gridBitmap && finalBitmap != null) {
                finalBitmap.recycle();
            }
            if (gridBitmap != null && !gridBitmap.isRecycled()) {
                gridBitmap.recycle();
            }
        }
        return saved ? photoFile : null;
    }

    private void writeExif(File file, String timestamp, int width, int height) {
        try {
            android.media.ExifInterface exif =
                    new android.media.ExifInterface(file.getAbsolutePath());

            String when;
            try {
                java.util.Date date = SharedSegmentName.parseTime(timestamp);
                when = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(date);
            } catch (Exception e) {
                when = new SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                        .format(new java.util.Date());
            }
            exif.setAttribute(android.media.ExifInterface.TAG_DATETIME, when);
            exif.setAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL, when);
            exif.setAttribute(android.media.ExifInterface.TAG_DATETIME_DIGITIZED, when);

            exif.setAttribute(android.media.ExifInterface.TAG_MAKE, android.os.Build.MANUFACTURER);
            exif.setAttribute(android.media.ExifInterface.TAG_MODEL, android.os.Build.MODEL);
            exif.setAttribute(android.media.ExifInterface.TAG_IMAGE_WIDTH, String.valueOf(width));
            exif.setAttribute(android.media.ExifInterface.TAG_IMAGE_LENGTH, String.valueOf(height));

            String version = "";
            try {
                version = context.getPackageManager()
                        .getPackageInfo(context.getPackageName(), 0).versionName;
            } catch (Exception ignored) {
            }
            exif.setAttribute(android.media.ExifInterface.TAG_SOFTWARE,
                    context.getString(com.kooo.evcam.R.string.app_name)
                            + (version.isEmpty() ? "" : " " + version));
            exif.setAttribute(android.media.ExifInterface.TAG_USER_COMMENT,
                    "camera=" + cameraId + " position=" + cameraPosition);
            exif.saveAttributes();
        } catch (Exception e) {
            AppLog.w(TAG, "Camera " + cameraId + " 写 EXIF 失败（照片已保存）: " + e);
        }
    }

    private android.graphics.Bitmap addWatermark(
            android.graphics.Bitmap originalBitmap, String timestamp, boolean withTime) {
        android.graphics.Bitmap mutableBitmap = null;
        try {
            java.util.List<String> lines = WatermarkText.photoLines(
                    buildPhotoBrandLine(), readableTime(timestamp),
                    originalBitmap.getWidth(), originalBitmap.getHeight(), withTime);
            if (lines.isEmpty()) {
                return originalBitmap;
            }

            mutableBitmap = originalBitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
            android.graphics.Canvas canvas = new android.graphics.Canvas(mutableBitmap);

            float textSize = mutableBitmap.getWidth() * 0.03f;
            textSize = Math.max(16f, Math.min(48f, textSize));

            android.graphics.Paint shadowPaint = new android.graphics.Paint();
            shadowPaint.setColor(android.graphics.Color.BLACK);
            shadowPaint.setTextSize(textSize);
            shadowPaint.setAntiAlias(true);
            shadowPaint.setTypeface(android.graphics.Typeface.MONOSPACE);

            android.graphics.Paint textPaint = new android.graphics.Paint();
            textPaint.setColor(android.graphics.Color.WHITE);
            textPaint.setTextSize(textSize);
            textPaint.setAntiAlias(true);
            textPaint.setTypeface(android.graphics.Typeface.MONOSPACE);

            float x = textSize * 0.5f;
            float y = textSize * 1.2f;
            for (String line : lines) {
                canvas.drawText(line, x + 2, y + 2, shadowPaint);
                canvas.drawText(line, x, y, textPaint);
                y += textSize * 1.25f;
            }

            AppLog.d(TAG, "Camera " + cameraId + " 照片角标: " + lines);
            return mutableBitmap;

        } catch (Exception | OutOfMemoryError e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to add watermark", e);
            if (mutableBitmap != null && mutableBitmap != originalBitmap) {
                mutableBitmap.recycle();
            }
            return originalBitmap;
        }
    }

    private String buildPhotoBrandLine() {
        String version = "";
        try {
            version = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            AppLog.w(TAG, "读取版本号失败: " + e);
        }
        return WatermarkText.brandLine(
                context.getString(com.kooo.evcam.R.string.app_name),
                version, new AppConfig(context).getLicensePlate());
    }

    private static String readableTime(String timestamp) {
        try {
            java.text.SimpleDateFormat out =
                    new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            return out.format(SharedSegmentName.parseTime(timestamp));
        } catch (Exception e) {
            return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",
                    Locale.US).format(new java.util.Date());
        }
    }

    public void closeCamera(String why) {
        final Round r;
        final boolean accepted;
        final CameraCaptureSession session;
        final CameraDevice device;
        final long requestedAt = SystemClock.elapsedRealtime();
        synchronized (deviceLock) {
            r = round;
            accepted = r != null && r.state.closeRequested(now());
            deviceLost = false;
            voidSessionWork();

            session = captureSession;
            captureSession = null;
            device = cameraDevice;
            cameraDevice = null;
            requested.set(Collections.emptySet());
            sessionGone();

            round = null;
            backgroundThread = null;
            backgroundHandler = null;
            if (accepted) {
                r.closeWhy = why;
                r.closeRequestedAt = requestedAt;
                r.closeCounts = device == null ? null : counts.snapshot();
            }
        }

        if (!accepted) {
            closeJpegReader();
            closeFrameSink();
            forgetCarried();
            AppLog.d(TAG, "Camera " + cameraId + " closed (was not open)");
            if (callback != null) {
                callback.onCameraClosed(cameraId);
            }
            return;
        }

        markInFlight();
        final String watchName = "Camera-" + cameraId + " closing";
        StallWatch.unwatchLooper(r.watchName, r.handler);
        r.watchName = watchName;
        StallWatch.watchLooper(watchName, r.handler);
        Runnable job = () -> closeJob(r, session, device, why, requestedAt);
        if (!r.handler.post(job)) {
            new Thread(job, watchName + " fallback").start();
        }
    }

    private void closeJob(Round r, CameraCaptureSession session, CameraDevice device, String why, long requestedAt) {
        closeSessionQuietly(session);
        closeDeviceTimed(device, why);
        closeJpegReader();
        closeFrameSink();
        forgetCarried();
        if (device != null) {
            StepLog.deviceClosed(cameraId, SystemClock.elapsedRealtime() - requestedAt, why);
        }
        boolean ended;
        synchronized (deviceLock) {
            if (device != null) {
                r.state.closed(device, now());
                r.closedDevice = true;
            }
            r.state.closeDone(now());
            ended = takeEnd(r);
            if (!ended) {
                r.closedOwed = true;
            }
        }
        lastProgressUptimeMs = SystemClock.uptimeMillis();
        if (ended) {
            finishRound(r, true);
        } else {
            AppLog.i(TAG, "Camera " + cameraId + " close job done, round " + r.state.number + " ends when its open answers ("
                    + r.state.status().kinds() + ")");
        }
    }

    private boolean takeEnd(Round r) {
        if (!r.state.takeEnd()) {
            return false;
        }
        if (round == r) {
            backgroundThread = null;
            backgroundHandler = null;
        }
        mainHandler().post(() -> roundEnded(r));
        return true;
    }

    private void roundEnded(Round r) {
        ROUNDS.end(r.state, now());
        synchronized (deviceLock) {
            if (round == r) {
                round = null;
            }
        }
        ChannelScheduler.wakeAll();
    }

    private void finishRound(Round r, boolean closedOwed) {
        StallWatch.unwatchLooper(r.watchName, r.handler);
        r.thread.quitSafely();
        AppLog.d(TAG, "Camera " + cameraId + " round " + r.state.number + " ended");
        if (r.lossOwed && callback != null) {
            callback.onLossClosed(cameraId, r.lossCode, r.lostAt, r.lossCloseMs);
        }
        if (closedOwed) {
            reportClosed(r);
        }
    }

    private void reportClosed(Round r) {
        long ms = SystemClock.elapsedRealtime() - r.closeRequestedAt;
        if (r.closedDevice) {
            AppLog.d(TAG, "Camera " + cameraId + " closed in " + ms + "ms");
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + who() + " 已关（"
                    + r.closeWhy + "，" + ms + "ms" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff() + "）");
            noteClosedWithoutFrames(r.closeCounts, r.closeWhy, ms);
        } else {
            AppLog.d(TAG, "Camera " + cameraId + " close done in " + ms + "ms without a device to close (" + r.closeWhy + ")");
        }
        if (callback != null) {
            callback.onCameraClosed(cameraId);
        }
    }

    private void abandonOpen(Round r) {
        boolean ended;
        boolean owed;
        synchronized (deviceLock) {
            r.state.noCall(now());
            ended = takeEnd(r);
            owed = ended && r.closedOwed;
        }
        if (ended) {
            finishRound(r, owed);
        }
    }

    private boolean isStale() {
        Handler current = backgroundHandler;
        return current == null || current.getLooper() != android.os.Looper.myLooper();
    }

    private void closeSessionQuietly(CameraCaptureSession session) {
        if (session == null) {
            return;
        }
        try {
            session.close();
        } catch (Exception e) {
            AppLog.d(TAG, "Camera " + cameraId + " ignored exception while closing session: " + e.getMessage());
        }
    }

    private static long now() {
        return SystemClock.uptimeMillis();
    }

    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler handler = mainHandler;
        if (handler == null) {
            synchronized (SingleCamera.class) {
                handler = mainHandler;
                if (handler == null) {
                    handler = new Handler(android.os.Looper.getMainLooper());
                    mainHandler = handler;
                }
            }
        }
        return handler;
    }


    private void failOpen(Round r, CameraTaken.Reason reason, boolean lost, int uiError, String errorName) {
        boolean current;
        boolean ended;
        boolean owed;
        synchronized (deviceLock) {
            current = round == r;
            r.state.noCall(now());
            if (current) {
                if (lost) {
                    deviceLost = true;
                }
                if (errorName != null) {
                    lastErrorName = errorName;
                }
            }
            ended = takeEnd(r);
            owed = ended && r.closedOwed;
        }
        if (ended) {
            finishRound(r, owed);
        }
        if (current) {
            if (uiError != 0 && callback != null) {
                callback.onCameraError(cameraId, uiError);
            }
            reportOpenFailed(reason);
        }
    }

    public void setImageAdjustEnabled(boolean enabled) {
        this.imageAdjustEnabled = enabled;
        AppLog.d(TAG, "Camera " + cameraId + " image adjust: " + (enabled ? "ENABLED" : "DISABLED"));
    }
    
    private void applyImageAdjustParamsFromConfig(CaptureRequest.Builder requestBuilder) {
        try {
            AppConfig appConfig = new AppConfig(context);
            
            int exposureComp = appConfig.getExposureCompensation();
            if (exposureComp != 0) {
                Range<Integer> range = getExposureCompensationRange();
                if (range != null) {
                    int clampedValue = Math.max(range.getLower(), Math.min(exposureComp, range.getUpper()));
                    requestBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, clampedValue);
                    AppLog.d(TAG, "Camera " + cameraId + " applied exposure compensation: " + clampedValue);
                }
            }
            
            int awbMode = appConfig.getAwbMode();
            if (awbMode >= 0) {
                int[] supportedModes = getSupportedAwbModes();
                if (supportedModes != null && isModeSupported(supportedModes, awbMode)) {
                    requestBuilder.set(CaptureRequest.CONTROL_AWB_MODE, awbMode);
                    AppLog.d(TAG, "Camera " + cameraId + " applied AWB mode: " + awbMode);
                }
            }
            
            int tonemapMode = appConfig.getTonemapMode();
            if (tonemapMode >= 0) {
                int[] supportedModes = getSupportedTonemapModes();
                if (supportedModes != null && isModeSupported(supportedModes, tonemapMode)) {
                    requestBuilder.set(CaptureRequest.TONEMAP_MODE, tonemapMode);
                    AppLog.d(TAG, "Camera " + cameraId + " applied tonemap mode: " + tonemapMode);
                }
            }
            
            int edgeMode = appConfig.getEdgeMode();
            if (edgeMode >= 0) {
                int[] supportedModes = getSupportedEdgeModes();
                if (supportedModes != null && isModeSupported(supportedModes, edgeMode)) {
                    requestBuilder.set(CaptureRequest.EDGE_MODE, edgeMode);
                    AppLog.d(TAG, "Camera " + cameraId + " applied edge mode: " + edgeMode);
                }
            }
            
            int noiseReductionMode = appConfig.getNoiseReductionMode();
            if (noiseReductionMode >= 0) {
                int[] supportedModes = getSupportedNoiseReductionModes();
                if (supportedModes != null && isModeSupported(supportedModes, noiseReductionMode)) {
                    requestBuilder.set(CaptureRequest.NOISE_REDUCTION_MODE, noiseReductionMode);
                    AppLog.d(TAG, "Camera " + cameraId + " applied noise reduction mode: " + noiseReductionMode);
                }
            }
            
            int effectMode = appConfig.getEffectMode();
            if (effectMode >= 0) {
                int[] supportedModes = getSupportedEffectModes();
                if (supportedModes != null && isModeSupported(supportedModes, effectMode)) {
                    requestBuilder.set(CaptureRequest.CONTROL_EFFECT_MODE, effectMode);
                    AppLog.d(TAG, "Camera " + cameraId + " applied effect mode: " + effectMode);
                }
            }
            
            AppLog.d(TAG, "Camera " + cameraId + " image adjust params applied from config");
            
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to apply image adjust params from config", e);
        }
    }
    
    public Range<Integer> getExposureCompensationRange() {
        try {
            CameraCharacteristics chars = getCameraCharacteristics();
            if (chars != null) {
                return chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get exposure compensation range", e);
        }
        return null;
    }
    
    public int[] getSupportedAwbModes() {
        try {
            CameraCharacteristics chars = getCameraCharacteristics();
            if (chars != null) {
                return chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get supported AWB modes", e);
        }
        return null;
    }
    
    public int[] getSupportedTonemapModes() {
        try {
            CameraCharacteristics chars = getCameraCharacteristics();
            if (chars != null) {
                return chars.get(CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get supported tonemap modes", e);
        }
        return null;
    }
    
    public int[] getSupportedEdgeModes() {
        try {
            CameraCharacteristics chars = getCameraCharacteristics();
            if (chars != null) {
                return chars.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get supported edge modes", e);
        }
        return null;
    }
    
    public int[] getSupportedNoiseReductionModes() {
        try {
            CameraCharacteristics chars = getCameraCharacteristics();
            if (chars != null) {
                return chars.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get supported noise reduction modes", e);
        }
        return null;
    }
    
    public int[] getSupportedEffectModes() {
        try {
            CameraCharacteristics chars = getCameraCharacteristics();
            if (chars != null) {
                return chars.get(CameraCharacteristics.CONTROL_AVAILABLE_EFFECTS);
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get supported effect modes", e);
        }
        return null;
    }
    
    private boolean sourceMirrored() {
        if (sourceMirrored != null) {
            return sourceMirrored;
        }
        CameraCharacteristics chars = getCameraCharacteristics();
        if (chars == null) {
            return false;
        }
        Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
        sourceMirrored = facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT;
        AppLog.i(TAG, "Camera " + cameraId + " LENS_FACING=" + facing + (sourceMirrored
                ? "：前置，系统会把预览左右翻一次，显示前先翻回正常视角" : ""));
        return sourceMirrored;
    }

    private android.graphics.Bitmap toNormalView(android.graphics.Bitmap bitmap) {
        if (!sourceMirrored()) {
            return bitmap;
        }
        android.graphics.Matrix flip = new android.graphics.Matrix();
        flip.setScale(-1f, 1f);
        android.graphics.Bitmap normal = android.graphics.Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), flip, true);
        if (normal != bitmap) {
            bitmap.recycle();
        }
        AppLog.i(TAG, "Camera " + cameraId + " 预览抓图：前置相机，翻回正常视角再存");
        return normal;
    }

    private CameraCharacteristics getCameraCharacteristics() {
        if (cameraCharacteristics != null) {
            return cameraCharacteristics;
        }
        CameraCharacteristics cached = CameraCapabilities.characteristics(cameraId);
        if (cached != null) {
            cameraCharacteristics = cached;
            return cached;
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            AppLog.w(TAG, "Camera " + cameraId + " characteristics not cached yet, not asking the camera service on the main thread");
            return null;
        }
        try {
            cameraCharacteristics = cameraManager.getCameraCharacteristics(cameraId);
            CameraCapabilities.record(cameraId, cameraCharacteristics);
            return cameraCharacteristics;
        } catch (CameraAccessException e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to get characteristics", e);
            return null;
        }
    }
    
    public boolean updateImageAdjustParams(int exposureCompensation, int awbMode, int tonemapMode,
                                           int edgeMode, int noiseReductionMode, int effectMode) {
        if (!imageAdjustEnabled) {
            AppLog.d(TAG, "Camera " + cameraId + " image adjust not enabled, skip update");
            return false;
        }
        latestAdjust = new int[]{exposureCompensation, awbMode, tonemapMode, edgeMode, noiseReductionMode, effectMode};
        Handler handler = backgroundHandler;
        if (cameraDevice == null || captureSession == null || currentRequestBuilder == null || handler == null) {
            AppLog.w(TAG, "Camera " + cameraId + " not ready for image adjust update");
            return false;
        }
        handler.post(() -> applyImageAdjustParamsNow(exposureCompensation, awbMode, tonemapMode,
                edgeMode, noiseReductionMode, effectMode));
        return true;
    }

    private boolean applyImageAdjustParamsNow(int exposureCompensation, int awbMode, int tonemapMode,
                                              int edgeMode, int noiseReductionMode, int effectMode) {
        if (cameraDevice == null || captureSession == null || currentRequestBuilder == null) {
            return false;
        }
        if (stepInFlight()) {
            AppLog.d(TAG, "Camera " + cameraId + " image adjust deferred: a step is in flight, the next session carries it");
            return false;
        }
        try {
            putAdjustParams(currentRequestBuilder, exposureCompensation, awbMode, tonemapMode,
                    edgeMode, noiseReductionMode, effectMode);

            captureSession.setRepeatingRequest(currentRequestBuilder.build(), activeCaptureCallback, backgroundHandler);
            AppLog.d(TAG, "Camera " + cameraId + " image adjust params updated successfully");
            return true;

        } catch (CameraAccessException e) {
            AppLog.e(TAG, "Camera " + cameraId + " failed to update image adjust params", e);
            return false;
        } catch (IllegalStateException e) {
            AppLog.e(TAG, "Camera " + cameraId + " session invalid during image adjust update", e);
            return false;
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " unexpected error during image adjust update", e);
            return false;
        }
    }

    private void overlayLatestAdjust(CaptureRequest.Builder builder) {
        int[] params = latestAdjust;
        if (!imageAdjustEnabled || params == null) {
            return;
        }
        try {
            putAdjustParams(builder, params[0], params[1], params[2], params[3], params[4], params[5]);
        } catch (Exception e) {
            AppLog.w(TAG, "Camera " + cameraId + " 带上最新的画面调节参数失败: " + e);
        }
    }

    private void putAdjustParams(CaptureRequest.Builder builder, int exposureCompensation, int awbMode,
                                 int tonemapMode, int edgeMode, int noiseReductionMode, int effectMode) {
        if (exposureCompensation != Integer.MIN_VALUE) {
            Range<Integer> range = getExposureCompensationRange();
            if (range != null) {
                int clampedValue = Math.max(range.getLower(), Math.min(exposureCompensation, range.getUpper()));
                builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, clampedValue);
                AppLog.d(TAG, "Camera " + cameraId + " set exposure compensation: " + clampedValue + " (range: " + range + ")");
            }
        }

        if (awbMode >= 0) {
            int[] supportedModes = getSupportedAwbModes();
            if (supportedModes != null && isModeSupported(supportedModes, awbMode)) {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, awbMode);
                AppLog.d(TAG, "Camera " + cameraId + " set AWB mode: " + awbMode);
            } else {
                AppLog.w(TAG, "Camera " + cameraId + " AWB mode " + awbMode + " not supported");
            }
        }

        if (tonemapMode >= 0) {
            int[] supportedModes = getSupportedTonemapModes();
            if (supportedModes != null && isModeSupported(supportedModes, tonemapMode)) {
                builder.set(CaptureRequest.TONEMAP_MODE, tonemapMode);
                AppLog.d(TAG, "Camera " + cameraId + " set tonemap mode: " + tonemapMode);
            } else {
                AppLog.w(TAG, "Camera " + cameraId + " tonemap mode " + tonemapMode + " not supported");
            }
        }

        if (edgeMode >= 0) {
            int[] supportedModes = getSupportedEdgeModes();
            if (supportedModes != null && isModeSupported(supportedModes, edgeMode)) {
                builder.set(CaptureRequest.EDGE_MODE, edgeMode);
                AppLog.d(TAG, "Camera " + cameraId + " set edge mode: " + edgeMode);
            } else {
                AppLog.w(TAG, "Camera " + cameraId + " edge mode " + edgeMode + " not supported");
            }
        }

        if (noiseReductionMode >= 0) {
            int[] supportedModes = getSupportedNoiseReductionModes();
            if (supportedModes != null && isModeSupported(supportedModes, noiseReductionMode)) {
                builder.set(CaptureRequest.NOISE_REDUCTION_MODE, noiseReductionMode);
                AppLog.d(TAG, "Camera " + cameraId + " set noise reduction mode: " + noiseReductionMode);
            } else {
                AppLog.w(TAG, "Camera " + cameraId + " noise reduction mode " + noiseReductionMode + " not supported");
            }
        }

        if (effectMode >= 0) {
            int[] supportedModes = getSupportedEffectModes();
            if (supportedModes != null && isModeSupported(supportedModes, effectMode)) {
                builder.set(CaptureRequest.CONTROL_EFFECT_MODE, effectMode);
                AppLog.d(TAG, "Camera " + cameraId + " set effect mode: " + effectMode);
            } else {
                AppLog.w(TAG, "Camera " + cameraId + " effect mode " + effectMode + " not supported");
            }
        }
    }
    
    private boolean isModeSupported(int[] supportedModes, int mode) {
        if (supportedModes == null) {
            return false;
        }
        for (int supported : supportedModes) {
            if (supported == mode) {
                return true;
            }
        }
        return false;
    }
}
