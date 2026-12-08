/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.camera.MultiCameraManager;
import com.kooo.evcam.camera.StoragePlan;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class RecentRecordings {

    private RecentRecordings() {
    }

    public static void appendTo(StringBuilder sb, Context context) {
        sb.append("## 8. 每一路最新的录像文件实际规格").append('\n');
        File chosen = null;
        try {
            chosen = StorageHelper.getVideoDir(context);
        } catch (Throwable t) {
            sb.append("!! 读取设定目录失败: ").append(t).append('\n');
        }
        File last = StorageHelper.lastRecordingDir();
        if (last != null && (chosen == null || !last.getAbsolutePath().equals(chosen.getAbsolutePath()))) {
            sb.append("最近一次录像写在（不是设定的目录）: ").append(last.getAbsolutePath()).append('\n');
            appendDir(sb, last);
            if (chosen != null) {
                sb.append("设定的目录: ").append(chosen.getAbsolutePath()).append('\n');
            }
        } else if (chosen != null) {
            sb.append("目录: ").append(chosen.getAbsolutePath()).append('\n');
        }
        if (chosen != null) {
            appendDir(sb, chosen);
        }
        sb.append('\n');
    }

    private static void appendDir(StringBuilder sb, File dir) {
        try {
            File[] files = dir != null ? dir.listFiles() : null;
            List<String> names = new ArrayList<>();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".mp4")) {
                        names.add(f.getName());
                    }
                }
            }
            int foreign = 0;
            for (String name : names) {
                if (!StoragePlan.isOwnClip(name)) {
                    foreign++;
                }
            }
            String others = foreign == 0 ? "" : "（另有 " + foreign + " 个 mp4 不是本应用的分段文件名，没列）";
            List<String> newest = newestOfEachSlot(names);
            if (newest.isEmpty()) {
                sb.append("  没有找到本应用的录像文件").append(others).append('\n');
                return;
            }
            SimpleDateFormat clock = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US);
            for (String name : newest) {
                File video = new File(dir, name);
                sb.append("  ").append(MultiCameraManager.roleName(slotKey(name))).append(": ").append(name)
                        .append("  ").append(StorageHelper.formatSize(video.length()))
                        .append("  最后写入 ").append(clock.format(new Date(video.lastModified()))).append('\n');
                describeTrack(sb, video);
            }
            if (!others.isEmpty()) {
                sb.append("  ").append(others).append('\n');
            }
        } catch (Throwable t) {
            sb.append("!! 读取失败: ").append(t).append('\n');
        }
    }

    static List<String> newestOfEachSlot(List<String> names) {
        List<StoragePlan.Clip> clips = new ArrayList<>();
        for (String name : names) {
            if (StoragePlan.isOwnClip(name)) {
                clips.add(new StoragePlan.Clip(name, 0));
            }
        }
        Map<String, String> newest = new LinkedHashMap<>();
        for (String name : StoragePlan.newestOfEachSlot(clips)) {
            newest.put(slotKey(name), name);
        }
        List<String> ordered = new ArrayList<>();
        for (String key : CameraSlots.openOrder(newest.keySet())) {
            ordered.add(newest.get(key));
        }
        return ordered;
    }

    private static String slotKey(String name) {
        return CameraSlots.keyForSuffix(RecordingTimeline.parseCameraSlot(name));
    }

    private static void describeTrack(StringBuilder sb, File video) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(video.getAbsolutePath());
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("video/")) {
                    continue;
                }
                sb.append("     编码: ").append(mime).append('\n');
                sb.append("     尺寸: ").append(getInt(format, MediaFormat.KEY_WIDTH, -1))
                        .append(" x ").append(getInt(format, MediaFormat.KEY_HEIGHT, -1)).append('\n');
                int fps = getInt(format, MediaFormat.KEY_FRAME_RATE, -1);
                if (fps > 0) {
                    sb.append("     帧率(容器声明): ").append(fps).append('\n');
                }
                long durationUs = format.containsKey(MediaFormat.KEY_DURATION)
                        ? format.getLong(MediaFormat.KEY_DURATION) : -1L;
                if (durationUs > 0) {
                    sb.append("     时长: ").append(durationUs / 1_000_000L).append(" 秒").append('\n');
                }
            }
        } catch (Throwable t) {
            sb.append("     !! 解析失败: ").append(t).append('\n');
        } finally {
            try {
                extractor.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static int getInt(MediaFormat format, String key, int fallback) {
        try {
            return format.containsKey(key) ? format.getInteger(key) : fallback;
        } catch (Throwable t) {
            return fallback;
        }
    }
}
