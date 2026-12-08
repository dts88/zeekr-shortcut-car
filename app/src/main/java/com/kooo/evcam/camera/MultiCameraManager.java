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
import com.kooo.evcam.profile.RecordSpecs;
import com.kooo.evcam.profile.StreamSpec;
import com.kooo.evcam.StorageHelper;
import android.content.Context;
import android.os.Environment;
import android.util.Log;
import android.util.Size;
import android.view.TextureView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MultiCameraManager {
    private static final String TAG = "MultiCameraManager";

    private static final int DEFAULT_MAX_OPEN_CAMERAS = 4;

    private final Context context;
    private final Map<String, SingleCamera> cameras = new LinkedHashMap<>();
    private final List<String> activeCameraKeys = new ArrayList<>();
    private Set<String> enabledLanes;
    private int maxOpenCameras = DEFAULT_MAX_OPEN_CAMERAS;
    private volatile boolean released;
    private volatile boolean camerasBuilt;

    private boolean isRecording = false;
    private boolean useCodecRecording = false;

    public static final long TIMESTAMP_CACHE_DURATION_MS = SharedSegmentName.SHARE_MS;
    private final SharedSegmentName sharedName = new SharedSegmentName();

    private StatusCallback statusCallback;
    private PreviewSizeCallback previewSizeCallback;
    private android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    private final android.os.Handler channelHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final ChannelScheduler.Pipeline channel;
    private final ChannelSide channelSide = new ChannelSide();
    private final com.kooo.evcam.screen.ScreenState.Listener screenWake =
            new com.kooo.evcam.screen.ScreenState.Listener() {
                @Override
                public void onScreenOff() {
                    newDarkPeriod();
                }

                @Override
                public void onScreenOn() {
                    boolean countedDark = channelCountedDark();
                    awaitingCabinRelease = false;
                    if (countedDark) {
                        liftRefusals("亮屏了", null);
                    }
                }
            };
    private PipelineCallback pipelineCallback;

    private volatile long cabinsReleasedAt;
    private volatile boolean cabinsOpenAtDark;
    private boolean awaitingCabinRelease;

    private volatile int recordGeneration;
    private final java.util.concurrent.ThreadPoolExecutor teardown = new java.util.concurrent.ThreadPoolExecutor(
            0, 1, 5, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(),
            runnable -> new Thread(runnable, "StopRecording"));

    private final RecordingLanes lanes = new RecordingLanes();
    private final Map<String, LanePlan> recordingPlan = new LinkedHashMap<>();
    private final Map<String, Size> recordSources = new HashMap<>();
    private final Map<String, Slot> slots = new HashMap<>();
    private volatile int darkFps;
    private final Map<String, Integer> building = new HashMap<>();
    private int buildSerial;
    private final Set<String> unrecordable = new HashSet<>();
    private final RecordRetries retries;
    private final Set<Slot> retiring = new HashSet<>();
    private File recordDir;
    private final Map<String, LaneTrip> trips = new HashMap<>();
    private RecordingLanes.Summary summary = RecordingLanes.Summary.NONE;
    private long noneLiveSince;
    private boolean startReported;
    private LaneListener laneListener;
    private final java.util.concurrent.ThreadPoolExecutor lanePrep = new java.util.concurrent.ThreadPoolExecutor(
            0, 1, 5, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(),
            runnable -> new Thread(runnable, "LanePrep"));
    private final android.os.Handler laneHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean releasing;
    private boolean leftoversDue;
    private final Map<String, VideoRecorder> videoRecorders = new HashMap<>();
    private final Map<String, MediaSlot> mediaSlots = new HashMap<>();

    private static final class LanePlan {
        final StreamSpec spec;
        final boolean infoBar;
        final String brandLine;
        final boolean forceH264;
        final boolean watermark;
        final boolean watermarkSpec;
        final String audio;

        LanePlan(StreamSpec spec, boolean infoBar, String brandLine, boolean forceH264,
                 boolean watermark, boolean watermarkSpec, String audio) {
            this.spec = spec;
            this.infoBar = infoBar;
            this.brandLine = brandLine;
            this.forceH264 = forceH264;
            this.watermark = watermark;
            this.watermarkSpec = watermarkSpec;
            this.audio = audio;
        }

        boolean sameAs(LanePlan other) {
            return other != null && spec.toMap().equals(other.spec.toMap()) && infoBar == other.infoBar
                    && brandLine.equals(other.brandLine) && forceH264 == other.forceH264
                    && watermark == other.watermark && watermarkSpec == other.watermarkSpec
                    && java.util.Objects.equals(audio, other.audio);
        }
    }

    private enum SlotPhase {
        PREPARED,
        PARKED,
        REARMING,
        RUNNING,
        STOPPING
    }

    private static final class RunTag {
        final String key;
        volatile int gen = -1;
        volatile int token;

        RunTag(String key) {
            this.key = key;
        }
    }

    private static final class Slot {
        final String key;
        final SingleCamera camera;
        final CodecVideoRecorder recorder;
        final RunTag tag;
        final LanePlan plan;
        final Size source;
        final android.graphics.SurfaceTexture texture;
        final android.view.Surface surface;
        final ChannelRules.Out out;
        SlotPhase phase = SlotPhase.PREPARED;
        long parkedAt;
        int reuseNotedGen = -1;
        String suspectWhy;
        boolean retired;
        String retiredWhy = "";
        boolean handedOver;
        boolean released;

        Slot(String key, SingleCamera camera, CodecVideoRecorder recorder, RunTag tag, LanePlan plan, Size source,
             android.graphics.SurfaceTexture texture, android.view.Surface surface) {
            this.key = key;
            this.camera = camera;
            this.recorder = recorder;
            this.tag = tag;
            this.plan = plan;
            this.source = source;
            this.texture = texture;
            this.surface = surface;
            this.out = new ChannelRules.Out(ChannelRules.Kind.RECORD, texture);
        }

        boolean idle() {
            return phase == SlotPhase.PREPARED || phase == SlotPhase.PARKED;
        }
    }

    private enum MediaPhase {
        PREPARING,
        READY,
        STARTING,
        RUNNING,
        STOPPING
    }

    private static final class MediaSlot {
        final String key;
        final SingleCamera camera;
        final VideoRecorder recorder;
        final RunTag tag;
        MediaPhase phase = MediaPhase.PREPARING;
        android.view.Surface surface;
        ChannelRules.Out out;
        String file;
        long preparedAt;
        boolean nextPending;
        boolean retired;

        MediaSlot(String key, SingleCamera camera, VideoRecorder recorder) {
            this.key = key;
            this.camera = camera;
            this.recorder = recorder;
            this.tag = new RunTag(key);
        }
    }

    private static final class LaneTrip {
        int joins;
        int leaves;
        long leftAt;
        long startedAt;
    }

    private static final class LaneChange {
        final long startedAt = android.os.SystemClock.uptimeMillis();
        final Map<String, Integer> generations;
        final String why;

        LaneChange(Map<String, Integer> generations, String why) {
            this.generations = generations;
            this.why = why;
        }
    }

    public interface LaneListener {
        void onLanesChanged();
    }

    public static final String STATUS_OPENED = "opened";
    public static final String STATUS_PREVIEW_STARTED = "preview_started";
    public static final String STATUS_CLOSED = "closed";
    public static final String STATUS_ERROR_PREFIX = "error:";

    public interface StatusCallback {
        void onCameraStatusUpdate(String cameraId, String status);
    }

    public interface PreviewSizeCallback {
        void onPreviewSizeChosen(String cameraKey, String cameraId, Size previewSize);
    }
    
    public interface SegmentSwitchCallback {
        void onSegmentSwitch(int newSegmentIndex);
    }

    public interface StorageFullCallback {
        void onStorageFull(StoragePlan.Decision decision);
    }

    public interface CorruptedFilesCallback {
        void onCorruptedFilesDeleted(List<String> deletedFiles);
    }

    public interface PipelineCallback {
        void onPipelineStarted(Set<String> active, Set<String> failed);

        void onPipelineStartFailed(String why);

        void onPipelineStopped();
    }

    public interface FirstDataWrittenCallback {
        void onFirstDataWritten();
    }

    public MultiCameraManager(Context context) {
        this.context = context;
        retries = CameraKeeper.get(context).recordRetries(this::retryLane);
        ChannelFacts.install(context);
        channel = ChannelScheduler.app().register(channelSide, new LaneSide());
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            com.kooo.evcam.screen.ScreenState.addListener(screenWake);
        } else {
            mainHandler.post(() -> com.kooo.evcam.screen.ScreenState.addListener(screenWake));
        }
    }

    private String laneName(String key) {
        SingleCamera camera = cameras.get(key);
        return (camera == null ? "?" : camera.getCameraId()) + "（" + roleName(key) + "）";
    }

    private String keyOf(String cameraId) {
        for (Map.Entry<String, SingleCamera> entry : cameras.entrySet()) {
            if (entry.getValue().getCameraId().equals(cameraId)) {
                return entry.getKey();
            }
        }
        return null;
    }

    static String seconds(long ms) {
        return String.format(java.util.Locale.US, "%.1f 秒", ms / 1000f);
    }

    static String moveText(ChannelRules.Move move) {
        switch (move) {
            case OPEN:
                return "开到一半";
            case APPLY:
                return "改输出到一半";
            case RESCUE:
                return "救到一半";
            case CLOSE:
                return "正在关";
            default:
                return "在途";
        }
    }

    private static String duration(long ms) {
        if (ms < 60_000L) {
            return seconds(Math.max(0, ms));
        }
        long s = ms / 1000;
        return (s / 60) + " 分 " + (s % 60) + " 秒";
    }

    private static String timeText(long ms) {
        long s = Math.max(0, ms) / 1000;
        if (s < 60) {
            return s + " 秒";
        }
        if (s < 3600) {
            return (s / 60) + " 分 " + (s % 60) + " 秒";
        }
        return (s / 3600) + " 小时 " + (s % 3600 / 60) + " 分";
    }

    private static String roles(List<String> keys) {
        List<String> names = new ArrayList<>();
        for (String key : keys) {
            names.add(roleName(key));
        }
        return String.join("、", names);
    }

    private final VideoRecorder.SegmentTimestampProvider segmentTimestampProvider = () -> {
        SharedSegmentName.Name name = sharedName.next(android.os.SystemClock.elapsedRealtime(), System.currentTimeMillis());
        if (name.fresh) {
            AppLog.d(TAG, "New shared segment name " + name.text + " (segment " + name.count + ")");
            final int count = name.count;
            mainHandler.post(() -> onSharedNameMinted(count));
        } else {
            AppLog.d(TAG, "Using shared segment name " + name.text);
        }
        return name.text;
    };

    private void onSharedNameMinted(int count) {
        alignJoinedLanes();
        if (segmentSwitchCallback != null) {
            segmentSwitchCallback.onSegmentSwitch(count);
        }
    }

    private SegmentSwitchCallback segmentSwitchCallback;
    private StorageFullCallback storageFullCallback;
    private long lastStorageCheckMs = 0;
    private static final long STORAGE_CHECK_DEBOUNCE_MS = 20_000L;
    private static final long STORAGE_TICK_MS = 30_000L;

    private final Runnable storageTick = new Runnable() {
        @Override
        public void run() {
            if (!isRecording) {
                return;
            }
            StorageGuard.freeBytesAsync(guardedVideoDir(), free -> {
                if (isRecording && free >= 0 && free < StorageGuard.lastMarginBytes()) {
                    checkStorage("剩余空间低于余量");
                }
            });
            mainHandler.postDelayed(this, STORAGE_TICK_MS);
        }
    };
    private WriteStallCallback writeStallCallback;
    private boolean interruptReported;

    private void noteRecordingDir(File dir) {
        try {
            StorageHelper.noteRecordingDir(dir);
            String[] off = StorageHelper.offTarget(context, dir);
            StorageHelper.noteRecordingFallback(off);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像写到 " + dir.getAbsolutePath()
                    + (off != null ? "（设定的是 " + (off[1] != null ? off[1] : "U 盘") + "，那个盘此刻不可用）" : "")
                    + "；此刻挂着的盘：" + com.kooo.evcam.storage.StorageState.current().mounts);
        } catch (RuntimeException e) {
            AppLog.w(TAG, "noteRecordingDir failed: " + e);
        }
    }

    public interface WriteStallCallback {
        void onWriteStalled(long stalledMs, boolean everWrote);
    }

    public interface WriteBacklogCallback {
        void onWriteBacklog(String cameraId);
    }

    private WriteBacklogCallback writeBacklogCallback;

    public void setWriteBacklogCallback(WriteBacklogCallback callback) {
        this.writeBacklogCallback = callback;
    }

    private void onWriteBacklog(String cameraId) {
        if (!isRecording) {
            return;
        }
        if (writeBacklogCallback != null) {
            writeBacklogCallback.onWriteBacklog(cameraId);
        }
    }

    public void setLaneListener(LaneListener listener) {
        this.laneListener = listener;
    }

    public RecordingLanes.Summary laneSummary() {
        return summary;
    }

    private void notifyLanes() {
        if (laneListener != null) {
            laneListener.onLanesChanged();
        }
    }

    private void publishLanes() {
        RecordingLanes.Summary before = summary;
        List<RecordingLanes.Facts> facts = isRecording ? laneFacts() : null;
        RecordingLanes.Summary now = facts == null ? RecordingLanes.Summary.NONE : lanes.summarize(facts);
        summary = now;
        if (facts != null) {
            noteViewChanged(before, now, facts);
        }
        if (!now.sameAs(before)) {
            notifyLanes();
        }
    }

    private void noteViewChanged(RecordingLanes.Summary before, RecordingLanes.Summary now,
                                 List<RecordingLanes.Facts> facts) {
        long at = android.os.SystemClock.uptimeMillis();
        if (!before.settled && now.settled) {
            StringBuilder waiting = new StringBuilder();
            for (RecordingLanes.Facts lane : facts) {
                if (lane.state != RecordingLanes.State.LIVE) {
                    waiting.append(waiting.length() > 0 ? "，" : "").append(roleName(lane.key)).append(" 等着（")
                            .append(laneWhy(lane)).append("）");
                }
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant("开录落定：" + now.liveKeys.size() + "/" + now.planned.size()
                    + " 路在录" + (now.liveKeys.isEmpty() ? "" : "（" + roles(now.liveKeys) + "）")
                    + (waiting.length() == 0 ? "" : "；" + waiting));
        }
        if (now.liveKeys.isEmpty()) {
            if (!before.liveKeys.isEmpty()) {
                boolean allReleased = !facts.isEmpty();
                for (RecordingLanes.Facts lane : facts) {
                    allReleased &= lane.releasedByDark;
                }
                com.kooo.evcam.blackbox.BlackBox.noteImportant((allReleased
                        ? "录像：熄屏放开了在录的几路（通道定的），录像随后停（相机管家）"
                        : "录像：一路都不在录了 —— 等待摄像头，恢复后自动继续（录像不算停）")
                        + "；各路：" + lanesText(facts));
            }
            if (now.view == RecordingLanes.View.WAITING && noneLiveSince == 0) {
                noneLiveSince = at;
            }
        } else {
            if (noneLiveSince > 0) {
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：又有一路在录了（" + roles(now.liveKeys)
                        + "），一路都不在录持续了 " + duration(at - noneLiveSince));
            }
            noneLiveSince = 0;
        }
        if (now.hint.kind == RecordingLanes.Hint.Kind.ALL_GAVE_UP
                && before.hint.kind != RecordingLanes.Hint.Kind.ALL_GAVE_UP) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：各路都停手了 —— 不再按节奏自己重试，等登记表变了、"
                    + "相机服务报它空闲、或者亮屏再试（录像不算停）；各路：" + lanesText(facts));
        }
    }

    private String lanesText(List<RecordingLanes.Facts> facts) {
        StringBuilder sb = new StringBuilder();
        for (RecordingLanes.Facts lane : facts) {
            sb.append(sb.length() > 0 ? "，" : "").append(roleName(lane.key)).append(" ").append(laneWhy(lane));
        }
        return sb.toString();
    }

    private String laneWhy(RecordingLanes.Facts lane) {
        if (lane.state == RecordingLanes.State.LIVE) {
            return "在录";
        }
        if (lane.state == RecordingLanes.State.STARTING) {
            return "在加入";
        }
        if (lane.releasedByDark) {
            return channelSide.darkText(lane.key);
        }
        if (unrecordable.contains(lane.key)) {
            return useCodecRecording ? "录制器建不起来" : "MediaRecorder 备不起来、或者开不了录";
        }
        if (retries.refusedUntilGone(lane.key)) {
            return "会话连着 " + CameraLiveness.MAX_ATTEMPTS + " 次带不上录像输出，等相机走了回来、登记表变了或者亮屏再试";
        }
        if (lane.heldByClose) {
            return "这一台上一轮的开或关还没返回，返回之前不开它";
        }
        switch (lane.condition) {
            case TAKEN:
                return "被占用";
            case RESCUING:
                return "在救";
            case GAVE_UP:
                return "停手了";
            case STREAMING:
                return retries.refused(lane.key) ? "在出画面，会话刚带不上录像输出，等一会儿再试" : "在出画面，录制器在备";
            default:
                return lane.cannotOpen ? "现在用不了相机，等主界面回到前台" : "在开";
        }
    }

    private List<RecordingLanes.Facts> laneFacts() {
        List<RecordingLanes.Facts> facts = new ArrayList<>();
        for (String key : lanes.keys()) {
            facts.add(new RecordingLanes.Facts(key, lanes.state(key), channel.condition(key),
                    channel.cannotOpen(key), channel.heldByClose(key), channel.releasedByDark(key),
                    recorderOf(key)));
        }
        return facts;
    }

    private RecordingLanes.Recorder recorderOf(String key) {
        if (unrecordable.contains(key) || retries.refusedUntilGone(key)) {
            return RecordingLanes.Recorder.FAILED;
        }
        if (!useCodecRecording) {
            MediaSlot media = mediaSlots.get(key);
            if (media == null) {
                return RecordingLanes.Recorder.NONE;
            }
            return media.phase == MediaPhase.PREPARING ? RecordingLanes.Recorder.BUILDING
                    : media.phase == MediaPhase.READY ? RecordingLanes.Recorder.READY : RecordingLanes.Recorder.BUSY;
        }
        Slot slot = slots.get(key);
        if (slot != null) {
            return slot.idle() ? RecordingLanes.Recorder.READY : RecordingLanes.Recorder.BUSY;
        }
        return building.containsKey(key) ? RecordingLanes.Recorder.BUILDING : RecordingLanes.Recorder.NONE;
    }

    private ChannelRules.RecordPrep recordPrepOf(String key) {
        if (!isRecording || !recordingPlan.containsKey(key)) {
            return ChannelRules.RecordPrep.NONE;
        }
        if (unrecordable.contains(key) || retries.refused(key)) {
            return ChannelRules.RecordPrep.FAILED;
        }
        if (!useCodecRecording) {
            MediaSlot media = mediaSlots.get(key);
            return media != null && media.phase == MediaPhase.PREPARING
                    ? ChannelRules.RecordPrep.PREPARING : ChannelRules.RecordPrep.NONE;
        }
        return slots.containsKey(key) ? ChannelRules.RecordPrep.NONE : ChannelRules.RecordPrep.PREPARING;
    }

    private final class LaneSide implements ChannelScheduler.Recording {
        @Override
        public void onLaneCameraStreaming(String key) {
            if (useCodecRecording) {
                tryJoin(key);
            } else {
                mediaStreaming(key);
            }
            publishLanes();
        }

        @Override
        public void onLaneCameraGone(String key, ChannelScheduler.Gone why, CameraTaken.Reason reason,
                                     ChannelRules.Why closed) {
            leaveLane(key, why == ChannelScheduler.Gone.LOST ? channelSide.lossText(reason)
                    : why == ChannelScheduler.Gone.RESCUED ? "相机卡住了，调度在救"
                    : closeText(key, closed, "相机关了"));
            if (retries.cameraGone(key)) {
                ensureLane(key);
            }
            publishLanes();
        }

        @Override
        public void onLaneConditionChanged(String key) {
            if (useCodecRecording) {
                ensureRecorder(key);
            } else {
                mediaConditionChanged(key);
            }
            publishLanes();
        }

        @Override
        public void onLaneWantersChanged(String key) {
            liftRefusals("登记表变了", java.util.Collections.singleton(key));
        }

        @Override
        public void onLaneSealing(String key, ChannelRules.Why closed) {
            leaveLane(key, closeText(key, closed, "要关相机，先收好文件"));
            publishLanes();
        }
    }

    private String closeText(String key, ChannelRules.Why closed, String other) {
        return closed == ChannelRules.Why.DARK_RELEASE || closed == ChannelRules.Why.SURROUND_FIRST
                ? channelSide.closeWhyText(closed)
                : closed == ChannelRules.Why.SCREEN_OFF && channel.releasedByDark(key) ? channelSide.darkText(key)
                : other;
    }

    private boolean writing(String key) {
        if (useCodecRecording) {
            Slot slot = slots.get(key);
            return slot != null && (slot.phase == SlotPhase.RUNNING || slot.phase == SlotPhase.STOPPING);
        }
        MediaSlot media = mediaSlots.get(key);
        return media != null && (media.phase == MediaPhase.STARTING || media.phase == MediaPhase.RUNNING
                || media.phase == MediaPhase.STOPPING);
    }

    private void ensureRecorder(String key) {
        if (!isRecording || !useCodecRecording || !recordingPlan.containsKey(key) || unrecordable.contains(key)
                || retries.refused(key) || building.containsKey(key) || channel.releasedByDark(key)) {
            return;
        }
        SingleCamera camera = cameras.get(key);
        Slot slot = slots.get(key);
        if (camera == null || (slot != null && !slot.idle())) {
            return;
        }
        LanePlan plan = recordingPlan.get(key);
        Size size = camera.resolvedSize();
        Size source = size == null ? null : sourceOf(key, size);
        if (slot != null) {
            if (slot.plan.sameAs(plan) && (source == null || slot.source.equals(source))) {
                if (slot.phase == SlotPhase.PARKED && slot.reuseNotedGen != recordGeneration) {
                    slot.reuseNotedGen = recordGeneration;
                    com.kooo.evcam.blackbox.BlackBox.note("录像：相机 " + laneName(key) + " 录制器沿用停放着的那个（停放了 "
                            + duration(android.os.SystemClock.uptimeMillis() - slot.parkedAt) + "），会话不动");
                }
                tryJoin(key);
                return;
            }
            retire(slot, "换下来了（录法或画面尺寸变了）");
        }
        if (size == null) {
            AppLog.i(TAG, "Recording lane " + key + " waits for its picture size (camera not listed yet)");
            return;
        }
        build(key, camera, plan, size, source);
    }

    private Size sourceOf(String key, Size size) {
        Size source = recordSources.get(key);
        if (source == null) {
            String role = com.kooo.evcam.profile.ProfileSizes.roleForCameraKey(key);
            Size record = role == null ? null : com.kooo.evcam.profile.ProfileSizes.record(context, role, size);
            source = record != null ? record : size;
            recordSources.put(key, source);
        }
        return source;
    }

    private File laneDir() {
        File actual = StorageHelper.lastRecordingDir();
        return actual != null ? actual : recordDir;
    }

    private void build(String key, SingleCamera camera, LanePlan plan, Size size, Size source) {
        final int ticket = ++buildSerial;
        building.put(key, ticket);
        final File dir = laneDir();
        final RunTag tag = new RunTag(key);
        final long startedAt = android.os.SystemClock.uptimeMillis();
        lanePrep.execute(() -> {
            CodecVideoRecorder recorder = null;
            android.graphics.SurfaceTexture texture = null;
            android.view.Surface surface = null;
            String failure = null;
            try {
                recorder = newCodecRecorder(key, camera.getCameraId(), plan, size, source);
                recorder.setCallback(laneCallback(tag));
                texture = recorder.prepareWithoutFile(dir, key);
                surface = texture == null ? null : recorder.getRecordSurface();
                if (surface == null) {
                    failure = "编码器、EGL 或输入画面没备好";
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Building the codec recorder of " + key + " failed", e);
                failure = String.valueOf(e);
            }
            final CodecVideoRecorder built = recorder;
            final android.graphics.SurfaceTexture builtTexture = texture;
            final android.view.Surface builtSurface = surface;
            final String why = failure;
            final long ms = android.os.SystemClock.uptimeMillis() - startedAt;
            laneHandler.post(() -> recorderBuilt(key, ticket, camera, plan, source, tag, built, builtTexture,
                    builtSurface, why, ms));
        });
    }

    private void recorderBuilt(String key, int ticket, SingleCamera camera, LanePlan plan, Size source, RunTag tag,
                               CodecVideoRecorder recorder, android.graphics.SurfaceTexture texture,
                               android.view.Surface surface, String failure, long ms) {
        Integer expected = building.get(key);
        if (expected == null || expected != ticket || cameras.get(key) != camera) {
            if (recorder != null) {
                releaseLater(recorder);
            }
            return;
        }
        building.remove(key);
        if (failure != null) {
            if (recorder != null) {
                releaseLater(recorder);
            }
            unrecordable.add(key);
            noteRecorderFailed(laneName(key), failure, ms);
            checkAllUnrecordable();
            channel.wake();
            publishLanes();
            return;
        }
        Slot slot = new Slot(key, camera, recorder, tag, plan, source, texture, surface);
        slot.reuseNotedGen = recordGeneration;
        slots.put(key, slot);
        recorder.setDarkFps(darkFps, false);
        camera.declareRecord(texture, surface, why -> onRecordOutputDropped(slot, why));
        noteRecorderBuilt(laneName(key), source.getWidth(), source.getHeight(), ms, "");
        channel.wake();
        tryJoin(key);
        publishLanes();
    }

    private void checkAllUnrecordable() {
        if (!isRecording || interruptReported || !unrecordable.containsAll(recordingPlan.keySet())) {
            return;
        }
        interruptReported = true;
        String what = useCodecRecording ? "录制器都建不起来" : "MediaRecorder 都备不起来、或者开不了录";
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：计划里每一路（" + roles(new ArrayList<>(recordingPlan.keySet()))
                + "）的" + what + " → 整次停");
        reportStartFailed(recordGeneration, "计划里每一路的" + what);
    }

    private void onSizeResolved(String cameraId) {
        String key = keyOf(cameraId);
        if (key == null || !isRecording || !recordingPlan.containsKey(key)) {
            return;
        }
        ensureLane(key);
        publishLanes();
    }

    private void ensureLane(String key) {
        if (useCodecRecording) {
            ensureRecorder(key);
        } else {
            ensureMedia(key);
        }
    }

    private void tryJoin(String key) {
        if (!isRecording || !useCodecRecording) {
            return;
        }
        Slot slot = slots.get(key);
        boolean streaming = channel.usable(key);
        boolean carried = slot != null && slot.camera.sessionOutputs().carries(slot.out);
        if (slot == null || !RecordingLanes.joins(lanes.state(key), recorderOf(key), streaming, carried)) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        final long frameAt = Math.max(slot.camera.firstFrameOfSessionAt(), lanes.sinceMs(key));
        final int token = lanes.starting(key, now);
        if (slot.phase == SlotPhase.PREPARED) {
            startSlot(slot, token, frameAt, -1);
            return;
        }
        slot.phase = SlotPhase.REARMING;
        lanePrep.execute(() -> {
            long from = android.os.SystemClock.uptimeMillis();
            boolean ok;
            try {
                ok = slot.recorder.rearm();
            } catch (Exception e) {
                AppLog.e(TAG, "Re-arming the codec recorder of " + key + " failed", e);
                ok = false;
            }
            final boolean armed = ok;
            final long ms = android.os.SystemClock.uptimeMillis() - from;
            laneHandler.post(() -> rearmed(slot, token, frameAt, armed, ms));
        });
        publishLanes();
    }

    private void rearmed(Slot slot, int token, long frameAt, boolean ok, long ms) {
        String key = slot.key;
        boolean current = !slot.retired && slots.get(key) == slot && isRecording && lanes.current(key, token);
        if (!ok) {
            slot.phase = SlotPhase.PARKED;
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + slotName(slot) + " 的录制器重新备好没成（" + ms
                    + " ms；写入线程被放弃过、或者编码器建不起来）：换一个新录制器");
            if (current) {
                lanes.waiting(key, android.os.SystemClock.uptimeMillis());
            }
            retire(slot, "换下来了（重新备好没成）");
            ensureRecorder(key);
            publishLanes();
            return;
        }
        if (!current) {
            stopAndPark(slot, null);
            return;
        }
        startSlot(slot, token, frameAt, ms);
    }

    private void startSlot(Slot slot, int token, long frameAt, long rearmMs) {
        String key = slot.key;
        slot.tag.gen = recordGeneration;
        slot.tag.token = token;
        boolean started;
        try {
            started = slot.recorder.startRecording(laneDir());
        } catch (Exception e) {
            AppLog.e(TAG, "Starting the codec recorder of " + key + " failed", e);
            started = false;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (!started) {
            slot.tag.gen = -1;
            slot.phase = SlotPhase.PREPARED;
            lanes.waiting(key, now);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + laneName(key) + " 开录没成（录制器不肯开）：换一个新录制器");
            retire(slot, "换下来了（开录没成）");
            ensureRecorder(key);
            publishLanes();
            return;
        }
        slot.phase = SlotPhase.RUNNING;
        retries.joined(key);
        noteJoined(key, frameAt, "文件按此刻起名", rearmMs >= 0 ? "（含重新备好 " + rearmMs + " ms）" : "");
        publishLanes();
    }

    private void noteJoined(String key, long frameAt, String fileText, String extra) {
        long now = android.os.SystemClock.uptimeMillis();
        LaneTrip trip = trip(key);
        boolean first = trip.leftAt == 0;
        trip.joins++;
        trip.startedAt = now;
        String live = liveNames();
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + laneName(key) + " 加入录像：" + fileText
                + "；出画面到开录 " + (now - frameAt) + " ms" + extra
                + "；" + (first ? "第一次" : "离开 " + duration(now - trip.leftAt) + "后接回")
                + "；在录：" + (live.isEmpty() ? "还没有" : live));
        if (!startReported) {
            startReported = true;
            Set<String> active = new HashSet<>();
            active.add(key);
            reportStarted(recordGeneration, active, new HashSet<>());
        }
    }

    private void onLaneFirstData(String key, int gen, int token) {
        if (gen != recordGeneration || !lanes.current(key, token) || lanes.state(key) != RecordingLanes.State.STARTING) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        lanes.live(key, now);
        String file = currentFileOf(key);
        com.kooo.evcam.blackbox.BlackBox.note("录像：相机 " + laneName(key) + " 写进第一笔（文件 "
                + (file == null ? "?" : new File(file).getName()) + "，开录后 " + (now - trip(key).startedAt) + " ms）");
        publishLanes();
    }

    private String currentFileOf(String key) {
        if (useCodecRecording) {
            Slot slot = slots.get(key);
            return slot == null ? null : slot.recorder.currentFile();
        }
        MediaSlot media = mediaSlots.get(key);
        return media == null ? null : media.recorder.currentFile();
    }

    private void leaveLane(String key, String why) {
        RecordingLanes.State state = lanes.state(key);
        if (!isRecording || (state != RecordingLanes.State.STARTING && state != RecordingLanes.State.LIVE)) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        LaneChange change = new LaneChange(liveGenerations(key), why);
        lanes.waiting(key, now);
        LaneTrip trip = trip(key);
        trip.leaves++;
        trip.leftAt = now;
        if (!useCodecRecording) {
            MediaSlot media = mediaSlots.get(key);
            if (media != null && media.phase == MediaPhase.RUNNING) {
                stopMedia(media, change);
            } else {
                noteLeftUnstarted(key, why, "MediaRecorder 还在开录，开起来就停掉、收文件");
            }
            publishLanes();
            return;
        }
        Slot slot = slots.get(key);
        if (slot != null && slot.phase == SlotPhase.RUNNING) {
            stopAndPark(slot, change);
        } else {
            noteLeftUnstarted(key, why, "还没开录（录制器在重新备好），没有文件");
        }
        publishLanes();
    }

    private void stopAndPark(Slot slot, LaneChange change) {
        slot.phase = SlotPhase.STOPPING;
        final CodecVideoRecorder recorder = slot.recorder;
        try {
            recorder.beginStop();
        } catch (Exception e) {
            AppLog.e(TAG, "Error asking the codec recorder of " + slot.key + " to stop", e);
        }
        final long deadline = android.os.SystemClock.uptimeMillis() + CodecVideoRecorder.STOP_BUDGET_MS;
        teardown.execute(() -> {
            String result;
            try {
                recorder.awaitDrain(deadline);
                recorder.finishStop(deadline);
                result = handOverStopped(recorder);
            } catch (Exception e) {
                AppLog.e(TAG, "Error stopping the codec recorder of " + slot.key, e);
                result = "收拾它的录制器出错：" + e;
            }
            final String sealed = result;
            lanePrep.execute(() -> {
                final String done = sealed + parkText(park(slot));
                laneHandler.post(() -> slotParked(slot, change, done));
            });
        });
    }

    private static boolean park(Slot slot) {
        try {
            return slot.recorder.park();
        } catch (Exception e) {
            AppLog.e(TAG, "Error parking the codec recorder of " + slot.key, e);
            return false;
        }
    }

    private void slotParked(Slot slot, LaneChange change, String result) {
        slot.phase = SlotPhase.PARKED;
        slot.parkedAt = android.os.SystemClock.uptimeMillis();
        if (change != null) {
            noteLeft(slotName(slot), change, slot.parkedAt, result, "录制器停放（同一个录像输出）");
        }
        slotIdle(slot);
        channel.wake();
    }

    private void slotIdle(Slot slot) {
        if (slot.retired || releasing) {
            retire(slot, slot.retired ? slot.retiredWhy : "随管线放了");
            return;
        }
        if (slot.suspectWhy != null) {
            retire(slot, slot.suspectWhy);
        }
        ensureRecorder(slot.key);
        publishLanes();
    }

    private void onRecordOutputDropped(Slot slot, SingleCamera.Drop why) {
        String key = slot.key;
        if (slot.retired || slots.get(key) != slot) {
            return;
        }
        String text = dropText(why);
        leaveLane(key, "它的录像输出" + text);
        retire(slot, text);
        if (why == SingleCamera.Drop.CONFIG_FAILED && isRecording && recordingPlan.containsKey(key)) {
            sessionRefused(key, slotName(slot));
        }
        ensureRecorder(key);
        channel.wake();
        publishLanes();
    }

    private void liftRefusals(String why, java.util.Collection<String> keys) {
        if (!isRecording) {
            return;
        }
        List<String> lifted = retries.lift(keys);
        if (lifted.isEmpty()) {
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：" + roles(lifted) + " 的会话连着 " + CameraLiveness.MAX_ATTEMPTS
                + " 次带不上录像输出，" + why + "：重新声明，从头再试");
        for (String key : lifted) {
            ensureLane(key);
        }
        channel.wake();
        publishLanes();
    }

    private void sessionRefused(String key, String name) {
        int count = retries.refuse(key);
        noteSessionRefused(name, count, !retries.refusedUntilGone(key));
    }

    private void retryLane(String key) {
        if (isRecording) {
            ensureLane(key);
            channel.wake();
            publishLanes();
        }
    }

    private static String dropText(SingleCamera.Drop why) {
        switch (why) {
            case REMOVED:
                return "摘掉了";
            case CLOSED:
                return "随相机关了";
            case CONFIG_FAILED:
                return "被相机丢了（会话配不上）";
            default:
                return "没了（消费者被收走）";
        }
    }

    private void retire(Slot slot, String why) {
        if (!slot.retired) {
            slot.retired = true;
            slot.retiredWhy = why;
            if (slots.get(slot.key) == slot) {
                slots.remove(slot.key);
            }
            slot.camera.withdrawRecord(slot.texture);
        }
        if (slot.idle()) {
            handOverForRelease(slot);
        }
    }

    private void handOverForRelease(Slot slot) {
        if (slot.handedOver || slot.released) {
            return;
        }
        slot.handedOver = true;
        if (leftoversDue) {
            releaseSlot(slot);
            return;
        }
        retiring.add(slot);
        channel.handOver(slot.key, slot.out, () -> releaseSlot(slot));
    }

    private void releaseSlot(Slot slot) {
        if (slot.released) {
            return;
        }
        slot.released = true;
        retiring.remove(slot);
        com.kooo.evcam.blackbox.BlackBox.note("录像：相机 " + slotName(slot) + " 的录像输出" + slot.retiredWhy + "：录制器放掉"
                + (slot.parkedAt > 0 ? "（停放了 " + duration(android.os.SystemClock.uptimeMillis() - slot.parkedAt) + "）"
                : ""));
        releaseLater(slot.recorder);
    }

    private void releaseLeftovers() {
        leftoversDue = true;
        String why = "随管线放了（调度 " + (ChannelRules.EXIT_WAIT_MAX_MS / 1000) + " 秒还没关完相机）";
        for (Slot slot : new ArrayList<>(slots.values())) {
            retire(slot, why);
        }
        for (Slot slot : new ArrayList<>(retiring)) {
            releaseSlot(slot);
        }
    }

    private final Runnable leftoversTask = this::releaseLeftovers;

    private static String slotName(Slot slot) {
        return slot.camera.getCameraId() + "（" + roleName(slot.key) + "）";
    }

    private void onLaneWriteStalled(String key, int gen, int token, long stalledMs, boolean everWrote) {
        RecordingLanes.State state = lanes.state(key);
        SingleCamera camera = cameras.get(key);
        ChannelRules.Out out = recordOutOf(key);
        if (gen != recordGeneration || !isRecording || !lanes.current(key, token) || camera == null || out == null
                || (state != RecordingLanes.State.STARTING && state != RecordingLanes.State.LIVE)) {
            return;
        }
        boolean streaming = channel.usable(key);
        boolean carried = camera.sessionOutputs().carries(out);
        boolean fresh = camera.hasFramesWithin(RecordingLanes.FRESH_FRAMES_MS);
        String head = "录像写不进：相机 " + laneName(key) + " " + (stalledMs / 1000) + " 秒没写进";
        if (RecordingLanes.stallIsCamera(streaming, carried, fresh)) {
            String what = !carried ? "会话里没有它的录像输出" : !streaming ? "它没在出画面"
                    : "它 " + seconds(RecordingLanes.FRESH_FRAMES_MS) + "没出过画面";
            com.kooo.evcam.blackbox.BlackBox.noteImportant(head + "，" + what + " → 只这一路退出");
            leaveLane(key, (stalledMs / 1000) + " 秒没写进、" + what);
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant(head + "，它在出画面、会话里有它的录像输出 → 盘或编码器的事：整次停"
                + (useCodecRecording ? "，这一路的录制器停放好就换下来、接回时另建" : ""));
        Slot stalled = useCodecRecording ? slots.get(key) : null;
        if (stalled != null) {
            stalled.suspectWhy = "换下来了（写不进，整次停）";
        }
        onWriteStalled(stalledMs, everWrote || firstDataWritten);
    }

    private ChannelRules.Out recordOutOf(String key) {
        if (useCodecRecording) {
            Slot slot = slots.get(key);
            return slot == null ? null : slot.out;
        }
        MediaSlot media = mediaSlots.get(key);
        return media == null ? null : media.out;
    }

    private String handOverStopped(CodecVideoRecorder recorder) {
        String held = recorder.heldFile();
        StringBuilder names = new StringBuilder();
        for (String path : recorder.stoppedFiles()) {
            File file = new File(path);
            if (path.equals(held) || !file.exists()) {
                continue;
            }
            names.append(names.length() > 0 ? "、" : "").append(file.getName());
        }
        String result = (names.length() == 0 ? "没有留下文件" : "文件 " + names + " 收好了")
                + (recorder.drainLate() ? "（编码线程到期限还没排空，最后几帧没要）" : "");
        return held == null ? result
                : result + "；" + new File(held).getName() + " 写入线程卡住没收好，交给了抢救";
    }

    private static String parkText(boolean parked) {
        return parked ? "" : "；编码器还没放完（编码线程忙，轮到时自己停放）";
    }

    private String liveNames() {
        StringBuilder sb = new StringBuilder();
        for (String key : recordingPlan.keySet()) {
            if (lanes.state(key) == RecordingLanes.State.LIVE) {
                sb.append(sb.length() > 0 ? "、" : "").append(roleName(key));
            }
        }
        return sb.toString();
    }

    private Map<String, Integer> liveGenerations(String exceptKey) {
        Map<String, Integer> generations = new LinkedHashMap<>();
        for (String key : recordingPlan.keySet()) {
            SingleCamera camera = cameras.get(key);
            if (!key.equals(exceptKey) && camera != null && lanes.state(key) == RecordingLanes.State.LIVE) {
                generations.put(key, camera.sessionGeneration());
            }
        }
        return generations;
    }

    private String othersDuring(LaneChange change) {
        List<ChannelScheduler.Other> others = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : change.generations.entrySet()) {
            SingleCamera camera = cameras.get(entry.getKey());
            if (camera != null) {
                others.add(new ChannelScheduler.Other(entry.getKey(), camera.longestFrameGapSince(change.startedAt),
                        camera.sessionGeneration() != entry.getValue()));
            }
        }
        return others.isEmpty() ? "这段时间里没有别的路在录" : "这段时间里" + gapsText(others);
    }

    private static String gapsText(List<ChannelScheduler.Other> others) {
        StringBuilder sb = new StringBuilder();
        for (ChannelScheduler.Other other : others) {
            sb.append(sb.length() > 0 ? "，" : "").append(roleName(other.key))
                    .append(other.gapMs < SingleCamera.NOTABLE_GAP_MS
                            ? "最长断帧不到 " + seconds(SingleCamera.NOTABLE_GAP_MS) : "最长断帧 " + seconds(other.gapMs))
                    .append(other.sessionChanged ? "、会话被重建过" : "、会话没动");
            if (other.ours != null) {
                sb.append("（只量到第 ").append(seconds(other.oursAtMs)).append("：那时我们")
                        .append(other.ours == ChannelRules.Move.CLOSE ? "关了它"
                                : other.ours == ChannelRules.Move.APPLY ? "改了它的输出"
                                : other.ours == ChannelRules.Move.RESCUE ? "在救它"
                                : other.ours == ChannelRules.Move.OPEN ? "重开了它" : "动了它")
                        .append("）");
            }
        }
        return sb.toString();
    }

    private void alignJoinedLanes() {
        for (Slot slot : slots.values()) {
            if (slot.phase == SlotPhase.RUNNING) {
                slot.recorder.switchNow();
            }
        }
        for (MediaSlot media : mediaSlots.values()) {
            if (media.phase == MediaPhase.RUNNING) {
                media.recorder.switchNow();
            }
        }
    }

    public void setDarkFps(int fps, boolean cutNow) {
        darkFps = fps;
        for (Slot slot : slots.values()) {
            slot.recorder.setDarkFps(fps, cutNow && slot.phase == SlotPhase.RUNNING);
        }
    }

    private void releaseLater(CodecVideoRecorder recorder) {
        teardown.execute(() -> {
            try {
                recorder.release();
            } catch (Exception e) {
                AppLog.e(TAG, "Error releasing an unused codec recorder", e);
            }
        });
    }

    private LaneTrip trip(String key) {
        LaneTrip trip = trips.get(key);
        if (trip == null) {
            trip = new LaneTrip();
            trips.put(key, trip);
        }
        return trip;
    }

    private RecordCallback laneCallback(RunTag tag) {
        return new RecordCallback() {
            @Override
            public void onRecordStart(String cameraId) {
                AppLog.d(TAG, "Recording started for camera " + cameraId);
            }

            @Override
            public void onRecordStop(String cameraId) {
                AppLog.d(TAG, "Recording stopped for camera " + cameraId);
            }

            @Override
            public void onRecordError(String cameraId, String error) {
                AppLog.e(TAG, "Recording error for camera " + cameraId + ": " + error);
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录制器报错（相机 " + cameraId + "）：" + error);
            }

            @Override
            public void onSegmentSwitch(String cameraId, int newSegmentIndex, String completedFilePath) {
                AppLog.d(TAG, "Segment switch for camera " + cameraId + " to segment " + newSegmentIndex);
                if (staleCallback(tag.gen, "segment switch", cameraId)) {
                    return;
                }
                checkStorage("分段切换");
            }

            @Override
            public void onCorruptedFilesDeleted(String cameraId, List<String> deletedFiles) {
                if (deletedFiles != null && !deletedFiles.isEmpty()) {
                    AppLog.w(TAG, "Corrupted files deleted for camera " + cameraId + ": " + deletedFiles.size()
                            + " file(s)");
                    for (String file : deletedFiles) {
                        AppLog.d(TAG, "  Deleted: " + file);
                    }
                    if (corruptedFilesCallback != null) {
                        mainHandler.post(() -> corruptedFilesCallback.onCorruptedFilesDeleted(deletedFiles));
                    }
                }
            }

            @Override
            public void onRecordingRelocated(String cameraId, File dir, String why, long rescuedMs) {
                AppLog.w(TAG, "Camera " + cameraId + " relocated recording to " + dir + " (" + why
                        + "), rescued " + rescuedMs + "ms from memory");
                if (staleCallback(tag.gen, "relocation", cameraId)) {
                    return;
                }
                noteRelocated(dir);
            }

            @Override
            public void onWriteStalled(String cameraId, long stalledMs, boolean everWrote) {
                final int gen = tag.gen;
                final int token = tag.token;
                mainHandler.post(() -> onLaneWriteStalled(tag.key, gen, token, stalledMs, everWrote));
            }

            @Override
            public void onWriteBacklog(String cameraId) {
                final int gen = tag.gen;
                mainHandler.post(() -> {
                    if (!staleCallback(gen, "write backlog", cameraId)) {
                        MultiCameraManager.this.onWriteBacklog(cameraId);
                    }
                });
            }

            @Override
            public void onFirstDataWritten(String cameraId) {
                AppLog.d(TAG, "First data written for camera " + cameraId);
                final int gen = tag.gen;
                final int token = tag.token;
                if (staleCallback(gen, "first data", cameraId)) {
                    return;
                }
                if (!firstDataWritten) {
                    firstDataWritten = true;
                    firstDataWrittenAtMs = System.currentTimeMillis();
                }
                if (!hasNotifiedFirstDataWritten && firstDataWrittenCallback != null) {
                    hasNotifiedFirstDataWritten = true;
                    AppLog.d(TAG, "Notifying external: first data written, recording truly started");
                    mainHandler.post(() -> firstDataWrittenCallback.onFirstDataWritten());
                }
                mainHandler.post(() -> onLaneFirstData(tag.key, gen, token));
            }
        };
    }

    private File guardedVideoDir() {
        File actual = StorageHelper.lastRecordingDir();
        if (!isRecording || actual == null) {
            return StorageHelper.getVideoDir(context);
        }
        return actual;
    }

    private List<File> fallbackDirsFor(Set<String> deadVolumes) {
        List<File> dirs = new ArrayList<>();
        AppConfig config = new AppConfig(context);
        StorageHelper.clearCache();
        File internal = StorageHelper.isInternalStorageAllowed()
                ? Environment.getExternalStorageDirectory() : null;
        for (File root : FallbackVolumes.rank(StorageHelper.mountedVolumes(), config.getCustomSdCardPath(),
                deadVolumes, StorageHelper::getAvailableSpace, internal)) {
            dirs.add(StorageHelper.videoDirOn(root));
        }
        return dirs;
    }

    private File homeDirFor(List<File> mounted) {
        AppConfig config = new AppConfig(context);
        if (!config.isUsingExternalSdCard()) {
            return null;
        }
        File root = FallbackVolumes.home(mounted, config.getCustomSdCardPath(), config.getLastDetectedSdPath());
        return root != null ? StorageHelper.videoDirOn(root) : null;
    }

    private void noteRelocated(File dir) {
        StorageHelper.noteRecordingDir(dir);
        StorageHelper.noteRecordingFallback(StorageHelper.offTarget(context, dir));
        checkStorage("换盘");
        com.kooo.evcam.storage.StorageState.refresh(context, "relocated");
    }

    public void setWriteStallCallback(WriteStallCallback callback) {
        this.writeStallCallback = callback;
    }

    private void onWriteStalled(long stalledMs, boolean everWrote) {
        if (!isRecording || interruptReported) {
            return;
        }
        interruptReported = true;
        if (writeStallCallback != null) {
            writeStallCallback.onWriteStalled(stalledMs, everWrote);
        } else {
            stopRecording();
        }
    }

    private CorruptedFilesCallback corruptedFilesCallback;
    private FirstDataWrittenCallback firstDataWrittenCallback;
    private boolean hasNotifiedFirstDataWritten = false;

    private volatile boolean firstDataWritten = false;
    private volatile long firstDataWrittenAtMs = 0;

    public void setStatusCallback(StatusCallback callback) {
        this.statusCallback = callback;
    }

    public void setPreviewSizeCallback(PreviewSizeCallback callback) {
        this.previewSizeCallback = callback;
    }
    
    public void setCorruptedFilesCallback(CorruptedFilesCallback callback) {
        this.corruptedFilesCallback = callback;
    }
    
    public void setPipelineCallback(PipelineCallback callback) {
        this.pipelineCallback = callback;
    }
    
    public void setSegmentSwitchCallback(SegmentSwitchCallback callback) {
        this.segmentSwitchCallback = callback;
    }

    public void setStorageFullCallback(StorageFullCallback callback) {
        this.storageFullCallback = callback;
    }

    public boolean hasWrittenFirstData() {
        return firstDataWritten;
    }

    public long getFirstDataWrittenAtMs() {
        return firstDataWrittenAtMs;
    }

    public int getCurrentSegmentIndex() {
        return sharedName.count();
    }

    private void detachUiCallbacks() {
        statusCallback = (cameraId, status) -> { };
        previewSizeCallback = (cameraKey, cameraId, previewSize) -> { };
        corruptedFilesCallback = deletedFiles -> { };
        segmentSwitchCallback = newSegmentIndex -> { };
        firstDataWrittenCallback = () -> { };
        AppLog.i(TAG, "主界面已离开，回调换成空实现，录制管线继续 recording=" + isRecording);
    }

    private Object uiCallbacksOwner;

    public void claimUiCallbacks(Object owner) {
        uiCallbacksOwner = owner;
    }

    public void detachUiCallbacks(Object owner) {
        if (uiCallbacksOwner != null && uiCallbacksOwner != owner) {
            AppLog.i(TAG, "主界面已离开，回调是另一个界面设的，不摘");
            return;
        }
        uiCallbacksOwner = null;
        detachUiCallbacks();
    }

    public void setFirstDataWrittenCallback(FirstDataWrittenCallback callback) {
        this.firstDataWrittenCallback = callback;
    }

    public void setMaxOpenCameras(int maxOpenCameras) {
        this.maxOpenCameras = Math.max(1, maxOpenCameras);
    }

    public void setEnabledLanes(Set<String> keys) {
        enabledLanes = keys == null ? null : new java.util.LinkedHashSet<>(keys);
    }

    private void retireFrontCabin(String key) {
        if (isReleased() || key == null) {
            return;
        }
        if (enabledLanes != null) {
            enabledLanes.remove(key);
        }
        boolean dropped = recordingPlan.containsKey(key);
        if (dropped) {
            leaveLane(key, "离车去掉了前座舱");
            recordingPlan.remove(key);
            lanes.drop(key);
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("前座舱只用一次：通道眼里熄屏，前座舱去掉、配置里它的开关关掉，"
                + "亮屏也不再开" + (dropped ? "（这一次录像不再录前座舱）" : ""));
        if (dropped) {
            publishLanes();
            channel.wake();
        }
        CameraManagerHolder.getInstance().frontCabinRetired(context, this, key);
    }

    private List<String> enabledActiveKeys() {
        List<String> keys = getActiveCameraKeys();
        if (enabledLanes != null) {
            keys.retainAll(enabledLanes);
        }
        return keys;
    }

    public void setCodecRecordingMode(boolean enabled) {
        this.useCodecRecording = enabled;
        AppLog.d(TAG, "Codec recording mode: " + (enabled ? "ENABLED" : "DISABLED"));
    }

    public boolean isCodecRecordingMode() {
        return useCodecRecording;
    }

    public int getCameraCount() {
        return cameras.size();
    }

    public SingleCamera getCamera(String position) {
        return cameras.get(position);
    }

    private final Map<ChannelRules.Kind, Map<String, android.graphics.SurfaceTexture>> keptCanvases = new HashMap<>();

    private Map<String, android.graphics.SurfaceTexture> keptOf(ChannelRules.Kind kind) {
        Map<String, android.graphics.SurfaceTexture> byLane = keptCanvases.get(kind);
        if (byLane == null) {
            byLane = new HashMap<>();
            keptCanvases.put(kind, byLane);
        }
        return byLane;
    }

    boolean declarePreview(String cameraKey, TextureView view) {
        SingleCamera camera = cameras.get(cameraKey);
        android.graphics.SurfaceTexture texture = view == null ? null : view.getSurfaceTexture();
        if (camera == null || texture == null || texture.isReleased()) {
            return false;
        }
        Map<String, android.graphics.SurfaceTexture> kept = keptOf(ChannelRules.Kind.PREVIEW);
        if (kept.get(cameraKey) == texture) {
            kept.remove(cameraKey);
            channel.reclaim(cameraKey, new ChannelRules.Out(ChannelRules.Kind.PREVIEW, texture));
        }
        boolean changed = camera.declarePreview(view, texture);
        if (changed) {
            channel.wake();
        }
        return changed;
    }

    static boolean keep(MultiCameraManager current, ChannelRules.Kind kind, String cameraKey,
                        android.graphics.SurfaceTexture texture) {
        MultiCameraManager owner = ownerOf(current, kind, cameraKey, texture);
        return owner != null && owner.keepCanvas(kind, cameraKey, texture);
    }

    static MultiCameraManager ownerOf(MultiCameraManager current, ChannelRules.Kind kind, String cameraKey,
                                      android.graphics.SurfaceTexture texture) {
        ChannelScheduler one = ChannelScheduler.app();
        ChannelScheduler.Pipeline carrier = one == null || texture == null ? null
                : one.carrierOf(cameraKey, new ChannelRules.Out(kind, texture));
        MultiCameraManager owner = carrier != null && carrier.host() instanceof ChannelSide
                ? ((ChannelSide) carrier.host()).owner() : null;
        return owner != null ? owner : current;
    }

    private boolean keepCanvas(ChannelRules.Kind kind, String cameraKey, android.graphics.SurfaceTexture texture) {
        if (texture == null || texture.isReleased()) {
            return false;
        }
        SingleCamera camera = cameras.get(cameraKey);
        if (camera == null && !channel.sessionCarries(cameraKey, new ChannelRules.Out(kind, texture))) {
            return false;
        }
        texture.setOnFrameAvailableListener(null);
        boolean withdrawn = camera != null && withdrawCanvas(camera, kind, texture);
        android.graphics.SurfaceTexture older = keptOf(kind).put(cameraKey, texture);
        if (older != null && older != texture) {
            AppLog.w(TAG, "Kept " + kind + " canvas for " + cameraKey + " replaced before it was taken back");
        }
        ChannelRules.Out out = new ChannelRules.Out(kind, texture);
        channel.handOver(cameraKey, out, () -> releaseKeptCanvas(kind, cameraKey, texture));
        if (withdrawn) {
            channel.wake();
        }
        AppLog.d(TAG, kind + " canvas for " + cameraKey + " kept by the pipeline (withdrawn=" + withdrawn
                + ", in session=" + channel.sessionCarries(cameraKey, out) + (released ? ", released pipeline" : "")
                + ")");
        return true;
    }

    static boolean withdrawCanvas(SingleCamera camera, ChannelRules.Kind kind,
                                          android.graphics.SurfaceTexture texture) {
        switch (kind) {
            case MIRROR:
                return camera.withdrawMirror(texture);
            case SIDE:
            case SIDE_SECOND:
            case HUD:
                return camera.withdrawSide(kind, texture);
            default:
                return camera.withdrawPreview(texture);
        }
    }

    android.graphics.SurfaceTexture takeKeptCanvas(ChannelRules.Kind kind, String cameraKey) {
        android.graphics.SurfaceTexture texture = keptOf(kind).remove(cameraKey);
        if (texture == null) {
            return null;
        }
        boolean held = channel.reclaim(cameraKey, new ChannelRules.Out(kind, texture));
        if (!held || texture.isReleased()) {
            return null;
        }
        AppLog.i(TAG, "Kept " + kind + " canvas for " + cameraKey + " taken back by a new view");
        return texture;
    }

    private void releaseKeptCanvas(ChannelRules.Kind kind, String cameraKey, android.graphics.SurfaceTexture texture) {
        Map<String, android.graphics.SurfaceTexture> kept = keptOf(kind);
        if (kept.get(cameraKey) == texture) {
            kept.remove(cameraKey);
        }
        SingleCamera camera = cameras.get(cameraKey);
        if (camera != null) {
            withdrawCanvas(camera, kind, texture);
        }
        texture.release();
        if (kind == ChannelRules.Kind.MIRROR) {
            com.kooo.evcam.blackbox.BlackBox.note("后视镜留下的画布没人接回：" + roleName(cameraKey)
                    + "的会话里已经没有它，放掉" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        } else if (ChannelRules.sideView(kind)) {
            com.kooo.evcam.blackbox.BlackBox.note("盲区画面" + (kind == ChannelRules.Kind.HUD ? "（HUD）"
                    : kind == ChannelRules.Kind.SIDE_SECOND ? "（中控屏第二块）" : "")
                    + "留下的画布没人接回：环视的会话里已经没有它，放掉" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        } else {
            com.kooo.evcam.blackbox.BlackBox.note("主界面留下的预览画布没人接回：" + roleName(cameraKey)
                    + " 那一块已经离开会话，放掉" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }
    }

    public void firePreviewSizeCallbacks() {
        if (previewSizeCallback == null) return;
        for (Map.Entry<String, SingleCamera> entry : cameras.entrySet()) {
            SingleCamera camera = entry.getValue();
            Size size = camera.getPreviewSize();
            if (size != null) {
                previewSizeCallback.onPreviewSizeChosen(entry.getKey(), camera.getCameraId(), size);
            }
        }
    }

    public void initCameras(String frontId, String backId, String leftId) {

        cameras.clear();

        Set<String> used = new HashSet<>();
        if (frontId != null && used.add(frontId)) {
            SingleCamera frontCamera = new SingleCamera(context, frontId);
            frontCamera.setCameraPosition("front");
            cameras.put("front", frontCamera);
            AppLog.d(TAG, "初始化前摄像头: ID=" + frontId);
        }

        if (backId != null && used.add(backId)) {
            SingleCamera backCamera = new SingleCamera(context, backId);
            backCamera.setCameraPosition("back");
            cameras.put("back", backCamera);
            AppLog.d(TAG, "初始化后摄像头: ID=" + backId);
        }

        if (leftId != null && used.add(leftId)) {
            SingleCamera leftCamera = new SingleCamera(context, leftId);
            leftCamera.setCameraPosition("left");
            cameras.put("left", leftCamera);
            AppLog.d(TAG, "初始化左摄像头: ID=" + leftId);
        }

        AppLog.d(TAG, "共初始化 " + cameras.size() + " 个摄像头");

        CameraCallback callback = new Reports(this, channel);

        for (Map.Entry<String, SingleCamera> entry : cameras.entrySet()) {
            entry.getValue().setCallback(callback);
        }

        activeCameraKeys.clear();
        Map<String, ChannelScheduler.CameraPort> ports = new LinkedHashMap<>();
        final List<SingleCamera> active = new ArrayList<>();
        Set<String> activeIds = new HashSet<>();
        for (String key : CameraSlots.openOrder(cameras.keySet())) {
            if (activeCameraKeys.size() >= maxOpenCameras) {
                break;
            }
            SingleCamera camera = cameras.get(key);
            if (camera == null || !activeIds.add(camera.getCameraId())) {
                continue;
            }
            activeCameraKeys.add(key);
            ports.put(key, new LanePort(camera));
            active.add(camera);
        }
        channelSide.noteIds(ports);
        final Set<String> enabled = enabledLanes == null ? null : new java.util.LinkedHashSet<>(enabledLanes);
        channelHandler.post(() -> {
            channel.setLanes(ports, enabled);
            for (SingleCamera camera : active) {
                camera.resolveSize();
            }
        });

        camerasBuilt = true;
        AppLog.d(TAG, "Cameras initialized: " + activeCameraKeys);
    }

    private static String getErrorMessage(int errorCode) {
        switch (errorCode) {
            case 1:
                return "摄像头正在被使用";
            case 2:
                return "已达到最大摄像头数量";
            case 3:
                return "摄像头被禁用";
            case 4:
                return "摄像头设备错误(资源不足?)";
            case 5:
                return "摄像头服务错误";
            case -1:
                return "访问失败";
            case -2:
                return "权限不足";
            case -3:
                return "会话配置失败";
            case -4:
                return "被相机服务断开(onDisconnected)";
            default:
                return "未知错误(" + errorCode + ")";
        }
    }

    private static String historyText(CameraHistory.Camera h) {
        if (h == null) {
            return "没有记录（2.11.5 起记：车机重新初始化以来开过几台、最后一次关完）";
        }
        java.text.SimpleDateFormat clock = new java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.US);
        StringBuilder sb = new StringBuilder();
        if (h.reset == null) {
            sb.append("记录开始以来开过 ").append(h.opens).append(" 台（记录从 ")
                    .append(h.sinceWall > 0 ? clock.format(new Date(h.sinceWall)) : "?").append(" 起，之前的重置不知道）");
        } else {
            sb.append("上一次重置以来开过 ").append(h.opens).append(" 台（上次重置：")
                    .append(h.reset == CameraHistory.Reset.BOOT ? "车机开机"
                            : h.reset == CameraHistory.Reset.TAKEN ? "别的程序拿了它又空出来"
                            : h.reset == CameraHistory.Reset.WOKE ? "车机睡醒（照它醒来会重新初始化相机算）"
                            : "它在相机服务里没了又回来")
                    .append(h.resetWall > 0 ? "，" + clock.format(new Date(h.resetWall)) : "").append("）");
        }
        sb.append("；最近开的那一台是").append(h.lastOrdinal > 0 ? "第 " + h.lastOrdinal + " 台" : "还没开过");
        sb.append("；最后一次关完").append(h.closedElapsed < 0 ? "：没有记录"
                : " " + timeText(android.os.SystemClock.elapsedRealtime() - h.closedElapsed) + "前、关了 " + seconds(h.closeMs)
                + (h.closeWhy == null ? "" : "（" + h.closeWhy + "）"));
        return sb.toString();
    }

    static String ignitionCode(int code) {
        if (code == com.kooo.evcam.telemetry.Signal.IGNITION_ACC) {
            return "ACC";
        }
        if (code == com.kooo.evcam.telemetry.Signal.IGNITION_ON) {
            return "ON";
        }
        if (code == com.kooo.evcam.telemetry.Signal.IGNITION_DRIVING) {
            return "DRIVING";
        }
        return String.format(Locale.US, "0x%08X", code);
    }

    public static String roleName(String key) {
        if (CameraSlots.KEY_SURROUND.equals(key)) {
            return "环视";
        }
        if (CameraSlots.KEY_CABIN_REAR.equals(key)) {
            return "后座舱";
        }
        if (CameraSlots.KEY_CABIN_FRONT.equals(key)) {
            return "前座舱";
        }
        return key;
    }

    private static void noteStep(List<String> trail, String key, long ms) {
        trail.add(roleName(key) + " " + String.format(java.util.Locale.US, "%.1fs", ms / 1000f));
    }

    private static void noteTrail(String what, List<String> trail, String separator) {
        if (!trail.isEmpty()) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant(what + "：" + String.join(separator, trail));
            trail.clear();
        }
    }

    public static boolean cameraUsableNow() {
        return StallWatch.isForeground() || com.kooo.evcam.CameraForegroundService.startedWhileVisible();
    }

    public ChannelScheduler.Pipeline channelScheduler() {
        return channel;
    }

    static long channelDarkForMs() {
        return com.kooo.evcam.screen.ScreenState.source() == com.kooo.evcam.screen.ScreenState.Source.VEHICLE_READ
                ? -1 : com.kooo.evcam.screen.ScreenState.darkForMs();
    }

    public static boolean channelCountsDark() {
        return ChannelRules.darkForChannel(com.kooo.evcam.screen.ScreenState.dark(), channelDarkForMs(),
                com.kooo.evcam.screen.ScreenState.androidOff());
    }

    public boolean channelCountedDark() {
        ChannelScheduler.Snapshot s = channel.snapshot();
        return s != null && !s.screenOn;
    }

    private void newDarkPeriod() {
        boolean open = false;
        for (Map.Entry<String, SingleCamera> entry : cameras.entrySet()) {
            if (!CameraSlots.KEY_SURROUND.equals(entry.getKey()) && entry.getValue().ownRoundLive()) {
                open = true;
                break;
            }
        }
        cabinsOpenAtDark = open;
        cabinsReleasedAt = 0;
        awaitingCabinRelease = open;
    }

    void watchSurroundAfterTake(String cameraId, long tookAtElapsed) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            mainHandler.post(() -> watchSurroundAfterTake(cameraId, tookAtElapsed));
            return;
        }
        SingleCamera surround = cameras.get(CameraSlots.KEY_SURROUND);
        if (released || cameraId == null || surround == null || cameraId.equals(surround.getCameraId())
                || !surround.ownRoundLive()) {
            return;
        }
        long ago = Math.max(0, android.os.SystemClock.elapsedRealtime() - tookAtElapsed);
        long since = android.os.SystemClock.uptimeMillis() - ago;
        channel.watchAfter("take " + cameraId, CameraSlots.KEY_SURROUND, since,
                others -> noteSurroundAfterTake(cameraId, surround, others));
    }

    private void noteSurroundAfterTake(String cameraId, SingleCamera surround, List<ChannelScheduler.Other> others) {
        if (released || cameras.get(CameraSlots.KEY_SURROUND) != surround) {
            return;
        }
        CameraTaken.Verdict mark = markOf(CameraSlots.KEY_SURROUND);
        RecordingLanes.State state = isRecording ? lanes.state(CameraSlots.KEY_SURROUND) : null;
        String recording = !surround.ownRoundLive() ? "环视已关"
                : !isRecording ? "没在录像"
                : state == null ? "环视不在这一次录像里"
                : state == RecordingLanes.State.LIVE ? "环视在录" : "环视没在录";
        com.kooo.evcam.blackbox.BlackBox.noteImportant("争用：相机 " + cameraId + " 被拿走之后 "
                + (ChannelScheduler.AFTERMATH_MS / 1000) + " 秒：" + gapsText(others)
                + (mark == CameraTaken.Verdict.BLOCKED ? "；环视被挡着（BLOCKED：等被拿着的那一路放开）"
                : mark == CameraTaken.Verdict.TAKEN ? "；环视也被别的程序拿着" : "")
                + "；" + recording + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
    }

    private CameraTaken.Verdict markOf(String key) {
        ChannelScheduler.Snapshot s = channel.snapshot();
        if (s == null) {
            return null;
        }
        for (ChannelScheduler.LaneView lane : s.lanes) {
            if (lane.key.equals(key)) {
                return lane.mark;
            }
        }
        return null;
    }

    public String describeChannel() {
        ChannelScheduler.Snapshot s = channel.snapshot();
        if (s == null) {
            return "调度还没跑过一轮\n";
        }
        long now = android.os.SystemClock.uptimeMillis();
        StringBuilder sb = new StringBuilder();
        sb.append("快照：").append(timeText(now - s.at)).append("前（进程里那一个调度每一轮最后记一份）").append('\n');
        sb.append("登记表：").append(channelSide.holderCodes(s.holders))
                .append(s.recordKeys.isEmpty() ? "" : "（录 " + roles(s.recordKeys) + "）")
                .append("；").append(!s.screenOn ? "熄屏" + darkSinceText()
                        : com.kooo.evcam.screen.ScreenState.dark() ? "熄屏" + darkSinceText() + "，不到 "
                        + (ChannelRules.HOLD_MS / 1000) + " 秒：开着的相机照旧、关着的座舱不开，黑满 "
                        + (ChannelRules.HOLD_MS / 1000) + " 秒放开座舱，环视照哨兵模式留或放" : "亮屏")
                .append("；前台服务").append(s.foregroundService ? "在" : "不在").append('\n');
        if (!s.screenOn) {
            sb.append("熄屏放开座舱：").append(cabinReleaseText()).append('\n');
            sb.append("熄屏时环视：").append(surroundInDarkText(s)).append('\n');
        }
        sb.append("能用相机：").append(usableText(s, now)).append('\n');
        sb.append("手上：").append(stepText(s.step, now)).append('\n');
        sb.append("在等：").append(waitText(s)).append('\n');
        if (s.sleepSince != 0) {
            sb.append("车机要睡：").append(timeText(now - s.sleepSince)).append("前起（不保持；手上那一步最多再等 ")
                    .append(ChannelRules.SLEEP_GRACE_MS / 1000).append(" 秒，然后按次序关）").append('\n');
        }
        if (s.exitSince != 0) {
            sb.append("退出：").append(timeText(now - s.exitSince)).append("前起（登记表作废，只关）").append('\n');
        }
        if (s.retiringSince != 0) {
            sb.append("管线换下去：接着的这一份 ").append(timeText(now - s.retiringSince))
                    .append("前放掉了（只关；各路关完、或者卡住的那一路那一下开始关以后满 ")
                    .append(ChannelRules.IN_FLIGHT_MAX_MS / 1000).append(" 秒，换上新的一份）").append('\n');
        }
        if (s.waiting != null) {
            sb.append("排着的一份：").append(timeText(now - s.waiting.since)).append("前接上来，")
                    .append(s.waiting.keys.isEmpty() ? "各路还没交" : "交了 " + roles(s.waiting.keys))
                    .append("（换上之前不开、不改、不救）").append('\n');
        }
        for (ChannelScheduler.Orphan o : s.orphans) {
            sb.append("换下去还没关完：").append(roleName(o.key)).append("（相机 ").append(o.cameraId).append("，第 ")
                    .append(o.round).append(" 轮").append(o.kinds.isEmpty() ? "" : "，" + o.kinds)
                    .append(o.outstandingSince == 0 ? "" : "，" + timeText(now - o.outstandingSince) + "前起一直有开或关没返回")
                    .append("）：那一下返回之前谁都不开这一台").append('\n');
        }
        sb.append("别人引起的变化：").append(s.lastOthersChangeAt == 0 ? "没有过"
                : "上一次 " + timeText(now - s.lastOthersChangeAt) + "前（安静满 " + (ChannelRules.QUIET_MS / 1000)
                + " 秒才开、改输出、救）").append('\n');
        sb.append("车机睡醒：").append(s.headUnitWokeAt == 0 ? "这个进程里没见过"
                : "上一次 " + timeText(now - s.headUnitWokeAt) + "前（醒来满 " + (ChannelRules.WAKE_SETTLE_MS / 1000)
                + " 秒才开、改输出、救）").append('\n');
        sb.append("相机服务的通知：").append(CameraAvailabilityWatch.listening() ? "挂着" : "没挂")
                .append(s.listenedSince == 0 ? "" : "，" + timeText(now - s.listenedSince) + "前挂上（挂上以后听满 "
                        + (ChannelRules.QUIET_MS / 1000) + " 秒才开、改输出、救）")
                .append("（用的时候挂上：人在车上，或者停车着还有人要相机、还有相机没关完）").append('\n');
        sb.append("问相机服务：").append(askText(s, now)).append('\n');
        for (ChannelScheduler.LaneView lane : s.lanes) {
            appendLane(sb, lane, now);
        }
        return sb.toString();
    }

    private static String darkSinceText() {
        com.kooo.evcam.screen.ScreenState.Now n = com.kooo.evcam.screen.ScreenState.describeNow();
        return n.dark ? "（" + com.kooo.evcam.zeekr.DiagnosticsCollector.darkText(n.source, n.darkForMs) + "）" : "";
    }

    private static String surroundInDarkText(ChannelScheduler.Snapshot s) {
        String facts = "（哨兵 " + (s.sentry == null ? "读不到" : s.sentry == 0 ? "关" : s.sentry == 1 ? "开" : "布防")
                + "，熄屏持续录制" + (s.keepWhenDark ? "开" : "关") + "）";
        if (s.driving) {
            return "在开车，照登记表" + facts;
        }
        return (s.surroundKept ? "留着（录像要它才开）" : "放开") + facts;
    }

    private String cabinReleaseText() {
        if (!cabinsOpenAtDark) {
            return "熄屏时座舱没开着";
        }
        long releasedAt = cabinsReleasedAt;
        if (releasedAt == 0) {
            return "还没关完";
        }
        long darkMs = com.kooo.evcam.screen.ScreenState.darkForMs();
        long now = android.os.SystemClock.elapsedRealtime();
        return darkMs < 0 ? timeText(now - releasedAt) + "前放开完"
                : "熄屏后 +" + (releasedAt - (now - darkMs)) + "ms 放开完";
    }

    private static String usableText(ChannelScheduler.Snapshot s, long now) {
        if (s.unusableSince != 0) {
            return "不能 —— 开相机时报了用不了相机（" + timeText(now - s.unusableSince) + "前），等主界面回到前台";
        }
        if (s.mainForeground) {
            return "能 —— 主界面在前";
        }
        if (s.serviceStartedWhileVisible) {
            return "能 —— 前台服务是主界面在前时起的（或那时刷新过）";
        }
        return "不能 —— 主界面不在前，前台服务" + (s.foregroundService
                ? "是后台起的（安卓 12 起后台才起的前台服务用不了相机）" : "不在");
    }

    private String stepText(ChannelRules.Step step, long now) {
        if (step == null) {
            return "没有";
        }
        String keys = roles(step.keys);
        String outputs = channelSide.kindNames(kindsOf(step.outputs));
        String what;
        switch (step.move) {
            case OPEN:
                what = "开 " + keys + "（输出 " + outputs + "）";
                break;
            case APPLY:
                what = "改输出 " + keys + "（改成 " + outputs + "）";
                break;
            case RESCUE:
                what = "救 " + keys + "：" + (step.rescue == ChannelRules.Rescue.REBUILD ? "重建会话" : "重开")
                        + (!step.split ? "" : step.openedAt == 0 ? "（先关、关完再开：开的那一半还没下达）"
                        : "（先关、关完再开：开的那一半 " + seconds(now - step.openedAt) + "前下达）")
                        + "（输出 " + outputs + "）";
                break;
            default:
                what = "关 " + keys;
                break;
        }
        return what + "，做了 " + seconds(now - step.startedAt) + "（最多 " + (step.maxMs / 1000) + " 秒）";
    }

    private String waitText(ChannelScheduler.Snapshot s) {
        String deferred = s.deferredKey == null ? "" : "；现在用不了相机，先不开 " + roleName(s.deferredKey);
        if (s.move != ChannelRules.Move.WAIT) {
            return "没在等" + deferred;
        }
        String key = s.key == null ? "" : roleName(s.key);
        String text;
        switch (s.why) {
            case STEP:
                text = "手上那一步做完";
                break;
            case LOSING:
                text = key + " 正被别人接手，我们这边的关还没关完（别的路这时一步都不动）";
                break;
            case BUSY:
                text = key + " 在途（相机层手上有动作）";
                break;
            case SURROUND_CLOSING:
                text = "环视先关完，再关座舱";
                break;
            case JUDGING:
                text = "判 " + key + " 那一次丢了 / 开不起来（关完再等 " + ChannelRules.JUDGE_DELAY_MS + " ms）";
                break;
            case QUIET:
                text = "通道安静（相机服务 " + (ChannelRules.QUIET_MS / 1000) + " 秒内报过别人引起的变化），再"
                        + channelSide.pendingText(s.pending, s.key);
                break;
            case WOKE:
                text = "车机睡醒满 " + (ChannelRules.WAKE_SETTLE_MS / 1000) + " 秒（它醒来会重新初始化相机），再"
                        + channelSide.pendingText(s.pending, s.key);
                break;
            case UNHEARD:
                text = "相机服务的通知挂上满 " + (ChannelRules.QUIET_MS / 1000) + " 秒（挂上之前别人动没动过相机听不到），再"
                        + channelSide.pendingText(s.pending, s.key);
                break;
            case RECORD_OUTPUT:
                text = "开 " + key + " 之前等它的录像输出（录制器在建）";
                break;
            case SCREEN_UNKNOWN:
                text = "屏幕知道黑没黑（进程刚起来 / 安卓刚亮），再开 " + key;
                break;
            case CLOSING:
                text = "退出 / 车机要睡：等 " + key + " 关完";
                break;
            default:
                text = s.why.name();
                break;
        }
        return text + (s.waitMs < 0 ? "" : "，最多还要 " + seconds(s.waitMs)) + deferred;
    }

    private static String askText(ChannelScheduler.Snapshot s, long now) {
        if (s.askedAt == 0) {
            return "还没问过（被拿着的一路有人要时每 " + (ChannelRules.ASK_EVERY_MS / 1000) + " 秒问一次，只问，不开）";
        }
        String asked = "上一次 " + timeText(now - s.askedAt) + "前问的";
        if (s.answeredAt < s.askedAt) {
            return asked + "，还没答回来";
        }
        return asked + "，" + (s.answered ? "问成了（收到了回放）" : "问不成（一声回放都没有：多半没连上相机服务）");
    }

    private void appendLane(StringBuilder sb, ChannelScheduler.LaneView v, long now) {
        sb.append("  ").append(roleName(v.key)).append("（相机 ").append(v.cameraId).append("）：")
                .append(conditionText(v)).append('\n');
        sb.append("    该开：").append(wantText(v, now)).append("；实际：").append(deviceText(v, now))
                .append(v.cannotOpen && !v.heldByClose ? "；现在用不了相机，主界面回到前台之前不开" : "").append('\n');
        if (v.round != 0) {
            sb.append("    这一台的一轮：").append(roundText(v, now)).append('\n');
        }
        sb.append("    会话：").append(outputsText(v, now)).append('\n');
        sb.append("    被拿着：").append(v.mark == null ? "没有"
                : (v.mark == CameraTaken.Verdict.TAKEN ? "别的程序拿着（TAKEN）" : "被拿着的另一路挡着（BLOCKED）")
                + "，" + timeText(now - v.markSince) + "前起")
                .append(v.absent ? "；不在：相机服务的缓存里没有它，" + timeText(now - v.serviceWordAt) + "前起" : "")
                .append('\n');
        sb.append("    相机服务最后一句：").append(v.absent ? "不在" : v.serviceFree == null ? "没说过"
                : (v.serviceFree ? "空闲" : "被占用") + (v.serviceWordOurs ? "（我们引起的）" : "（别人引起的）")
                + "，" + timeText(now - v.serviceWordAt) + "前").append('\n');
        sb.append("    最近一次开不起来：").append(judgedText(v.lastOpenFailure, now)).append('\n');
        sb.append("    最近一次丢了：").append(judgedText(v.lastLoss, now)).append('\n');
        sb.append("    救援梯子：").append(ladderText(v, now)).append('\n');
        sb.append("    来历：").append(historyText(StepLog.history().camera(v.cameraId))).append('\n');
        if (v.asks > 0 || v.lastAnswer != null) {
            ChannelScheduler.Answer a = v.lastAnswer;
            sb.append("    问相机服务：被拿着以来问了 ").append(v.asks).append(" 次")
                    .append(a == null ? "" : "；最后一次（第 " + a.n + " 次）" + timeText(now - a.at) + "前答："
                            + (a.absent ? "还是不在" : Boolean.TRUE.equals(a.free) ? "说空闲了" : "还被占着"))
                    .append('\n');
        }
    }

    private static String roundText(ChannelScheduler.LaneView v, long now) {
        CameraRound.Status st = v.roundStatus;
        StringBuilder sb = new StringBuilder("第 ").append(v.round).append(" 轮（")
                .append(v.roundOwnedByLane ? (v.held ? "这一路关了、还没结束的那一轮" : "这一路手上的")
                        : "另一份管线的" + roleName(v.roundOwnerKey))
                .append("，").append(timeText(now - v.roundSince)).append("前下达）：");
        switch (st.phase) {
            case OPENING:
                sb.append("在开");
                break;
            case OPEN:
                sb.append("开着");
                break;
            case LOSING:
                sb.append("在丢（丢了之后那一次关还没返回）");
                break;
            default:
                sb.append("在关");
                break;
        }
        sb.append(st.kinds().isEmpty() ? "" : "（" + st.kinds() + "）");
        if (st.outstandingSince != 0) {
            sb.append("，").append(timeText(now - st.outstandingSince)).append("前起一直有开或关没返回");
        }
        if (v.held) {
            sb.append("；被它占着：它结束之前不开这一路");
        }
        if (v.heldByClose) {
            sb.append(v.held ? "，" : "；").append("别的路不再等它");
        }
        return sb.toString();
    }

    private static String conditionText(ChannelScheduler.LaneView v) {
        switch (v.condition) {
            case STREAMING:
                return "在出画面";
            case TAKEN:
                return "被拿着";
            case RESCUING:
                return "在救";
            case GAVE_UP:
                return "停手了";
            default:
                return v.shouldOpen ? "在起来" : "没在用";
        }
    }

    private String wantText(ChannelScheduler.LaneView v, long now) {
        if (v.releasedByDark) {
            return "不该开（" + channelSide.darkText(v.key) + "）";
        }
        String unwanted = v.unwantedSince == 0 ? "" : " " + timeText(now - v.unwantedSince);
        if (!v.wantedBy.isEmpty()) {
            return v.shouldOpen ? "是（为 " + channelSide.holderNames(v.wantedBy) + "）"
                    : "不该开（退出 / 车机要睡 / 管线换下去：只关）";
        }
        return v.holding ? "保持（没人要" + unwanted + "，满 " + (ChannelRules.HOLD_MS / 1000) + " 秒关）"
                : "不该开（没人要" + unwanted + "）";
    }

    private static String deviceText(ChannelScheduler.LaneView v, long now) {
        String since = v.deviceSince == 0 ? "" : " " + timeText(now - v.deviceSince);
        String busy = v.busySince == 0 ? "" : "，相机层手上有动作 " + seconds(now - v.busySince);
        switch (v.device) {
            case OPEN:
                return "开着" + since + busy;
            case OPENING:
                return "在开" + since;
            case CLOSING:
                return "在关" + since;
            case LOSING:
                return "被接手（丢了，我们这边的关还没关完）" + since;
            default:
                return "关着" + since;
        }
    }

    private String outputsText(ChannelScheduler.LaneView v, long now) {
        StringBuilder sb = new StringBuilder();
        if (v.sessionSince == 0 || v.outputs.isEmpty()) {
            sb.append("没有");
        } else {
            sb.append("配好 ").append(timeText(now - v.sessionSince)).append("前");
            ChannelRules.OutState[] order = {
                    ChannelRules.OutState.WANTED, ChannelRules.OutState.KEPT, ChannelRules.OutState.DEAD};
            String[] names = {"要的", "留着的", "死的"};
            for (int i = 0; i < order.length; i++) {
                List<String> items = new ArrayList<>();
                for (ChannelScheduler.OutputState state : v.outputs) {
                    if (state.state == order[i]) {
                        items.add(channelSide.kindNames(java.util.EnumSet.of(state.kind)) + "（"
                                + timeText(now - state.since) + "前起）");
                    }
                }
                sb.append("；").append(names[i]).append(' ').append(items.isEmpty() ? "没有" : String.join("、", items));
            }
        }
        if (!v.handedOver.isEmpty()) {
            sb.append("；交给管线留着、等离开会话再放：").append(channelSide.kindNames(v.handedOver));
        }
        return sb.toString();
    }

    private String judgedText(ChannelScheduler.Judgement j, long now) {
        if (j == null) {
            return "没有";
        }
        boolean loss = j.origin == ChannelRules.Failure.Origin.LOSS;
        String cause = loss ? channelSide.lossText(j.reason)
                + (j.closeMs >= 0 ? "，关完用了 " + seconds(j.closeMs) : "")
                : j.reason != null && j.reason.source == CameraTaken.Reason.Source.NOT_LISTED ? "不在相机列表里"
                : channelSide.openFailText(j.reason)
                + (j.origin == ChannelRules.Failure.Origin.REOPEN ? "（救援里的重开）" : "");
        String verdict;
        switch (j.verdict) {
            case TAKEN:
                verdict = "别的程序拿着它（TAKEN）";
                break;
            case BLOCKED:
                verdict = "它自己空着，别的程序拿着相机 " + String.join("、", j.takenIds) + "，也算被拿着（BLOCKED）";
                break;
            case UNUSABLE:
                verdict = j.unusableThen == ChannelRules.UnusableThen.LADDER
                        ? "现在用不了相机，主界面一直在前：按普通故障救"
                        : j.unusableThen == ChannelRules.UnusableThen.MAIN_CAME_BACK
                        ? "现在用不了相机，主界面已经回到前台：不计次数，不用再等"
                        : "现在用不了相机，不计次数，等主界面回到前台";
                break;
            default:
                verdict = "普通故障，按救援的节奏救";
                break;
        }
        return timeText(now - j.at) + "前，" + cause + " → " + verdict;
    }

    private static String ladderText(ChannelScheduler.LaneView v, long now) {
        if (v.ladderStopped) {
            return "停手了（救了 " + CameraLiveness.MAX_CYCLES + " 轮没用"
                    + (v.stoppedAt == 0 ? "" : "，" + timeText(now - v.stoppedAt) + "前")
                    + "；等登记表变了、相机服务报它空闲、或者亮屏再试）";
        }
        if (v.resting) {
            return "连着救 " + CameraLiveness.MAX_ATTEMPTS + " 次没用，歇 " + (CameraLiveness.COOL_OFF_MS / 1000)
                    + " 秒（已 " + v.cycles + " 轮）";
        }
        if (v.judging) {
            return "丢了 / 开不起来，等判";
        }
        if (v.attempts > 0) {
            return "第 " + v.attempts + " 次（第 " + (v.cycles + 1) + " 轮）";
        }
        return v.lostForRescue ? "丢了、判成普通故障，等救" : "没在救";
    }

    private static Set<ChannelRules.Kind> kindsOf(Set<ChannelRules.Out> outs) {
        Set<ChannelRules.Kind> kinds = java.util.EnumSet.noneOf(ChannelRules.Kind.class);
        for (ChannelRules.Out out : outs) {
            kinds.add(out.kind);
        }
        return kinds;
    }

    private Set<String> recordPlanKeys() {
        Set<String> keys = new java.util.LinkedHashSet<>();
        if (!CameraNeeds.current().isHeld(CameraNeeds.Holder.RECORDING)) {
            return keys;
        }
        keys.addAll(recordingPlan.isEmpty() ? enabledActiveKeys() : recordingPlan.keySet());
        return keys;
    }

    private static final class Reports implements CameraCallback {
        private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());
        private final java.lang.ref.WeakReference<MultiCameraManager> manager;
        private final ChannelScheduler.Pipeline channel;

        Reports(MultiCameraManager manager, ChannelScheduler.Pipeline channel) {
            this.manager = new java.lang.ref.WeakReference<>(manager);
            this.channel = channel;
        }

        private void status(String cameraId, String status) {
            MultiCameraManager m = manager.get();
            StatusCallback cb = m == null ? null : m.statusCallback;
            if (cb != null) {
                cb.onCameraStatusUpdate(cameraId, status);
            }
        }

        @Override
        public void onCameraOpened(String cameraId) {
            AppLog.d(TAG, "Callback: Camera " + cameraId + " opened");
            MAIN.post(() -> channel.onOpened(cameraId));
            status(cameraId, STATUS_OPENED);
        }

        @Override
        public void onCameraConfigured(String cameraId) {
            AppLog.d(TAG, "Callback: Camera " + cameraId + " configured");
            MAIN.post(channel::onCameraEvent);
            status(cameraId, STATUS_PREVIEW_STARTED);
        }

        @Override
        public void onCameraClosed(String cameraId) {
            AppLog.d(TAG, "Callback: Camera " + cameraId + " closed");
            MAIN.post(() -> channel.onClosed(cameraId));
            status(cameraId, STATUS_CLOSED);
        }

        @Override
        public void onCameraError(String cameraId, int errorCode) {
            AppLog.e(TAG, "Callback: Camera " + cameraId + " error: " + errorCode + " - " + getErrorMessage(errorCode));
            MAIN.post(channel::onCameraEvent);
            status(cameraId, STATUS_ERROR_PREFIX + errorCode);
        }

        @Override
        public void onFirstFrame(String cameraId) {
            MAIN.post(channel::onCameraEvent);
        }

        @Override
        public void onLossStarted(String cameraId, int code) {
            MAIN.post(() -> channel.onLossStarted(cameraId, code));
        }

        @Override
        public void onLossClosed(String cameraId, int code, long lostAt, long closeMs) {
            MAIN.post(() -> channel.onLossClosed(cameraId, closeMs));
        }

        @Override
        public void onOpenFailed(String cameraId, CameraTaken.Reason reason) {
            MAIN.post(() -> channel.onOpenFailed(cameraId, reason));
        }

        @Override
        public void onOutputDropped(String cameraId, ChannelRules.Out out, SingleCamera.Drop why) {
            MAIN.post(() -> channel.onOutputDropped(cameraId, out, why));
        }

        @Override
        public void onPreviewSizeChosen(String cameraId, Size previewSize) {
            AppLog.d(TAG, "Callback: Camera " + cameraId + " preview size: " + previewSize);
            MultiCameraManager m = manager.get();
            if (m == null) {
                return;
            }
            m.laneHandler.post(() -> m.onSizeResolved(cameraId));
            for (Map.Entry<String, SingleCamera> entry : m.cameras.entrySet()) {
                if (entry.getValue().getCameraId().equals(cameraId)) {
                    if (m.previewSizeCallback != null) {
                        m.previewSizeCallback.onPreviewSizeChosen(entry.getKey(), cameraId, previewSize);
                    }
                }
            }
        }
    }

    private static final class LanePort implements ChannelScheduler.CameraPort {
        private final SingleCamera camera;

        LanePort(SingleCamera camera) {
            this.camera = camera;
        }

        @Override
        public String cameraId() {
            return camera.getCameraId();
        }

        @Override
        public boolean open(Set<ChannelRules.Out> outputs, SingleCamera.OpenKind kind) {
            return camera.open(outputs, kind);
        }

        @Override
        public boolean applyOutputs(Set<ChannelRules.Out> outputs) {
            return camera.applyOutputs(outputs);
        }

        @Override
        public boolean rebuildSession(Set<ChannelRules.Out> outputs) {
            return camera.rebuildSession(outputs);
        }

        @Override
        public void close(String why) {
            camera.closeCamera(why);
        }

        @Override
        public void resolveSize() {
            camera.resolveSize();
        }

        @Override
        public boolean sizeResolved() {
            return camera.resolvedSize() != null;
        }

        @Override
        public boolean deviceOpen() {
            return camera.isCameraOpened();
        }

        @Override
        public boolean holdsOrIsOpening() {
            return camera.holdsOrIsOpening();
        }

        @Override
        public long busySince() {
            return camera.busySince();
        }

        @Override
        public CameraRound round() {
            return camera.currentRound();
        }

        @Override
        public boolean owns(CameraRound round) {
            return camera.owns(round);
        }

        @Override
        public SingleCamera.LastClose lastClose() {
            return camera.lastClose();
        }

        @Override
        public SessionCounts.Snapshot sessionCounts() {
            return camera.sessionCounts();
        }

        @Override
        public long lastResultAt() {
            return camera.lastResultAt();
        }

        @Override
        public long captureFailures() {
            return camera.captureFailures();
        }

        @Override
        public long lostBuffers() {
            return camera.lostBuffers();
        }

        @Override
        public String describeBusy() {
            return camera.busyKinds();
        }

        @Override
        public SingleCamera.SessionOutputs sessionOutputs() {
            return camera.sessionOutputs();
        }

        @Override
        public boolean stillCarries(ChannelRules.Out out) {
            return camera.stillCarries(out);
        }

        @Override
        public Set<ChannelRules.Out> declaredOutputs() {
            return camera.declaredOutputs();
        }

        @Override
        public Set<ChannelRules.Out> deadInSession() {
            return camera.deadInSession();
        }

        @Override
        public long firstFrameAt() {
            return camera.firstFrameOfSessionAt();
        }

        @Override
        public long progressAgeMs() {
            return camera.progressAgeMs();
        }

        @Override
        public int sessionGeneration() {
            return camera.sessionGeneration();
        }

        @Override
        public long longestFrameGapSince(long since) {
            return camera.longestFrameGapSince(since);
        }

        @Override
        public String lastErrorName() {
            return camera.lastErrorName();
        }

        @Override
        public void dropped(ChannelRules.Out out, SingleCamera.Drop why) {
            SingleCamera.RecordDropped listener = camera.dropListener(out);
            if (listener != null) {
                listener.onDropped(why);
            }
        }

        @Override
        public void outputStates(Map<ChannelRules.Out, ChannelScheduler.OutputState> states) {
            camera.noteOutputStates(states);
        }
    }

    private final class ChannelSide implements ChannelScheduler.PipelineHost {

        private final Map<String, String> ids = new java.util.concurrent.ConcurrentHashMap<>();

        void noteIds(Map<String, ChannelScheduler.CameraPort> ports) {
            for (Map.Entry<String, ChannelScheduler.CameraPort> entry : ports.entrySet()) {
                ids.put(entry.getKey(), entry.getValue().cameraId());
            }
        }

        MultiCameraManager owner() {
            return MultiCameraManager.this;
        }

        @Override
        public Set<String> recordPlan() {
            return recordPlanKeys();
        }

        @Override
        public ChannelRules.RecordPrep recordPrep(String key) {
            return recordPrepOf(key);
        }

        @Override
        public boolean writing(String key) {
            return MultiCameraManager.this.writing(key);
        }

        @Override
        public void frontCabinRetired(String key) {
            retireFrontCabin(key);
        }

        @Override
        public void retired() {
            laneHandler.removeCallbacks(leftoversTask);
            AppLog.i(TAG, "pipeline retired from the channel scheduler");
        }

        @Override
        public void needs(Set<CameraNeeds.Holder> holders, List<String> recordKeys) {
            com.kooo.evcam.blackbox.BlackBox.note("登记表：" + holderCodes(holders)
                    + (recordKeys.isEmpty() ? "" : "（录 " + roles(recordKeys) + "）"));
        }

        @Override
        public void holding(List<String> keys, Set<ChannelRules.Kind> outlets) {
            boolean dark = com.kooo.evcam.screen.ScreenState.dark();
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：没人要 " + roles(keys) + " 了：" + (dark
                    ? "熄屏还不到 " + (ChannelRules.HOLD_MS / 1000) + " 秒、前台服务在，保持到熄屏满 "
                    + (ChannelRules.HOLD_MS / 1000) + " 秒"
                    : "亮屏、前台服务在，保持 " + (ChannelRules.HOLD_MS / 1000) + " 秒")
                    + "（画面接着送进 " + kindNames(outlets) + "）" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void holdCancelled(List<String> keys, Set<CameraNeeds.Holder> by) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：" + roles(keys) + " 保持取消（" + holderCodes(by) + " 又要了）");
        }

        @Override
        public void recognized(String key, String cameraId, boolean absent) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + cameraId + "（" + roleName(key) + "）还没开，相机服务说它"
                    + (absent ? "不在" : "被占用、不是我们") + " → 不抢，等它空出来（每 "
                    + (ChannelRules.ASK_EVERY_MS / 1000) + " 秒问一次相机服务，只问，不开）");
        }

        @Override
        public void judged(ChannelScheduler.Judgement j) {
            String who = j.cameraId + "（" + roleName(j.key) + "）";
            String line;
            if (j.origin == ChannelRules.Failure.Origin.LOSS) {
                String head = "相机 " + who + " 丢了（" + lossText(j.reason) + "）"
                        + (j.closeMs >= 0 ? "，关完用了 " + seconds(j.closeMs) : "") + "；";
                switch (j.verdict) {
                    case TAKEN:
                        line = head + (j.absent ? "相机服务的缓存里没有它（不在）"
                                : j.serviceFree == null ? "相机服务没说过它空闲" : "相机服务一直没说它空闲")
                                + " → 别的程序拿着它：不抢，每 " + (ChannelRules.ASK_EVERY_MS / 1000)
                                + " 秒问一次相机服务（只问，不开）";
                        break;
                    case BLOCKED:
                        line = head + "它自己空着，别的程序拿着相机 " + String.join("、", j.takenIds)
                                + " → 也算被拿着，等都放开再开";
                        break;
                    case UNUSABLE:
                        line = head + (j.unusableThen == ChannelRules.UnusableThen.LADDER
                                ? "主界面一直在前也用不了相机 → 按普通故障，按救援的节奏重开"
                                : j.unusableThen == ChannelRules.UnusableThen.MAIN_CAME_BACK
                                ? "现在用不了相机，主界面在这之后回到了前台 → 不计次数，不用再等"
                                : "现在用不了相机 → 不计次数，等主界面回到前台");
                        break;
                    default:
                        line = head + (!j.heardAnything ? "相机服务从没报过空闲 / 被占用 → 认不出被拿走，按普通故障救"
                                : "相机服务说它空闲" + wordWhen(j.wordBeforeCloseMs) + " → 普通故障，按救援的节奏重开");
                        break;
                }
            } else {
                boolean reopen = j.origin == ChannelRules.Failure.Origin.REOPEN;
                String head = "通道：" + (reopen ? "救 " + roleName(j.key) + " 重开" : "开 " + roleName(j.key))
                        + " → 开不起来" + (j.reason != null && j.reason.source == CameraTaken.Reason.Source.NOT_LISTED
                        ? "：相机 " + j.cameraId + " 不在相机列表里" : "（" + openFailText(j.reason) + "）");
                switch (j.verdict) {
                    case TAKEN:
                        line = head + " → 别的程序拿着它：不抢，每 " + (ChannelRules.ASK_EVERY_MS / 1000)
                                + " 秒问一次（只问，不开）";
                        break;
                    case BLOCKED:
                        line = head + "，别的程序拿着相机 " + String.join("、", j.takenIds) + " → 也算被拿着，等都放开再开";
                        break;
                    case UNUSABLE:
                        line = head + (j.unusableThen == ChannelRules.UnusableThen.LADDER
                                ? " → 主界面一直在前也用不了：按普通故障，按救援的节奏，第 " + Math.max(1, j.attempt) + " 次"
                                : j.unusableThen == ChannelRules.UnusableThen.MAIN_CAME_BACK
                                ? " → 不计次数；主界面已经回到前台，不用再等"
                                : " → 不计次数，等主界面回到前台");
                        break;
                    default:
                        line = head + (j.heardAnything ? "" : "（相机服务从没报过空闲 / 被占用，认不出被拿走）")
                                + " → 普通故障，按救援的节奏，第 " + Math.max(1, j.attempt) + " 次";
                        break;
                }
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant(line);
        }

        @Override
        public void released(String key, String cameraId, CameraTaken.Verdict was, long heldMs, boolean asked,
                             boolean stillHeld) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("相机 " + cameraId + "（" + roleName(key) + "）放开了（"
                    + (was == CameraTaken.Verdict.BLOCKED ? "挡着它的那一路放开了；被挡了 "
                    : (asked ? "问出来的" : "相机服务报的") + "；被拿走 ") + duration(heldMs) + "）"
                    + (stillHeld ? "；这一台上一轮的开或关还没返回，返回之前不开"
                    : "：等通道安静 " + (ChannelRules.QUIET_MS / 1000) + " 秒，单独开"));
        }

        @Override
        public void stopLifted(String key, ChannelRules.Event.Cause cause, Set<CameraNeeds.Holder> holders) {
            String why = cause == ChannelRules.Event.Cause.SCREEN_ON ? "亮屏了"
                    : cause == ChannelRules.Event.Cause.SERVICE_FREE ? "相机服务报它空闲"
                    : "登记表变了（" + holderCodes(holders) + "）";
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：" + why + "，停手的 " + roleName(key) + " 重新救");
        }

        @Override
        public void surroundInDark(boolean kept, ChannelRules.Event.Cause why, Integer sentry, boolean keepSetting,
                                   boolean recording, boolean recordsSurround) {
            String keptText = recordsSurround ? "环视留下（录像）"
                    : recording ? "环视不用（录像计划里没有环视）"
                    : why == ChannelRules.Event.Cause.SENTRY_ON ? "环视留下（没在录：「这一趟要录」立着的话录像接着开）"
                    : "环视留下（没在录）";
            String line;
            switch (why) {
                case DARK_ONSET:
                    line = kept ? "通道：熄屏，哨兵 " + sentryText(sentry) + "、熄屏持续录制开 → " + keptText
                            : "通道：熄屏，环视放开（" + (!keepSetting ? "熄屏持续录制关着"
                            : sentry == null ? "哨兵读不到" : "哨兵关") + "）";
                    break;
                case SENTRY_ON:
                    line = "通道：熄屏中哨兵变成 " + sentryText(sentry) + " → "
                            + (kept ? keptText : "环视不开（熄屏持续录制关着）");
                    break;
                case SENTRY_OFF:
                    line = "通道：熄屏中哨兵关了 → 环视放开";
                    break;
                default:
                    line = "通道：车机要睡（安卓熄屏）→ 环视放开；醒来不为它开（哨兵关了再开、或者人回来才开）";
                    break;
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant(line + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        private String sentryText(Integer sentry) {
            return sentry != null && sentry == 2 ? "布防" : "开";
        }

        String darkText(String key) {
            return CameraSlots.KEY_SURROUND.equals(key) ? "熄屏：环视放开"
                    : closeWhyText(ChannelRules.Why.DARK_RELEASE);
        }

        @Override
        public void gaveUp(String key) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：救 " + roleName(key) + " 连着救 "
                    + CameraLiveness.MAX_ATTEMPTS + " 次没用，歇 " + (CameraLiveness.COOL_OFF_MS / 1000) + " 秒");
        }

        @Override
        public void stopped(String key, String lastError) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：救 " + roleName(key) + " 救了 "
                    + CameraLiveness.MAX_CYCLES + " 轮没用，停手：等登记表变了、相机服务报它空闲、或者亮屏再试（最后一次报错 "
                    + (lastError == null ? "没有" : lastError) + "）");
        }

        @Override
        public void waiting(ChannelScheduler.Wait wait) {
            String line;
            switch (wait.why) {
                case LOSING:
                case BUSY:
                    line = "通道：等 " + roleName(wait.key) + " 在途（" + (wait.busy.isEmpty() ? "" : wait.busy + " ")
                            + String.format(java.util.Locale.US, "%.1f s", wait.agoMs / 1000f) + "）再动别的";
                    break;
                case QUIET:
                    line = "通道：相机服务 " + seconds(wait.agoMs) + "前报了别人引起的变化"
                            + (wait.wordCameraId == null ? "" : "（" + wait.wordCameraId + " "
                            + (wait.wordAbsent ? "不在" : Boolean.TRUE.equals(wait.wordFree) ? "空闲"
                            : Boolean.FALSE.equals(wait.wordFree) ? "被占用" : "?")
                            + (wait.weHoldIt ? "，我们开着它" : "") + "）")
                            + "，安静满 " + (ChannelRules.QUIET_MS / 1000) + " 秒再" + pendingText(wait.pending, wait.key);
                    break;
                case WOKE:
                    line = "通道：车机 " + seconds(wait.agoMs) + "前睡醒，等它把相机重新初始化完，醒来满 "
                            + (ChannelRules.WAKE_SETTLE_MS / 1000) + " 秒再" + pendingText(wait.pending, wait.key);
                    break;
                case UNHEARD:
                    line = "通道：相机服务的通知 " + seconds(wait.agoMs) + "前才挂上，之前别人动没动过相机听不到，听满 "
                            + (ChannelRules.QUIET_MS / 1000) + " 秒再" + pendingText(wait.pending, wait.key);
                    break;
                case RECORD_OUTPUT:
                    line = "通道：开 " + roleName(wait.key) + " 之前先等它的录像输出（录制器在建，最多 "
                            + (ChannelRules.RECORD_OUTPUT_WAIT_MS / 1000) + " 秒）";
                    break;
                case SCREEN_UNKNOWN:
                    line = "通道：屏幕还不知道黑没黑（进程刚起来 / 安卓刚亮），先不开 " + roleName(wait.key);
                    break;
                default:
                    return;
            }
            com.kooo.evcam.blackbox.BlackBox.note(line);
        }

        @Override
        public void held(ChannelScheduler.Held h) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：" + roleName(h.key) + "（相机 " + h.cameraId + "）这一台的第 "
                    + h.round + " 轮 " + duration(h.ms) + "还有开或关没返回（"
                    + (h.ownRound ? "这一路的" : "另一份管线的" + roleName(h.ownerKey))
                    + (h.kinds.isEmpty() ? "" : "，" + h.kinds) + "）：返回之前不开它，别的路照常");
        }

        @Override
        public void heldEnded(String key, String cameraId, int round, long ms, CameraTaken.Verdict mark, boolean wanted) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：" + roleName(key) + "（相机 " + cameraId + "）第 " + round
                    + " 轮那一下返回了（没返回了 " + duration(ms) + "）："
                    + (!wanted ? "眼下没人要它，不开"
                    : mark == CameraTaken.Verdict.TAKEN ? "别的程序拿着它，等它空出来再开"
                    : mark == CameraTaken.Verdict.BLOCKED ? "也算被拿着，等都放开再开"
                    : "照常开"));
        }

        @Override
        public void deferred(String key, ChannelScheduler.Unusable why) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：现在用不了相机（"
                    + (why == ChannelScheduler.Unusable.REPORTED ? "打开时报了用不了相机，等主界面回到前台"
                    : why == ChannelScheduler.Unusable.NO_SERVICE ? "主界面不在前，前台服务不在"
                    : "主界面不在前，前台服务是后台起的") + "），先不开 " + roleName(key));
        }

        @Override
        public void recordWaitEnded(String key, long waitedMs, boolean withRecord) {
            com.kooo.evcam.blackbox.BlackBox.note("通道：开 " + roleName(key) + " 之前等录像输出："
                    + (withRecord ? "等了 " + seconds(waitedMs) + "，带着录像输出开"
                    : (ChannelRules.RECORD_OUTPUT_WAIT_MS / 1000) + " 秒还没好，先开"));
        }

        @Override
        public void stepEnded(ChannelScheduler.StepReport r) {
            String name = roleName(r.key);
            String result;
            if (r.failure != null) {
                result = "没做完：" + (r.failure.origin == ChannelRules.Failure.Origin.LOSS
                        ? "这一步里丢了（" + lossText(r.failure.reason) + "）"
                        : "开不起来（" + openFailText(r.failure.reason) + "）")
                        + "，做了 " + seconds(r.durationMs) + "（" + wallClock(r.startedAt) + " 开始）"
                        + (r.configuredMs >= 0 ? "，配好过（" + seconds(r.configuredMs) + "）" : "");
            } else if (r.dropped != null) {
                result = "没做完：关了旧设备，不再开（" + (r.dropped == ChannelRules.Why.UNUSABLE ? "现在用不了相机"
                        : r.dropped == ChannelRules.Why.SCREEN_UNKNOWN ? "屏幕不知道黑没黑" : closeWhyText(r.dropped))
                        + "），做了 " + seconds(r.durationMs) + "（" + wallClock(r.startedAt) + " 开始）";
            } else if (r.timedOut) {
                result = (ChannelRules.STEP_MAX_MS / 1000) + " 秒没出画面" + (r.move == ChannelRules.Move.OPEN
                        ? "，先往下走（由救援接手）" : "（由救援接手）")
                        + "；" + (r.configuredMs >= 0 ? "配好 " + seconds(r.configuredMs) : "没配好");
            } else {
                result = (r.configuredMs >= 0 && r.move != ChannelRules.Move.OPEN
                        ? "配好 " + seconds(r.configuredMs) + "、" : "")
                        + "出画面 " + seconds(Math.max(0, r.frameMs));
            }
            if (r.counts != null && (r.failure != null || r.timedOut)) {
                result += "；" + SingleCamera.countsText(r.counts);
            }
            String line;
            switch (r.move) {
                case OPEN:
                    line = "通道：开 " + name + "（为 " + holderNames(r.forWhom) + "，输出 " + kindNames(r.outputs) + "）→ "
                            + result;
                    break;
                case APPLY:
                    if (r.why == ChannelRules.Why.DEAD) {
                        line = "通道：马上摘 " + name + " 的" + kindNames(r.removed) + "（" + deadText(r.removed) + "）"
                                + (r.added.isEmpty() ? "" : "；顺带加 " + kindNames(r.added)) + " → " + result;
                    } else {
                        line = "通道：改输出 " + name + "：加 " + kindNames(r.added)
                                + (r.removed.isEmpty() ? "" : "；顺带摘 " + kindNames(r.removed)) + " → " + result;
                    }
                    break;
                default:
                    line = "通道：救 " + name + "（" + (r.ageMs >= 0 ? seconds(r.ageMs) + "没画面" : "关着：丢了 / 开不起来")
                            + "），第 " + r.attempt + " 次：" + (r.rescue == ChannelRules.Rescue.REBUILD ? "重建会话" : "重开")
                            + " → " + result;
                    break;
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant(line + othersText(r.others));
        }

        @Override
        public void opening(ChannelScheduler.StepContext c) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：" + (c.move == ChannelRules.Move.RESCUE ? "救" : "开") + " "
                    + roleName(c.key) + " 时的情形：" + contextText(c));
        }

        private String contextText(ChannelScheduler.StepContext c) {
            ChannelScheduler.Vehicle v = c.vehicle;
            StringBuilder sb = new StringBuilder("哨兵 ").append(v.sentry == null ? "读不到"
                    : v.sentry + (v.sentry == 0 ? "（关）" : v.sentry == 1 ? "（开）" : v.sentry == 2 ? "（布防）" : ""));
            sb.append("；点火").append(changedText(v.sinceIgnitionMs)).append("、主驾门").append(changedText(v.sinceDoorMs))
                    .append("、屏幕电源事件").append(changedText(v.sinceScreenEventMs));
            sb.append("；主界面").append(c.mainForeground ? "在前" : "在后台")
                    .append("（importance ").append(v.importance < 0 ? "?" : String.valueOf(v.importance)).append('）');
            sb.append("；相机服务").append(c.wordAgoMs < 0 ? "没说过它"
                    : " " + duration(c.wordAgoMs) + "前说" + (c.wordAbsent ? "不在" : Boolean.TRUE.equals(c.wordFree)
                    ? "空闲" : Boolean.FALSE.equals(c.wordFree) ? "被占用" : "?") + (c.wordOurs ? "（我们引起的）" : "（别人引起的）"));
            sb.append("；我们").append(c.sinceCloseMs < 0 ? "没有关过它的记录"
                    : "上一次关它 " + duration(c.sinceCloseMs) + "前、关了 " + seconds(c.closeMs));
            if (c.heldMs >= 0) {
                sb.append("；车机拿过它 ").append(duration(c.heldMs)).append("、").append(duration(c.releasedAgoMs)).append("前放开");
            }
            if (c.surround != null) {
                sb.append("；环视").append(c.surround == ChannelScheduler.SurroundState.STREAMING ? "在出画面"
                        : c.surround == ChannelScheduler.SurroundState.OPEN ? "开着、没在出画面" : "关着");
                if (c.surround != ChannelScheduler.SurroundState.CLOSED && c.surroundHistory != null) {
                    CameraHistory.Camera h = c.surroundHistory;
                    sb.append("；环视：").append(lineageText(h.lastOrdinal, h.lastReset, h.lastResetWall, h.sinceWall));
                }
            } else if (CameraSlots.KEY_SURROUND.equals(c.key)) {
                CameraHistory.Camera h = c.history;
                sb.append("；环视：").append(h == null ? lineageText(1, null, 0, 0)
                        : lineageText(h.opens + 1, h.reset, h.resetWall, h.sinceWall));
            }
            return sb.toString();
        }

        private String lineageText(int ordinal, CameraHistory.Reset reset, long resetWall, long sinceWall) {
            if (ordinal <= 0) {
                return "第几次打开不知道（这一台是 2.11.5 之前开的，或者来历还没读回来）";
            }
            if (reset == null) {
                return "记录开始以来第 " + ordinal + " 次打开（" + (sinceWall > 0 ? "记录从 " + wallText(sinceWall) + " 起，" : "")
                        + "之前的重置不知道）";
            }
            return "车机重新初始化后第 " + ordinal + " 次打开（上次重置：" + resetText(reset)
                    + (resetWall > 0 ? "，" + wallText(resetWall) + "，" + timeText(System.currentTimeMillis() - resetWall) + "前"
                    : "") + "）";
        }

        private String resetText(CameraHistory.Reset reset) {
            switch (reset) {
                case BOOT:
                    return "车机开机";
                case TAKEN:
                    return "别的程序拿了它又空出来";
                case WOKE:
                    return "车机睡醒（照它醒来会重新初始化相机算）";
                default:
                    return "它在相机服务里没了又回来";
            }
        }

        private String wallText(long wall) {
            return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date(wall));
        }

        @Override
        public void coupling(ChannelScheduler.Coupling c) {
            StringBuilder sb = new StringBuilder();
            switch (c.phase) {
                case END:
                    sb.append("通道：座舱关完时环视：").append(closedText(c, true)).append("；")
                            .append(lastResultText(c, true)).append("；开始关以来")
                            .append(gapsText(java.util.Collections.singletonList(c.surround)));
                    break;
                case AFTER_1S:
                    sb.append("通道：座舱关完 ").append(seconds(c.measuredAt - c.endedAt)).append("后环视（")
                            .append(closedText(c, false)).append("）：")
                            .append(c.deliveredAfterEnd() ? "关完以后出过画面" : "关完以后没出过画面")
                            .append("（").append(lastResultText(c, false)).append("）");
                    break;
                default:
                    if (c.kind == ChannelScheduler.Coupling.Kind.PLANNED) {
                        sb.append("通道：关 ").append(roles(c.keys)).append("（").append(closeWhyText(c.why))
                                .append("）之后 ").append(ChannelScheduler.AFTERMATH_MS / 1000).append(" 秒：")
                                .append(gapsText(c.others.isEmpty()
                                        ? java.util.Collections.singletonList(c.surround) : c.others));
                    } else {
                        sb.append("通道：座舱关完 ").append(ChannelScheduler.AFTERMATH_MS / 1000).append(" 秒后环视（")
                                .append(closedText(c, false)).append("）：")
                                .append(gapsText(java.util.Collections.singletonList(c.surround)));
                    }
                    sb.append("；").append(lastResultText(c, false)).append("；").append(c.deliveredAfter < 0
                            ? "关完 1 秒后没量到" : c.deliveredAfter == 1 ? "关完 1 秒后出过画面" : "关完 1 秒后没出过画面");
                    break;
            }
            sb.append("；失败 / 丢缓冲（开始关以来）：").append(troubleText(c.trouble));
            if (c.phase != ChannelScheduler.Coupling.Phase.AFTER_1S) {
                ChannelScheduler.Vehicle v = c.vehicle;
                sb.append("；点火 ").append(v.ignition == null ? "读不到" : ignitionText(v.ignition))
                        .append("（").append(v.sinceIgnitionMs < 0 ? "起来以后没变过" : duration(v.sinceIgnitionMs) + "前变过")
                        .append("）；主界面").append(c.mainForeground ? "在前" : "在后台")
                        .append("；环视：").append(lineageText(c.lineage, c.lineageReset, c.lineageResetWall, 0));
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant(sb + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        private String closedText(ChannelScheduler.Coupling c, boolean withTimes) {
            String lane = c.keys.isEmpty() ? "?" : roleName(c.keys.get(0));
            long ms = c.endedMs.isEmpty() ? -1 : c.endedMs.get(0);
            switch (c.kind) {
                case LOSS:
                    return lane + " 丢了" + (withTimes ? "（" + lossText(c.reason) + "），关了 " + seconds(Math.max(0, ms))
                            : "：" + lossText(c.reason));
                case REOPEN:
                    return "救 " + lane + " 重开时关旧设备" + (withTimes ? "，关了 " + seconds(Math.max(0, ms)) : "");
                default:
                    if (!withTimes) {
                        return "关 " + roles(c.keys) + "，" + closeWhyText(c.why);
                    }
                    List<String> parts = new ArrayList<>();
                    for (int i = 0; i < c.keys.size(); i++) {
                        long each = i < c.endedMs.size() ? c.endedMs.get(i) : -1;
                        parts.add(roleName(c.keys.get(i)) + (each < 0 ? " 到点还没关完" : " " + seconds(each)));
                    }
                    return "关 " + String.join("、", parts) + "（" + closeWhyText(c.why) + "）";
            }
        }

        private String lastResultText(ChannelScheduler.Coupling c, boolean fromStart) {
            long afterStart = c.lastResultAfterStartMs();
            if (afterStart == Long.MIN_VALUE) {
                return "环视还没出过画面";
            }
            if (!fromStart) {
                return "最后一帧在关完" + relativeText(c.lastResultAfterEndMs());
            }
            StringBuilder sb = new StringBuilder("环视最后一帧在开始关").append(relativeText(afterStart));
            for (int i = 0; i < c.keys.size() && i < c.endedMs.size(); i++) {
                long ended = c.endedMs.get(i);
                if (ended >= 0) {
                    sb.append("、").append(roleName(c.keys.get(i))).append("关完").append(relativeText(afterStart - ended));
                }
            }
            return sb.toString();
        }

        private String relativeText(long ms) {
            long abs = Math.abs(ms);
            String amount = abs < 1_000L ? abs + " ms" : seconds(abs);
            return ms >= 0 ? "后 +" + amount : "前 " + amount;
        }

        private String troubleText(List<ChannelScheduler.Trouble> trouble) {
            List<String> parts = new ArrayList<>();
            for (ChannelScheduler.Trouble t : trouble) {
                parts.add(roleName(t.key) + " " + t.failures + " / " + t.lost);
            }
            return parts.isEmpty() ? "没有" : String.join("、", parts);
        }

        private String ignitionText(int code) {
            return ignitionCode(code);
        }

        @Override
        public void rescueAftermath(String key, long stepMs, long measuredMs, ChannelRules.Move next, String nextKey,
                                    List<ChannelScheduler.Other> others) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：救 " + roleName(key) + " 之后接着量到下一步开始（救那一步量了 "
                    + seconds(stepMs) + "，一共量了 " + seconds(measuredMs) + "；"
                    + (next == null ? (ChannelScheduler.AFTERMATH_MS / 1000) + " 秒里没有下一步"
                    : "下一步：" + stepName(next) + " " + roleName(nextKey)) + "）：" + gapsText(others)
                    + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        private String stepName(ChannelRules.Move move) {
            switch (move) {
                case OPEN:
                    return "开";
                case APPLY:
                    return "改输出";
                case RESCUE:
                    return "救";
                case CLOSE:
                    return "关";
                default:
                    return "动";
            }
        }

        private String changedText(long agoMs) {
            return agoMs < 0 ? "起来以后没变过" : " " + duration(agoMs) + "前变过";
        }

        @Override
        public void recorded(ChannelScheduler.StepRecord r) {
            ChannelScheduler.StepContext c = r.context;
            ChannelScheduler.Vehicle v = c.vehicle;
            StepStats.Builder b = new StepStats.Builder()
                    .step(System.currentTimeMillis(), c.key, c.cameraId, r.move, r.result, r.ms)
                    .configured(r.configuredMs)
                    .error(r.reason == null ? null : r.reason.source + (r.reason.code == 0 ? "" : ":" + r.reason.code))
                    .counts(r.counts)
                    .oldClose(r.oldCloseMs)
                    .vehicle(v.sentry, v.sinceIgnitionMs, v.sinceDoorMs, v.sinceScreenEventMs, v.importance)
                    .main(c.mainForeground)
                    .lastClose(c.sinceCloseMs, c.closeMs)
                    .released(c.heldMs, c.releasedAgoMs)
                    .word(c.wordAgoMs, c.wordAgoMs < 0 ? null : c.wordOurs)
                    .surround(c.surround == null ? null : c.surround.name(),
                            r.surround == null ? -1 : r.surround.gapMs,
                            r.surround == null ? null : r.surround.sessionChanged)
                    .closeKind(r.closeKind)
                    .lineage(r.lineage, r.lineageReset == null ? null : r.lineageReset.name())
                    .surroundFirst(r.surroundFirstStartMs, r.surroundFirstCabinMs);
            ChannelScheduler.Coupling coupling = r.coupling;
            if (coupling != null) {
                b.coupling(coupling.keys, coupling.kind == ChannelScheduler.Coupling.Kind.PLANNED
                                ? (coupling.why == null ? null : coupling.why.name())
                                : coupling.reason == null ? coupling.kind.name()
                                : coupling.reason.source + (coupling.reason.code == 0 ? "" : ":" + coupling.reason.code),
                        coupling.lastResultAfterEndMs(), coupling.deliveredAfter,
                        coupling.surround.ours == null ? null : coupling.surround.ours.name(), coupling.surround.oursAtMs)
                        .ignition(v.ignition == null ? null : ignitionCode(v.ignition));
            }
            StepLog.append(context, b.build());
        }

        private String wallClock(long uptimeMs) {
            long wall = System.currentTimeMillis() - (android.os.SystemClock.uptimeMillis() - uptimeMs);
            return new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(wall));
        }

        @Override
        public void openTrail(List<String> keys, List<Long> ms) {
            List<String> trail = new ArrayList<>();
            for (int i = 0; i < keys.size(); i++) {
                noteStep(trail, keys.get(i), ms.get(i));
            }
            noteTrail("按次序开相机", trail, " → ");
        }

        @Override
        public void closing(List<String> keys, ChannelRules.Why why) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：关 " + roles(keys) + "（" + closeWhyText(why) + "）"
                    + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void sealing(List<String> keys, ChannelRules.Why why) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：要关 " + roles(keys) + "（" + closeWhyText(why)
                    + "），先收尾：录像封好文件再关，最多等 " + (ChannelRules.SEAL_MAX_MS / 1000) + " 秒"
                    + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void sealed(String key, long waitedMs, boolean timedOut) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant(timedOut
                    ? "通道：" + roleName(key) + " 等了 " + seconds(waitedMs) + "，录像文件还没封好，不再等，照常关"
                    : "通道：" + roleName(key) + " 录像文件封好了（等了 " + seconds(waitedMs) + "），照常关");
        }

        @Override
        public void sealCalledOff(String key, long ms) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：" + roleName(key) + " 不关了（收尾 " + seconds(ms)
                    + " 后），录像照常加入" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void closeTimedOut(List<String> keys, long maxMs, boolean surround) {
            if (surround) {
                com.kooo.evcam.blackbox.BlackBox.noteImportant("关相机：环视等了 " + (maxMs / 1000)
                        + " 秒还没关完（相机服务卡住？），先关座舱" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
                return;
            }
            StringBuilder stuck = new StringBuilder();
            for (String key : keys) {
                stuck.append(stuck.length() > 0 ? "、" : "").append(roleName(key)).append("(")
                        .append(ids.containsKey(key) ? ids.get(key) : "?").append(")");
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant("关相机：座舱等了 " + (maxMs / 1000)
                    + " 秒还没关完：" + stuck + "，不再等" + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void closeRound(String surroundKey, long surroundMs, boolean surroundTimedOut,
                               List<String> cabinKeys, List<Long> cabinMs, List<ChannelScheduler.Carried> carried,
                               List<ChannelScheduler.Other> others) {
            List<String> cabins = new ArrayList<>();
            for (int i = 0; i < cabinKeys.size(); i++) {
                noteStep(cabins, cabinKeys.get(i), cabinMs.get(i));
            }
            String surround = surroundKey == null ? null : surroundTimedOut
                    ? roleName(surroundKey) + " >" + (surroundMs / 1000) + "s"
                    : roleName(surroundKey) + " " + String.format(java.util.Locale.US, "%.1fs", surroundMs / 1000f);
            String cabinLine = String.join("、", cabins);
            String line = surround == null ? cabinLine : cabinLine.isEmpty() ? surround : surround + " → " + cabinLine;
            if (!line.isEmpty()) {
                com.kooo.evcam.blackbox.BlackBox.noteImportant("关相机：" + line
                        + com.kooo.evcam.blackbox.BlackBox.afterScreenOff() + carriedText(carried) + othersText(others));
            }
            if (awaitingCabinRelease && !cabinKeys.isEmpty()) {
                awaitingCabinRelease = false;
                cabinsReleasedAt = android.os.SystemClock.elapsedRealtime();
            }
        }

        @Override
        public void closeAftermath(List<String> closedKeys, ChannelRules.Why why, List<ChannelScheduler.Other> others) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：关 " + roles(closedKeys) + "（" + closeWhyText(why)
                    + "）之后 " + (ChannelScheduler.AFTERMATH_MS / 1000) + " 秒：" + gapsText(others)
                    + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void surroundFirst(ChannelScheduler.SurroundFirst f) {
            List<String> parts = new ArrayList<>();
            parts.add(f.surroundMs < 0 ? "关 还没关完" : f.surroundTimedOut
                    ? "关 " + (ChannelRules.CLOSE_SURROUND_MAX_MS / 1000) + " 秒还没关完" : "关 " + seconds(f.surroundMs));
            parts.add(f.cabinMs < 0 ? "座舱没关（又有人要了）" : f.cabinTimedOut
                    ? "座舱关 " + (ChannelRules.CLOSE_CABINS_MAX_MS / 1000) + " 秒还没关完" : "座舱关 " + seconds(f.cabinMs));
            String head;
            switch (f.end) {
                case FRAMED:
                    parts.add("开 " + seconds(f.reopenMs));
                    head = "环视断了 " + seconds(f.gapMs);
                    break;
                case NO_FRAMES:
                    parts.add("开 " + (ChannelRules.STEP_MAX_MS / 1000) + " 秒没画面");
                    head = "环视开回来 " + (ChannelRules.STEP_MAX_MS / 1000) + " 秒没出画面，由救援接手";
                    break;
                case ERROR:
                    parts.add("开 " + seconds(Math.max(0, f.reopenMs)) + " 出事");
                    head = "环视开回来" + (f.failure != null && f.failure.origin == ChannelRules.Failure.Origin.LOSS
                            ? "那一步里丢了（" + lossText(f.failure.reason) + "）"
                            : "时开不起来（" + openFailText(f.failure == null ? null : f.failure.reason) + "）");
                    break;
                case WINDING:
                    head = "退出 / 车机要睡，环视不再开回来";
                    break;
                default:
                    head = "环视没人要了，不再开回来";
                    break;
            }
            String tail = f.end == ChannelScheduler.SurroundFirst.End.NO_FRAMES
                    || f.end == ChannelScheduler.SurroundFirst.End.ERROR
                    ? "；从开始关环视起 " + seconds(f.endedAt - f.startedAt) : "";
            com.kooo.evcam.blackbox.BlackBox.noteImportant("关座舱前先关环视：" + head + "（" + String.join(" → ", parts) + "）"
                    + tail + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
        }

        @Override
        public void openSpan(ChannelScheduler.OpenSpan span) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("关相机小结：" + roleName(span.key) + " 这一次开了 "
                    + timeText(span.openMs) + "：重配 " + span.reconfigured() + " 次（加输出 " + span.added
                    + "、摘死的 " + span.deadRemoved + "、救援 " + span.rescued + "），"
                    + (span.removedOnly == 0 ? "没为摘输出重建过" : "为摘输出重建过 " + span.removedOnly + " 次"));
        }

        private String carriedText(List<ChannelScheduler.Carried> carried) {
            if (carried.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            String lane = null;
            for (ChannelScheduler.Carried one : carried) {
                boolean first = !one.key.equals(lane);
                if (first) {
                    sb.append(lane == null ? "" : "；").append(roleName(one.key)).append(' ');
                    lane = one.key;
                } else {
                    sb.append('、');
                }
                sb.append(kindNames(java.util.EnumSet.of(one.kind))).append('（').append(first ? "留了 " : "")
                        .append(timeText(one.keptMs)).append('）');
            }
            return "；带走留着的输出：" + sb;
        }

        @Override
        public void retiring(String key, ChannelRules.Move move, long ms) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：管线重建：这一份换下去，只关，"
                    + (key == null || move == null ? "按次序关"
                    : "手上的 " + roleName(key) + " " + moveText(move) + "（" + seconds(ms) + "）做完后按次序关")
                    + "；关完换上新的一份");
        }

        @Override
        public void swapped(long retiredMs, boolean successor, List<ChannelScheduler.Orphan> orphans) {
            StringBuilder stuck = new StringBuilder();
            long now = android.os.SystemClock.uptimeMillis();
            for (ChannelScheduler.Orphan o : orphans) {
                stuck.append(stuck.length() == 0 ? "" : "、").append(roleName(o.key)).append("（相机 ").append(o.cameraId)
                        .append("，第 ").append(o.round).append(" 轮").append(o.kinds.isEmpty() ? "" : "，" + o.kinds)
                        .append(o.outstandingSince == 0 ? "" : "，" + duration(now - o.outstandingSince)).append("）");
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：换下去的那一份管线关了 " + duration(retiredMs)
                    + (successor ? "，换上新的一份" : "，没有新的一份")
                    + (stuck.length() == 0 ? "" : "；还没关完：" + stuck + " —— 那一下返回之前谁都不开这一台，别的路照常"));
        }

        @Override
        public void stray(String cameraId, String report) {
            com.kooo.evcam.blackbox.BlackBox.note("通道：相机 " + cameraId + " 报的 " + report
                    + " 来自已经换下去的那一份管线：只记账本，不动这一份");
        }

        @Override
        public void superseded() {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("通道：这一份管线还没放掉，又接上了一份新的：以新的那一份为准，这一份换下去");
        }

        @Override
        public void asked(String key, String cameraId, CameraTaken.Verdict mark, int n, long heldMs, Boolean free,
                          boolean absent, boolean important) {
            boolean blocked = mark == CameraTaken.Verdict.BLOCKED && !absent && Boolean.TRUE.equals(free);
            String line = "问相机服务：" + cameraId + " " + (blocked
                    ? "自己空着，等挡着它的那一路放开（被挡了 "
                    : (absent ? "还是不在" : Boolean.TRUE.equals(free) ? "说空闲了" : "还被占着") + "（被拿走 ")
                    + duration(heldMs) + "，第 " + n + " 次）";
            AppLog.i(TAG, line);
            if (important) {
                com.kooo.evcam.blackbox.BlackBox.note(line);
            }
        }

        private String roles(List<String> keys) {
            List<String> names = new ArrayList<>();
            for (String key : keys) {
                names.add(roleName(key));
            }
            return String.join("、", names);
        }

        private String holderCodes(Set<CameraNeeds.Holder> holders) {
            List<String> codes = new ArrayList<>();
            for (CameraNeeds.Holder holder : holders) {
                codes.add(holder.name());
            }
            return codes.isEmpty() ? "(none)" : String.join("+", codes);
        }

        private String holderNames(Set<CameraNeeds.Holder> holders) {
            List<String> names = new ArrayList<>();
            for (CameraNeeds.Holder holder : holders) {
                switch (holder) {
                    case PREVIEW:
                        names.add("预览");
                        break;
                    case RECORDING:
                        names.add("录像");
                        break;
                    case PHOTO:
                        names.add("拍照");
                        break;
                    case MIRROR:
                        names.add("后视镜");
                        break;
                    case SIDE_VIEW:
                        names.add("盲区画面");
                        break;
                    default:
                        names.add(holder.name());
                        break;
                }
            }
            return names.isEmpty() ? "保持" : String.join("、", names);
        }

        private String kindNames(Set<ChannelRules.Kind> kinds) {
            List<String> names = new ArrayList<>();
            for (ChannelRules.Kind kind : kinds) {
                switch (kind) {
                    case PREVIEW:
                        names.add("预览");
                        break;
                    case MIRROR:
                        names.add("后视镜");
                        break;
                    case SIDE:
                        names.add("盲区画面");
                        break;
                    case HUD:
                        names.add("HUD 盲区画面");
                        break;
                    case SIDE_SECOND:
                        names.add("中控屏第二块盲区画面");
                        break;
                    case RECORD:
                        names.add("录像");
                        break;
                    default:
                        names.add("出帧口");
                        break;
                }
            }
            return names.isEmpty() ? "（无）" : String.join("、", names);
        }

        private String deadText(Set<ChannelRules.Kind> removed) {
            boolean canvas = removed.contains(ChannelRules.Kind.PREVIEW) || removed.contains(ChannelRules.Kind.MIRROR)
                    || removed.contains(ChannelRules.Kind.SIDE) || removed.contains(ChannelRules.Kind.HUD)
                    || removed.contains(ChannelRules.Kind.SIDE_SECOND);
            boolean record = !useCodecRecording && removed.contains(ChannelRules.Kind.RECORD);
            if (record && !canvas) {
                return "MediaRecorder 停了";
            }
            return record ? "画布被系统收走、MediaRecorder 停了" : "画布被系统收走";
        }

        private String closeWhyText(ChannelRules.Why why) {
            switch (why) {
                case EXIT:
                    return "退出";
                case REBUILD:
                    return "管线重建";
                case SLEEP:
                    return "车机要睡";
                case SCREEN_OFF:
                    return "熄屏";
                case DARK_RELEASE:
                    return "熄屏：座舱放开";
                case SURROUND_FIRST:
                    return "关座舱前先关环视";
                case HOLD_OVER:
                    return "保持到点";
                default:
                    return "没人要";
            }
        }

        private String pendingText(ChannelRules.Move pending, String key) {
            String name = roleName(key);
            if (pending == ChannelRules.Move.APPLY) {
                return "改 " + name + " 的输出";
            }
            if (pending == ChannelRules.Move.RESCUE) {
                return "救 " + name;
            }
            return "开 " + name;
        }

        private String lossText(CameraTaken.Reason reason) {
            if (reason == null) {
                return "原因不明";
            }
            if (reason.source == CameraTaken.Reason.Source.DISCONNECTED) {
                return "被断开";
            }
            return "报错 " + reason.code + (reason.unusable() ? "，现在用不了相机" : "");
        }

        private String openFailText(CameraTaken.Reason reason) {
            if (reason == null) {
                return "原因不明";
            }
            String text;
            switch (reason.source) {
                case DISCONNECTED:
                    text = "被断开";
                    break;
                case DEVICE_ERROR:
                    text = reason.inUseKind() ? reason.codeName() : "报错 " + reason.code;
                    break;
                default:
                    text = reason.codeName();
                    break;
            }
            return text + (reason.unusable() ? "，现在用不了相机" : "");
        }

        private String wordWhen(long beforeCloseMs) {
            if (beforeCloseMs == Long.MIN_VALUE) {
                return "";
            }
            return beforeCloseMs >= 0 ? "（关完前 " + beforeCloseMs + " ms 报的）" : "（关完后 " + (-beforeCloseMs) + " ms 报的）";
        }

        private String duration(long ms) {
            if (ms < 60_000L) {
                return seconds(Math.max(0, ms));
            }
            long s = ms / 1000;
            return (s / 60) + " 分 " + (s % 60) + " 秒";
        }

        private String othersText(List<ChannelScheduler.Other> others) {
            return others.isEmpty() ? "" : "（这段时间里" + gapsText(others) + "）";
        }
    }

    public boolean startRecording(Set<String> enabledCameras, com.kooo.evcam.storage.StorageState.Snapshot storage) {
        if (isRecording) {
            AppLog.w(TAG, "Already recording");
            return false;
        }
        ++recordGeneration;
        sharedName.reset();
        interruptReported = false;

        boolean started = openRecordingIntent(enabledCameras, storage);
        if (started) {
            lastStorageCheckMs = 0;
            mainHandler.removeCallbacks(storageTick);
            mainHandler.postDelayed(storageTick, STORAGE_TICK_MS);
            noteRecordingDir(recordDir);
        }
        return started;
    }

    private boolean staleCallback(int gen, String what, String cameraId) {
        if (gen == recordGeneration) {
            return false;
        }
        AppLog.d(TAG, "Ignoring " + what + " from camera " + cameraId + " of recording gen " + gen
                + " (now gen " + recordGeneration + ")");
        return true;
    }

    private void reportStarted(int gen, Set<String> active, Set<String> failed) {
        final Set<String> activeCopy = new HashSet<>(active);
        final Set<String> failedCopy = new HashSet<>(failed);
        mainHandler.post(() -> {
            if (gen != recordGeneration) {
                return;
            }
            if (pipelineCallback != null) {
                pipelineCallback.onPipelineStarted(activeCopy, failedCopy);
            }
        });
    }

    private void reportStartFailed(int gen, String why) {
        mainHandler.post(() -> {
            if (gen != recordGeneration) {
                AppLog.w(TAG, "过时的开录失败（第 " + gen + " 代，现在第 " + recordGeneration + " 代），不报: " + why);
                return;
            }
            AppLog.e(TAG, "开录失败: " + why);
            if (pipelineCallback != null) {
                pipelineCallback.onPipelineStartFailed(why);
            }
        });
    }

    private void setRecording(boolean recording) {
        isRecording = recording;
        if (!recording) {
            com.kooo.evcam.telemetry.InfoBar.recordingStopped();
        }
    }

    private void checkStorage(String why) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastStorageCheckMs < STORAGE_CHECK_DEBOUNCE_MS) {
            return;
        }
        lastStorageCheckMs = now;
        StorageGuard.enforceAsync(context, guardedVideoDir(),
                decision -> {
                    if (decision.verdict != StoragePlan.Verdict.FULL || !isRecording) {
                        return;
                    }
                    AppLog.w(TAG, "存储检查（" + why + "）：录不下去了，停止录制 capless="
                            + decision.capless + " locked=" + decision.lockedFull);
                    if (storageFullCallback != null) {
                        storageFullCallback.onStorageFull(decision);
                    }
                });
    }

    private CodecVideoRecorder newCodecRecorder(String key, String cameraId, LanePlan plan, Size size, Size source) {
        StreamSpec spec = plan.spec;

        int targetFrameRate = RecordSpecs.nominal(spec.fps, hardwareMaxFps());
        int frameRateCap = RecordSpecs.cap(spec.fps, hardwareMaxFps());
        long segmentDurationMs = RecordSpecs.segmentMs(spec.segmentMinutes);
        AppLog.d(TAG, "Camera " + key + " 录制配置: " + spec + "，节流上限 "
                + (frameRateCap == 0 ? "不限制" : frameRateCap + " fps")
                + "，分段 " + (segmentDurationMs / 1000) + " 秒");

        if (!source.equals(size)) {
            AppLog.i(TAG, "Camera " + key + " 录制流按配置用 " + source + "（画面是 " + size + "）");
        }
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        EncodeSize encodeSize = EncodeSize.forSource(cameraId, sourceWidth, sourceHeight, spec.grid);
        if (plan.infoBar) {
            encodeSize = encodeSize.withInfoBar(com.kooo.evcam.telemetry.InfoBar.HEIGHT);
        }

        com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan fourLanePlan = null;
        if (encodeSize.grid) {
            fourLanePlan = com.kooo.evcam.zeekr.CompositeStreamGeometry.analyse(cameraId, sourceWidth, sourceHeight);
            AppLog.i(TAG, "Camera " + key + " 四宫格录制: 源 "
                    + sourceWidth + "x" + sourceHeight
                    + " -> 编码 " + encodeSize.width + "x" + encodeSize.height);
        } else {
            boolean sourceIsComposite =
                    com.kooo.evcam.zeekr.CompositeStreamGeometry.looksLikeComposite(cameraId, sourceWidth, sourceHeight);
            AppLog.i(TAG, "Camera " + key + " 不做四宫格重排："
                    + (spec.grid ? "" : "配置为原始长条；")
                    + (sourceIsComposite ? "" : "源尺寸 " + sourceWidth + "x" + sourceHeight
                            + " 不像合成条带；")
                    + "将按原样编码");
            if (encodeSize.width != sourceWidth || encodeSize.height != sourceHeight) {
                AppLog.i(TAG, "Camera " + key + " 超出编码器上限，缩到 "
                        + encodeSize.width + "x" + encodeSize.height
                        + "（上限 " + EncodeSize.MAX_SIDE + "）");
            }
        }

        CodecVideoRecorder codecRecorder = new CodecVideoRecorder(cameraId, encodeSize.width, encodeSize.height);
        codecRecorder.setBrandLine(plan.brandLine);
        if (plan.infoBar) {
            codecRecorder.setInfoBar(
                    new com.kooo.evcam.telemetry.InfoBarRenderer(context, encodeSize.width));
        }
        if (fourLanePlan != null) {
            codecRecorder.setFourLaneSource(sourceWidth, sourceHeight, fourLanePlan, null);
        }
        codecRecorder.setTimestampProvider(segmentTimestampProvider);
        codecRecorder.setFallbackDirs(new CodecVideoRecorder.FallbackDirs() {
            @Override
            public List<File> candidates(Set<String> deadVolumes) {
                return fallbackDirsFor(deadVolumes);
            }

            @Override
            public File home(List<File> mounted) {
                return homeDirFor(mounted);
            }
        });
        codecRecorder.setSegmentDuration(segmentDurationMs);
        codecRecorder.setFrameRate(targetFrameRate, frameRateCap);
        codecRecorder.setDarkFps(darkFps, false);
        codecRecorder.setQualityLevel(RecordSpecs.qualityLevel(spec.bitrate));
        codecRecorder.setForceH264(plan.forceH264);
        codecRecorder.setWatermarkEnabled(plan.watermark);
        codecRecorder.setWatermarkSpecEnabled(plan.watermarkSpec);
        codecRecorder.setFootageAudio(plan.audio);
        return codecRecorder;
    }

    private LanePlan planFor(String key, AppConfig appConfig, boolean infoBarOn, String brandLine) {
        StreamSpec spec = RecordSpecs.forCameraKey(context, key);
        boolean stamp = appConfig.isTimestampWatermarkEnabled();
        return new LanePlan(spec, CameraSlots.KEY_SURROUND.equals(key) && infoBarOn, brandLine,
                appConfig.isForceH264Encoding() || RecordSpecs.forceH264(spec.codec),
                stamp, stamp,
                CameraSlots.KEY_SURROUND.equals(key) ? footageAudioSource(appConfig) : null);
    }

    private String footageAudioSource(AppConfig appConfig) {
        if (!appConfig.isFootageAudioEnabled()) {
            return null;
        }
        String source = FootageAudio.sourceFor(context, appConfig);
        if (source == null) {
            AppLog.w(TAG, "录制声音开着，但这一次环视录像不带声音（没有录音权限，或者安卓 11 以下）");
        }
        return source;
    }

    private boolean openRecordingIntent(Set<String> enabledCameras, com.kooo.evcam.storage.StorageState.Snapshot storage) {
        hasNotifiedFirstDataWritten = false;
        firstDataWritten = false;
        firstDataWrittenAtMs = 0;

        AppConfig appConfig = new AppConfig(context);
        File saveDir = storage == null ? null : storage.videoDir;
        if (saveDir == null) {
            AppLog.e(TAG, "没有地方存录像（没有 U 盘），不开录");
            return false;
        }
        List<String> keys = new ArrayList<>();
        for (String key : enabledActiveKeys()) {
            if (enabledCameras == null || enabledCameras.isEmpty() || enabledCameras.contains(key)) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            AppLog.e(TAG, "No camera to record: active=" + activeCameraKeys + ", built enabled=" + enabledLanes
                    + ", profile enabled=" + enabledCameras);
            return false;
        }

        boolean infoBarOn = useCodecRecording && com.kooo.evcam.telemetry.InfoBar.isOnForRecording(context);
        if (infoBarOn) {
            com.kooo.evcam.telemetry.InfoBar.recordingStarted(context);
        }

        recordDir = saveDir;
        StorageHelper.noteRecordingDir(saveDir);
        recordingPlan.clear();
        recordSources.clear();
        unrecordable.clear();
        retries.clear();
        trips.clear();
        startReported = false;
        noneLiveSince = 0;
        String brandLine = buildBrandLine();
        for (String key : keys) {
            recordingPlan.put(key, planFor(key, appConfig, infoBarOn, brandLine));
        }
        lanes.begin(keys, android.os.SystemClock.uptimeMillis());
        setRecording(true);
        for (String key : keys) {
            ensureLane(key);
        }
        channel.wake();
        publishLanes();
        return true;
    }

    public void stopRecording() {
        stopRecording(false);
    }

    private void stopRecording(boolean forRelease) {
        final int gen = ++recordGeneration;
        AppLog.d(TAG, "stopRecording gen=" + gen + ", isRecording=" + isRecording + ", useCodecRecording="
                + useCodecRecording);

        setRecording(false);
        mainHandler.removeCallbacks(storageTick);
        StorageHelper.noteRecordingFallback(null);
        final String tally = tripsText();
        lanes.clear();
        recordingPlan.clear();
        recordSources.clear();
        building.clear();
        unrecordable.clear();
        retries.clear();
        trips.clear();
        startReported = false;
        noneLiveSince = 0;
        publishLanes();

        final List<Slot> stopping = new ArrayList<>();
        for (String key : CameraSlots.openOrder(new ArrayList<>(slots.keySet()))) {
            Slot slot = slots.get(key);
            if (slot == null) {
                continue;
            }
            if (slot.phase == SlotPhase.RUNNING || slot.phase == SlotPhase.PREPARED) {
                slot.phase = SlotPhase.STOPPING;
                try {
                    slot.recorder.beginStop();
                } catch (Exception e) {
                    AppLog.e(TAG, "Error asking the codec recorder of " + key + " to stop", e);
                }
                stopping.add(slot);
            } else if (forRelease && slot.idle()) {
                retire(slot, "随管线放了");
            }
        }
        final List<MediaSlot> mediaStopping = new ArrayList<>();
        final List<VideoRecorder.Stopping> mediaTickets = new ArrayList<>();
        for (String key : CameraSlots.openOrder(new ArrayList<>(mediaSlots.keySet()))) {
            MediaSlot media = mediaSlots.get(key);
            if (media == null) {
                continue;
            }
            media.retired = true;
            if (media.phase == MediaPhase.RUNNING || media.phase == MediaPhase.READY) {
                media.phase = MediaPhase.STOPPING;
                media.nextPending = false;
                withdrawMedia(media);
                mediaTickets.add(media.recorder.stop());
                mediaStopping.add(media);
            }
        }
        if (!mediaStopping.isEmpty()) {
            channel.wake();
        }
        final List<VideoRecorder> mediaIdle = new ArrayList<>();
        if (forRelease) {
            for (java.util.Iterator<Map.Entry<String, VideoRecorder>> it = videoRecorders.entrySet().iterator();
                 it.hasNext(); ) {
                Map.Entry<String, VideoRecorder> entry = it.next();
                if (!mediaSlots.containsKey(entry.getKey())) {
                    mediaIdle.add(entry.getValue());
                    it.remove();
                }
            }
        }
        final long codecStopDeadline = android.os.SystemClock.uptimeMillis() + CodecVideoRecorder.STOP_BUDGET_MS;
        final boolean codec = useCodecRecording;

        teardown.execute(() -> {
            final String[] results = new String[stopping.size()];
            final List<VideoRecorder.Stopped> mediaOutcomes = new ArrayList<>();
            final String[] mediaResults = new String[mediaStopping.size()];
            try {
                for (Slot slot : stopping) {
                    try {
                        slot.recorder.awaitDrain(codecStopDeadline);
                    } catch (Exception e) {
                        AppLog.e(TAG, "Error draining the codec recorder of " + slot.key, e);
                    }
                }
                for (int i = 0; i < stopping.size(); i++) {
                    Slot slot = stopping.get(i);
                    try {
                        slot.recorder.finishStop(codecStopDeadline);
                        results[i] = handOverStopped(slot.recorder);
                    } catch (Exception e) {
                        AppLog.e(TAG, "Error stopping the codec recorder of " + slot.key, e);
                        results[i] = "收拾它的录制器出错：" + e;
                    }
                }

                for (int i = 0; i < mediaStopping.size(); i++) {
                    VideoRecorder.Stopped outcome = mediaTickets.get(i).await(codecStopDeadline);
                    mediaOutcomes.add(outcome);
                    mediaResults[i] = mediaHandOver(outcome);
                }
                for (VideoRecorder idle : mediaIdle) {
                    idle.release();
                }
            } catch (Exception e) {
                AppLog.e(TAG, "Error in stopRecording", e);
            }

            if (!codec) {
                laneHandler.post(() -> mediaStopsDone(mediaStopping, mediaOutcomes, mediaResults, tally));
            }
            laneHandler.post(() -> pipelineStopped(gen));
            if (!codec) {
                return;
            }

            lanePrep.execute(() -> {
                final String[] parks = new String[stopping.size()];
                for (int i = 0; i < stopping.size(); i++) {
                    parks[i] = parkText(park(stopping.get(i)));
                }
                laneHandler.post(() -> lanesParked(stopping, results, parks, tally));
            });
        });

        AppLog.d(TAG, "All cameras stopped recording");
    }

    public void afterStopsFinished(Runnable done) {
        teardown.execute(done);
    }

    private void pipelineStopped(int gen) {
        if (gen != recordGeneration) {
            AppLog.d(TAG, "stopRecording gen=" + gen + " superseded by gen=" + recordGeneration);
            return;
        }
        AppLog.d(TAG, "stopRecording completed gen=" + gen);
        if (pipelineCallback != null) {
            pipelineCallback.onPipelineStopped();
        }
    }

    private void lanesParked(List<Slot> parked, String[] results, String[] parks, String tally) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < parked.size(); i++) {
            Slot slot = parked.get(i);
            lines.add(roleName(slot.key) + " " + (results[i] == null ? "没收完（收拾出错）" : results[i])
                    + (parks[i] == null ? "" : parks[i]));
        }
        noteStopped(lines, "录制器停放（编码器放掉），" + (releasing
                ? "管线放了：等调度关完相机、录像输出离开会话再放"
                : "录像输出留在会话里，等下一次本来要动通道或关相机时一起摘"), tally);
        for (Slot slot : parked) {
            slotParked(slot, null, null);
        }
    }

    private static void noteRecorderBuilt(String name, int width, int height, long ms, String extra) {
        com.kooo.evcam.blackbox.BlackBox.note("录像：相机 " + name + " 录制器建好了 " + width + "x" + height + "，" + ms
                + " ms" + extra);
    }

    private static void noteRecorderFailed(String name, String why, long ms) {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + name + " 录制器建不起来（" + why + "，" + ms
                + " ms）：这个录像意图不录这一路，别的路照录");
    }

    private void noteLeftUnstarted(String key, String why, String what) {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + laneName(key) + " 退出录像（" + why + "）：" + what);
    }

    private void noteLeft(String name, LaneChange change, long doneAt, String result, String recorder) {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + name + " 退出录像（" + change.why + "，用了 "
                + seconds(doneAt - change.startedAt) + "）：" + result + "；" + recorder + "，别的路照录："
                + othersDuring(change));
    }

    private static void noteSessionRefused(String name, int count, boolean again) {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + name + " 的会话带不上录像输出（配不上，被相机丢了；连着第 "
                + count + " 次）：这一路退出，别的路照录；" + (again
                ? "隔 " + (CameraLiveness.RETRY_GAP_MS / 1000) + " 秒再声明一次"
                : "等这一路的相机走了回来、登记表变了或者亮屏时再试"));
    }

    private static void noteStopped(List<String> lines, String recorder, String tally) {
        if (lines.isEmpty() && tally.isEmpty()) {
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("停录：" + (lines.isEmpty() ? "没有在录的录制器"
                : String.join("；", lines) + " —— " + recorder) + (tally.isEmpty() ? "" : "；这一次录像：" + tally));
    }

    private String tripsText() {
        List<String> parts = new ArrayList<>();
        for (String key : lanes.keys()) {
            LaneTrip trip = trips.get(key);
            int joins = trip == null ? 0 : trip.joins;
            int leaves = trip == null ? 0 : trip.leaves;
            parts.add(roleName(key) + (joins == 0 ? " 没录起来"
                    : " 加入 " + joins + " 次" + (leaves == 0 ? "" : "、退出 " + leaves + " 次")));
        }
        return String.join("，", parts);
    }

    private void ensureMedia(String key) {
        if (!isRecording || useCodecRecording || !recordingPlan.containsKey(key) || unrecordable.contains(key)
                || retries.refused(key) || mediaSlots.containsKey(key) || lanes.state(key) != RecordingLanes.State.WAITING) {
            return;
        }
        SingleCamera camera = cameras.get(key);
        if (camera == null || !RecordingLanes.keepsNamedRecorder(channel.condition(key), channel.cannotOpen(key),
                channel.releasedByDark(key))) {
            return;
        }
        final Size size = camera.resolvedSize();
        if (size == null) {
            AppLog.i(TAG, "Recording lane " + key + " waits for its picture size (camera not listed yet)");
            return;
        }
        final VideoRecorder recorder = videoRecorderFor(key, camera);
        final MediaSlot media = new MediaSlot(key, camera, recorder);
        recorder.setCallback(laneCallback(media.tag));
        recorder.setSegmentOutputs((next, leaving) -> laneHandler.post(() -> mediaNextSegment(media, next, leaving)));
        mediaSlots.put(key, media);
        StreamSpec spec = recordingPlan.get(key).spec;
        final int frameRate = RecordSpecs.nominal(spec.fps, hardwareMaxFps());
        final long segmentMs = RecordSpecs.segmentMs(spec.segmentMinutes);
        final int bitrate = AppConfig.actualBitrate(spec.bitrate, size.getWidth(), size.getHeight(), frameRate);
        final File dir = laneDir();
        final long startedAt = android.os.SystemClock.uptimeMillis();
        lanePrep.execute(() -> {
            VideoRecorder.Prepared prepared;
            try {
                prepared = recorder.prepare(dir, size, frameRate, bitrate, segmentMs);
            } catch (Exception e) {
                AppLog.e(TAG, "Preparing the MediaRecorder of " + key + " failed", e);
                prepared = null;
            }
            final VideoRecorder.Prepared result = prepared;
            final long ms = android.os.SystemClock.uptimeMillis() - startedAt;
            laneHandler.post(() -> mediaPrepared(media, result, ms));
        });
    }

    private VideoRecorder videoRecorderFor(String key, SingleCamera camera) {
        VideoRecorder recorder = videoRecorders.get(key);
        if (recorder != null && !recorder.cameraId().equals(camera.getCameraId())) {
            videoRecorders.remove(key);
            releaseVideoRecorderLater(recorder);
            recorder = null;
        }
        if (recorder == null) {
            recorder = new VideoRecorder(camera.getCameraId(), key);
            recorder.setTimestampProvider(segmentTimestampProvider);
            videoRecorders.put(key, recorder);
        }
        return recorder;
    }

    private void mediaPrepared(MediaSlot media, VideoRecorder.Prepared prepared, long ms) {
        String key = media.key;
        boolean current = !media.retired && mediaSlots.get(key) == media && isRecording
                && cameras.get(key) == media.camera;
        if (prepared == null || prepared.surface == null) {
            if (current) {
                unrecordable.add(key);
                noteRecorderFailed(laneName(key), "MediaRecorder：" + (prepared == null ? "出错" : prepared.failure), ms);
                checkAllUnrecordable();
                channel.wake();
            } else {
                AppLog.w(TAG, "MediaRecorder of " + key + " could not be prepared after the run was dropped: "
                        + (prepared == null ? "error" : prepared.failure));
            }
            mediaGone(media, prepared != null && prepared.stuck ? null : VideoRecorder.Stopped.NOTHING);
            publishLanes();
            return;
        }
        media.surface = prepared.surface;
        media.out = new ChannelRules.Out(ChannelRules.Kind.RECORD, prepared.surface);
        media.file = prepared.file;
        media.preparedAt = android.os.SystemClock.uptimeMillis();
        if (!current || !RecordingLanes.keepsNamedRecorder(channel.condition(key), channel.cannotOpen(key),
                channel.releasedByDark(key))) {
            media.retired = true;
            stopMedia(media, null);
            return;
        }
        media.phase = MediaPhase.READY;
        final android.view.Surface surface = prepared.surface;
        media.camera.declareRecord(surface, surface, why -> onMediaOutputDropped(media, surface, why));
        noteRecorderBuilt(laneName(key), prepared.width, prepared.height, ms,
                "（MediaRecorder，文件 " + new File(prepared.file).getName() + " 按此刻起名）");
        channel.wake();
        tryJoinMedia(key);
        publishLanes();
    }

    private void tryJoinMedia(String key) {
        MediaSlot media = mediaSlots.get(key);
        if (!isRecording || media == null || media.retired || media.phase != MediaPhase.READY) {
            return;
        }
        boolean streaming = channel.usable(key);
        boolean carried = media.camera.sessionOutputs().carries(media.out);
        if (!RecordingLanes.joins(lanes.state(key), RecordingLanes.Recorder.READY, streaming, carried)) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        final long frameAt = Math.max(media.camera.firstFrameOfSessionAt(), lanes.sinceMs(key));
        final int token = lanes.starting(key, now);
        media.phase = MediaPhase.STARTING;
        media.tag.gen = recordGeneration;
        media.tag.token = token;
        lanePrep.execute(() -> {
            long from = android.os.SystemClock.uptimeMillis();
            boolean ok;
            try {
                ok = media.recorder.start();
            } catch (Exception e) {
                AppLog.e(TAG, "Starting the MediaRecorder of " + key + " failed", e);
                ok = false;
            }
            final boolean started = ok;
            final long ms = android.os.SystemClock.uptimeMillis() - from;
            laneHandler.post(() -> mediaStarted(media, token, frameAt, started, ms));
        });
        publishLanes();
    }

    private void mediaStarted(MediaSlot media, int token, long frameAt, boolean ok, long ms) {
        String key = media.key;
        boolean current = !media.retired && mediaSlots.get(key) == media && isRecording && lanes.current(key, token);
        if (!ok) {
            media.tag.gen = -1;
            if (current) {
                lanes.waiting(key, android.os.SystemClock.uptimeMillis());
                unrecordable.add(key);
                com.kooo.evcam.blackbox.BlackBox.noteImportant("录像：相机 " + laneName(key) + " 开录没成（MediaRecorder 不肯开，"
                        + ms + " ms）：这个录像意图不录这一路，别的路照录");
                checkAllUnrecordable();
            }
            media.retired = true;
            stopMedia(media, null);
            publishLanes();
            return;
        }
        if (!current) {
            media.retired = true;
            stopMedia(media, null);
            return;
        }
        media.phase = MediaPhase.RUNNING;
        retries.joined(key);
        noteJoined(key, frameAt, "文件 " + new File(media.file).getName() + "（备好时起的名，备好到开录 "
                + seconds(android.os.SystemClock.uptimeMillis() - media.preparedAt) + "）", "（开录用了 " + ms + " ms）");
        publishLanes();
    }

    private void mediaStreaming(String key) {
        MediaSlot media = mediaSlots.get(key);
        if (media != null && media.phase == MediaPhase.RUNNING && media.nextPending
                && media.camera.sessionOutputs().carries(media.out)) {
            media.nextPending = false;
            media.recorder.segmentCarried(media.surface);
        }
        ensureMedia(key);
        tryJoinMedia(key);
    }

    private void mediaConditionChanged(String key) {
        MediaSlot media = mediaSlots.get(key);
        if (media == null) {
            ensureMedia(key);
            return;
        }
        ChannelRules.Condition condition = channel.condition(key);
        boolean cannotOpen = channel.cannotOpen(key);
        boolean dark = channel.releasedByDark(key);
        if (media.phase == MediaPhase.READY && !media.retired
                && !RecordingLanes.keepsNamedRecorder(condition, cannotOpen, dark)) {
            AppLog.i(TAG, "MediaRecorder of " + key + " was prepared but the camera is " + condition
                    + (cannotOpen ? " (cannot open now)" : "") + (dark ? " (released by the dark screen)" : "")
                    + ": released, a new one is prepared when it comes back");
            media.retired = true;
            stopMedia(media, null);
        }
    }

    private void mediaNextSegment(MediaSlot media, android.view.Surface next, android.view.Surface leaving) {
        if (media.retired || mediaSlots.get(media.key) != media || media.phase != MediaPhase.RUNNING) {
            return;
        }
        media.surface = next;
        media.out = new ChannelRules.Out(ChannelRules.Kind.RECORD, next);
        media.nextPending = true;
        media.camera.declareRecord(next, next, why -> onMediaOutputDropped(media, next, why));
        final VideoRecorder recorder = media.recorder;
        channel.handOver(media.key, new ChannelRules.Out(ChannelRules.Kind.RECORD, leaving),
                () -> recorder.segmentLeft(leaving));
        channel.wake();
        AppLog.d(TAG, "MediaRecorder of " + media.key + " switches segment: next output declared, the old one leaves");
    }

    private void onMediaOutputDropped(MediaSlot media, android.view.Surface surface, SingleCamera.Drop why) {
        String key = media.key;
        if (media.retired || mediaSlots.get(key) != media || media.surface != surface) {
            return;
        }
        String text = dropText(why);
        boolean configFailed = why == SingleCamera.Drop.CONFIG_FAILED;
        if (configFailed && isRecording && recordingPlan.containsKey(key)) {
            sessionRefused(key, mediaName(media));
        }
        if (media.phase == MediaPhase.RUNNING || media.phase == MediaPhase.STARTING) {
            leaveLane(key, "它的录像输出" + text);
        } else if (media.phase == MediaPhase.READY && (configFailed || why == SingleCamera.Drop.RELEASED)) {
            media.retired = true;
            stopMedia(media, null);
        }
        channel.wake();
        publishLanes();
    }

    private static void withdrawMedia(MediaSlot media) {
        if (media.surface != null) {
            media.camera.withdrawRecord(media.surface);
        }
    }

    private void stopMedia(MediaSlot media, LaneChange change) {
        media.phase = MediaPhase.STOPPING;
        media.nextPending = false;
        withdrawMedia(media);
        final VideoRecorder.Stopping ticket = media.recorder.stop();
        channel.wake();
        final long deadline = android.os.SystemClock.uptimeMillis() + CodecVideoRecorder.STOP_BUDGET_MS;
        teardown.execute(() -> {
            VideoRecorder.Stopped outcome = ticket.await(deadline);
            String text;
            try {
                text = mediaHandOver(outcome);
            } catch (Exception e) {
                AppLog.e(TAG, "Error handing over the files of the MediaRecorder of " + media.key, e);
                text = "收拾它的文件出错：" + e;
            }
            final String result = text;
            laneHandler.post(() -> mediaStopped(media, change, outcome, result));
        });
    }

    private String mediaHandOver(VideoRecorder.Stopped outcome) {
        StringBuilder names = new StringBuilder();
        for (String path : outcome.files) {
            File file = new File(path);
            if (!file.exists()) {
                continue;
            }
            names.append(names.length() > 0 ? "、" : "").append(file.getName());
        }
        if (!outcome.finished) {
            return "MediaRecorder " + (CodecVideoRecorder.STOP_BUDGET_MS / 1000) + " 秒还没停下"
                    + (outcome.held == null ? "" : "（" + new File(outcome.held).getName() + " 没收好）")
                    + "，这一路换一个新的录制器";
        }
        return names.length() == 0 ? "没有留下文件" : "文件 " + names + " 收好了";
    }

    private void mediaStopped(MediaSlot media, LaneChange change, VideoRecorder.Stopped outcome, String result) {
        if (change != null) {
            noteLeft(mediaName(media), change, android.os.SystemClock.uptimeMillis(), result,
                    "录制器放掉（MediaRecorder 不能停放，回来时另备一个）");
        } else {
            AppLog.i(TAG, "MediaRecorder run of " + media.key + " stopped: " + result);
        }
        mediaGone(media, outcome);
        publishLanes();
    }

    private void mediaStopsDone(List<MediaSlot> stopped, List<VideoRecorder.Stopped> outcomes, String[] results,
                                String tally) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < stopped.size(); i++) {
            MediaSlot media = stopped.get(i);
            lines.add(roleName(media.key) + " " + (results[i] == null ? "没收完（收拾出错）" : results[i]));
            mediaGone(media, i < outcomes.size() ? outcomes.get(i) : null);
        }
        noteStopped(lines, "MediaRecorder 停了就放掉，录像输出马上摘", tally);
    }

    private void mediaGone(MediaSlot media, VideoRecorder.Stopped outcome) {
        String key = media.key;
        if (mediaSlots.get(key) == media) {
            mediaSlots.remove(key);
            channel.wake();
        }
        boolean stuck = outcome == null || !outcome.finished;
        if ((stuck || releasing) && videoRecorders.get(key) == media.recorder) {
            videoRecorders.remove(key);
            releaseVideoRecorderLater(media.recorder);
        }
        ensureMedia(key);
    }

    private void releaseVideoRecorderLater(VideoRecorder recorder) {
        teardown.execute(() -> {
            try {
                recorder.release();
            } catch (Exception e) {
                AppLog.e(TAG, "Error releasing a MediaRecorder recorder", e);
            }
        });
    }

    private static String mediaName(MediaSlot media) {
        return media.camera.getCameraId() + "（" + roleName(media.key) + "）";
    }

    public void release() {
        released = true;
        com.kooo.evcam.screen.ScreenState.removeListener(screenWake);
        if (photoJob != null) {
            photoJob = null;
            CameraNeeds.current().release(CameraNeeds.Holder.PHOTO);
        }
        AppLog.d(TAG, "Releasing MultiCameraManager resources");

        try {
            if (mainHandler != null) {
                mainHandler.removeCallbacksAndMessages(null);
            }

            releasing = true;
            try {
                stopRecording(true);
            } catch (Exception e) {
                AppLog.e(TAG, "Error stopping recording during release", e);
            }

            laneHandler.removeCallbacks(leftoversTask);
            laneHandler.postDelayed(leftoversTask, ChannelRules.EXIT_WAIT_MAX_MS);
            try {
                channel.retire();
            } catch (Exception e) {
                AppLog.e(TAG, "Error handing the cameras to the scheduler during release", e);
            }
            
        } catch (Exception e) {
            AppLog.e(TAG, "Unexpected error during release", e);
        } finally {
            cameras.clear();
            setRecording(false);
            AppLog.d(TAG, "All resources released");
        }
    }

    public boolean isReleased() {
        return released;
    }

    public boolean isBuilt() {
        return camerasBuilt;
    }

    public interface PhotoCallback {
        default void onWaitingForCameras() {
        }

        void onPhotoResult(int saved, int pressed, int expected);

        void onNoStorage();

        default void onNoCameraEnabled() {
            onPhotoResult(0, 0, 0);
        }

        default void onPhotoFiles(Map<String, File> files) {
        }
    }

    private static final long PHOTO_READY_TIMEOUT_MS = 10_000L;
    private static final long PHOTO_SAVE_TIMEOUT_MS = 5_000L;
    private static final long PHOTO_FRESH_MS = 1_500L;
    private static final long PHOTO_STAGGER_MS = 300L;
    private static final long PHOTO_POLL_MS = 200L;

    private PhotoJob photoJob;

    private static final class PhotoJob {
        final PhotoCallback callback;
        final long startedAt = android.os.SystemClock.uptimeMillis();
        final long readyDeadline = startedAt + PHOTO_READY_TIMEOUT_MS;
        boolean toldWaiting;
        boolean notedLeftOut;
        boolean shutterPressed;
        int expected;
        int pressed;
        int saved;
        final Set<String> reported = new HashSet<>();
        final Map<String, File> files = new LinkedHashMap<>();

        PhotoJob(PhotoCallback callback) {
            this.callback = callback;
        }
    }

    private final Runnable photoTick = this::stepPhoto;

    public boolean takePhoto(PhotoCallback callback) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            mainHandler.post(() -> takePhoto(callback));
            return true;
        }
        if (photoJob != null) {
            AppLog.d(TAG, "上一张还在拍，这一次不接");
            return false;
        }
        if (isReleased()) {
            callback.onPhotoResult(0, 0, 0);
            return false;
        }
        if (com.kooo.evcam.profile.RecordSpecs.enabledCameraKeys(context).isEmpty()) {
            callback.onNoCameraEnabled();
            return false;
        }
        final PhotoJob job = new PhotoJob(callback);
        photoJob = job;
        com.kooo.evcam.storage.StorageState.refresh(context, "photo", snapshot -> {
            if (photoJob != job) {
                return;
            }
            if (!snapshot.available) {
                photoJob = null;
                com.kooo.evcam.blackbox.BlackBox.note("拍照：没有地方存（没有 U 盘），不拍；" + snapshot.describe());
                callback.onNoStorage();
                return;
            }
            CameraNeeds.current().claim(CameraNeeds.Holder.PHOTO);
            stepPhoto();
        });
        return true;
    }

    private void stepPhoto() {
        PhotoJob job = photoJob;
        if (job == null) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (job.shutterPressed) {
            AppLog.w(TAG, "拍照：" + PHOTO_SAVE_TIMEOUT_MS + "ms 内只报回 " + job.reported.size()
                    + "/" + job.pressed + " 路");
            finishPhoto(job);
            return;
        }
        List<String> keys = enabledActiveKeys();
        List<String> leftOut = new ArrayList<>();
        for (java.util.Iterator<String> it = keys.iterator(); it.hasNext(); ) {
            String key = it.next();
            if (channel.excludedFromPhoto(key)) {
                ChannelRules.Condition condition = channel.condition(key);
                leftOut.add(laneName(key) + (channel.releasedByDark(key) ? channelSide.darkText(key)
                        : condition == ChannelRules.Condition.TAKEN ? "被别的程序拿着"
                        : channel.roundStuck(key) ? "那一轮 " + ChannelRules.IN_FLIGHT_MAX_MS / 1000
                                + " 秒还有开或关没返回"
                        : channel.parkedDark() && condition != ChannelRules.Condition.GAVE_UP ? "熄屏：不为拍照开相机"
                        : "救了 " + CameraLiveness.MAX_CYCLES + " 轮没用、停手了"));
                it.remove();
            }
        }
        if (!leftOut.isEmpty() && !job.notedLeftOut) {
            job.notedLeftOut = true;
            com.kooo.evcam.blackbox.BlackBox.noteImportant("拍照：相机 " + String.join("、相机 ", leftOut)
                    + "，这一张不拍");
        }
        List<String> ready = new ArrayList<>();
        for (String key : keys) {
            SingleCamera camera = cameras.get(key);
            if (camera != null && camera.readyForPhoto(PHOTO_FRESH_MS)) {
                ready.add(key);
            }
        }
        boolean allReady = !keys.isEmpty() && ready.size() == keys.size();
        boolean nothingToWaitFor = keys.isEmpty() && (!leftOut.isEmpty() || isBuilt());
        if (!allReady && !nothingToWaitFor && now < job.readyDeadline) {
            if (!job.toldWaiting) {
                job.toldWaiting = true;
                job.callback.onWaitingForCameras();
            }
            mainHandler.postDelayed(photoTick, PHOTO_POLL_MS);
            return;
        }
        job.expected = keys.size();
        if (ready.isEmpty()) {
            AppLog.w(TAG, "拍照：等了 " + (now - job.startedAt) + "ms，没有一路出画面");
            finishPhoto(job);
            return;
        }
        if (!allReady) {
            AppLog.w(TAG, "拍照：到点只有 " + ready + " 出了画面（该拍 " + keys + "），先拍这几路");
        }
        pressShutter(job, ready);
    }

    private void pressShutter(PhotoJob job, List<String> keys) {
        String timestamp = SharedSegmentName.fileTime().format(new Date());
        job.shutterPressed = true;
        job.pressed = keys.size();
        AppLog.d(TAG, "拍照：按快门 " + keys + " ts=" + timestamp);
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            mainHandler.postDelayed(() -> {
                if (photoJob != job) {
                    return;
                }
                SingleCamera camera = cameras.get(key);
                if (camera == null) {
                    onCameraPhotoDone(job, key, null);
                    return;
                }
                camera.takePicture(timestamp,
                        saved -> mainHandler.post(() -> onCameraPhotoDone(job, key, saved)));
            }, i * PHOTO_STAGGER_MS);
        }
        mainHandler.postDelayed(photoTick, PHOTO_SAVE_TIMEOUT_MS + (keys.size() - 1) * PHOTO_STAGGER_MS);
    }

    private void onCameraPhotoDone(PhotoJob job, String key, File saved) {
        if (photoJob != job || !job.reported.add(key)) {
            return;
        }
        if (saved != null) {
            job.saved++;
            job.files.put(key, saved);
        }
        if (job.reported.size() >= job.pressed) {
            finishPhoto(job);
        }
    }

    private void finishPhoto(PhotoJob job) {
        if (photoJob != job) {
            return;
        }
        photoJob = null;
        mainHandler.removeCallbacks(photoTick);
        long ms = android.os.SystemClock.uptimeMillis() - job.startedAt;
        com.kooo.evcam.blackbox.BlackBox.note("拍照：存下 " + job.saved + "/" + job.expected + " 路"
                + (job.pressed < job.expected ? "（" + (job.expected - job.pressed) + " 路没出画面）" : "")
                + "，用时 " + ms + "ms" + (job.toldWaiting ? "（等了相机）" : ""));
        CameraNeeds.current().release(CameraNeeds.Holder.PHOTO);
        job.callback.onPhotoFiles(java.util.Collections.unmodifiableMap(new LinkedHashMap<>(job.files)));
        job.callback.onPhotoResult(job.saved, job.pressed, job.expected);
    }

    private List<String> getActiveCameraKeys() {
        if (!activeCameraKeys.isEmpty()) {
            return new ArrayList<>(activeCameraKeys);
        }
        List<String> keys = new ArrayList<>();
        int opened = 0;
        Set<String> openedIds = new HashSet<>();
        for (Map.Entry<String, SingleCamera> entry : cameras.entrySet()) {
            if (opened >= maxOpenCameras) {
                break;
            }
            SingleCamera camera = entry.getValue();
            String id = camera.getCameraId();
            if (!openedIds.add(id)) {
                continue;
            }
            keys.add(entry.getKey());
            opened++;
        }
        return keys;
    }

    public String getDebugStats() {
        StringBuilder sb = new StringBuilder();
        String[] order = CameraNames.POSITIONS;
        for (int i = 0; i < order.length; i++) {
            SingleCamera camera = cameras.get(order[i]);
            if (camera == null) continue;
            if (sb.length() > 0) sb.append("\n");
            android.util.Size previewSize = camera.getPreviewSize();
            String res = previewSize != null
                    ? previewSize.getWidth() + "×" + previewSize.getHeight()
                    : "-";
            float fps = camera.getCurrentFps();
            sb.append(CameraNames.of(context, order[i]))
                    .append("(").append(camera.getCameraId()).append(") ");
            sb.append(String.format(java.util.Locale.US, "%.1f fps  ", fps));
            sb.append(res);
        }
        return sb.toString();
    }

    private String buildBrandLine() {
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

    private static int hardwareMaxFps() {
        int declared = CameraCapabilities.declaredMaxFps();
        return declared > 0 ? declared : AppConfig.RECORDER_MAX_FPS;
    }

}
