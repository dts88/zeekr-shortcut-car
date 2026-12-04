/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import java.io.File;

public class StorageHelper {
    private static final String TAG = "StorageHelper";
    
    public static final String VIDEO_DIR_NAME = "EVCam_Video";
    public static final String PHOTO_DIR_NAME = "EVCam_Photo";
    public static final String LOG_DIR_NAME = "EVCam_Log";
    
    private static volatile Boolean cachedHasSdCard = null;
    private static volatile File cachedSdCardRoot = null;
    private static volatile long cacheTimestamp = 0;
    private static final long CACHE_VALIDITY_MS = 5000;
    
    private static final Object cacheLock = new Object();
    
    private static volatile File lastRecordingDir;

    public static void noteRecordingDir(File dir) {
        lastRecordingDir = dir;
    }

    private static volatile String[] recordingFallback;

    public static void noteRecordingFallback(String[] fallback) {
        recordingFallback = fallback;
    }

    public static String[] recordingFallback() {
        return recordingFallback;
    }

    public static String[] offTarget(Context context, File dir) {
        AppConfig config = new AppConfig(context);
        if (dir == null || !config.isUsingExternalSdCard()) {
            return null;
        }
        String path = dir.getAbsolutePath();
        String writing = volumeOf(path);
        String pinned = config.getCustomSdCardPath();
        if (pinned != null && !pinned.isEmpty()) {
            return path.equals(pinned) || path.startsWith(pinned + "/") ? null
                    : new String[]{writing, volumeOf(pinned)};
        }
        if (!"emulated".equals(writing)) {
            return null;
        }
        String last = config.getLastDetectedSdPath();
        return new String[]{writing, last == null || last.isEmpty() ? null : volumeOf(last)};
    }

    public static String volumeOf(String path) {
        if (path == null) {
            return "";
        }
        String prefix = "/storage/";
        if (path.startsWith(prefix)) {
            int end = path.indexOf('/', prefix.length());
            return end > 0 ? path.substring(prefix.length(), end) : path.substring(prefix.length());
        }
        return path;
    }

    public static File lastRecordingDir() {
        return lastRecordingDir;
    }

    public static java.util.List<File> mountedVolumes() {
        return listSdCardRootsFromMounts();
    }

    public static File videoDirOn(File root) {
        return new File(new File(root, Environment.DIRECTORY_DCIM), VIDEO_DIR_NAME);
    }

    public static File logDirOn(File root) {
        return new File(new File(root, Environment.DIRECTORY_DOWNLOADS), LOG_DIR_NAME);
    }

