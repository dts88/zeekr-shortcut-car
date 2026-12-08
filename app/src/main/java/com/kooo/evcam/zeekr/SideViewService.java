/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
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
import android.os.SystemClock;
import android.util.Size;
import android.view.Display;
import android.view.TextureView;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraManagerHolder;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.camera.CanvasSlot;
import com.kooo.evcam.camera.ChannelRules;
import com.kooo.evcam.camera.ChannelScheduler;
import com.kooo.evcam.camera.MultiCameraManager;
import com.kooo.evcam.camera.SingleCamera;
import com.kooo.evcam.screen.ScreenState;
import com.kooo.evcam.telemetry.MirrorLamps;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;
import com.kooo.evcam.telemetry.VehicleState;

public class SideViewService extends Service {

    private static final String TAG = "SideViewSvc";
    private static final String TELEMETRY_USER = "side-view";

    private static final long HUD_CHECK_MS = 2000L;

    private static volatile SideViewService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SideViewTrigger centerTrigger = new SideViewTrigger();
    private final SideViewTrigger hudTrigger = new SideViewTrigger();
    private final Output center = new Output(ChannelRules.Kind.SIDE);
    private final Output centerSecond = new Output(ChannelRules.Kind.SIDE_SECOND);
    private final Output hud = new Output(ChannelRules.Kind.HUD);
    private AppConfig appConfig;
    private boolean listening;
    private boolean destroyed;
    private boolean refusalShown;
    private boolean unavailableShown;
    private long hudCheckedAt;
    private Display hudDisplay;
    private long clusterCheckedAt;
    private Display clusterDisplay;
    private boolean night;

    private final Runnable evaluateRunnable = this::evaluate;
    private final Telemetry.Listener readingsListener = readings -> evaluate();
    private final Telemetry.LampListener lampListener = lamps -> evaluate();
    private boolean lampsHeld;

    private final ScreenState.Listener screenListener = new ScreenState.Listener() {
        @Override
        public void onScreenOff() {
            BlackBox.note("熄屏：盲区画面停止监听、移走窗口" + BlackBox.afterScreenOff());
            stopListening();
        }

        @Override
        public void onScreenOn() {
            startListening();
        }
    };

