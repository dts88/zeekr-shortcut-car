/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.app.ActivityManager;
import android.content.Context;
import android.os.SystemClock;

import com.kooo.evcam.MainActivity;
import com.kooo.evcam.blackbox.BlackBox;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

public final class CameraContention {

    private static final long LINK_MS = 5_000L;

    private static final Map<String, Long> OTHERS_TOOK_AT = new ConcurrentHashMap<>();
    private static final Set<String> VANISHED = ConcurrentHashMap.newKeySet();
    private static volatile String lastOthersId = "";
    private static volatile long lastOthersAt;
    private static volatile String lastOurOpenId = "";
    private static volatile long lastOurOpenAt;

    private CameraContention() {
    }

    static void reset() {
        OTHERS_TOOK_AT.clear();
        VANISHED.clear();
        lastOthersId = "";
        lastOthersAt = 0;
    }

    static void othersTook(String cameraId, boolean initial, boolean vanished) {
        long now = SystemClock.elapsedRealtime();
        OTHERS_TOOK_AT.put(cameraId, now);
        markVanished(cameraId, vanished);
        lastOthersId = cameraId;
        lastOthersAt = now;
        BlackBox.noteImportant("争用：" + (vanished ? "相机 " + cameraId + " 从相机列表消失" : "别的程序拿了相机 " + cameraId)
                + "；我们此刻 " + describeUs() + BlackBox.afterScreenOff());
        if (!initial) {
            if (!vanished) {
                CameraHolderSuspects.lookAround(cameraId, true);
            }
            watchSurroundAfter(cameraId, now);
        }
    }

    static void othersTookAt(String cameraId, long atElapsed) {
        long ago = Math.max(0, SystemClock.elapsedRealtime() - atElapsed);
        boolean vanished = !CameraAvailabilityWatch.listed(cameraId);
        OTHERS_TOOK_AT.put(cameraId, atElapsed);
        markVanished(cameraId, vanished);
        lastOthersId = cameraId;
        lastOthersAt = atElapsed;
        BlackBox.noteImportant("争用：" + (vanished ? "相机 " + cameraId + " 从相机列表消失" : "别的程序拿了相机 " + cameraId)
                + "（" + ago + " ms 前我们丢了它，关完才认出来）；我们此刻 " + describeUs() + BlackBox.afterScreenOff());
        if (!vanished) {
            CameraHolderSuspects.lookAround(cameraId, true, System.currentTimeMillis() - ago);
        }
        watchSurroundAfter(cameraId, atElapsed);
    }

    private static void watchSurroundAfter(String cameraId, long atElapsed) {
        try {
            MultiCameraManager manager = CameraManagerHolder.getInstance().getCameraManager();
            if (manager != null) {
                manager.watchSurroundAfterTake(cameraId, atElapsed);
            }
        } catch (Throwable t) {
            com.kooo.evcam.AppLog.w("CameraContention", "watchSurroundAfter: " + t);
        }
    }

    static boolean othersHoldNow(String cameraId) {
        return OTHERS_TOOK_AT.containsKey(cameraId);
    }

    static void othersReleased(String cameraId) {
        Long took = OTHERS_TOOK_AT.remove(cameraId);
        boolean vanished = VANISHED.remove(cameraId);
        if (took == null) {
            return;
        }
        StepLog.cameraReset(cameraId, vanished ? CameraHistory.Reset.CAME_BACK : CameraHistory.Reset.TAKEN);
        long now = SystemClock.elapsedRealtime();
        long sinceOurOpen = lastOurOpenAt == 0 ? -1 : now - lastOurOpenAt;
        BlackBox.noteImportant("争用：相机 " + cameraId + (vanished ? " 回到相机列表，消失了 " : " 空出来了，别的程序拿了 ")
                + (now - took) + " ms"
                + (!vanished && sinceOurOpen >= 0 && sinceOurOpen < LINK_MS
                        ? "；距我们重开相机 " + lastOurOpenId + " 才 " + sinceOurOpen + " ms —— 多半是被我们顶掉的" : "")
                + BlackBox.afterScreenOff());
        if (!vanished) {
            CameraHolderSuspects.lookAround(cameraId, false);
        }
    }