    public static String describeMounts() {
        java.util.List<File> roots = listSdCardRootsFromMounts();
        if (roots.isEmpty()) {
            return "none";
        }
        StringBuilder sb = new StringBuilder();
        for (File root : roots) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(root.getName());
        }
        return sb.toString();
    }

    public static void clearCache() {
        synchronized (cacheLock) {
            cachedHasSdCard = null;
            cachedSdCardRoot = null;
            cacheTimestamp = 0;
            AppLog.d(TAG, "U盘检测缓存已清除");
        }
    }
    
    private static boolean isCacheValid() {
        return cacheTimestamp > 0 && (System.currentTimeMillis() - cacheTimestamp) < CACHE_VALIDITY_MS;
    }
    
    public static boolean hasExternalSdCard(Context context) {
        synchronized (cacheLock) {
            if (isCacheValid() && cachedHasSdCard != null) {
                return cachedHasSdCard;
            }
        }
        
        File sdCardRoot = getExternalSdCardRoot(context);
        boolean result = false;
        
        if (sdCardRoot != null && sdCardRoot.exists()) {
            File dcimDir = new File(sdCardRoot, Environment.DIRECTORY_DCIM);
            if (!dcimDir.exists()) {
                boolean created = dcimDir.mkdirs();
                if (!created) {
                    AppLog.w(TAG, "无法在U盘上创建 DCIM 目录");
                }
            }
            result = dcimDir.exists() && dcimDir.canWrite();
        }
        
        synchronized (cacheLock) {
            cachedHasSdCard = result;
            cacheTimestamp = System.currentTimeMillis();
        }
        
        return result;
    }
    
    public static class VolumeInfo {
        public final File root;
        public final File appDir;
        public final String label;
        public final long freeBytes;
        public final long totalBytes;

        private final String description;

        VolumeInfo(Context context, File root, File appDir, String label,
                   long freeBytes, long totalBytes) {
            this.root = root;
            this.appDir = appDir;
            this.label = label;
            this.freeBytes = freeBytes;
            this.totalBytes = totalBytes;
            this.description = totalBytes <= 0 ? label
                    : context.getString(R.string.storage_volume_desc, label,
                            formatSize(freeBytes), formatSize(totalBytes));
        }

        public String describe() {
            return description;
        }
    }

    public static java.util.List<VolumeInfo> listExternalVolumes(Context context) {
        java.util.List<VolumeInfo> volumes = new java.util.ArrayList<>();
        if (context == null) {
            return volumes;
        }
        java.util.Set<String> seenRoots = new java.util.HashSet<>();

        for (File root : listSdCardRootsFromMounts()) {
            if (!seenRoots.add(root.getAbsolutePath())) {
                continue;
            }
            long free = 0L;
            long total = 0L;
            try {
                free = root.getUsableSpace();
                total = root.getTotalSpace();
            } catch (Exception ignored) {
            }
            volumes.add(new VolumeInfo(context, root, root,
                    context.getString(R.string.storage_external_named, root.getName()),
                    free, total));
        }

        try {
            File[] externalDirs = context.getExternalFilesDirs(null);
            if (externalDirs == null) {
                return volumes;
            }
            for (int i = 1; i < externalDirs.length; i++) {
                File appDir = externalDirs[i];
                if (appDir == null) {
                    continue;
                }
                if (!appDir.exists() && !appDir.mkdirs()) {
                    AppLog.d(TAG, "存储卷 " + i + " 不可用: " + appDir);
                    continue;
                }

                File root = appDir;
                String path = appDir.getAbsolutePath();
                int cut = path.indexOf("/Android/data/");
                if (cut > 0) {
                    File candidate = new File(path.substring(0, cut));
                    if (candidate.exists() && candidate.canRead()) {
                        root = candidate;
                    }
                }

                if (!seenRoots.add(root.getAbsolutePath())) {
                    continue;
                }

                String name = root.getName();
                String label = name.isEmpty()
                        ? context.getString(R.string.storage_external_n, i)
                        : context.getString(R.string.storage_external_n_named, i, name);

                long free = 0L;
                long total = 0L;
                try {
                    free = appDir.getUsableSpace();
                    total = appDir.getTotalSpace();
                } catch (Exception ignored) {
                }

                volumes.add(new VolumeInfo(context, root, appDir, label, free, total));
            }
        } catch (Exception e) {
            AppLog.e(TAG, "枚举存储卷失败", e);
        }
        AppLog.d(TAG, "检测到 " + volumes.size() + " 个外置存储卷");
        return volumes;
    }

    public static File getVideoDir(Context context, boolean useExternalSd) {
        return getStorageDir(footageRoot(context, useExternalSd), VIDEO_DIR_NAME, Environment.DIRECTORY_DCIM);
    }

    public static File getPhotoDir(Context context, boolean useExternalSd) {
        return getStorageDir(footageRoot(context, useExternalSd), PHOTO_DIR_NAME, Environment.DIRECTORY_DCIM);
    }

    public static File getLogDir(Context context, boolean useExternalSd) {
        File sdCardRoot = useExternalSd ? getExternalSdCardRoot(context) : null;
        if (useExternalSd && sdCardRoot == null) {
            AppLog.w(TAG, "U盘不可用，日志目录回退到内置存储");
        }
        return getStorageDir(sdCardRoot != null ? sdCardRoot : Environment.getExternalStorageDirectory(),
                LOG_DIR_NAME, Environment.DIRECTORY_DOWNLOADS);
    }

    public static File usbLogDir(Context context) {
        if (context == null || !new AppConfig(context).isUsingExternalSdCard()) {
            return null;
        }
        File root = getExternalSdCardRoot(context);
        if (root == null) {
            return null;
        }
        File dir = logDirOn(root);
        return dir.isDirectory() || dir.mkdirs() ? dir : null;
    }

    public static File getExportDir(Context context) {
        File dir = getLogDir(context, new AppConfig(context).isUsingExternalSdCard());
        return dir != null ? dir : context.getExternalFilesDir(null);
    }

    public static File getVideoDir(Context context) {
        AppConfig config = new AppConfig(context);
        return getVideoDir(context, config.isUsingExternalSdCard());
    }
    
    public static File getPhotoDir(Context context) {
        AppConfig config = new AppConfig(context);
        return getPhotoDir(context, config.isUsingExternalSdCard());
    }

    private static File footageRoot(Context context, boolean useExternalSd) {
        if (useExternalSd) {
            File sdCardRoot = getExternalSdCardRoot(context);
            if (sdCardRoot != null) {
                return sdCardRoot;
            }
        }
        if (!isInternalStorageAllowed()) {
            return null;
        }
        if (useExternalSd) {
            AppLog.w(TAG, "U盘不可用，开发者选项打开着：降级到内置存储");
        }
        return Environment.getExternalStorageDirectory();
    }

    private static File getStorageDir(File root, String dirName, String parentDirType) {
        if (root == null) {
            return null;
        }
        File dir = new File(new File(root, parentDirType), dirName);

        if (!dir.exists()) {
            boolean created = dir.mkdirs();
            if (created) {
                AppLog.d(TAG, "创建存储目录: " + dir.getAbsolutePath());
            } else {
                AppLog.e(TAG, "创建存储目录失败: " + dir.getAbsolutePath());
            }
        }
        
        return dir;
    }
    
    public static boolean isInternalStorageAllowed() {
        return com.kooo.evcam.settings.DeveloperMode.isUnlocked();
    }

    public static boolean isRecordingStorageAvailable(Context context) {
        if (context == null) {
            return false;
        }
        return !willRecordToInternal(context) || isInternalStorageAllowed();
    }

    public static boolean willRecordToInternal(Context context) {
        if (context == null) {
            return false;
        }
        return !new AppConfig(context).isUsingExternalSdCard() || !hasExternalSdCard(context);
    }

    public static File getExternalSdCardRoot(Context context) {
        if (context == null) {
            return null;
        }
        
        synchronized (cacheLock) {
            if (isCacheValid() && cachedSdCardRoot != null) {
                if (cachedSdCardRoot.exists() && cachedSdCardRoot.canRead()) {
                    return cachedSdCardRoot;
                }
                cachedSdCardRoot = null;
                cachedHasSdCard = null;
            }
        }
        
        File result = getExternalSdCardRootInternal(context);
        
        synchronized (cacheLock) {
            cachedSdCardRoot = result;
            cacheTimestamp = System.currentTimeMillis();
        }
        
        return result;
    }
    
    private static File getExternalSdCardRootInternal(Context context) {
        AppConfig config = new AppConfig(context);
        
        String customPath = config.getCustomSdCardPath();
        if (customPath != null && !customPath.isEmpty()) {
            File customDir = new File(customPath);
            if (customDir.exists() && customDir.isDirectory() && customDir.canRead()) {
                return customDir;
            }
        }
        
        String spCachedPath = config.getLastDetectedSdPath();
        if (spCachedPath != null && !spCachedPath.isEmpty()) {
            File cachedDir = new File(spCachedPath);
            if (cachedDir.exists() && cachedDir.isDirectory() && cachedDir.canRead()) {
                return cachedDir;
            }
        }
        
        File sdRoot = getSdCardFromMounts();
        if (sdRoot != null) {
            config.setLastDetectedSdPath(sdRoot.getAbsolutePath());
            return sdRoot;
        }
        
        sdRoot = getSdCardFromExternalFilesDirs(context);
        if (sdRoot != null) {
            config.setLastDetectedSdPath(sdRoot.getAbsolutePath());
            return sdRoot;
        }
        
        AppLog.d(TAG, "未检测到U盘");
        return null;
    }
    
    private static java.util.List<File> listSdCardRootsFromMounts() {
        java.util.List<File> roots = new java.util.ArrayList<>();
        java.io.BufferedReader reader = null;
        try {
            reader = new java.io.BufferedReader(new java.io.FileReader("/proc/mounts"));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\\s+");
                if (parts.length < 2) {
                    continue;
                }
                String mountPoint = parts[1];
                if (!mountPoint.matches("/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) {
                    continue;
                }
                File dir = new File(mountPoint);
                if (dir.exists() && dir.isDirectory() && dir.canRead()) {
                    roots.add(dir);
                }
            }
        } catch (Exception e) {
            AppLog.d(TAG, "读取 /proc/mounts 失败: " + e.getMessage());
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Exception ignored) {
                }
            }
        }
        return roots;
    }

    private static File getSdCardFromMounts() {
        try {
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.FileReader("/proc/mounts"));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\\s+");
                if (parts.length < 2) continue;
                
                String mountPoint = parts[1];
                if (mountPoint.matches("/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) {
                    File sdCard = new File(mountPoint);
                    if (sdCard.exists() && sdCard.isDirectory() && sdCard.canRead()) {
                        AppLog.d(TAG, "通过 /proc/mounts 找到U盘: " + mountPoint);
                        reader.close();
                        return sdCard;
                    }
                }
            }
            reader.close();
        } catch (Exception e) {
        }
        return null;
    }
    
    private static File getSdCardFromExternalFilesDirs(Context context) {
        try {
            File[] externalDirs = context.getExternalFilesDirs(null);
            
            if (externalDirs == null || externalDirs.length < 2) {
                return null;
            }
            
            for (int i = 1; i < externalDirs.length; i++) {
                File dir = externalDirs[i];
                if (dir != null && dir.exists()) {
                    String path = dir.getAbsolutePath();
                    int index = path.indexOf("/Android/data/");
                    if (index > 0) {
                        String sdRootPath = path.substring(0, index);
                        if (sdRootPath.matches("/storage/[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) {
                            File sdRoot = new File(sdRootPath);
                            if (sdRoot.exists() && sdRoot.canRead()) {
                                AppLog.d(TAG, "通过 getExternalFilesDirs 找到U盘: " + sdRoot.getAbsolutePath());
                                return sdRoot;
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
        }
        return null;
    }
    
    
    
    public static long getAvailableSpace(File path) {
        if (path == null || !path.exists()) {
            return -1;
        }
        
        try {
            StatFs stat = new StatFs(path.getAbsolutePath());
            return stat.getAvailableBlocksLong() * stat.getBlockSizeLong();
        } catch (Exception e) {
            AppLog.e(TAG, "获取存储空间信息失败", e);
            return -1;
        }
    }
    
    public static String formatSize(long bytes) {
        if (bytes < 0) {
            return "—";
        }
        
        final long KB = 1024;
        final long MB = KB * 1024;
        final long GB = MB * 1024;
        
        if (bytes >= GB) {
            return String.format("%.1f GB", (double) bytes / GB);
        } else if (bytes >= MB) {
            return String.format("%.1f MB", (double) bytes / MB);
        } else if (bytes >= KB) {
            return String.format("%.1f KB", (double) bytes / KB);
        } else {
            return bytes + " B";
        }
    }
    
    public static File savedVideoDir(Context context, boolean recording) {
        File actual = lastRecordingDir;
        if (recording && actual != null) {
            return actual;
        }
        if (!isRecordingStorageAvailable(context)) {
            return null;
        }
        return getVideoDir(context);
    }
}
