/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.media.MediaMetadataRetriever;

import com.kooo.evcam.AppLog;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class ClipDurations {

    private static final Map<String, Long> CACHE = new ConcurrentHashMap<>();

    private static final String TAG = "ClipDurations";

    private ClipDurations() {
    }

    static long of(File file) {
        String key = file.getAbsolutePath() + "|" + file.length() + "|" + file.lastModified();
        Long known = CACHE.get(key);
        if (known != null) {
            return known;
        }
        long measured = measure(file);
        if (measured > 0) {
            CACHE.put(key, measured);
        }
        return measured;
    }

    private static long measure(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return value != null ? Long.parseLong(value) : -1L;
        } catch (Exception e) {
            AppLog.d(TAG, "读取时长失败: " + file.getName());
            return -1L;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }
}
