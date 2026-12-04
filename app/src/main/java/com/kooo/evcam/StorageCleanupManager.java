/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.kooo.evcam.settings.Languages;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class StorageCleanupManager {
    private static final String TAG = "StorageCleanupManager";

    private static final long INITIAL_DELAY_MS = 30 * 1000;
    private static final long PERIODIC_INTERVAL_MS = 60 * 60 * 1000;
    private static final long CATCH_UP_AFTER_LIT_MS = 10 * 60 * 1000;

    private static final double EXTRA_DELETE_RATIO = 0.20;

    private static final long GB_TO_BYTES = 1024L * 1024L * 1024L;

    private final Context context;
    private final AppConfig appConfig;
    private ScheduledExecutorService scheduler;
    private Handler mainHandler;
    private boolean isRunning = false;
    private volatile boolean skippedInDark;
    private final com.kooo.evcam.screen.ScreenState.Listener screen = new com.kooo.evcam.screen.ScreenState.Listener() {
        @Override
        public void onScreenOff() {
        }

        @Override
        public void onScreenOn() {
            ScheduledExecutorService s = scheduler;
            if (!skippedInDark || s == null || s.isShutdown()) {
                return;
            }
            skippedInDark = false;
            s.schedule(StorageCleanupManager.this::performCleanup, CATCH_UP_AFTER_LIT_MS, TimeUnit.MILLISECONDS);
            AppLog.i(TAG, "亮屏：黑着时跳过的存储清理 " + (CATCH_UP_AFTER_LIT_MS / 60_000) + " 分钟后补一次");
        }
    };
    
    public StorageCleanupManager(Context context) {
        this.context = context.getApplicationContext();
        this.appConfig = new AppConfig(context);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }
    
    public void start() {
        if (isRunning) {
            AppLog.d(TAG, "存储清理任务已在运行");
            return;
        }
        
        isRunning = true;
        scheduler = Executors.newSingleThreadScheduledExecutor();
        
        scheduler.schedule(this::performCleanup, INITIAL_DELAY_MS, TimeUnit.MILLISECONDS);
        
        scheduler.scheduleAtFixedRate(
            this::performCleanup,
            INITIAL_DELAY_MS + PERIODIC_INTERVAL_MS,
            PERIODIC_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        );
        
        com.kooo.evcam.screen.ScreenState.addListener(screen);
        AppLog.d(TAG, "存储清理任务已启动：30秒后首次检测，之后每1小时检测一次（屏幕黑着时到点不跑，亮屏 10 分钟后补）");
        AppLog.d(TAG, "视频限制: " + appConfig.getVideoStorageLimitGb() + " GB, 图片限制: " + appConfig.getPhotoStorageLimitGb() + " GB");
    }
    
    public void stop() {
        com.kooo.evcam.screen.ScreenState.removeListener(screen);
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdown();
            scheduler = null;
        }
        isRunning = false;
        AppLog.d(TAG, "存储清理任务已停止");
    }
    
    private void performCleanup() {
        if (com.kooo.evcam.screen.ScreenState.dark()) {
            if (!skippedInDark) {
                skippedInDark = true;
                com.kooo.evcam.blackbox.BlackBox.note("存储清理：屏幕黑着，到点不跑，亮屏 10 分钟后补一次");
            }
            return;
        }
        AppLog.d(TAG, "开始执行存储清理检测...");
        
        int videoLimitGb = appConfig.getVideoStorageLimitGb();
        int photoLimitGb = appConfig.getPhotoStorageLimitGb();
        
        if (videoLimitGb > 0) {
            com.kooo.evcam.camera.StorageGuard.enforce(context, StorageHelper.getVideoDir(context));
        }
        
        if (photoLimitGb > 0) {
            CleanupResult photoResult = cleanupPhotos(
                StorageHelper.getPhotoDir(context),
                photoLimitGb * GB_TO_BYTES
            );
            if (photoResult.deletedCount > 0) {
                showCleanupNotification(photoResult);
            }
        }
        
        AppLog.d(TAG, "存储清理检测完成");
    }
    
    private CleanupResult cleanupPhotos(File directory, long limitBytes) {
        synchronized (com.kooo.evcam.storage.FootageLocks.guard()) {
            return cleanupPhotosLocked(directory, limitBytes);
        }
    }

    private CleanupResult cleanupPhotosLocked(File directory, long limitBytes) {
        CleanupResult result = new CleanupResult();
        
        if (directory == null) {
            return result;
        }
        if (!directory.exists() || !directory.isDirectory()) {
            AppLog.w(TAG, "照片目录不存在: " + directory.getAbsolutePath());
            return result;
        }
        
        File[] files = directory.listFiles(file -> file.isFile()
                && (com.kooo.evcam.camera.StoragePlan.isOwnClip(file.getName())
                || com.kooo.evcam.camera.StoragePlan.isOwnPhoto(file.getName())));
        
        if (files == null || files.length == 0) {
            AppLog.d(TAG, "照片目录为空");
            return result;
        }
        
        long totalSize = 0;
        for (File file : files) {
            totalSize += file.length();
        }
        
        result.originalSize = totalSize;
        
        AppLog.d(TAG, "照片当前占用: " + StorageHelper.formatSize(totalSize) + 
                " / 限制: " + StorageHelper.formatSize(limitBytes));
        
        if (totalSize <= limitBytes) {
            AppLog.d(TAG, "照片未超过限制，无需清理");
            return result;
        }
        
        long targetSize = (long) (limitBytes * (1 - EXTRA_DELETE_RATIO));
        long needToDelete = totalSize - targetSize;
        
        AppLog.d(TAG, "照片超过限制，需要删除: " + StorageHelper.formatSize(needToDelete) + 
                "，目标大小: " + StorageHelper.formatSize(targetSize));
        
        List<File> sortedFiles = deletableOldestFirst(directory, files);
        if (sortedFiles == null) {
            return result;
        }
        
        long deletedSize = 0;
        int deletedCount = 0;
        List<String> gone = new ArrayList<>();
        
        for (File file : sortedFiles) {
            if (totalSize - deletedSize <= targetSize) {
                break;
            }
            
            long fileSize = file.length();
            String fileName = file.getName();
            
            if (file.delete()) {
                gone.add(fileName);
                deletedSize += fileSize;
                deletedCount++;
                AppLog.d(TAG, "已删除照片: " + fileName + " (" + StorageHelper.formatSize(fileSize) + ")");
            } else {
                AppLog.w(TAG, "删除照片失败: " + fileName);
            }
        }
        
        com.kooo.evcam.storage.FootageLocks.forget(directory, gone);
        result.deletedCount = deletedCount;
        result.deletedSize = deletedSize;
        result.finalSize = totalSize - deletedSize;
        
        AppLog.d(TAG, "照片清理完成：删除 " + deletedCount + " 个文件，释放 " + 
                StorageHelper.formatSize(deletedSize) + "，剩余 " + StorageHelper.formatSize(result.finalSize));
        
        return result;
    }
    
    private List<File> deletableOldestFirst(File directory, File[] files) {
        java.util.Set<String> locked =
                com.kooo.evcam.storage.FootageLocks.protectedNames(context, directory);
        if (locked == null) {
            AppLog.w(TAG, "锁定清单读不出来，这一轮不清理: " + directory);
            return null;
        }
        List<File> sorted = new ArrayList<>();
        for (File file : files) {
            if (!locked.contains(file.getName())) {
                sorted.add(file);
            }
        }
        sorted.sort(Comparator.comparingLong(File::lastModified));
        return sorted;
    }

    private void showCleanupNotification(CleanupResult result) {
        mainHandler.post(() -> {
            String message = Languages.localized(context).getResources().getQuantityString(
                    R.plurals.msg_cleanup_photos, result.deletedCount,
                    result.deletedCount, StorageHelper.formatSize(result.deletedSize));
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
            AppLog.d(TAG, "清理通知: " + message);
        });
    }
    
    private static class CleanupResult {
        long originalSize = 0;
        long deletedSize = 0;
        long finalSize = 0;
        int deletedCount = 0;
    }
}