    public static void start(Context context) {
        context.startService(new Intent(context, SideViewService.class));
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, SideViewService.class));
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public static void applyAim() {
        SideViewService svc = instance;
        if (svc != null) {
            svc.center.applyAim();
            svc.centerSecond.applyAim();
            svc.hud.applyAim();
        }
    }

    public static void applyConfig() {
        SideViewService svc = instance;
        if (svc != null) {
            svc.handler.post(() -> {
                if (svc.hud.window instanceof SideViewHudWindow) {
                    ((SideViewHudWindow) svc.hud.window).applyConfig();
                }
                svc.evaluate();
            });
        }
    }

    public static void applyPlacement() {
        SideViewService svc = instance;
        if (svc != null) {
            svc.handler.post(() -> {
                for (Output output : new Output[]{svc.center, svc.centerSecond}) {
                    if (output.window instanceof SideViewWindow) {
                        ((SideViewWindow) output.window).applyPlacement();
                    }
                }
            });
        }
    }

    public static String describeForStall() {
        SideViewService svc = instance;
        if (svc == null) {
            return "side view: service not running";
        }
        return "side view: listening=" + svc.listening
                + " mode=" + svc.appConfig.getSideViewMode()
                + " lamps=" + (svc.lampsHeld ? Telemetry.get().lamps() : "off")
                + " claimed=" + CameraKeeper.get(svc).needs(CameraKeeper.Use.SIDE_VIEW)
                + " center{" + svc.center.describe() + "} second{" + svc.centerSecond.describe()
                + "} hud{" + svc.hud.describe() + "}";
    }

    public static String describeHud() {
        SideViewService svc = instance;
        return svc == null ? null : svc.hud.describe();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        BlackBox.attach(this, "Service:SideViewService");
        BlackBox.noteImportant("后台服务 SideViewService onCreate");
        appConfig = new AppConfig(this);
        center.open();
        centerSecond.open();
        hud.open();
        instance = this;
        ScreenState.addListener(screenListener);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (com.kooo.evcam.UserExit.blocks(this, "SideViewService")) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!appConfig.isSideViewEnabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!WakeUpHelper.hasOverlayPermission(this)) {
            AppLog.e(TAG, "没有悬浮窗权限，盲区画面无法显示");
            stopSelf();
            return START_NOT_STICKY;
        }
        ScreenState.whenKnown(() -> {
            if (!destroyed && !ScreenState.dark()) {
                startListening();
            }
        });
        return START_NOT_STICKY;
    }

    private void startListening() {
        if (listening || destroyed) {
            return;
        }
        listening = true;
        Telemetry.get().acquire(this, TELEMETRY_USER);
        Telemetry.get().addListener(readingsListener);
        syncLamps();
        AppLog.i(TAG, "盲区画面：开始听转向灯、挡位和后视镜上的灯（情境 " + appConfig.getSideViewMode() + "）");
        evaluate();
    }

    private void stopListening() {
        if (!listening) {
            return;
        }
        listening = false;
        handler.removeCallbacks(evaluateRunnable);
        Telemetry.get().removeListener(readingsListener);
        Telemetry.get().release(TELEMETRY_USER);
        syncLamps();
        centerTrigger.reset();
        hudTrigger.reset();
        center.stop();
        centerSecond.stop();
        hud.stop();
        refusalShown = false;
        unavailableShown = false;
        AppLog.i(TAG, "盲区画面：停止监听");
    }

    private void syncLamps() {
        boolean want = listening && !destroyed;
        if (want == lampsHeld) {
            return;
        }
        lampsHeld = want;
        if (want) {
            Telemetry.get().addLampListener(lampListener);
            Telemetry.get().acquireLamps(this, TELEMETRY_USER);
        } else {
            Telemetry.get().removeLampListener(lampListener);
            Telemetry.get().releaseLamps(TELEMETRY_USER);
        }
    }

    private void evaluate() {
        handler.removeCallbacks(evaluateRunnable);
        if (!listening || destroyed) {
            return;
        }
        VehicleState s = Telemetry.get().latest();
        Readings r = Telemetry.get().readings();
        long now = SystemClock.uptimeMillis();
        boolean dark = ScreenState.dark();
        night = Integer.valueOf(Signal.NIGHT).equals(r.code(Signal.DAY_NIGHT));

        String target = appConfig.getSideViewTarget();
        boolean onCluster = AppConfig.sideViewOnCluster(target);
        hud.useScreen(onCluster);
        Display second = onCluster ? clusterDisplay(now) : AppConfig.sideViewOnHud(target) ? hudDisplay(now) : null;
        boolean useHud = second != null;
        boolean useCenter = AppConfig.sideViewOnCenter(target) || !useHud || hud.refused();

        MirrorLamps lamps = Telemetry.get().lamps();
        SideViewDecision.Input in = input(s, r, lamps, appConfig.getSideViewMinSpeed());
        SideViewDecision.Input hudIn = input(s, r, lamps, 0);
        SideViewTrigger.Result centerResult = centerTrigger.update(now, in, dark);
        SideViewTrigger.Result hudResult = hudTrigger.update(now, hudIn, dark);
        ChannelRules.Condition surround = surroundCondition();
        boolean pair = !centerSecond.refused();
        center.evaluate(useCenter ? centerResult : null, in,
                pair ? new int[]{LaneCycle.LEFT} : new int[]{centerResult.lane}, surround);
        centerSecond.evaluate(useCenter ? centerResult : null, in, new int[]{LaneCycle.RIGHT}, surround);
        hud.evaluate(useHud ? hudResult : null, hudIn,
                onCluster ? new int[]{hudResult.lane} : new int[]{LaneCycle.LEFT, LaneCycle.RIGHT}, surround);
        if (hud.window instanceof SideViewHudWindow) {
            ((SideViewHudWindow) hud.window).setNight(night);
        }
        noteRefusal(useCenter && centerResult.shown, useHud && hudResult.shown);
        noteSurroundUnavailable((useCenter && centerResult.shown && !center.refused())
                || (useHud && hudResult.shown && !hud.refused()), surround);

        long wakeAt = centerResult.wakeAt;
        if (hudResult.wakeAt > 0 && (wakeAt == 0 || hudResult.wakeAt < wakeAt)) {
            wakeAt = hudResult.wakeAt;
        }
        if (wakeAt > 0) {
            handler.postAtTime(evaluateRunnable, wakeAt);
        }
    }

    private SideViewDecision.Input input(VehicleState s, Readings r, MirrorLamps lamps, int minSpeedKmh) {
        SideViewDecision.Input in = new SideViewDecision.Input();
        in.turnSignal = s.turnSignal;
        in.hazard = s.hazard;
        in.gear = s.gear;
        in.stock360Shown = s.stockSurroundShown;
        in.stockPopupShown = r.bool(Signal.STOCK_POPUP);
        in.parkAssistOn = r.bool(Signal.PARK_ASSIST);
        in.speedKmh = s.speedKmh;
        in.minSpeedKmh = minSpeedKmh;
        in.mode = SideViewDecision.Mode.of(appConfig.getSideViewMode());
        MirrorLamps held = lampsHeld ? lamps : MirrorLamps.UNKNOWN;
        in.blindSpotLeft = held.blindSpotLeft;
        in.blindSpotRight = held.blindSpotRight;
        in.doorWarningLeft = held.doorWarningLeft;
        in.doorWarningRight = held.doorWarningRight;
        in.fade = com.kooo.evcam.ui.MotionPolicy.decorative(this);
        return in;
    }

    private void noteRefusal(boolean centerWants, boolean hudWants) {
        if (!center.refused() && !hud.refused()) {
            refusalShown = false;
            return;
        }
        boolean refusedWanted = (centerWants && center.refused()) || (hudWants && hud.refused());
        if (refusedWanted && !center.showing() && !centerSecond.showing() && !hud.showing() && !refusalShown) {
            refusalShown = true;
            showToast(R.string.msg_side_view_unavailable);
        }
    }

    private void noteSurroundUnavailable(boolean wanted, ChannelRules.Condition surround) {
        if (SideViewDecision.surroundCanShow(surround)) {
            unavailableShown = false;
            return;
        }
        if (wanted && !unavailableShown) {
            unavailableShown = true;
            showToast(surround == ChannelRules.Condition.TAKEN
                    ? R.string.msg_side_view_camera_in_use : R.string.msg_side_view_unavailable);
        }
    }

    private static ChannelRules.Condition surroundCondition() {
        MultiCameraManager manager = CameraManagerHolder.getInstance().getCameraManager();
        if (manager == null || manager.isReleased()) {
            return ChannelRules.Condition.BRINGING_UP;
        }
        return manager.channelScheduler().condition(CameraSlots.KEY_SURROUND);
    }

    private Display hudDisplay(long now) {
        if (hudCheckedAt == 0 || now - hudCheckedAt >= HUD_CHECK_MS) {
            hudCheckedAt = now;
            Display found = HudScreen.find(this);
            if ((found == null) != (hudDisplay == null)) {
                BlackBox.note(found == null ? "盲区画面：找不到 HUD 那块屏"
                        : "盲区画面：找到 HUD 那块屏（id " + found.getDisplayId() + "）");
            }
            hudDisplay = found;
        }
        return hudDisplay;
    }

    private Display clusterDisplay(long now) {
        if (clusterCheckedAt == 0 || now - clusterCheckedAt >= HUD_CHECK_MS) {
            clusterCheckedAt = now;
            Display found = ClusterScreen.find(this);
            if ((found == null) != (clusterDisplay == null)) {
                BlackBox.note(found == null ? "盲区画面：找不到仪表那块屏"
                        : "盲区画面：找到仪表那块屏（id " + found.getDisplayId() + "）");
            }
            clusterDisplay = found;
        }
        return clusterDisplay;
    }

    private void onCloseTapped(int lane) {
        BlackBox.note("盲区画面：点了「" + LaneCycle.labelOf(lane) + "」的关闭，这一次不再显示");
        center.noteIfNoFrame();
        centerSecond.noteIfNoFrame();
        hud.noteIfNoFrame();
        centerTrigger.dismiss(lane);
        hudTrigger.dismiss(lane);
        evaluate();
    }

    private void showToast(int message) {
        try {
            android.widget.Toast.makeText(com.kooo.evcam.settings.Languages.localized(this),
                    message, android.widget.Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            AppLog.w(TAG, "提示弹不出来: " + e);
        }
    }

    private void releaseClaimIfUnused() {
        if (!center.claimed && !centerSecond.claimed && !hud.claimed) {
            CameraKeeper.get(this).release(CameraKeeper.Use.SIDE_VIEW);
        }
    }

    @Override
    public void onDestroy() {
        BlackBox.noteImportant("后台服务 SideViewService onDestroy");
        destroyed = true;
        instance = null;
        ScreenState.removeListener(screenListener);
        stopListening();
        center.detach();
        centerSecond.detach();
        hud.detach();
        center.close();
        centerSecond.close();
        hud.close();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private final class Output implements CanvasSlot.Listener {

        final ChannelRules.Kind kind;
        final boolean isHud;
        boolean onCluster;
        SideViewOutputWindow window;
        CanvasSlot slot;
        boolean restoreBufferOnFrame;
        boolean claimed;
        long shownAtMs;
        boolean firstFrameSeen;
        boolean heldBack;
        int edgeLeft = SideViewAlert.NONE;
        int edgeRight = SideViewAlert.NONE;

        Output(ChannelRules.Kind kind) {
            this.kind = kind;
            this.isHud = kind == ChannelRules.Kind.HUD;
        }

        void open() {
            slot = CameraKeeper.get(SideViewService.this).canvas(kind, CameraSlots.KEY_SURROUND, this);
        }

        void close() {
            slot.close();
        }

        boolean refused() {
            return slot.refused();
        }

        String label() {
            return kind == ChannelRules.Kind.SIDE ? "" : "（" + (onCluster ? "CLUSTER" : kind.name()) + "）";
        }

        void useScreen(boolean cluster) {
            if (cluster == onCluster) {
                return;
            }
            if (window != null) {
                BlackBox.note("盲区画面" + label() + "：显示位置换了一块屏，移走窗口");
                detach();
            }
            onCluster = cluster;
        }

        boolean showing() {
            SideViewOutputWindow w = window;
            return w != null && w.isShowing();
        }

        String describe() {
            SideViewOutputWindow w = window;
            SingleCamera camera = slot.camera();
            return "refused=" + refused() + " claimed=" + claimed
                    + " window=" + (w == null ? "none" : w.describe())
                    + " boundCamera=" + (camera != null ? camera.getCameraId() : "none")
                    + " inSession=" + inSession();
        }

        void applyAim() {
            SideViewOutputWindow w = window;
            if (w != null) {
                w.applyAim();
            }
        }

        void stop() {
            heldBack = false;
            if (refused()) {
                slot.retry();
                BlackBox.note(destroyed ? "盲区画面" + label() + "：服务停下，不带它的这一段结束"
                        : "盲区画面" + label() + "：熄屏，不带它的这一段结束，亮屏后再挂窗口时重试");
            }
            detach();
        }

        void evaluate(SideViewTrigger.Result result, SideViewDecision.Input in, int[] lanes,
                      ChannelRules.Condition surround) {
            if (result == null) {
                if (window != null) {
                    BlackBox.note("盲区画面" + label() + "：这一刻不用这一处，移走窗口");
                    detach();
                }
                slot.retry();
                heldBack = false;
                return;
            }
            if (refused() && !result.attached) {
                slot.retry();
                BlackBox.note("盲区画面" + label() + "：不带它的这一段结束，下一次挂窗口时重试");
            }
            if (!refused()) {
                apply(result, in, lanes, surround);
            }
        }

        private void apply(SideViewTrigger.Result result, SideViewDecision.Input in, int[] lanes,
                           ChannelRules.Condition surround) {
            SideViewOutputWindow w = window;
            if (w != null && !w.isAttached()) {
                BlackBox.noteImportant("盲区画面" + label() + "：窗口被系统收掉了，这一段不再挂");
                refuse();
                return;
            }
            boolean canShow = SideViewDecision.surroundCanShow(surround);
            noteHeldBack(!canShow && wantsAny(result, lanes), surround);
            if (!result.attached) {
                if (w != null) {
                    BlackBox.note("盲区画面" + label() + "：移走窗口（" + (ScreenState.dark() ? "熄屏"
                            : SideViewDecision.factoryViewActive(in) ? "原厂画面在：挡位 " + in.gear
                                    + "、原厂 360 " + in.stock360Shown + "、原厂小窗 " + in.stockPopupShown
                                    + "、泊车辅助 " + in.parkAssistOn
                            : result.graceEnded ? "离开 D 挡 " + SideViewTrigger.READY_GRACE_MS / 1000 + " 秒"
                            : "显示结束，不在 D 挡（挡位 " + in.gear + "）") + "）");
                    detach();
                }
                return;
            }
            int first = SideViewDecision.NONE;
            for (int lane : lanes) {
                if (canShow && result.side(lane).shown) {
                    first = lane;
                    break;
                }
            }
            if (w == null) {
                SideViewTrigger.Cause firstCause = first != SideViewDecision.NONE ? result.side(first).cause : null;
                BlackBox.note(first != SideViewDecision.NONE
                        ? "盲区画面" + label() + "：显示「" + LaneCycle.labelOf(first) + "」"
                        + (firstCause == SideViewTrigger.Cause.TURN_TOWARD_CAR ? "（往盲区指示灯亮的一侧打转向灯）"
                        : firstCause == SideViewTrigger.Cause.BLIND_SPOT ? "（盲区指示灯亮）"
                        : firstCause == SideViewTrigger.Cause.DOOR_WARNING ? "（开门预警亮）" : "")
                        + "（窗口没备着，现在挂）"
                        : heldBack ? "盲区画面" + label() + "：该显示，环视出不了画面，窗口先备着"
                        : "盲区画面" + label() + "：D 挡，窗口备着");
                open(first != SideViewDecision.NONE ? first : lanes.length > 0 ? lanes[0] : result.lane,
                        first != SideViewDecision.NONE);
                w = window;
                if (w == null) {
                    return;
                }
            }
            for (int lane : lanes) {
                SideViewTrigger.Side side = result.side(lane);
                if (!canShow || !side.shown) {
                    continue;
                }
                if (!w.isShowing(lane)) {
                    BlackBox.note("盲区画面" + label() + "：显示「" + LaneCycle.labelOf(lane) + "」"
                            + (side.cause == SideViewTrigger.Cause.TURN_TOWARD_CAR ? "（往盲区指示灯亮的一侧打转向灯）"
                            : side.cause == SideViewTrigger.Cause.BLIND_SPOT ? "（盲区指示灯亮）"
                            : side.cause == SideViewTrigger.Cause.DOOR_WARNING ? "（开门预警亮）" : ""));
                    noteShown();
                    w.show(lane);
                } else if (side.fadeMs == 0 && w.isFading(lane)) {
                    BlackBox.note("盲区画面" + label() + "：淡出中又显示「" + LaneCycle.labelOf(lane) + "」");
                    w.show(lane);
                }
                if (side.fadeMs > 0) {
                    w.fadeOut(lane, side.fadeMs);
                }
            }
            for (int lane : new int[]{LaneCycle.LEFT, LaneCycle.RIGHT}) {
                if (w.isShowing(lane) && !(canShow && manages(lanes, lane) && result.side(lane).shown)) {
                    noteIfNoFrame();
                    w.conceal(lane);
                    BlackBox.note("盲区画面" + label() + "：收起「" + LaneCycle.labelOf(lane) + "」"
                            + (w.isShowing() ? "" : "，窗口备着"));
                }
            }
            for (int lane : new int[]{LaneCycle.LEFT, LaneCycle.RIGHT}) {
                boolean mine = manages(lanes, lane);
                w.setAlert(lane, mine ? SideViewAlert.level(in, lane) : SideViewAlert.NONE);
                noteEdge(w, lane, mine ? in : null);
            }
        }

        private void noteEdge(SideViewOutputWindow w, int lane, SideViewDecision.Input in) {
            boolean visible = w.isShowing(lane);
            int level = visible && in != null ? SideViewAlert.level(in, lane) : SideViewAlert.NONE;
            int before = lane == LaneCycle.LEFT ? edgeLeft : edgeRight;
            if (level == before) {
                return;
            }
            if (lane == LaneCycle.LEFT) {
                edgeLeft = level;
            } else {
                edgeRight = level;
            }
            if (visible && in != null) {
                BlackBox.note("盲区画面" + label() + "「" + LaneCycle.labelOf(lane) + "」边框："
                        + (level == SideViewAlert.NONE ? "去掉"
                        : level == SideViewAlert.WARNING ? "红（开门预警亮）"
                        : level == SideViewAlert.CAUTION_BLINK ? "黄（盲区指示灯亮、往这一侧打着转向灯）"
                        : "黄（盲区指示灯亮）")
                        + (SideViewAlert.blinks(level) ? "，闪" : ""));
            }
        }

        private boolean manages(int[] lanes, int lane) {
            for (int one : lanes) {
                if (one == lane) {
                    return true;
                }
            }
            return false;
        }

        private boolean wantsAny(SideViewTrigger.Result result, int[] lanes) {
            for (int lane : lanes) {
                if (result.side(lane).shown) {
                    return true;
                }
            }
            return false;
        }

        private void open(int lane, boolean show) {
            SideViewOutputWindow w;
            if (isHud) {
                Display display = onCluster ? clusterDisplay : hudDisplay;
                if (display == null) {
                    return;
                }
                SideViewHudWindow hudWindow = onCluster
                        ? new SideViewClusterWindow(SideViewService.this, appConfig, display)
                        : new SideViewHudWindow(SideViewService.this, appConfig, display);
                hudWindow.setNight(night);
                w = hudWindow;
            } else {
                w = new SideViewWindow(SideViewService.this, appConfig, SideViewService.this::onCloseTapped);
            }
            w.getTextureView().setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
                    bindCamera(st);
                    handler.post(() -> {
                        if (window == w) {
                            w.syncCanvas();
                        }
                    });
                }

                @Override
                public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) {
                    restoreBufferSize(st);
                }

                @Override
                public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                    return !handCanvasToPipeline(st);
                }

                @Override
                public void onSurfaceTextureUpdated(SurfaceTexture st) {
                    if (restoreBufferOnFrame) {
                        restoreBufferOnFrame = false;
                        restoreBufferSize(st);
                    }
                    onFrame();
                }
            });
            window = w;
            restoreBufferOnFrame = false;
            if (show) {
                noteShown();
                w.show(lane);
            } else {
                w.attachHidden(lane);
            }
            if (!w.isAttached()) {
                window = null;
                if (isHud) {
                    BlackBox.noteImportant("盲区画面（HUD）：窗口挂不上（屏 " + ((SideViewHudWindow) w).displayId()
                            + "），这一段不再挂");
                    refuse();
                    return;
                }
                boolean permitted = WakeUpHelper.hasOverlayPermission(SideViewService.this);
                BlackBox.noteImportant("盲区画面：窗口挂不上" + (permitted ? "，这一段不再挂" : "，没有悬浮窗权限，服务停下"));
                refuse();
                if (!permitted) {
                    stopSelf();
                }
                return;
            }
            takeBackKeptCanvas();
        }

        void takeBackKeptCanvas() {
            SideViewOutputWindow w = window;
            if (w == null || !w.isAttached()) {
                return;
            }
            SurfaceTexture kept = slot.takeKept();
            if (kept == null) {
                return;
            }
            try {
                w.getTextureView().setSurfaceTexture(kept);
            } catch (RuntimeException e) {
                AppLog.w(TAG, "接回留着的盲区画面画布失败" + label() + ": " + e);
                if (!slot.keep(kept)) {
                    kept.release();
                }
                return;
            }
            restoreBufferOnFrame = true;
            BlackBox.note("盲区画面" + label() + "：接回留着的画布（同一块画布，通道不动）");
            bindCamera(kept);
            w.syncCanvas();
        }

        private boolean handCanvasToPipeline(SurfaceTexture st) {
            restoreBufferOnFrame = false;
            if (st == slot.texture()) {
                unbindCamera();
            }
            boolean kept = slot.keep(st);
            if (!kept) {
                AppLog.i(TAG, "盲区画面" + label() + "画布没了、管线里没有环视：照旧放掉，还在会话里的由通道调度马上摘");
                CameraKeeper.factsChanged();
            }
            return kept;
        }

        void detach() {
            edgeLeft = SideViewAlert.NONE;
            edgeRight = SideViewAlert.NONE;
            SideViewOutputWindow w = window;
            if (w == null) {
                unbindCamera();
                slot.withdraw();
                return;
            }
            if (w.isShowing()) {
                noteIfNoFrame();
            }
            SurfaceTexture orphan = w.getTextureView().isAttachedToWindow() ? null : w.getTextureView().getSurfaceTexture();
            unbindCamera();
            slot.withdraw();
            window = null;
            w.detach();
            if (orphan != null && !orphan.isReleased() && !handCanvasToPipeline(orphan)) {
                orphan.release();
            }
        }

        private void noteShown() {
            shownAtMs = SystemClock.uptimeMillis();
            firstFrameSeen = false;
        }

        private void noteHeldBack(boolean now, ChannelRules.Condition surround) {
            if (now == heldBack) {
                return;
            }
            heldBack = now;
            BlackBox.note(now
                    ? "盲区画面" + label() + "：该显示，环视此刻 " + surround + "，不显示（只会是一块黑框），窗口备着"
                    : "盲区画面" + label() + "：不再因为环视拦着（灯灭了或环视能显示了，环视此刻 " + surround + "）");
        }

        void noteIfNoFrame() {
            SideViewOutputWindow w = window;
            if (firstFrameSeen || w == null || !w.isShowing()) {
                return;
            }
            SingleCamera camera = slot.camera();
            BlackBox.note("盲区画面" + label() + "收起：显示了 " + (SystemClock.uptimeMillis() - shownAtMs)
                    + " ms 一帧都没来；" + (camera == null ? "没接上相机" : "环视" + (camera.isCameraOpened() ? "开着" : "没开")
                    + "、会话里" + (inSession() ? "带着" : "没有") + "盲区画面、最近错误 " + camera.lastErrorName()));
        }

        private void onFrame() {
            SideViewOutputWindow w = window;
            if (w == null) {
                return;
            }
            SingleCamera camera = slot.camera();
            if (!w.hasGeometry() && camera != null) {
                w.setSourceSize(camera.getPreviewSize());
            }
            w.noteFrame();
            if (w.isShowing() && !firstFrameSeen) {
                firstFrameSeen = true;
                BlackBox.note("盲区画面" + label() + "出画面：显示后 " + (SystemClock.uptimeMillis() - shownAtMs)
                        + " ms，几何" + (w.hasGeometry() ? "已知" : "未知"));
            }
        }

        void rebindIfAttached() {
            SideViewOutputWindow w = window;
            if (w != null && w.isAttached() && !ScreenState.dark() && w.getTextureView().isAvailable()) {
                bindCamera(w.getTextureView().getSurfaceTexture());
            }
        }

        private void bindCamera(SurfaceTexture surfaceTexture) {
            SideViewOutputWindow w = window;
            if (ScreenState.dark() || w == null || !w.isAttached()
                    || surfaceTexture == null || surfaceTexture.isReleased()) {
                return;
            }
            CanvasSlot.Offer offer = slot.offer(surfaceTexture, null);
            if (offer == CanvasSlot.Offer.NO_CAMERA) {
                return;
            }
            if (offer == CanvasSlot.Offer.REFUSED) {
                return;
            }
            SingleCamera camera = slot.camera();
            Size previewSize = camera.getPreviewSize();
            if (previewSize != null && !w.hasGeometry()) {
                w.setSourceSize(previewSize);
            }
            boolean declared = offer == CanvasSlot.Offer.DECLARED;
            CameraKeeper keeper = CameraKeeper.get(SideViewService.this);
            boolean newlyClaimed = !keeper.needs(CameraKeeper.Use.SIDE_VIEW);
            claimed = true;
            keeper.need(CameraKeeper.Use.SIDE_VIEW);
            if (declared || newlyClaimed) {
                AppLog.i(TAG, "盲区画面" + label() + (declared ? "声明了输出" : "的输出早已声明")
                        + (newlyClaimed ? "、登记了 SIDE_VIEW" : "，SIDE_VIEW 早已登记")
                        + "：开环视、把画布加进会话都由通道调度做（环视此刻 "
                        + slot.manager().channelScheduler().condition(CameraSlots.KEY_SURROUND)
                        + "，预览尺寸 " + previewSize + "，缓冲区 " + camera.getPreviewBufferSize() + "）");
            }
        }

        @Override
        public void onBound(SingleCamera camera) {
            restoreBufferSize(slot.texture());
            SideViewOutputWindow w = window;
            Size previewSize = camera.getPreviewSize();
            if (w != null && previewSize != null && !w.hasGeometry()) {
                w.setSourceSize(previewSize);
            }
        }

        @Override
        public void onRefused() {
            if (destroyed) {
                return;
            }
            BlackBox.noteImportant("盲区画面" + label() + "：相机层这一回不带它（共享预览流挂不下或会话配不上），这一段不再挂"
                    + "（离开 D 挡 30 秒、熄屏或原厂画面之后再试）");
            refuse();
        }

        @Override
        public void onRebuilt() {
            if (!destroyed) {
                rebindIfAttached();
            }
        }

        private void refuse() {
            slot.refuse();
            refusalShown = false;
            detach();
            handler.post(evaluateRunnable);
        }

        private void restoreBufferSize(SurfaceTexture surfaceTexture) {
            SingleCamera camera = slot.camera();
            if (surfaceTexture == null || camera == null) {
                return;
            }
            Size buffer = camera.getPreviewBufferSize();
            if (buffer == null || buffer.getWidth() <= 0 || buffer.getHeight() <= 0) {
                return;
            }
            surfaceTexture.setDefaultBufferSize(buffer.getWidth(), buffer.getHeight());
        }

        boolean inSession() {
            return slot.inSession();
        }

        private void unbindCamera() {
            claimed = false;
            releaseClaimIfUnused();
        }
    }
}
