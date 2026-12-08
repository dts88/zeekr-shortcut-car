/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import com.kooo.evcam.AppLog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;

public final class DiagnosticsJson {

    private static final String TAG = "DiagnosticsJson";

    private static final int SCHEMA_VERSION = 3;

    private DiagnosticsJson() {
    }

    public static String build(Context context, String textReport) {
        JSONObject root = new JSONObject();
        try {
            root.put("schema_version", SCHEMA_VERSION);
            root.put("generated_at", System.currentTimeMillis());
            root.put("meta", meta(context));
            root.put("settings", settings(context));
            root.put("text_report", textReport != null ? textReport : "");
        } catch (Throwable t) {
            AppLog.e(TAG, "组装 JSON 失败", t);
            try {
                root.put("error", String.valueOf(t));
                root.put("text_report", textReport != null ? textReport : "");
            } catch (Throwable ignored) {
                return "{\"error\":\"failed to build report\"}";
            }
        }
        try {
            return root.toString(2);
        } catch (Throwable t) {
            return root.toString();
        }
    }

    private static JSONObject settings(Context context) throws Exception {
        try {
            return com.kooo.evcam.settings.SettingsBackup.snapshot(context);
        } catch (Throwable t) {
            AppLog.w(TAG, "读不出设置: " + t);
            JSONObject error = new JSONObject();
            error.put("error", String.valueOf(t));
            return error;
        }
    }

    private static JSONObject meta(Context context) throws Exception {
        JSONObject meta = new JSONObject();
        meta.put("build_display_id", Build.DISPLAY);
        meta.put("android_release", Build.VERSION.RELEASE);
        meta.put("android_sdk", Build.VERSION.SDK_INT);
        meta.put("manufacturer", Build.MANUFACTURER);
        meta.put("model", Build.MODEL);
        meta.put("device", Build.DEVICE);
        try {
            PackageManager pm = context.getPackageManager();
            meta.put("app_version",
                    pm.getPackageInfo(context.getPackageName(), 0).versionName);
        } catch (Throwable t) {
            meta.put("app_version", "unknown");
        }
        return meta;
    }

}
