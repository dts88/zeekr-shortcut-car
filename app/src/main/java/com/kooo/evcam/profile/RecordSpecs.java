/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import android.content.Context;

import com.kooo.evcam.AppLog;

public final class RecordSpecs {

    private static final String TAG = "RecordSpecs";

    public static final int FPS_UNLIMITED = 0;

    public static final int DEFAULT_SEGMENT_MINUTES = 1;

    private RecordSpecs() {
    }

    public static StreamSpec forCameraKey(Context context, String cameraKey) {
        return forRole(context, ProfileSizes.roleForCameraKey(cameraKey));
    }

    public static boolean storedAsGrid(Context context, String cameraKey) {
        return CameraProfile.ROLE_COMPOSITE.equals(ProfileSizes.roleForCameraKey(cameraKey))
                && forCameraKey(context, cameraKey).grid;
    }

    public static StreamSpec forRole(Context context, String role) {
        if (context == null || role == null) {
            return defaults();
        }
        try {
            CameraProfile camera = effectiveProfile(context).camera(role);
            if (camera == null || camera.record == null) {
                return defaults();
            }
            return camera.record;
        } catch (Exception e) {
            AppLog.w(TAG, "读不到 " + role + " 的录制配置，用默认值: " + e);
            return defaults();
        }
    }

    public static java.util.Set<String> enabledCameraKeys(Context context) {
        if (context == null) {
            return new java.util.LinkedHashSet<>();
        }
        java.util.Set<String> effective = com.kooo.evcam.camera.CameraManagerHolder.getInstance().effectiveLanes();
        return effective != null ? effective : storedEnabledCameraKeys(context);
    }

    public static Profile effectiveProfile(Context context) {
        Profile effective = com.kooo.evcam.camera.CameraManagerHolder.getInstance().effectiveProfile();
        return effective != null ? effective : new ProfileStore(context).current();
    }

    public static java.util.Set<String> storedEnabledCameraKeys(Context context) {
        if (context == null) {
            return new java.util.LinkedHashSet<>();
        }
        try {
            return enabledCameraKeys(new ProfileStore(context).current());
        } catch (Exception e) {
            AppLog.w(TAG, "读不到配置里启用的相机: " + e);
            return new java.util.LinkedHashSet<>();
        }
    }

    public static String shownCameraKey(Context context) {
        java.util.Set<String> enabled = enabledCameraKeys(context);
        if (enabled.isEmpty() || enabled.contains(com.kooo.evcam.camera.CameraSlots.KEY_SURROUND)) {
            return com.kooo.evcam.camera.CameraSlots.KEY_SURROUND;
        }
        return com.kooo.evcam.camera.CameraSlots.openOrder(enabled).get(0);
    }

    public static java.util.Set<String> enabledCameraKeys(Profile profile) {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        for (CameraProfile camera : profile.cameras) {
            if (!camera.enabled) {
                continue;
            }
            String key = ProfileSizes.cameraKeyForRole(camera.role);
            if (key != null) {
                keys.add(key);
            }
        }
        return keys;
    }

    public static boolean anyGridEnabled(Context context) {
        if (context == null) {
            return true;
        }
        try {
            for (CameraProfile camera : effectiveProfile(context).cameras) {
                if (camera.enabled && camera.record != null && camera.record.grid) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            AppLog.w(TAG, "读不到配置里的排列，按四宫格处理: " + e);
            return true;
        }
    }

    public static StreamSpec defaults() {
        return StreamSpec.record(StreamSpec.RESOLUTION_AUTO, StreamSpec.FPS_UNLIMITED,
                "medium", "auto", DEFAULT_SEGMENT_MINUTES);
    }

    public static int cap(String fps, int hardwareMaxFps) {
        if (fps == null || fps.isEmpty() || StreamSpec.FPS_UNLIMITED.equals(fps)) {
            return FPS_UNLIMITED;
        }
        return explicit(fps, hardwareMaxFps);
    }

    public static int nominal(String fps, int hardwareMaxFps) {
        if (fps == null || fps.isEmpty() || StreamSpec.FPS_UNLIMITED.equals(fps)) {
            return Math.max(5, hardwareMaxFps);
        }
        return explicit(fps, hardwareMaxFps);
    }

    public static int limitedFps(int nominal, int darkFps) {
        return darkFps > 0 ? Math.min(nominal, darkFps) : nominal;
    }

    public static int limitedCap(int cap, int darkFps) {
        if (darkFps <= 0) {
            return cap;
        }
        return cap == FPS_UNLIMITED ? darkFps : Math.min(cap, darkFps);
    }

    private static int explicit(String fps, int hardwareMaxFps) {
        try {
            return Math.max(5, Math.min(hardwareMaxFps, Integer.parseInt(fps)));
        } catch (NumberFormatException e) {
            AppLog.w(TAG, "解不开的录制帧率「" + fps + "」，按硬件上限处理");
            return Math.max(5, hardwareMaxFps);
        }
    }

    public static int qualityLevel(String bitrate) {
        if (StreamSpec.BITRATE_VERY_LOW.equals(bitrate)) {
            return 0;
        }
        if (StreamSpec.BITRATE_LOW.equals(bitrate)) {
            return 1;
        }
        if (StreamSpec.BITRATE_HIGH.equals(bitrate)) {
            return 3;
        }
        return 2;
    }

    public static boolean forceH264(String codec) {
        return "h264".equals(codec);
    }

    public static long segmentMs(int minutes) {
        int safe = minutes > 0 ? minutes : DEFAULT_SEGMENT_MINUTES;
        return safe * 60L * 1000L;
    }
}
