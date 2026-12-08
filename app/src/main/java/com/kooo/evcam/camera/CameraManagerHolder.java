/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileResolution;
import com.kooo.evcam.profile.ProfileSizes;
import com.kooo.evcam.profile.ProfileStore;
import com.kooo.evcam.profile.RecordSpecs;
import com.kooo.evcam.zeekr.StreamLayoutTable;
import com.kooo.evcam.zeekr.ZeekrCameraLocator;
import com.kooo.evcam.zeekr.ZeekrMultiPlan;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class CameraManagerHolder {
    private static final String TAG = "CameraManagerHolder";
    private static CameraManagerHolder instance;
    private MultiCameraManager cameraManager;
    private volatile Shape effective;
    private final List<Runnable> lanesListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private Built built;
    private final List<Waiter> waiters = new ArrayList<>();
    private final List<Runnable> replacedListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    static final long FAILED_REBUILD_GAP_MS = 10_000L;
    private long failedAtMs;
    private int failedStreak;
    private final java.util.concurrent.ThreadPoolExecutor setup = new java.util.concurrent.ThreadPoolExecutor(
            0, 1, 5, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(),
            runnable -> new Thread(runnable, "CameraSetup"));

    private CameraManagerHolder() {}

    public static synchronized CameraManagerHolder getInstance() {
        if (instance == null) {
            instance = new CameraManagerHolder();
        }
        return instance;
    }

    public static final class Built {
        public final ZeekrMultiPlan plan;
        public final Size compositeSize;
        public final Size compositeUse;
        public final String diagnostics;
        public final boolean failed;

        Built(ZeekrMultiPlan plan, Size compositeSize, Size compositeUse, String diagnostics, boolean failed) {
            this.plan = plan;
            this.compositeSize = compositeSize;
            this.compositeUse = compositeUse;
            this.diagnostics = diagnostics;
            this.failed = failed;
        }
    }

    private static final class Waiter {
        final MultiCameraManager manager;
        final Consumer<Built> then;

        Waiter(MultiCameraManager manager, Consumer<Built> then) {
            this.manager = manager;
            this.then = then;
        }
    }

    static final class Shape {
        final String carModel;
        final Profile profile;
        final Set<String> enabled;
        final boolean mirrorCabin;
        final String overrideSurround;
        final String overrideCabinFront;
        final String overrideCabinRear;
        final boolean cabinFront;
        final boolean cabinRear;
        final int count;

        Shape(String carModel, Profile profile, Set<String> enabled, boolean mirrorCabin,
              String overrideSurround, String overrideCabinFront, String overrideCabinRear) {
            this.carModel = carModel;
            this.profile = profile;
            this.enabled = enabled;
            this.mirrorCabin = mirrorCabin;
            this.overrideSurround = overrideSurround;
            this.overrideCabinFront = overrideCabinFront;
            this.overrideCabinRear = overrideCabinRear;
            this.cabinFront = enabled.contains(CameraSlots.KEY_CABIN_FRONT);
            this.cabinRear = enabled.contains(CameraSlots.KEY_CABIN_REAR) || mirrorCabin;
            this.count = 1 + (cabinFront ? 1 : 0) + (cabinRear ? 1 : 0);
        }

        static Shape of(Context app) {
            return of(app, new ProfileStore(app).current());
        }

        static Shape of(Context app, Profile profile) {
            AppConfig config = new AppConfig(app);
            return new Shape(config.getCarModel(), profile, RecordSpecs.enabledCameraKeys(profile),
                    config.isRearViewEnabled() && config.rearViewWantsCabinRear(),
                    config.getCameraOverride(CameraSlots.KEY_SURROUND),
                    config.getCameraOverride(CameraSlots.KEY_CABIN_FRONT),
                    config.getCameraOverride(CameraSlots.KEY_CABIN_REAR));
        }

        Shape withMirrorCabin(boolean wants) {
            return new Shape(carModel, profile, enabled, wants, overrideSurround, overrideCabinFront, overrideCabinRear);
        }

        Shape withoutFrontCabin(String key, Profile off) {
            Set<String> remaining = new java.util.LinkedHashSet<>(enabled);
            remaining.remove(key);
            return new Shape(carModel, off != null ? off : profile, remaining, mirrorCabin,
                    overrideSurround, overrideCabinFront, overrideCabinRear);
        }

        String lanesKey() {
            return lanesKeyOf(carModel, enabled);
        }

        String key() {
            return keyOf(carModel, enabled, cabinRear);
        }

        String overridesKey() {
            return ZeekrMultiPlan.Stored.overridesKey(overrideSurround, overrideCabinFront, overrideCabinRear);
        }

        String pipelineKey() {
            return key() + "|" + overridesKey() + "|" + profileKey(profile, false);
        }

        String configKey() {
            return lanesKey() + "|" + overridesKey() + "|" + profileKey(profile, true);
        }

        static String lanesKeyOf(String carModel, Set<String> enabled) {
            return carModel + "/" + (enabled.isEmpty() ? "-" : String.join("+", CameraSlots.openOrder(enabled)));
        }

        static String keyOf(String carModel, Set<String> enabled, boolean cabinRear) {
            return lanesKeyOf(carModel, enabled) + (cabinRear && !enabled.contains(CameraSlots.KEY_CABIN_REAR)
                    ? "/mirror:" + CameraSlots.KEY_CABIN_REAR : "");
        }

        static String profileKey(Profile profile, boolean withView) {
            if (profile == null) {
                return "-";
            }
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> entry : profile.toMap().entrySet()) {
                String key = entry.getKey();
                if (!withView && ("name".equals(key) || key.endsWith(".lanes") || key.contains(".lane."))) {
                    continue;
                }
                sb.append(key).append('=').append(entry.getValue()).append(';');
            }
            return sb.toString();
        }
    }

    public static String configKeyOf(Context context, Profile profile) {
        return Shape.of(context.getApplicationContext(), profile).configKey();
    }

    synchronized MultiCameraManager getOrInit(Context context) {
        return obtain(context, null);
    }

    synchronized void commitForMainScreen(Context context, String laidOut) {
        if (cameraManager != null && !cameraManager.isReleased() && laidOut != null) {
            obtain(context, laidOut);
        }
    }

    public String effectiveConfigKey() {
        Shape now = effective;
        return now == null ? null : now.configKey();
    }

    private MultiCameraManager obtain(Context context, String laidOut) {
        Context app = context.getApplicationContext();
        boolean have = cameraManager != null && !cameraManager.isReleased() && effective != null;
        Shape stored = Shape.of(app);
        boolean commits = laidOut != null && laidOut.equals(stored.configKey());
        Shape shape = commits ? stored : have ? effective.withMirrorCabin(stored.mirrorCabin) : stored;
        if (have) {
            Rebuild why = rebuildReason(shape, commits);
            if (why == Rebuild.NO) {
                if (commits && !shape.configKey().equals(effective.configKey())) {
                    BlackBox.note("管线：主界面照存下的配置重新摆了，建管线用到的没变（" + effective.key() + "），管线不换");
                    effective = shape;
                }
                return cameraManager;
            }
            if (why == Rebuild.LISTING_FAILED && failedStreak > 1) {
                AppLog.w(TAG, "管线：上一次列相机出错，放掉重建（连着第 " + failedStreak + " 次出错）");
            } else if (why == Rebuild.CONFIG) {
                noteConfigChange(effective, shape);
            } else {
                BlackBox.noteImportant("管线：" + (why == Rebuild.LISTING_FAILED ? "上一次列相机出错，放掉重建（再出错的话，隔 "
                        + FAILED_REBUILD_GAP_MS / 1000 + " 秒以上才再重建，不再逐次记）"
                        : "超级镜子要后座舱（切换范围「后视 + 后座舱」），这一份里没有（"
                        + effective.key() + " → " + shape.key() + "），放掉旧的、重建"));
            }
            cameraManager.release();
            cameraManager = null;
            for (Runnable listener : replacedListeners) {
                main.post(listener);
            }
        }
        effective = shape;
        MultiCameraManager manager = new MultiCameraManager(app);
        CameraKeeper.get(app).pipelineCreated(manager);
        manager.setMaxOpenCameras(shape.count);
        manager.setCodecRecordingMode(new AppConfig(app).shouldUseCodecRecording());
        cameraManager = manager;
        built = null;
        AppLog.i(TAG, "建相机管线（" + shape.key() + "，建 " + shape.count + " 路）：相机列表、合成流探测在相机线程上做");
        FrontCabinOneShot.built(app, shape.profile, shape.cabinFront);
        setup.execute(() -> build(app, manager, shape));
        return manager;
    }

    private static void noteConfigChange(Shape from, Shape to) {
        String fromId = from.profile == null ? "-" : from.profile.id;
        String toId = to.profile == null ? "-" : to.profile.id;
        boolean params = !Shape.profileKey(from.profile, false).equals(Shape.profileKey(to.profile, false));
        BlackBox.noteImportant("管线：回到主界面，配置变了（建的几路 " + from.key() + " → " + to.key()
                + "，视频流配置 " + fromId + " → " + toId + (params ? "（参数变了）" : "")
                + "，摄像头映射 " + from.overridesKey() + " → " + to.overridesKey() + "），放掉旧的、重建");
    }

    public Set<String> effectiveLanes() {
        Shape now = effective;
        return now == null ? null : new java.util.LinkedHashSet<>(now.enabled);
    }

    public Profile effectiveProfile() {
        Shape now = effective;
        return now == null ? null : now.profile;
    }

    synchronized void frontCabinRetired(Context context, MultiCameraManager manager, String key) {
        boolean current = manager == cameraManager && effective != null;
        Profile off = FrontCabinOneShot.retire(context.getApplicationContext(), current ? effective.profile : null);
        if (current) {
            effective = effective.withoutFrontCabin(key, off);
        }
        for (Runnable listener : lanesListeners) {
            main.post(listener);
        }
    }

    public void addLanesListener(Runnable listener) {
        if (listener != null && !lanesListeners.contains(listener)) {
            lanesListeners.add(listener);
        }
    }

    public void removeLanesListener(Runnable listener) {
        lanesListeners.remove(listener);
    }

    enum Rebuild {
        NO,
        LISTING_FAILED,
        CONFIG,
        MIRROR_CABIN
    }

    private Rebuild rebuildReason(Shape shape, boolean forMainScreen) {
        Rebuild why = rebuildFor(shape, effective, forMainScreen);
        if (why == Rebuild.NO && built != null && built.failed) {
            return android.os.SystemClock.elapsedRealtime() - failedAtMs < FAILED_REBUILD_GAP_MS
                    ? Rebuild.NO : Rebuild.LISTING_FAILED;
        }
        return why;
    }

    static Rebuild rebuildFor(Shape shape, Shape effective, boolean forMainScreen) {
        if (forMainScreen && !shape.pipelineKey().equals(effective.pipelineKey())) {
            return Rebuild.CONFIG;
        }
        if (shape.mirrorCabin && !effective.cabinRear) {
            return Rebuild.MIRROR_CABIN;
        }
        return Rebuild.NO;
    }

    public synchronized boolean isCurrent(MultiCameraManager manager) {
        return manager != null && manager == cameraManager && !manager.isReleased()
                && !(built != null && built.failed);
    }

    public void addReplacedListener(Runnable listener) {
        if (listener != null && !replacedListeners.contains(listener)) {
            replacedListeners.add(listener);
        }
    }

    public void removeReplacedListener(Runnable listener) {
        replacedListeners.remove(listener);
    }

    public synchronized MultiCameraManager getCameraManager() {
        return cameraManager;
    }

    public void whenBuilt(MultiCameraManager manager, Consumer<Built> then) {
        Built done;
        synchronized (this) {
            if (manager == null || manager != cameraManager) {
                return;
            }
            done = built;
            if (done == null) {
                waiters.add(new Waiter(manager, then));
                return;
            }
        }
        then.accept(done);
    }

    public synchronized void release() {
        if (cameraManager != null) {
            cameraManager.release();
            cameraManager = null;
        }
        effective = null;
        built = null;
        failedAtMs = 0;
        failedStreak = 0;
        waiters.clear();
    }

    private void build(Context app, MultiCameraManager manager, Shape shape) {
        AppLog.i(TAG, "本次建管线使用的配置:\n" + shape.profile);
        AppConfig config = new AppConfig(app);
        CameraManager service = (CameraManager) app.getSystemService(Context.CAMERA_SERVICE);
        String[] ids;
        try {
            if (service == null) {
                throw new IllegalStateException("camera service not available");
            }
            ids = service.getCameraIdList();
        } catch (CameraAccessException | RuntimeException e) {
            AppLog.e(TAG, "管线：列相机失败，这一份没有相机，隔够 " + FAILED_REBUILD_GAP_MS / 1000 + " 秒之后有人要管线时重建: " + e);
            Built failed = new Built(null, null, null, String.valueOf(e), true);
            main.post(() -> finish(manager, shape, failed, null, null));
            return;
        }
        ZeekrCameraLocator.Result located = ZeekrCameraLocator.locate(service);
        AppLog.i(TAG, "极氪合成流探测结果（相机列表 " + java.util.Arrays.toString(ids) + "）:\n" + located.diagnostics);

        String overrideComposite = shape.overrideSurround;
        String overrideCabin1 = shape.overrideCabinFront;
        String overrideCabin2 = shape.overrideCabinRear;
        String overrides = shape.overridesKey();
        String storedText = config.getStoredSlotMap(shape.carModel);
        ZeekrMultiPlan.Stored stored = ZeekrMultiPlan.Stored.decode(storedText);
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(ids, located.found() ? located.cameraId : null,
                overrideComposite, overrideCabin1, overrideCabin2, stored);
        AppLog.i(TAG, "槽位分配:\n" + plan.explanation + "-> " + plan);

        Size compositeSize = null;
        if (located.found() && located.cameraId.equals(plan.compositeId)) {
            compositeSize = located.size;
        } else if (plan.fromStored && stored != null && stored.compositeWidth > 0 && stored.compositeHeight > 0) {
            compositeSize = new Size(stored.compositeWidth, stored.compositeHeight);
        }

        if (plan.fromStored) {
            List<String> absent = new ArrayList<>();
            for (String id : plan.missing) {
                if (id.equals(plan.compositeId) || shape.cabinFront && id.equals(plan.cabin1Id)
                        || shape.cabinRear && id.equals(plan.cabin2Id)) {
                    absent.add(id);
                }
            }
            BlackBox.noteImportant("管线：照存下的映射建 环视=" + plan.compositeId + "、后座舱=" + plan.cabin2Id
                    + "、前座舱=" + plan.cabin1Id + "（车型 " + shape.carModel + "）"
                    + (absent.isEmpty() ? "" : "；相机列表里现在没有 " + String.join("、", absent) + " → 交给调度判"));
        } else if (plan.worthStoring(stored, overrides)) {
            ZeekrMultiPlan.Stored now = ZeekrMultiPlan.Stored.of(plan,
                    compositeSize == null ? 0 : compositeSize.getWidth(),
                    compositeSize == null ? 0 : compositeSize.getHeight(), overrides);
            String encoded = now.encode();
            if (!encoded.equals(storedText)) {
                config.setStoredSlotMap(shape.carModel, encoded);
                BlackBox.noteImportant("管线：相机列表完整，更新存下的映射 " + now + "（车型 " + shape.carModel + "）");
            }
        }

        StreamLayoutTable.setCompositeCameraId(plan.compositeIsReal ? plan.compositeId : null);

        Size compositeUse = plan.compositeIsReal && compositeSize != null
                ? profileSize(app, shape.profile, CameraProfile.ROLE_COMPOSITE, compositeSize) : null;
        Size cabinFrontUse = shape.cabinFront ? profileSize(app, shape.profile, CameraProfile.ROLE_CABIN_1, null) : null;
        Size cabinRearUse = shape.cabinRear ? profileSize(app, shape.profile, CameraProfile.ROLE_CABIN_2, null) : null;
        Built result = new Built(plan, compositeSize, compositeUse, located.diagnostics, false);
        main.post(() -> finish(manager, shape, result, cabinFrontUse, cabinRearUse));
    }

    private void finish(MultiCameraManager manager, Shape shape, Built result, Size cabinFrontUse, Size cabinRearUse) {
        List<Waiter> due = new ArrayList<>();
        synchronized (this) {
            if (manager != cameraManager || manager.isReleased()) {
                return;
            }
            ZeekrMultiPlan plan = result.plan;
            if (plan == null) {
                manager.initCameras(null, null, null);
            } else {
                manager.setEnabledLanes(shape.enabled);
                manager.initCameras(plan.compositeId,
                        shape.cabinFront ? plan.cabin1Id : null,
                        shape.cabinRear ? plan.cabin2Id : null);
                pin(manager, CameraSlots.KEY_SURROUND, result.compositeUse);
                pin(manager, CameraSlots.KEY_CABIN_FRONT, cabinFrontUse);
                pin(manager, CameraSlots.KEY_CABIN_REAR, cabinRearUse);
                AppLog.i(TAG, "相机管线建好了（" + shape.key() + "）: " + plan + "，环视尺寸 " + result.compositeUse
                        + "（合成流 " + result.compositeSize + "），前座舱 " + cabinFrontUse + "，后座舱 " + cabinRearUse);
            }
            if (result.failed) {
                failedAtMs = android.os.SystemClock.elapsedRealtime();
                failedStreak++;
            } else {
                if (failedStreak > 1) {
                    BlackBox.noteImportant("管线：列相机连着出错 " + failedStreak + " 次之后建好了");
                }
                failedAtMs = 0;
                failedStreak = 0;
            }
            built = result;
            for (java.util.Iterator<Waiter> it = waiters.iterator(); it.hasNext(); ) {
                Waiter waiter = it.next();
                if (waiter.manager == manager) {
                    due.add(waiter);
                }
                it.remove();
            }
        }
        for (Waiter waiter : due) {
            waiter.then.accept(result);
        }
    }

    private static void pin(MultiCameraManager manager, String key, Size size) {
        SingleCamera camera = manager.getCamera(key);
        if (camera != null && size != null) {
            camera.setPreferredSize(size);
        }
    }

    private static Size profileSize(Context app, Profile profile, String role, Size probed) {
        CameraProfile camera = profile.camera(role);
        if (camera == null) {
            return probed;
        }
        int[] probedPair = probed == null ? null : new int[]{probed.getWidth(), probed.getHeight()};
        ProfileResolution.Size size = ProfileResolution.resolve(camera.preview.resolution,
                probedPair, ProfileSizes.declaredMax(app, role));
        return size.specified() ? new Size(size.width, size.height) : null;
    }
}
