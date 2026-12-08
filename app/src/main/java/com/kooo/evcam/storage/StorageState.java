/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.storage;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.blackbox.BlackBox;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class StorageState {

    private static final String TAG = "StorageState";
    private static final long PERIODIC_MS = 30_000L;

    public static final class Snapshot {
        public final boolean known;
        public final File root;
        public final File videoDir;
        public final long freeBytes;
        public final long totalBytes;
        public final boolean available;
        public final String mounts;

        static final Snapshot EMPTY = new Snapshot(false, null, null, -1L, -1L, false, "?");

        Snapshot(boolean known, File root, File videoDir, long freeBytes, long totalBytes, boolean available,
                 String mounts) {
            this.known = known;
            this.root = root;
            this.videoDir = videoDir;
            this.freeBytes = freeBytes;
            this.totalBytes = totalBytes;
            this.available = available;
            this.mounts = mounts;
        }

        boolean sameShape(Snapshot other) {
            return known == other.known && available == other.available
                    && mounts.equals(other.mounts)
                    && (root == null ? other.root == null
                            : other.root != null && root.getAbsolutePath().equals(other.root.getAbsolutePath()));
        }

        public boolean onInternal() {
            return videoDir != null && "emulated".equals(StorageHelper.volumeOf(videoDir.getAbsolutePath()));
        }

        public String describe() {
            return "root=" + (root == null ? "none" : root.getName()) + " available=" + (available ? "yes" : "no")
                    + " internal=" + (onInternal() ? "yes" : "no")
                    + " free=" + (freeBytes < 0 ? "?" : StorageHelper.formatSize(freeBytes))
                    + " mounts=" + mounts;
        }
    }

    public interface Listener {
        void onStorageChanged(Snapshot snapshot);
    }

    public interface Callback {
        void onSnapshot(Snapshot snapshot);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "storage-state");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static volatile Snapshot current = Snapshot.EMPTY;
    private static volatile Context app;
    private static final Runnable PERIODIC = new Runnable() {
        @Override
        public void run() {
            Context context = app;
            if (LISTENERS.isEmpty() || context == null) {
                return;
            }
            refresh(context, "periodic");
            MAIN.postDelayed(this, PERIODIC_MS);
        }
    };

    private StorageState() {
    }

    public static Snapshot current() {
        return current;
    }

    public static void refresh(Context context, String why) {
        refresh(context, why, null);
    }

    public static void refresh(Context context, String why, Callback callback) {
        final Context c = context.getApplicationContext();
        app = c;
        EXECUTOR.execute(() -> {
            Snapshot before = current;
            Snapshot now;
            try {
                now = take(c);
            } catch (Throwable t) {
                AppLog.w(TAG, "探测存储失败: " + t);
                now = before;
            }
            current = now;
            if (!now.sameShape(before)) {
                BlackBox.noteImportant("存储（" + why + "）: " + now.describe());
            }
            final Snapshot result = now;
            MAIN.post(() -> {
                for (Listener listener : new ArrayList<>(LISTENERS)) {
                    listener.onStorageChanged(result);
                }
                if (callback != null) {
                    callback.onSnapshot(result);
                }
            });
        });
    }

    private static Snapshot take(Context context) {
        StorageHelper.clearCache();
        File root = StorageHelper.getExternalSdCardRoot(context);
        File videoDir = StorageHelper.getVideoDir(context);
        long free = -1L;
        if (videoDir != null) {
            try {
                free = StorageHelper.getAvailableSpace(videoDir);
            } catch (Exception e) {
                AppLog.w(TAG, "读不到剩余空间: " + e);
            }
        }
        long total = -1L;
        if (root != null) {
            try {
                total = root.getTotalSpace();
            } catch (Exception e) {
                AppLog.w(TAG, "读不到 U 盘大小: " + e);
            }
        }
        boolean available = StorageHelper.isRecordingStorageAvailable(context);
        return new Snapshot(true, root, videoDir, free, total, available, StorageHelper.describeMounts());
    }

    public static void addListener(Context context, Listener listener) {
        app = context.getApplicationContext();
        if (!LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
        if (LISTENERS.size() == 1) {
            MAIN.removeCallbacks(PERIODIC);
            MAIN.postDelayed(PERIODIC, PERIODIC_MS);
        }
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
        if (LISTENERS.isEmpty()) {
            MAIN.removeCallbacks(PERIODIC);
        }
    }
}
