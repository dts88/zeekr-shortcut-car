/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.StorageHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class StorageGuard {

    private static final String TAG = "StorageGuard";
    private static final long GB = 1024L * 1024L * 1024L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "StorageGuard");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile long lastMarginBytes =
            StoragePlan.margin(StoragePlan.DEFAULT_SEGMENT_BYTES);

    public interface Callback {
        void onResult(StoragePlan.Decision decision);
    }

    private StorageGuard() {
    }

    public static long lastMarginBytes() {
        return lastMarginBytes;
    }

    public static long freeBytes(File dir) {
        if (dir == null) {
            return -1;
        }
        try {
            return StorageHelper.getAvailableSpace(dir);
        } catch (Exception e) {
            AppLog.w(TAG, "读不到剩余空间: " + e);
            return -1;
        }
    }

    public static StoragePlan.Decision enforce(Context context, File videoDir) {
        return enforce(context, videoDir, null);
    }

    private static StoragePlan.Decision enforce(Context context, File videoDir, Runnable beforeDelete) {
        synchronized (com.kooo.evcam.storage.FootageLocks.guard()) {
            return enforceLocked(context, videoDir, beforeDelete);
        }
    }

    private static StoragePlan.Decision enforceLocked(Context context, File videoDir, Runnable beforeDelete) {
        List<StoragePlan.Clip> clips = new ArrayList<>();
        File[] files = videoDir != null ? videoDir.listFiles() : null;
        if (files != null) {
            for (File file : files) {
                if (file.isFile() && StoragePlan.isOwnClip(file.getName())) {
                    clips.add(new StoragePlan.Clip(file.getName(), file.length()));
                }
            }
        }

        Set<String> locked = com.kooo.evcam.storage.FootageLocks.protectedNames(context, videoDir);
        if (locked == null) {
            locked = new HashSet<>();
            for (StoragePlan.Clip clip : clips) {
                locked.add(clip.name);
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant("存储检查：锁定清单读不出来，这一轮不删录像");
        }

        long capBytes = new AppConfig(context).getVideoStorageLimitGb() * GB;
        long free = freeBytes(videoDir);
        long segment = StoragePlan.estimateSegmentBytes(clips);
        StoragePlan.Decision decision = StoragePlan.decide(
                clips, locked, capBytes, free < 0 ? Long.MAX_VALUE : free, segment);
        lastMarginBytes = decision.marginBytes;

        AppLog.i(TAG, "存储检查: " + clips.size() + " 个录像 上限="
                + (capBytes > 0 ? StorageHelper.formatSize(capBytes) : "不限制")
                + " 剩余=" + (free < 0 ? "未知" : StorageHelper.formatSize(free))
                + " 一个分段≈" + StorageHelper.formatSize(segment)
                + " 余量=" + StorageHelper.formatSize(decision.marginBytes)
                + " → " + decision.verdict
                + (decision.verdict == StoragePlan.Verdict.FULL
                        ? (decision.capless ? "（没设上限，不删）" : decision.lockedFull
                                ? "（剩下的都锁着，没锁的删光也不够）" : "（删光本应用的旧录像也不够）")
                        : ""));

        if (decision.verdict == StoragePlan.Verdict.DELETE) {
            if (beforeDelete != null) {
                MAIN.post(beforeDelete);
            }
            int deleted = 0;
            List<String> gone = new ArrayList<>();
            for (String name : decision.toDelete) {
                File file = new File(videoDir, name);
                if (file.delete()) {
                    deleted++;
                    gone.add(name);
                } else {
                    AppLog.w(TAG, "删不掉: " + name);
                }
            }
            com.kooo.evcam.storage.FootageLocks.forget(videoDir, gone);
            AppLog.i(TAG, "删掉最旧的录像 " + deleted + "/" + decision.toDelete.size()
                    + " 个，约 " + StorageHelper.formatSize(decision.deleteBytes));
        }
        return decision;
    }

    public static void enforceAsync(Context context, File videoDir, Callback callback) {
        enforceAsync(context, videoDir, null, callback);
    }

    public static void enforceAsync(Context context, File videoDir, Runnable beforeDelete, Callback callback) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            StoragePlan.Decision decision;
            try {
                decision = enforce(app, videoDir, beforeDelete);
            } catch (Exception e) {
                AppLog.e(TAG, "存储检查失败", e);
                return;
            }
            if (callback != null) {
                MAIN.post(() -> callback.onResult(decision));
            }
        });
    }

    public interface FreeBytesCallback {
        void onFreeBytes(long freeBytes);
    }

    public static void freeBytesAsync(File dir, FreeBytesCallback callback) {
        EXECUTOR.execute(() -> {
            long free = freeBytes(dir);
            MAIN.post(() -> callback.onFreeBytes(free));
        });
    }
}
