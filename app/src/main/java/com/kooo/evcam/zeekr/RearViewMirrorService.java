/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Size;
import android.view.TextureView;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.camera.CameraManagerHolder;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.camera.CanvasSlot;
import com.kooo.evcam.camera.ChannelRules;
import com.kooo.evcam.camera.ChannelScheduler;
import com.kooo.evcam.camera.MultiCameraManager;
import com.kooo.evcam.camera.SingleCamera;
import com.kooo.evcam.camera.StallWatch;

public class RearViewMirrorService extends Service {

    private static final String TAG = "RearViewMirrorSvc";

    private static volatile RearViewMirrorService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AppConfig appConfig;
    private RearViewMirrorView mirrorView;
    private final MirrorCanvas surround = new MirrorCanvas(CameraSlots.KEY_SURROUND, false);
    private final MirrorCanvas cabin = new MirrorCanvas(CameraSlots.KEY_CABIN_REAR, true);
    private static final long EXPLAIN_AFTER_MS = 2500L;
    private static final long EXPLAIN_GIVE_UP_MS = ChannelRules.STEP_MAX_MS + ChannelRules.QUIET_MS;
    private long explainSince;
    private final Runnable explainRunnable = this::explainIfStillDark;

    public static void start(Context context) {
        context.startService(new Intent(context, RearViewMirrorService.class));
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, RearViewMirrorService.class));
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public static void refreshCameraLabel() {
        RearViewMirrorService svc = instance;
        if (svc != null && svc.mirrorView != null) {
            svc.mirrorView.invalidate();
        }
    }

    public static void applyButtonMode(Context context) {
        RearViewMirrorService svc = instance;
        if (svc != null && svc.mirrorView != null) {
            svc.mirrorView.applyButtonModeFromConfig();
        }
    }

    public static void applySize(Context context) {
        RearViewMirrorService svc = instance;
        if (svc != null && svc.mirrorView != null) {
            svc.mirrorView.applySizeFromConfig();
        }
    }

    public static void applyCorrection(Context context) {
        RearViewMirrorService svc = instance;
        if (svc != null && svc.mirrorView != null) {
            svc.mirrorView.applyCorrectionFromConfig();
        }
    }

    public static void applyLaneMode(Context context) {
        RearViewMirrorService svc = instance;
        if (svc != null && svc.mirrorView != null) {
            svc.mirrorView.applyLaneModeFromConfig();
            svc.syncCabin();
        }
    }

    public static android.graphics.Rect windowOnScreen() {
        RearViewMirrorService svc = instance;
        RearViewMirrorView view = svc != null ? svc.mirrorView : null;
        if (view == null || !view.isShowing() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return null;
        }
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new android.graphics.Rect(location[0], location[1],
                location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    public static boolean isWindowVisibleForStall() {
        RearViewMirrorService svc = instance;
        RearViewMirrorView view = svc != null ? svc.mirrorView : null;
        return view != null && view.isShowing()
                && view.getWindowVisibility() == android.view.View.VISIBLE;
    }

    public static String describeForStall() {
        RearViewMirrorService svc = instance;
        if (svc == null) {
            return "mirror: service not running";
        }
        RearViewMirrorView view = svc.mirrorView;
        if (view == null) {
            return "mirror: service running, no window";
        }
        SingleCamera camera = svc.surround.slot.camera();
        SingleCamera cabinCamera = svc.cabin.slot.camera();
        TextureView tv = view.getTextureView();
        return "mirror: showing=" + view.isShowing()
                + " windowVisibility=" + view.getWindowVisibility()
                + " shown=" + view.isShown()
                + " docked=" + view.isDocked()
                + " size=" + view.getWidth() + "x" + view.getHeight()
                + " textureAvailable=" + tv.isAvailable()
                + " boundCamera=" + (camera != null ? camera.getCameraId() : "none")
                + " cameraOpened=" + (camera != null && camera.isCameraOpened())
                + " claimed=" + CameraKeeper.get(svc).needs(CameraKeeper.Use.MIRROR)
                + " inSession=" + svc.surround.inSession()
                + " showingCabin=" + view.isShowingCabin()
                + " cabinCamera=" + (cabinCamera != null ? cabinCamera.getCameraId() : "none")
                + " cabinInSession=" + svc.cabin.inSession();
    }

    private final com.kooo.evcam.screen.ScreenState.Listener screenListener =
            new com.kooo.evcam.screen.ScreenState.Listener() {
                @Override
                public void onScreenOff() {
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("熄屏：后视镜放开相机"
                            + com.kooo.evcam.blackbox.BlackBox.afterScreenOff());
                    unbindCamera();
                }

                @Override
                public void onScreenOn() {
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("亮屏：后视镜重新接相机");
                    if (mirrorView != null) {
                        mirrorView.screenLit();
                    }
                    rebindNow();
                }
            };

    @Override
    public void onCreate() {
        super.onCreate();
        com.kooo.evcam.blackbox.BlackBox.attach(this, "Service:RearViewMirrorService");
        com.kooo.evcam.blackbox.BlackBox.noteImportant("后台服务 RearViewMirrorService onCreate");
        appConfig = new AppConfig(this);
        surround.open();
        cabin.open();
        instance = this;
        com.kooo.evcam.screen.ScreenState.addListener(screenListener);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (com.kooo.evcam.UserExit.blocks(this, "RearViewMirrorService")) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (flags != 0 || intent == null) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("RearViewMirrorService onStartCommand flags=" + flags
                    + (intent == null ? " intent=null(sticky重启)" : "")
                    + " startId=" + startId);
        }
        if (!appConfig.isRearViewEnabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!WakeUpHelper.hasOverlayPermission(this)) {
            AppLog.e(TAG, "没有悬浮窗权限，后视镜无法显示");
            stopSelf();
            return START_NOT_STICKY;
        }
        showMirror();
        return START_NOT_STICKY;
    }

    private void showMirror() {
        if (mirrorView != null && mirrorView.isShowing()) {
            return;
        }
        CameraKeeper.get(this).checkPipeline();
        mirrorView = new RearViewMirrorView(this, appConfig);
        surround.attach(mirrorView);
        cabin.attach(mirrorView);
        mirrorView.setCanvasHost(canvasHost);
        mirrorView.setResumeAction(() -> rebindNow(true));
        mirrorView.setDockListener(this::onDockChanged);
        mirrorView.show();
        takeBackKeptCanvas();
        ensureStillBound();
    }

    private final RearViewMirrorView.CanvasHost canvasHost = new RearViewMirrorView.CanvasHost() {
        @Override
        public boolean streaming(boolean onCabin) {
            return (onCabin ? cabin : surround).streaming();
        }

        @Override
        public void shown(boolean onCabin) {
            (onCabin ? cabin : surround).restoreOnFrame = true;
        }

        @Override
        public void beforeDraw(boolean onCabin) {
            MirrorCanvas canvas = onCabin ? cabin : surround;
            if (canvas.source == null) {
                canvas.syncSource(canvas.slot.camera());
            }
        }
    };

    private void takeBackKeptCanvas() {
        if (mirrorView == null || !mirrorView.isShowing()) {
            return;
        }
        if (appConfig.rearViewWantsCabinRear()) {
            cabin.takeBack();
        }
        surround.takeBack();
    }

    private void bindCamera(SurfaceTexture surfaceTexture) {
        if (com.kooo.evcam.screen.ScreenState.dark()) {
            AppLog.d(TAG, "屏幕黑着，后视镜先不登记相机");
            return;
        }
        if (mirrorView == null || surfaceTexture == null || surfaceTexture.isReleased()) {
            return;
        }
        if (mirrorView.isDocked()) {
            AppLog.i(TAG, "后视镜处于贴边状态，暂不登记相机");
            return;
        }
        CanvasSlot.Offer offer = surround.offer(surfaceTexture);
        if (offer == CanvasSlot.Offer.NO_CAMERA) {
            return;
        }
        boolean declared = offer == CanvasSlot.Offer.DECLARED;
        CameraKeeper keeper = CameraKeeper.get(this);
        boolean claimed = !keeper.needs(CameraKeeper.Use.MIRROR);
        keeper.need(CameraKeeper.Use.MIRROR);
        if (claimed) {
            StallWatch.armMirror(true);
        }
        if (declared || claimed) {
            MultiCameraManager manager = CameraManagerHolder.getInstance().getCameraManager();
            SingleCamera camera = manager != null ? manager.getCamera(CameraSlots.KEY_SURROUND) : null;
            AppLog.i(TAG, "后视镜" + (declared ? "声明了输出" : "的输出早已声明")
                    + (claimed ? "、登记了 MIRROR" : "，MIRROR 早已登记")
                    + "：开环视、把后视镜加进会话都由通道调度做（环视此刻 "
                    + (manager != null ? manager.channelScheduler().condition(CameraSlots.KEY_SURROUND) : null)
                    + "，预览尺寸 " + (camera != null ? camera.getPreviewSize() : null)
                    + "，缓冲区 " + (camera != null ? camera.getPreviewBufferSize() : null) + "）");
        }
        syncCabin();
    }

    private void syncCabin() {
        if (!appConfig.rearViewWantsCabinRear()) {
            cabin.withdraw();
            return;
        }
        SurfaceTexture canvas = cabin.canvas();
        if (canvas != null) {
            bindCabin(canvas);
        }
    }

    private void bindCabin(SurfaceTexture surfaceTexture) {
        if (com.kooo.evcam.screen.ScreenState.dark() || mirrorView == null || mirrorView.isDocked()
                || surfaceTexture == null || surfaceTexture.isReleased()) {
            return;
        }
        if (!appConfig.rearViewWantsCabinRear()) {
            cabin.withdraw();
            return;
        }
        if (cabin.offer(surfaceTexture) == CanvasSlot.Offer.DECLARED) {
            SingleCamera camera = cabin.slot.camera();
            MultiCameraManager manager = cabin.slot.manager();
            AppLog.i(TAG, "后视镜声明了后座舱的输出：开后座舱、把画布加进会话都由通道调度做（后座舱此刻 "
                    + manager.channelScheduler().condition(CameraSlots.KEY_CABIN_REAR)
                    + "，预览尺寸 " + camera.getPreviewSize() + "）");
        }
    }

    private void clearRefusals() {
        surround.slot.retry();
        cabin.slot.retry();
    }

    private void ensureStillBound() {
        if (mirrorView == null || !mirrorView.isShowing()) {
            return;
        }
        if (mirrorView.isDocked() || com.kooo.evcam.screen.ScreenState.dark()) {
            return;
        }
        SurfaceTexture canvas = surround.canvas();
        if (canvas != null) {
            bindCamera(canvas);
        }
    }

    private void onDockChanged(boolean docked) {
        if (docked) {
            com.kooo.evcam.blackbox.BlackBox.note(surround.inSession()
                    ? "后视镜贴边收起：放开相机登记，画面留在会话里（不重建）"
                    : "后视镜贴边收起：放开相机登记（画面这时不在会话里）");
            unbindCamera();
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.note(surround.inSession()
                ? "后视镜放回来：画面还在会话里，直接接着显示"
                : "后视镜放回来：画面已不在会话里，排一步加上");
        rebindNow();
    }

    private void rebindNow() {
        rebindNow(false);
    }

    private void rebindNow(boolean explainIfItFails) {
        if (explainIfItFails && com.kooo.evcam.screen.ScreenState.dark()) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("点了后视镜：接回相机");
            com.kooo.evcam.screen.ScreenState.refresh();
        }
        if (mirrorView == null || !mirrorView.isShowing()) {
            return;
        }
        clearRefusals();
        SurfaceTexture canvas = surround.canvas();
        if (canvas == null) {
            AppLog.w(TAG, "后视镜画布还没准备好，暂不登记相机");
            return;
        }
        bindCamera(canvas);
        if (explainIfItFails) {
            explainSince = android.os.SystemClock.uptimeMillis();
            handler.removeCallbacks(explainRunnable);
            handler.postDelayed(explainRunnable, EXPLAIN_AFTER_MS);
        }
    }

    private void explainIfStillDark() {
        if (mirrorView == null || !mirrorView.isShowing() || mirrorView.isDocked()
                || com.kooo.evcam.screen.ScreenState.dark()) {
            return;
        }
        boolean onCabin = mirrorView.isShowingCabin();
        MirrorCanvas shown = onCabin ? cabin : surround;
        SingleCamera camera = shown.slot.camera();
        MultiCameraManager manager = shown.slot.manager();
        ChannelRules.Condition condition = manager != null
                ? manager.channelScheduler().condition(shown.cameraKey) : null;
        boolean waiting = android.os.SystemClock.uptimeMillis() - explainSince < EXPLAIN_GIVE_UP_MS;
        if (condition == ChannelRules.Condition.STREAMING) {
            if (shown.inSession()) {
                AppLog.i(TAG, "点击恢复之后" + (onCabin ? "后座舱" : "环视") + "在出画面、会话里带着后视镜，不用提示");
                return;
            }
            if (waiting) {
                handler.postDelayed(explainRunnable, EXPLAIN_AFTER_MS);
            } else {
                AppLog.w(TAG, "点击恢复之后" + (onCabin ? "后座舱" : "环视") + "在出画面，后视镜还没加进会话：等通道调度那一步，不提示");
            }
            return;
        }
        if (condition == ChannelRules.Condition.BRINGING_UP && waiting) {
            handler.postDelayed(explainRunnable, EXPLAIN_AFTER_MS);
            return;
        }
        String error = camera == null ? null : camera.lastErrorName();
        String message = condition == ChannelRules.Condition.TAKEN
                ? getString(R.string.mirror_resume_busy)
                : getString(R.string.mirror_resume_failed, error == null ? "?" : error);
        AppLog.w(TAG, "点击恢复之后画面仍然没回来: " + (onCabin ? "后座舱 " : "环视 ") + condition + "，最后一次报错 " + error);
        try {
            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            AppLog.w(TAG, "提示弹不出来: " + e);
        }
    }

    private void unbindCamera() {
        CameraKeeper.get(this).release(CameraKeeper.Use.MIRROR);
        StallWatch.armMirror(false);
    }

    private final class MirrorCanvas implements CanvasSlot.Listener {
        final String cameraKey;
        final boolean cabin;
        CanvasSlot slot;
        Size source;
        boolean restoreOnFrame;

        MirrorCanvas(String cameraKey, boolean cabin) {
            this.cameraKey = cameraKey;
            this.cabin = cabin;
        }

        void open() {
            slot = CameraKeeper.get(RearViewMirrorService.this).canvas(ChannelRules.Kind.MIRROR, cameraKey, this);
        }

        void close() {
            slot.close();
        }

        @Override
        public void onBound(SingleCamera camera) {
            source = null;
            restoreBufferSize(slot.texture());
            syncSource(camera);
        }

        @Override
        public void onRefused() {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("超级镜子：相机层这一回不带" + (cabin ? "后座舱" : "环视")
                    + "的画布（会话配不上），撤回；重新打开、亮屏、放回来、点击恢复时再试");
            source = null;
        }

        @Override
        public void onRebuilt() {
            if (!cabin) {
                ensureStillBound();
            }
        }

        TextureView view() {
            RearViewMirrorView window = mirrorView;
            if (window == null) {
                return null;
            }
            return cabin ? window.getCabinTextureView() : window.getTextureView();
        }

        void attach(RearViewMirrorView window) {
            source = null;
            restoreOnFrame = false;
            slot.retry();
            (cabin ? window.getCabinTextureView() : window.getTextureView()).setSurfaceTextureListener(listener);
        }

        final TextureView.SurfaceTextureListener listener = new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                bind(st);
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
                restoreBufferSize(st);
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                return !handToPipeline(st);
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture st) {
                if (restoreOnFrame) {
                    restoreOnFrame = false;
                    restoreBufferSize(st);
                }
                StallWatch.mirrorFrame();
                RearViewMirrorView window = mirrorView;
                if (window != null) {
                    window.noteFrame(cabin);
                }
            }
        };

        void bind(SurfaceTexture st) {
            if (cabin) {
                bindCabin(st);
            } else {
                bindCamera(st);
            }
        }

        SurfaceTexture canvas() {
            TextureView view = view();
            if (view == null) {
                return null;
            }
            if (view.isAvailable()) {
                return view.getSurfaceTexture();
            }
            if (view.getVisibility() == android.view.View.VISIBLE || mirrorView.isDocked()) {
                return null;
            }
            SurfaceTexture created = new SurfaceTexture(false);
            view.setSurfaceTexture(created);
            restoreOnFrame = true;
            AppLog.i(TAG, (cabin ? "后座舱" : "环视") + "那块画布看不见、自己不建：建了一块交给它");
            return created;
        }

        CanvasSlot.Offer offer(SurfaceTexture st) {
            CanvasSlot.Offer result = slot.offer(st, null);
            if (result == CanvasSlot.Offer.DECLARED || result == CanvasSlot.Offer.UNCHANGED) {
                syncSource(slot.camera());
            }
            return result;
        }

        void syncSource(SingleCamera to) {
            Size preview = to != null ? to.getPreviewSize() : null;
            RearViewMirrorView window = mirrorView;
            if (preview != null && !preview.equals(source) && window != null) {
                if (cabin) {
                    window.setCabinSource(preview.getWidth(), preview.getHeight(), to.laneRotation(),
                            to.isSourceMirrored());
                } else {
                    window.setSourceSize(preview);
                }
                source = preview;
            }
        }

        void restoreBufferSize(SurfaceTexture st) {
            SingleCamera bound = slot.camera();
            if (st == null || bound == null) {
                return;
            }
            Size buffer = bound.getPreviewBufferSize();
            if (buffer == null || buffer.getWidth() <= 0 || buffer.getHeight() <= 0) {
                return;
            }
            st.setDefaultBufferSize(buffer.getWidth(), buffer.getHeight());
            AppLog.d(TAG, (cabin ? "后座舱" : "环视") + "画布缓冲区尺寸已恢复为 " + buffer);
        }

        void withdraw() {
            source = null;
            slot.withdraw();
        }

        boolean inSession() {
            return slot.inSession();
        }

        boolean streaming() {
            SingleCamera bound = slot.camera();
            return bound != null && inSession() && bound.firstFrameOfSessionAt() != 0
                    && bound.hasFramesWithin(StalledPicture.AFTER_MS);
        }

        void handOrphan() {
            TextureView view = view();
            if (view == null || view.isAttachedToWindow()) {
                return;
            }
            SurfaceTexture st = view.getSurfaceTexture();
            if (st != null && !st.isReleased() && !handToPipeline(st)) {
                st.release();
            }
        }

        void takeBack() {
            TextureView view = view();
            if (view == null) {
                return;
            }
            SurfaceTexture kept = slot.takeKept();
            if (kept == null) {
                return;
            }
            try {
                view.setSurfaceTexture(kept);
            } catch (RuntimeException e) {
                AppLog.w(TAG, "接回留着的" + (cabin ? "后座舱" : "环视") + "画布失败: " + e);
                if (!slot.keep(kept)) {
                    kept.release();
                }
                return;
            }
            restoreOnFrame = true;
            com.kooo.evcam.blackbox.BlackBox.note("后视镜重新打开：接回留着的" + (cabin ? "后座舱" : "环视")
                    + "画布（同一块画布，通道不动）");
            bind(kept);
        }

        boolean handToPipeline(SurfaceTexture st) {
            restoreOnFrame = false;
            if (st == slot.texture()) {
                if (!cabin) {
                    unbindCamera();
                }
                source = null;
            }
            boolean kept = slot.keep(st);
            if (kept) {
                com.kooo.evcam.blackbox.BlackBox.note("后视镜窗口移走：" + (cabin ? "后座舱" : "环视")
                        + "画布交给管线留着，那一路不动（没人接回的等它离开会话再放）");
            } else {
                AppLog.i(TAG, "后视镜" + (cabin ? "后座舱" : "环视") + "画布没了、管线里没有这一路：照旧放掉，还在会话里的由通道调度马上摘");
                CameraKeeper.factsChanged();
            }
            return kept;
        }
    }

    @Override
    public void onDestroy() {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("RearViewMirrorService onDestroy");
        instance = null;
        com.kooo.evcam.screen.ScreenState.removeListener(screenListener);
        handler.removeCallbacks(explainRunnable);
        unbindCamera();
        surround.withdraw();
        cabin.withdraw();
        surround.handOrphan();
        cabin.handOrphan();
        if (mirrorView != null) {
            mirrorView.hide();
            mirrorView = null;
        }
        surround.close();
        cabin.close();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