    public static void ourCameraDisconnected(String cameraId) {
        long since = lastOthersAt == 0 ? -1 : SystemClock.elapsedRealtime() - lastOthersAt;
        BlackBox.noteImportant("争用：我们的相机 " + cameraId + " 被断开"
                + (since >= 0 && since < LINK_MS
                        ? "，距别的程序拿相机 " + lastOthersId + " 才 " + since + " ms —— 两路在相机服务里冲突" : "")
                + "；我们此刻 " + describeUs() + BlackBox.afterScreenOff());
    }

    public static void ourCameraOpened(String cameraId) {
        lastOurOpenId = cameraId;
        lastOurOpenAt = SystemClock.elapsedRealtime();
        if (!OTHERS_TOOK_AT.isEmpty()) {
            String taken = ids(OTHERS_TOOK_AT.keySet(), VANISHED, false);
            String gone = ids(OTHERS_TOOK_AT.keySet(), VANISHED, true);
            BlackBox.noteImportant("争用：" + (taken.isEmpty() ? "" : "别的程序占着相机 " + taken + (gone.isEmpty() ? "" : "、"))
                    + (gone.isEmpty() ? "" : "相机 " + gone + " 不在相机列表")
                    + "，我们开相机 " + cameraId + " 成功；我们此刻 " + describeUs());
        }
    }

    public static void ourOpenFailed(String cameraId, String error) {
        if (!OTHERS_TOOK_AT.isEmpty()) {
            String taken = ids(OTHERS_TOOK_AT.keySet(), VANISHED, false);
            String gone = ids(OTHERS_TOOK_AT.keySet(), VANISHED, true);
            BlackBox.noteImportant("争用：我们开相机 " + cameraId + " 失败：" + error + "；"
                    + (taken.isEmpty() ? "" : "别的程序占着 " + taken + (gone.isEmpty() ? "" : "、"))
                    + (gone.isEmpty() ? "" : "相机 " + gone + " 不在相机列表")
                    + "；我们此刻 " + describeUs());
        }
    }

    static String ids(Collection<String> took, Set<String> vanishedIds, boolean vanished) {
        TreeSet<String> out = new TreeSet<>();
        for (String id : took) {
            if (vanishedIds.contains(id) == vanished) {
                out.add(id);
            }
        }
        return out.isEmpty() ? "" : out.toString();
    }

    private static void markVanished(String cameraId, boolean vanished) {
        if (vanished) {
            VANISHED.add(cameraId);
        } else {
            VANISHED.remove(cameraId);
        }
    }

    static void prioritiesChanged() {
        BlackBox.noteImportant("相机服务：访问优先级变了；我们此刻 " + describeUs());
    }

    public static String describeUs() {
        StringBuilder sb = new StringBuilder();
        try {
            ActivityManager.RunningAppProcessInfo info = new ActivityManager.RunningAppProcessInfo();
            ActivityManager.getMyMemoryState(info);
            sb.append("importance=").append(info.importance);
        } catch (Throwable t) {
            sb.append("importance=?");
        }
        sb.append(" main=").append(MainActivity.getInstance() == null ? "none"
                : (StallWatch.isForeground() ? "foreground" : "background"));
        try {
            MultiCameraManager manager = CameraManagerHolder.getInstance().getCameraManager();
            StringBuilder open = new StringBuilder();
            if (manager != null) {
                for (String key : new String[]{CameraSlots.KEY_SURROUND, CameraSlots.KEY_CABIN_FRONT,
                        CameraSlots.KEY_CABIN_REAR}) {
                    SingleCamera camera = manager.getCamera(key);
                    if (camera != null && camera.holdsOrIsOpening()) {
                        open.append(open.length() > 0 ? "," : "").append(camera.getCameraId());
                    }
                }
            }
            sb.append(" open=[").append(open).append("]");
        } catch (Throwable t) {
            sb.append(" open=?");
        }
        return sb.toString();
    }
}
