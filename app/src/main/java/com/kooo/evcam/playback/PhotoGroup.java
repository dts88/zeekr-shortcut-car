/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import java.io.File;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class PhotoGroup {

    public static final String POSITION_FRONT = com.kooo.evcam.camera.CameraSlots.SURROUND;
    public static final String POSITION_BACK = com.kooo.evcam.camera.CameraSlots.CABIN_FRONT;
    public static final String POSITION_LEFT = com.kooo.evcam.camera.CameraSlots.CABIN_REAR;
    public static final String POSITION_RIGHT = com.kooo.evcam.camera.CameraSlots.KEY_FOURTH;

    private final String timestampPrefix;

    private final Date captureTime;

    private final Map<String, File> photoFiles;

    private long totalSize;

    public PhotoGroup(String timestampPrefix) {
        this.timestampPrefix = timestampPrefix;
        this.photoFiles = new HashMap<>();
        this.totalSize = 0;
        this.captureTime = parseTimestamp(timestampPrefix);
    }

    public void addFile(File file) {
        String position = extractPosition(file.getName());
        if (position != null) {
            photoFiles.put(position, file);
            totalSize += file.length();
        }
    }

    public static String extractTimestampPrefix(String fileName) {
        String nameWithoutExt = fileName;
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0) {
            nameWithoutExt = fileName.substring(0, dotIndex);
        }

        int lastUnderscore = nameWithoutExt.lastIndexOf('_');
        if (lastUnderscore > 0) {
            return nameWithoutExt.substring(0, lastUnderscore);
        }
        return nameWithoutExt;
    }

    public static String extractPosition(String fileName) {
        String nameWithoutExt = fileName;
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0) {
            nameWithoutExt = fileName.substring(0, dotIndex);
        }

        int lastUnderscore = nameWithoutExt.lastIndexOf('_');
        if (lastUnderscore > 0 && lastUnderscore < nameWithoutExt.length() - 1) {
            return com.kooo.evcam.camera.CameraSlots.canonical(
                    nameWithoutExt.substring(lastUnderscore + 1).toLowerCase(Locale.US));
        }
        return null;
    }

    private Date parseTimestamp(String timestamp) {
        try {
            return com.kooo.evcam.camera.SharedSegmentName.parseTime(timestamp);
        } catch (ParseException e) {
            return new Date(0);
        }
    }

    public String getTimestampPrefix() {
        return timestampPrefix;
    }

    public Date getCaptureTime() {
        return captureTime;
    }

    public String getFormattedDateTime() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        return sdf.format(captureTime);
    }

    public String getFormattedTime() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        return sdf.format(captureTime);
    }

    public File getPhotoFile(String position) {
        return photoFiles.get(position);
    }

    public File getFrontPhoto() {
        return photoFiles.get(POSITION_FRONT);
    }

    public File getBackPhoto() {
        return photoFiles.get(POSITION_BACK);
    }

    public File getLeftPhoto() {
        return photoFiles.get(POSITION_LEFT);
    }

    public File getRightPhoto() {
        return photoFiles.get(POSITION_RIGHT);
    }

    public int getPhotoCount() {
        return photoFiles.size();
    }

    public String getFormattedSize() {
        if (totalSize < 1024) {
            return totalSize + " B";
        } else if (totalSize < 1024 * 1024) {
            return String.format(Locale.getDefault(), "%.2f KB", totalSize / 1024.0);
        } else if (totalSize < 1024L * 1024 * 1024) {
            return String.format(Locale.getDefault(), "%.2f MB", totalSize / (1024.0 * 1024.0));
        } else {
            return String.format(Locale.getDefault(), "%.2f GB", totalSize / (1024.0 * 1024.0 * 1024.0));
        }
    }

    public boolean hasPhoto(String position) {
        return photoFiles.containsKey(position);
    }

    public List<String> fileNames() {
        List<String> names = new ArrayList<>();
        for (File file : photoFiles.values()) {
            names.add(file.getName());
        }
        return names;
    }

    public boolean isLocked(Set<String> locked) {
        for (File file : photoFiles.values()) {
            if (locked.contains(file.getName())) {
                return true;
            }
        }
        return false;
    }

    public List<File> files() {
        return new ArrayList<>(photoFiles.values());
    }

    public void dropDeleted(Set<String> deletedNames) {
        Iterator<Map.Entry<String, File>> it = photoFiles.entrySet().iterator();
        while (it.hasNext()) {
            if (deletedNames.contains(it.next().getValue().getName())) {
                it.remove();
            }
        }
        totalSize = 0;
        for (File file : photoFiles.values()) {
            totalSize += file.length();
        }
    }
}
