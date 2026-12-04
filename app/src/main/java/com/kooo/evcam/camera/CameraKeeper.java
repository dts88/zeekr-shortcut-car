/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.CameraForegroundService;
import com.kooo.evcam.R;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.ChannelRules.PipelineReport;
import com.kooo.evcam.camera.ChannelRules.RecordPhase;
import com.kooo.evcam.camera.ChannelRules.RecordStop;
import com.kooo.evcam.recovery.Recovery;
import com.kooo.evcam.screen.ScreenState;
import com.kooo.evcam.storage.AutoLock;
import com.kooo.evcam.storage.StorageState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class CameraKeeper {

    private static final String TAG = "CameraKeeper";

    static final long POLL_MS = 2_000L;
    static final long SLOW_WRITE_NOTICE_GAP_MS = 30 * 60 * 1000L;

    public enum Why {
        USER, FLOATING, AUTO_START, RESUME, SCREEN_ON, SENTRY, BUTTON
    }

    public enum View {
        IDLE,
        PREPARING,
        RECORDING,
        WAITING
    }

    public interface Listener {
        void onRecordingStarted();

        default void onStartSettled(Collection<String> liveKeys, Collection<String> planned) {
        }

        default void onRecordingViewChanged() {
        }

        void onRecordingStopped(RecordStop reason, long lastedMs, boolean willResume);

        void onRecordingRefused(String reason);

        default void onWriteSlow() {
        }
    }

    private static CameraKeeper instance;

    public static synchronized CameraKeeper get(Context context) {
        if (instance == null) {
            instance = new CameraKeeper(context);
        }
        return instance;
    }

    private final Context context;
    private final AppConfig appConfig;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final Trip trip;

    private MultiCameraManager cameraManager;
    private MultiCameraManager awaitedBuild;
    private MultiCameraManager attemptManager;

    private RecordPhase phase = RecordPhase.IDLE;
    private long stoppingSinceMs;
    private Why pending;
    private boolean startLookOwed;
    private int resumeTries;
    private long diskWaitSince;
    private RecordStop lastStopReason;
    private long startedAtMs;

    private View shownView = View.IDLE;
    private long viewSinceMs;
    private long recordedMs;
    private long waitedMs;
    private boolean settleReported;
    private long liveSinceMs;
    private long slowWriteNoticedAtMs;
    private boolean slowWriteNoticedThisRecording;
    private boolean screenOffResumes;
    private int darkFps;

    private CameraKeeper(Context context) {
        this.context = context.getApplicationContext();
        this.appConfig = new AppConfig(this.context);
        this.trip = new Trip(new TripStore(this.context.getSharedPreferences(TripStore.FILE, Context.MODE_PRIVATE)));
        ChannelFacts.install(this.context);
        ChannelScheduler.setSurroundVerdictListener(() -> main.post(this::onChannelVerdict));
    }

    public void startByUser(Why who) {
        trip.useAutoStart();
        resumeTries = 0;
        AppLog.d(TAG, "人按了开始（" + who + "）");
        request(who);
    }

    public void stopByUser(Why who) {
        trip.userStopped();
        AppLog.d(TAG, "人按了停止（" + who + "），这一趟不再自动开始");
        stop(RecordStop.USER);
    }

    public boolean toggleByUser(Why who) {
        if (view() != View.IDLE) {
            stopByUser(who);
            return false;
        }
        startByUser(who);
        return true;
    }

    private void endTripForExit() {
        newTrip("exit");
        startLookOwed = false;
        stop(RecordStop.USER);
    }

    public void newTrip(String why) {
        boolean keepWanted = isRecording() || pending != null;
        if (trip.reset(keepWanted)) {
            BlackBox.noteImportant("新的一趟（" + why + "）：撤掉「这一趟要录」");
        }
    }

    public void screenOn() {
        reconsider(false, "screen-on");
        if (isRecording() || overlaysWantCameras()) {
            bringUpMainIfCamerasUnusable(Why.SCREEN_ON);
        }
    }

    private boolean overlaysWantCameras() {
        return (appConfig.isRearViewEnabled() || appConfig.isSideViewEnabled())
                && com.kooo.evcam.overlay.OverlayCoordinator.canShowOverlay(context) && foregroundServiceNeeded();
    }

    public void appRestored(String why) {
        reconsider(true, why);
    }

    public void mainScreenOpened() {
        reconsider(true, "main-screen-opened");
    }

    public void mainScreenShown() {
        reconsider(false, "main-screen");
    }

    private void reconsider(boolean appStarting, String where) {
        ScreenState.whenKnown(() -> {
            if (UserExit.isExited(context)) {
                return;
            }
            boolean dark = ScreenState.dark();
            boolean starting = appStarting || startLookOwed;
            startLookOwed = ChannelRules.startLookOwed(trip.autoStartUsed(), starting, dark);
            boolean autoStart = false;
            if (ChannelRules.autoStartMoment(trip.autoStartUsed(), starting, dark)) {
                trip.useAutoStart();
                autoStart = appConfig.isAutoStartRecording();
                AppLog.d(TAG, "这一趟看启动自动录制（" + where + "）：" + (autoStart ? "开着，要录" : "关着，不录"));
            }
            if (isRecording() || pending != null) {
                return;
            }
            if (trip.wanted()) {
                resume(where, Why.SCREEN_ON);
            } else if (autoStart) {
                request(Why.AUTO_START);
            }
        });
    }

    public enum Use {
        PREVIEW(CameraNeeds.Holder.PREVIEW),
        MIRROR(CameraNeeds.Holder.MIRROR),
        SIDE_VIEW(CameraNeeds.Holder.SIDE_VIEW);

        final CameraNeeds.Holder holder;

        Use(CameraNeeds.Holder holder) {
            this.holder = holder;
        }
    }

    public void need(Use use) {
        CameraNeeds.current().claim(use.holder);
    }

    public void release(Use use) {
        CameraNeeds.current().release(use.holder);
    }

    public boolean needs(Use use) {
        return CameraNeeds.current().isHeld(use.holder);
    }

    public String describeNeeds() {
        return CameraNeeds.current().describe();
    }

    public boolean takePhoto(MultiCameraManager.PhotoCallback callback) {
        return pipeline().takePhoto(callback);
    }

    private final List<CanvasSlot> canvases = new ArrayList<>();

    private void offerCanvasesWhenBuilt(MultiCameraManager manager) {
        CameraManagerHolder holder = CameraManagerHolder.getInstance();
        main.post(() -> holder.whenBuilt(manager, built -> main.post(() -> {
            if (holder.getCameraManager() != manager || manager.isReleased()) {
                return;
            }
            List<CanvasSlot> slots = new ArrayList<>(canvases);
            for (CanvasSlot slot : slots) {
                slot.onNewPipeline(manager);
            }
            for (CanvasSlot slot : slots) {
                slot.rebuilt();
            }
        })));
    }

    public CanvasSlot canvas(ChannelRules.Kind kind, String lane, CanvasSlot.Listener listener) {
        CanvasSlot slot = new CanvasSlot(this, kind, lane, listener);
        canvases.add(slot);
        return slot;
    }

    void closed(CanvasSlot slot) {
        canvases.remove(slot);
    }

    Context appContext() {
        return context;
    }

    RecordRetries recordRetries(RecordRetries.Due due) {
        return new RecordRetries(due, (delayMs, task) -> main.postDelayed(task, delayMs),
                android.os.SystemClock::uptimeMillis);
    }

    public MultiCameraManager pipeline() {
        return CameraManagerHolder.getInstance().getOrInit(context);
    }

    public void commitConfigForMainScreen(String laidOut) {
        CameraManagerHolder.getInstance().commitForMainScreen(context, laidOut);
    }

    public void checkPipeline() {
        CameraManagerHolder holder = CameraManagerHolder.getInstance();
        if (holder.getCameraManager() != null) {
            holder.getOrInit(context);
        }
    }

    public void mainScreenForeground(boolean foreground) {
        StallWatch.setForeground(foreground);
    }

    public static void factsChanged() {
        ChannelScheduler.wakeAll();
    }

    public ChannelRules.DarkOutlook darkOutlook() {
        return ChannelScheduler.darkOutlook(appConfig.isScreenOffKeepRecording(), surroundPlanned(),
                appConfig.isAutoStartRecording());
    }

    public boolean onlySentryMissing() {
        return ChannelScheduler.onlySentryMissing(appConfig.isScreenOffKeepRecording(), surroundPlanned(),
                appConfig.isAutoStartRecording());
    }

    public static void exitCleared() {
        ChannelScheduler scheduler = ChannelScheduler.app();
        if (scheduler != null) {
            scheduler.resumeAfterExit();
        }
    }

    public boolean foregroundServiceNeeded() {
        boolean parked = com.kooo.evcam.screen.Parked.is();
        boolean sentryCanStart = parked && ChannelRules.sentryCanStartWhileParked(appConfig.isScreenOffKeepRecording(),
                surroundPlanned(), com.kooo.evcam.screen.Parked.headUnitSlept());
        return ChannelRules.foregroundServiceNeeded(UserExit.isExited(context), appConfig.isAutoStartOnBoot(),
                isRecording(), trip.wanted(), parked, sentryCanStart);
    }

    public void parkingChanged() {
        if (CameraForegroundService.isRunning() && !foregroundServiceNeeded()) {
            BlackBox.noteImportant("停车：前台服务停掉（没在录" + (com.kooo.evcam.screen.Parked.headUnitSlept() ? "、车机要睡" : "")
                    + "）" + BlackBox.afterScreenOff());
            CameraForegroundService.stop(context);
        }
        factsChanged();
    }

    private void syncForegroundService() {
        if (foregroundServiceNeeded()) {
            if (CameraForegroundService.isRunning()) {
                CameraForegroundService.showText(context, notificationTitle(), notificationContent());
            } else if (!com.kooo.evcam.screen.Parked.is()) {
                CameraForegroundService.start(context);
            }
        } else {
            CameraForegroundService.stop(context);
        }
    }

    public void refreshForegroundService(String why) {
        boolean needed = foregroundServiceNeeded();
        AppLog.d(TAG, "刷新前台服务（" + why + "）：" + (needed ? "要" : "不要"));
        if (needed) {
            CameraForegroundService.start(context);
        } else if (CameraForegroundService.isRunning()) {
            CameraForegroundService.stop(context);
        }
    }

    public void ensureForegroundService(String why) {
        if (foregroundServiceNeeded() && !CameraForegroundService.isRunning()) {
            AppLog.d(TAG, "前台服务没在，起来（" + why + "）");
            CameraForegroundService.start(context);
        }
    }

    public void mainScreenGone(boolean changingConfigurations) {
        if (!changingConfigurations) {
            syncForegroundService();
        }
    }

    private static final long EXIT_DEADLINE_MS = ChannelRules.EXIT_WAIT_MAX_MS;

    public static final class Exit {
        private final java.util.concurrent.CountDownLatch uiDone = new java.util.concurrent.CountDownLatch(1);

        public void uiDone() {
            uiDone.countDown();
        }
    }

    public Exit beginExit() {
        BlackBox.noteImportant("==== 用户退出应用 ====");
        UserExit.markExited(context);
        Exit exit = new Exit();
        final long startedAt = SystemClock.elapsedRealtime();
        final java.util.concurrent.CountDownLatch filesClosed = new java.util.concurrent.CountDownLatch(1);
        new Thread(() -> finishExit(context, startedAt, exit.uiDone, filesClosed), "exit-watchdog").start();

        CameraManagerHolder holder = CameraManagerHolder.getInstance();
        MultiCameraManager pipeline = holder.getCameraManager();
        ChannelScheduler scheduler = ChannelScheduler.app();
        if (scheduler != null) {
            scheduler.exit();
        }
        endTripForExit();
        CameraForegroundService.stop(context);
        com.kooo.evcam.zeekr.RearViewMirrorService.stop(context);
        com.kooo.evcam.zeekr.SideViewService.stop(context);
        com.kooo.evcam.button.SmartButtons buttons = com.kooo.evcam.button.SmartButtons.get();
        if (buttons != null) {
            buttons.userExits();
        }
        com.kooo.evcam.WakeUpHelper.releasePersistentWakeLock();
        holder.release();
        if (pipeline != null) {
            pipeline.afterStopsFinished(filesClosed::countDown);
        } else {
            filesClosed.countDown();
        }
        return exit;
    }

    private static void finishExit(Context app, long startedAt, java.util.concurrent.CountDownLatch uiDone,
                                   java.util.concurrent.CountDownLatch filesClosed) {
        boolean mainDone = false;
        try {
            mainDone = uiDone.await(EXIT_DEADLINE_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        List<String> stuck;
        while (true) {
            long left = EXIT_DEADLINE_MS - (SystemClock.elapsedRealtime() - startedAt);
            stuck = CameraRounds.process().closingIds();
            if (left <= 0 || (!ChannelScheduler.closingAnywhere() && stuck.isEmpty())) {
                break;
            }
            try {
                Thread.sleep(Math.min(200L, left));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        boolean filesDone = false;
        try {
            long left = EXIT_DEADLINE_MS - (SystemClock.elapsedRealtime() - startedAt);
            filesDone = filesClosed.await(Math.max(left, 0L), java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        long took = SystemClock.elapsedRealtime() - startedAt;
        if (mainDone && stuck.isEmpty() && filesDone) {
            BlackBox.noteImportant("退出：收尾用了 " + took + "ms，相机都关好了");
        } else {
            BlackBox.noteImportant("退出：等满 " + EXIT_DEADLINE_MS
                    + "ms 强制结束。" + (mainDone ? "" : "主线程收尾没做完；")
                    + (filesDone ? "" : "停录还没收好文件；")
                    + (stuck.isEmpty() ? "" : "相机 " + stuck + " 还没关好"));
        }
        if (!UserExit.isExited(app)) {
            BlackBox.noteImportant("退出：收尾的时候应用又被打开了，不结束进程（新打开的主界面接着用）");
            return;
        }
        BlackBox.flush(1000);
        System.exit(0);
    }

    public void pipelineCreated(MultiCameraManager manager) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            setCameraManager(manager);
        } else {
            main.post(() -> setCameraManager(manager));
        }
    }

    private void setCameraManager(MultiCameraManager manager) {
        if (cameraManager == manager || manager == null) {
            return;
        }
        cameraManager = manager;
        wire(manager);
        offerCanvasesWhenBuilt(manager);
        if (isRecording() && attemptManager != null && attemptManager != manager) {
            BlackBox.noteImportant("录着的那一份相机管线换掉了：这一段到头，收拾完在新的管线上自动接回");
            end(RecordStop.UNKNOWN);
        }
    }

    private void wire(MultiCameraManager manager) {
        manager.setStorageFullCallback(decision -> main.post(() -> {
            if (manager == attemptManager) {
                stop(decision.capless ? RecordStop.STORAGE_FULL : decision.lockedFull
                        ? RecordStop.STORAGE_LOCKED : RecordStop.STORAGE_CANNOT_FREE);
            }
        }));
        manager.setWriteStallCallback((stalledMs, everWrote) -> main.post(() -> {
            if (manager == attemptManager) {
                stop(everWrote ? RecordStop.WRITE_STALLED : RecordStop.NO_DATA);
            }
        }));
        manager.setLaneListener(() -> main.post(() -> {
            if (manager == attemptManager) {
                pushView();
            }
        }));
        manager.setWriteBacklogCallback(cameraId -> main.post(() -> {
            if (manager == attemptManager) {
                onWriteBacklog(cameraId);
            }
        }));
        manager.setPipelineCallback(new MultiCameraManager.PipelineCallback() {
            @Override
            public void onPipelineStarted(Set<String> active, Set<String> failed) {
                main.post(() -> onPipelineReport(manager, PipelineReport.STARTED,
                        active + (failed.isEmpty() ? "" : " / failed " + failed)));
            }

            @Override
            public void onPipelineStartFailed(String why) {
                main.post(() -> onPipelineReport(manager, PipelineReport.START_FAILED, why));
            }

            @Override
            public void onPipelineStopped() {
                main.post(() -> onPipelineReport(manager, PipelineReport.STOPPED, null));
            }
        });
    }

    private void onPipelineReport(MultiCameraManager from, PipelineReport report, String detail) {
        if (from != attemptManager) {
            return;
        }
        switch (ChannelRules.onPipelineReport(phase, report)) {
            case NOTE:
                phase = RecordPhase.RECORDING;
                BlackBox.noteImportant("录制器已启动 " + detail);
                pushView();
                break;
            case END:
                BlackBox.noteImportant(report == PipelineReport.START_FAILED
                        ? "开录失败：" + detail : "录制管线自己停了（没人叫它停，被释放了）");
                end(ChannelRules.endReason(phase, report));
                break;
            case SETTLED:
                phase = RecordPhase.IDLE;
                settled("pipeline-stopped");
                break;
            default:
                break;
        }
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public boolean isRecording() {
        return phase.recording();
    }

    public long startedAtElapsedMs() {
        return isRecording() ? startedAtMs : 0;
    }

    public long liveSinceElapsedMs() {
        return isRecording() ? liveSinceMs : 0;
    }

    public boolean isWaiting() {
        return pending != null;
    }

    public boolean needsPipeline() {
        return phase != RecordPhase.IDLE || pending != null;
    }

    public boolean recordingWanted() {
        return trip.wanted();
    }

    public RecordStop lastStopReason() {
        return lastStopReason;
    }

    public String describe() {
        return "phase=" + phase + " pending=" + pending + " " + trip.describe() + " resumeTries=" + resumeTries;
    }

    public View view() {
        return viewOf(summary());
    }

    public RecordingLanes.Summary summary() {
        return isRecording() && attemptManager != null ? attemptManager.laneSummary() : null;
    }

    private View viewOf(RecordingLanes.Summary summary) {
        if (!isRecording()) {
            return View.IDLE;
        }
        if (summary == null || summary.planned.isEmpty()) {
            return phase == RecordPhase.RECORDING ? View.RECORDING : View.PREPARING;
        }
        switch (summary.view) {
            case RECORDING:
                return View.RECORDING;
            case WAITING:
                return View.WAITING;
            default:
                return View.PREPARING;
        }
    }

    public String notificationTitle() {
        return titleFor(view());
    }

    public String notificationContent() {
        return contentFor(view());
    }

    private String titleFor(View view) {
        return context.getString(view == View.WAITING ? R.string.notif_waiting_cameras_title
                : view == View.IDLE ? R.string.notif_background_title : R.string.notif_recording_title);
    }

    private String contentFor(View view) {
        return context.getString(view == View.IDLE ? R.string.notif_tap_to_return : R.string.notif_recording_tap);
    }

    private void pushView() {
        RecordingLanes.Summary summary = summary();
        View now = viewOf(summary);
        if (now != shownView) {
            long at = SystemClock.elapsedRealtime();
            account(at);
            AppLog.i(TAG, "录像的样子：" + shownView + " → " + now);
            liveSinceMs = now == View.RECORDING ? at : 0;
            shownView = now;
            CameraForegroundService.showText(context, titleFor(now), contentFor(now));
        }
        if (summary != null && summary.settled && !settleReported) {
            settleReported = true;
            for (Listener listener : new ArrayList<>(listeners)) {
                listener.onStartSettled(summary.liveKeys, summary.planned);
            }
        }
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onRecordingViewChanged();
        }
    }

    private void account(long at) {
        long span = viewSinceMs > 0 ? at - viewSinceMs : 0;
        if (shownView == View.RECORDING) {
            recordedMs += span;
        } else if (shownView == View.WAITING) {
            waitedMs += span;
        }
        viewSinceMs = at;
    }

    private static String roles(Collection<String> keys) {
        List<String> names = new ArrayList<>();
        for (String key : CameraSlots.openOrder(keys)) {
            names.add(MultiCameraManager.roleName(key));
        }
        return String.join("、", names);
    }

    public boolean surroundPlanned() {
        RecordingLanes.Summary s = summary();
        if (s != null && !s.planned.isEmpty()) {
            return s.planned.contains(CameraSlots.KEY_SURROUND);
        }
        return com.kooo.evcam.profile.RecordSpecs.enabledCameraKeys(context).contains(CameraSlots.KEY_SURROUND);
    }

    private void request(Why why) {
        if (isRecording()) {
            return;
        }
        ChannelRules.DarkStart start = ScreenState.dark() && why != Why.RESUME ? darkStartNow(why) : null;
        if (start != null && start != ChannelRules.DarkStart.STARTS) {
            if (trip.want(true)) {
                BlackBox.noteImportant("要录像（" + why + "）：屏幕黑着（"
                        + (start == ChannelRules.DarkStart.SLEEPS ? "车机要睡"
                        : start == ChannelRules.DarkStart.NO_SURROUND ? "计划里没有环视"
                        : start == ChannelRules.DarkStart.SETTING_OFF ? "熄屏持续录制关着，熄屏后不录"
                        : start == ChannelRules.DarkStart.RELEASED ? "通道没留环视"
                        : start == ChannelRules.DarkStart.NO_SENTRY_RISE ? "通道留着环视，熄屏中只在哨兵模式变成开时开录"
                        : "现在用不了相机") + "），先不开录；记下「这一趟要录」，"
                        + (appConfig.isScreenOffKeepRecording() && surroundPlanned()
                        ? "亮屏、或熄屏中哨兵模式变成开（布防）后接着录" : "亮屏后接着录"));
            }
            return;
        }
        if (pending == null) {
            BlackBox.noteImportant("要录像（" + why + "）：查过盘就开录，不等环视"
                    + (!ScreenState.dark() ? "" : MultiCameraManager.channelCountsDark() ? "（屏幕黑着：只录环视）"
                    : "（屏幕黑了不到 " + (ChannelRules.HOLD_MS / 1000)
                    + " 秒：座舱不开，开着的录到黑满 " + (ChannelRules.HOLD_MS / 1000) + " 秒）"));
        }
        pending = why;
        noteWanted(true, why.name());
        main.removeCallbacks(poll);
        main.post(poll);
    }

    private void cancelPending(String why) {
        if (pending != null) {
            AppLog.i(TAG, "不再等开录（" + why + "）");
            pending = null;
            main.removeCallbacks(poll);
        }
        diskWaitSince = 0;
        releaseResumeClaim(why);
    }

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (pending == null) {
                return;
            }
            if (isRecording()) {
                pending = null;
                return;
            }
            if (phase != RecordPhase.IDLE) {
                return;
            }
            if (currentManager() == null) {
                main.postDelayed(this, POLL_MS);
                return;
            }
            start(pending);
        }
    };

    public void screenOff(boolean androidOff) {
        boolean keep = appConfig.isScreenOffKeepRecording();
        boolean auto = appConfig.isAutoStartRecording();
        boolean surround = surroundPlanned();
        ChannelRules.DarkOutlook outlook = darkOutlook();
        BlackBox.noteImportant("熄屏时" + (isRecording() ? "在录像"
                : pending == null ? "没在录像" : resuming() ? "在等自动接回" : "在等开录（" + pending + "）")
                + "：录像停不停由相机管家在通道算黑时定（黑满 " + (ChannelRules.HOLD_MS / 1000) + " 秒、或者车机要睡），照现在的车和设置是「"
                + (outlook == ChannelRules.DarkOutlook.CONTINUE ? "接着录环视"
                : "黑满 " + (ChannelRules.HOLD_MS / 1000) + " 秒停，亮屏后"
                + (outlook == ChannelRules.DarkOutlook.PAUSE ? "接着录" : "不接"))
                + "」（熄屏持续录制" + (keep ? "开" : "关") + "、启动自动录制" + (auto ? "开" : "关")
                + (surround ? "" : "、计划里没有环视") + "）"
                + (androidOff ? "；安卓也熄屏了" : "") + BlackBox.afterScreenOff());
    }

    private void stopForScreenOff(ChannelRules.RecordInDark why) {
        screenOffResumes = ChannelRules.resumesOnLit(appConfig.isScreenOffKeepRecording(),
                appConfig.isAutoStartRecording());
        BlackBox.noteImportant("录像：相机管家定了熄屏停（" + (why == ChannelRules.RecordInDark.SLEEPS ? "车机要睡"
                : why == ChannelRules.RecordInDark.SETTING_OFF ? "熄屏持续录制关着，黑满 " + (ChannelRules.HOLD_MS / 1000) + " 秒"
                : why == ChannelRules.RecordInDark.NO_SURROUND ? "计划里没有环视，黑满 " + (ChannelRules.HOLD_MS / 1000) + " 秒"
                : why == ChannelRules.RecordInDark.RELEASED ? "停着车、哨兵模式没开，环视放开" : why.name())
                + "）：" + (isRecording() ? "现在停录" : resuming() ? "不等自动接回了" : "不等开录了")
                + (screenOffResumes ? "；亮屏后接着录" : "；亮屏后不接") + BlackBox.afterScreenOff());
        stop(RecordStop.SCREEN_OFF);
    }

    private ChannelRules.DarkStart darkStartNow(Why why) {
        return ChannelScheduler.startsInDark(surroundPlanned(), why == Why.SENTRY, MultiCameraManager.cameraUsableNow());
    }

    private void onChannelVerdict() {
        if (!ScreenState.known()) {
            ScreenState.whenKnown(this::onChannelVerdict);
            return;
        }
        ChannelRules.RecordInDark verdict = ChannelScheduler.recordInDark();
        switch (ChannelRules.onRecordVerdict(verdict, ChannelScheduler.surroundVerdictCause(), ScreenState.dark(),
                isRecording() || pending != null)) {
            case STOP:
                stopForScreenOff(verdict);
                break;
            case START:
                if (trip.wanted() && darkStartNow(Why.SENTRY) == ChannelRules.DarkStart.CAMERA_UNUSABLE) {
                    BlackBox.noteImportant("通道留下了环视（熄屏中哨兵模式变成开或布防），「这一趟要录」立着，但现在用不了相机"
                            + "（前台服务是后台起的）：不开录，亮屏后接着录" + BlackBox.afterScreenOff());
                } else {
                    resume("sentry", Why.SENTRY);
                }
                break;
            default:
                break;
        }
        followDarkFps();
    }

    private int darkFpsNow() {
        return ChannelRules.darkFps(ChannelScheduler.surroundVerdict(), appConfig.getScreenOffFps());
    }

    private void followDarkFps() {
        int target = darkFpsNow();
        ChannelRules.FpsChange change = ChannelRules.darkFpsChange(darkFps, target);
        if (change == ChannelRules.FpsChange.NONE) {
            return;
        }
        darkFps = target;
        if (!isRecording() || attemptManager == null || attemptManager.isReleased()) {
            return;
        }
        boolean cut = change == ChannelRules.FpsChange.CUT_NOW;
        attemptManager.setDarkFps(target, cut);
        BlackBox.noteImportant("录像：通道对环视的熄屏决定是 " + ChannelScheduler.surroundVerdict() + "，"
                + (cut ? "马上切一段，按" : "从下一段起按")
                + (target > 0 ? "「熄屏后的帧率」" + target + " fps（视频流配置更低的照低的）" : "视频流配置的帧率") + "录");
    }

    private void resume(String where, Why why) {
        if (isRecording() || pending != null || !trip.wanted()) {
            return;
        }
        boolean dark = ScreenState.dark();
        if (dark && darkStartNow(why) != ChannelRules.DarkStart.STARTS) {
            return;
        }
        BlackBox.noteImportant("「这一趟要录」还在（" + where
                + (lastStopReason == null ? "，上一个进程留下的" : "，" + lastStopReason + " 停的") + "）：接着录"
                + (!dark ? "" : MultiCameraManager.channelCountsDark() ? "（屏幕黑着，只录环视）"
                : "（屏幕黑了不到 " + (ChannelRules.HOLD_MS / 1000)
                + " 秒，座舱不开，开着的录到黑满 " + (ChannelRules.HOLD_MS / 1000) + " 秒）"));
        request(why);
    }

    private MultiCameraManager currentManager() {
        MultiCameraManager held = pipeline();
        if (held != cameraManager) {
            setCameraManager(held);
        }
        if (held.isBuilt()) {
            return held;
        }
        if (awaitedBuild != held) {
            awaitedBuild = held;
            CameraManagerHolder.getInstance().whenBuilt(held, built -> {
                awaitedBuild = null;
                if (pending != null) {
                    main.removeCallbacks(poll);
                    main.post(poll);
                }
            });
        }
        return null;
    }

    private void start(Why why) {
        Set<String> cameras = com.kooo.evcam.profile.RecordSpecs.enabledCameraKeys(context);
        if (cameras.isEmpty()) {
            refused(why, context.getString(R.string.msg_keep_one_camera_refuse), false);
            return;
        }
        main.removeCallbacks(poll);
        main.postDelayed(poll, ChannelRules.START_RETRY_MS);
        StorageState.refresh(context, "start", snapshot -> startWith(snapshot, cameras, why, true));
    }

    private void startWith(StorageState.Snapshot storage, Set<String> cameras, Why why, boolean checkStorage) {
        if (pending == null) {
            return;
        }
        MultiCameraManager manager = currentManager();
        if (phase != RecordPhase.IDLE || manager == null) {
            main.removeCallbacks(poll);
            main.postDelayed(poll, POLL_MS);
            return;
        }
        if (!storage.available) {
            refused(why, context.getString(R.string.msg_refuse_no_external), true);
            return;
        }
        if (diskWaitSince != 0) {
            BlackBox.noteImportant("U 盘能用了：开录（" + why + "）等了 " + String.format(Locale.US, "%.1f",
                    (SystemClock.elapsedRealtime() - diskWaitSince) / 1000f) + " 秒（盘不能用时头 "
                    + (ChannelRules.DISK_FAST_FOR_MS / 60_000) + " 分钟每 " + (ChannelRules.DISK_FAST_EVERY_MS / 1000)
                    + " 秒查一次）；此刻挂着的盘：" + storage.mounts);
            diskWaitSince = 0;
        }
        if (checkStorage && !ensureRoomToStart(storage, cameras, why)) {
            return;
        }
        phase = RecordPhase.PREPARING;
        pending = null;
        main.removeCallbacks(poll);
        attemptManager = manager;
        startedAtMs = SystemClock.elapsedRealtime();
        lastStopReason = null;
        slowWriteNoticedThisRecording = false;
        settleReported = false;
        viewSinceMs = 0;
        recordedMs = 0;
        waitedMs = 0;
        if (why == Why.RESUME) {
            resumeTries++;
        }
        BlackBox.noteImportant("开录（" + why + (why == Why.RESUME ? "，第 " + resumeTries + " 次自动接回" : "")
                + "）：计划 " + roles(cameras) + "，写到 " + storage.videoDir
                + "；不等环视，每一路带着录像输出出了画面就加入");
        CameraNeeds.current().claim(CameraNeeds.Holder.RECORDING);
        noteWanted(true, why.name());
        darkFps = darkFpsNow();
        manager.setDarkFps(darkFps, false);
        if (darkFps > 0) {
            BlackBox.noteImportant("录像：环视留着只录像，按「熄屏后的帧率」" + darkFps + " fps 录（视频流配置更低的照低的）");
        }
        if (!manager.startRecording(cameras, storage)) {
            BlackBox.noteImportant("开录失败：相机层没能开始（" + why + "）");
            end(RecordStop.START_FAILED);
            return;
        }
        AutoLock.get().recordingStarted(context);
        AppLog.d(TAG, "开始录制 " + cameras.size() + " 路: " + cameras);
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onRecordingStarted();
        }
        pushView();
        syncForegroundService();
        bringUpMainIfCamerasUnusable(why);
    }

    private void bringUpMainIfCamerasUnusable(Why why) {
        if (!ScreenState.dark() && !MultiCameraManager.cameraUsableNow()) {
            Recovery.bringUpMainForRecording(context, why.name());
        }
    }

    private boolean ensureRoomToStart(StorageState.Snapshot storage, Set<String> cameras, Why why) {
        java.io.File dir = storage.videoDir;
        long free = storage.freeBytes;
        if (dir == null || free < 0 || free >= StorageGuard.lastMarginBytes()) {
            return true;
        }
        if (appConfig.getVideoStorageLimitGb() <= 0) {
            refused(why, context.getString(R.string.msg_storage_full_refuse), false);
            return false;
        }
        AppLog.i(TAG, "开录前空间不够，先清理最旧的录像");
        main.removeCallbacks(poll);
        main.postDelayed(poll, ChannelRules.START_RETRY_MS);
        StorageGuard.enforceAsync(context, dir,
                () -> notifyRefused(context.getString(R.string.msg_storage_cleaning)), decision -> {
            if (pending == null) {
                return;
            }
            if (decision.verdict == StoragePlan.Verdict.FULL) {
                refused(why, context.getString(decision.lockedFull
                        ? R.string.msg_storage_locked_refuse : R.string.msg_storage_cannot_free), false);
            } else {
                startWith(storage, cameras, why, false);
            }
        });
        return false;
    }

    private void refused(Why why, String reason, boolean noDisk) {
        long now = SystemClock.elapsedRealtime();
        boolean repeat = noDisk && ChannelRules.inFastDiskWait(diskWaitSince, now);
        if (noDisk && diskWaitSince == 0) {
            diskWaitSince = now;
        }
        if (!repeat) {
            notifyRefused(reason);
        }
        pending = why;
        main.removeCallbacks(poll);
        main.postDelayed(poll, noDisk ? ChannelRules.nextStartCheckMs(diskWaitSince, now) : ChannelRules.START_RETRY_MS);
        releaseResumeClaim("refused");
    }

    private void stop(RecordStop reason) {
        boolean wasRecording = isRecording();
        if (!wasRecording && pending == null) {
            return;
        }
        if (reason == RecordStop.USER || reason == RecordStop.SCREEN_OFF) {
            if (!wasRecording) {
                lastStopReason = reason;
                settleWanted(reason);
                syncForegroundService();
                cancelPending(reason.name());
                return;
            }
            cancelPending(reason.name());
        }
        if (wasRecording) {
            end(reason);
        }
    }

    private void end(RecordStop reason) {
        long now = SystemClock.elapsedRealtime();
        if (!isRecording()) {
            return;
        }
        phase = RecordPhase.STOPPING;
        stoppingSinceMs = now;
        if (attemptManager != null && !attemptManager.isReleased()) {
            attemptManager.stopRecording();
        }
        main.removeCallbacks(stopDeadline);
        main.postDelayed(stopDeadline, ChannelRules.STOP_DEADLINE_MS);

        long lasted = startedAtMs > 0 ? now - startedAtMs : 0;
        account(now);
        startedAtMs = 0;
        lastStopReason = reason;
        if (recordedMs >= ChannelRules.RESUME_COUNTS_MS) {
            resumeTries = 0;
        }
        BlackBox.noteImportant("录像停止原因: " + reason + "，这一段录了 " + (lasted / 1000) + " 秒（有一路在录 "
                + recordedMs / 1000 + " 秒" + (waitedMs > 0 ? "，一路都不在录 " + waitedMs / 1000 + " 秒" : "") + "）"
                + BlackBox.afterScreenOff());
        AppLog.d(TAG, "录制已停止（" + reason + "）");

        boolean willResume = resumeAfter(reason);
        if (!willResume && pending == null) {
            settleWanted(reason);
        }
        syncForegroundService();
        if (!willResume) {
            CameraNeeds.current().release(CameraNeeds.Holder.RECORDING);
        }
        AutoLock.get().recordingStopped();
        pushView();
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onRecordingStopped(reason, lasted, willResume);
        }
    }

    private final Runnable stopDeadline = () -> {
        if (phase == RecordPhase.STOPPING
                && SystemClock.elapsedRealtime() - stoppingSinceMs >= ChannelRules.STOP_DEADLINE_MS) {
            phase = RecordPhase.IDLE;
            BlackBox.noteImportant("停录收拾了 " + (ChannelRules.STOP_DEADLINE_MS / 1000) + " 秒还没报完，不等了");
            settled("deadline");
        }
    };

    private void settled(String why) {
        main.removeCallbacks(stopDeadline);
        attemptManager = null;
        AppLog.d(TAG, "停录收拾完（" + why + "）");
        if (pending != null) {
            main.removeCallbacks(poll);
            main.post(poll);
        }
    }

    private boolean resumeAfter(RecordStop reason) {
        if (!ChannelRules.resumesAfter(reason)) {
            return false;
        }
        if (!ChannelRules.resumeAllowed(resumeTries)) {
            BlackBox.noteImportant("录像被打断（" + reason + "），自动恢复已连续 "
                    + resumeTries + " 次没录满一分钟，不再尝试");
            return false;
        }
        BlackBox.noteImportant("录像被打断（" + reason + "）：收拾完、查过盘就自动接回（已试 "
                + resumeTries + " 次）；相机留着等接回");
        request(Why.RESUME);
        return true;
    }

    private boolean resuming() {
        return !isRecording() && CameraNeeds.current().isHeld(CameraNeeds.Holder.RECORDING);
    }

    private void releaseResumeClaim(String why) {
        if (!resuming()) {
            return;
        }
        BlackBox.noteImportant("不等自动接回了（" + why + "）：留着的相机放开");
        CameraNeeds.current().release(CameraNeeds.Holder.RECORDING);
    }

    private void settleWanted(RecordStop reason) {
        noteWanted(reason == RecordStop.SCREEN_OFF && screenOffResumes, reason.name());
    }

    private void noteWanted(boolean wanted, String why) {
        if (trip.want(wanted)) {
            BlackBox.noteImportant(wanted ? "记下「这一趟要录」（" + why + "）：进程被结束了，屏幕亮着时也接着录"
                    : "撤掉「这一趟要录」（" + why + "）");
        }
    }

    private void onWriteBacklog(String cameraId) {
        if (!isRecording()) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (slowWriteNoticedThisRecording
                || (slowWriteNoticedAtMs != 0 && now - slowWriteNoticedAtMs < SLOW_WRITE_NOTICE_GAP_MS)) {
            return;
        }
        slowWriteNoticedThisRecording = true;
        slowWriteNoticedAtMs = now;
        BlackBox.noteImportant("提示用户：U 盘写入跟不上（相机 " + cameraId + " 的写入排队满了，开始丢帧）");
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onWriteSlow();
        }
    }

    private void notifyRefused(String reason) {
        AppLog.w(TAG, "不满足录制条件：" + reason);
        for (Listener listener : new ArrayList<>(listeners)) {
            listener.onRecordingRefused(reason);
        }
    }

    public static final class Trip {

        public interface Store {
            boolean autoStartUsed();

            boolean wanted();

            void put(boolean autoStartUsed, boolean wanted, boolean durable);
        }

        private final Store store;
        private boolean autoStartUsed;
        private boolean wanted;

        public Trip(Store store) {
            this.store = store;
            if (store != null) {
                autoStartUsed = store.autoStartUsed();
                wanted = store.wanted();
            }
        }

        public boolean autoStartUsed() {
            return autoStartUsed;
        }

        public boolean wanted() {
            return wanted;
        }

        public void useAutoStart() {
            if (!autoStartUsed) {
                autoStartUsed = true;
                persist(false);
            }
        }

        public void userStopped() {
            if (autoStartUsed && !wanted) {
                return;
            }
            autoStartUsed = true;
            wanted = false;
            persist(true);
        }

        public boolean want(boolean value) {
            if (wanted == value) {
                return false;
            }
            wanted = value;
            persist(true);
            return true;
        }

        public boolean reset(boolean keepWanted) {
            boolean dropWanted = wanted && !keepWanted;
            if (!autoStartUsed && !dropWanted) {
                return false;
            }
            autoStartUsed = false;
            if (dropWanted) {
                wanted = false;
            }
            persist(dropWanted);
            return dropWanted;
        }

        public String describe() {
            return "autoStartUsed=" + autoStartUsed + " wanted=" + wanted;
        }

        private void persist(boolean durable) {
            if (store != null) {
                store.put(autoStartUsed, wanted, durable);
            }
        }
    }

    private static final class TripStore implements Trip.Store {
        static final String FILE = "recording_intent";
        private static final String USED = "autoStartUsed";
        private static final String WANTED = "recordingWanted";

        private final SharedPreferences prefs;

        TripStore(SharedPreferences prefs) {
            this.prefs = prefs;
        }

        @Override
        public boolean autoStartUsed() {
            if (prefs.contains(USED)) {
                return prefs.getBoolean(USED, false);
            }
            return prefs.getBoolean("autoStarted", false) || prefs.getBoolean("stoppedByUser", false);
        }

        @Override
        public boolean wanted() {
            return prefs.getBoolean(WANTED, false);
        }

        @Override
        public void put(boolean autoStartUsed, boolean wanted, boolean durable) {
            SharedPreferences.Editor editor = prefs.edit()
                    .putBoolean(USED, autoStartUsed)
                    .putBoolean(WANTED, wanted)
                    .remove("autoStarted")
                    .remove("stoppedByUser")
                    .remove("everStarted");
            if (!durable) {
                editor.apply();
            } else if (!editor.commit()) {
                AppLog.w(TAG, "trip not saved: autoStartUsed=" + autoStartUsed + " wanted=" + wanted);
            }
        }
    }
}
