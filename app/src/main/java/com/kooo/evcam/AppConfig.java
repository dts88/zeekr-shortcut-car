/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.camera.CameraNames;
import com.kooo.evcam.zeekr.FisheyeProjection;
import com.kooo.evcam.settings.SettingSpec;
import com.kooo.evcam.settings.LicensePlate;
import com.kooo.evcam.settings.SettingsRegistry;

public class AppConfig {
    private static final String TAG = "AppConfig";
    public static final String PREF_NAME = "app_config";
    
    private static final String KEY_FIRST_LAUNCH = "first_launch";
    private static final String KEY_LANGUAGE_CHOSEN = "language_chosen";
    private static final String KEY_RAIL_SIDE_CHOSEN = "rail_side_chosen";
    private static final String KEY_REDUCE_MOTION_RECORDING = "reduce_motion_recording";
    private static final String KEY_SCREEN_OFF_WAKE_MINUTES = "screen_off_wake_min";
    private static final String KEY_AUTO_START_ON_BOOT = "keep_alive_enabled";
    private static final String KEY_AUTO_START_ON_BOOT_LEGACY = "auto_start_on_boot";
    private static final String KEY_AUTO_START_RECORDING = "auto_start_recording";
    private static final String KEY_SCREEN_OFF_RECORDING = "screen_off_recording";
    private static final String KEY_SCREEN_OFF_KEEP_RECORDING = "screen_off_keep_recording";
    private static final String KEY_FOOTAGE_LOCK = "footage_lock";
    private static final String KEY_FOOTAGE_LOCK_FLASH = "footage_lock_flash";
    private static final String KEY_FOOTAGE_LOCK_HAZARD = "footage_lock_hazard";
    private static final String KEY_UI_LEFT_FOR_SCREEN_OFF = "ui_left_for_screen_off";
    private static final String KEY_FRONT_CABIN_IN_USE = "front_cabin_in_use";

    private static final String KEY_STORAGE_LOCATION = "storage_location";
    private static final String KEY_CUSTOM_SD_CARD_PATH = "custom_sd_card_path";
    private static final String KEY_LAST_DETECTED_SD_PATH = "last_detected_sd_path";
    
    public static final String STORAGE_INTERNAL = "internal";
    public static final String STORAGE_EXTERNAL_SD = "external_sd";
    
    private static final String KEY_FLOATING_WINDOW_ALPHA = "floating_window_alpha";
    
    private static final String KEY_VIDEO_STORAGE_LIMIT_GB = "video_storage_limit_gb";
    private static final String KEY_PHOTO_STORAGE_LIMIT_GB = "photo_storage_limit_gb";
    
    private static final String KEY_RECORDING_STATS_ENABLED = "recording_stats_enabled";


    private static final String KEY_REARVIEW_ENABLED = "rearview_enabled";
    private static final String KEY_REARVIEW_FISHEYE = "rearview_fisheye";
    private static final String KEY_PHOTO_FISHEYE = "photo_fisheye";
    private static final String KEY_RAW_FRAME_DUMP = "raw_frame_dump";
    private static final String KEY_FOOTAGE_AUDIO = "footage_audio";
    private static final String KEY_DRIVE_SOUND = "drive_sound";
    private static final String KEY_DRIVE_SOUND_STANDARD = "drive_sound_standard";
    private static final String KEY_AUTOMATION_PLACES = "automation_places";
    private static final String KEY_AUTOMATION_RULES = "automation_rules";
    private static final String KEY_GPU_FISHEYE_PREVIEW = "gpu_fisheye_preview";
    private static final String KEY_GPU_FISHEYE_VIDEO = "gpu_fisheye_video";
    private static final String KEY_PLAYBACK_READ_DURATIONS = "playback_read_durations";
    private static final String KEY_SPEED_LIMIT_ON_BUTTON = "speed_limit_on_button";
    private static final String KEY_CAMERA_HOLDER_SUSPECTS = "camera_holder_suspects";
    private static final String KEY_PHOTO_FISHEYE_FOV = "photo_fisheye_fov";
    private static final String KEY_REARVIEW_FOV = "rearview_fov";
    private static final String KEY_REARVIEW_WIDTH = "rearview_width";
    private static final String KEY_REARVIEW_HEIGHT = "rearview_height";
    private static final String KEY_REARVIEW_PAN = "rearview_pan";
    private static final String KEY_REARVIEW_LANE = "rearview_lane";
    private static final String KEY_REARVIEW_FRONT_REAR_LEGACY = "rearview_front_rear";
    private static final String KEY_REARVIEW_GUIDE_SEEN = "rearview_guide_seen";
    private static final String KEY_UPDATE_BETA = "update_include_beta";
    private static final String KEY_UPDATE_ALPHA = "update_include_alpha";
    private static final String KEY_REARVIEW_X = "rearview_x";
    private static final String KEY_SIDE_VIEW_ENABLED = "side_view_enabled";
    private static final String KEY_SIDE_VIEW_MIN_SPEED = "side_view_min_speed";
    private static final String KEY_SIDE_VIEW_BACK = "side_view_back";
    private static final String KEY_SIDE_VIEW_UP = "side_view_up";
    private static final String KEY_SIDE_VIEW_FOV = "side_view_fov";
    private static final String KEY_SIDE_VIEW_BLIND_SPOT_OLD = "side_view_blind_spot";
    private static final String KEY_SIDE_VIEW_DOOR_WARNING_OLD = "side_view_door_warning";
    private static final String KEY_SIDE_VIEW_PLACE_HEIGHT = "side_view_place_height";
    private static final String KEY_SIDE_VIEW_PLACE_EDGE = "side_view_place_edge";
    private static final String KEY_SIDE_VIEW_PLACE_TOP = "side_view_place_top";
    private static final String KEY_HUD_MIRROR = "side_view_hud_mirror";
    private static final String KEY_HUD_HEIGHT = "side_view_hud_height";
    private static final String KEY_HUD_SHAPE = "side_view_hud_shape";
    private static final String KEY_HUD_EDGE = "side_view_hud_edge";
    private static final String KEY_HUD_VERTICAL = "side_view_hud_vertical";
    private static final String KEY_HUD_OPACITY = "side_view_hud_opacity";
    private static final String KEY_HUD_CONTRAST = "side_view_hud_contrast";
    private static final String KEY_HUD_CONTRAST_NIGHT = "side_view_hud_contrast_night";
    private static final String KEY_HUD_NIGHT = "side_view_hud_night";
    private static final String KEY_HUD_FADE = "side_view_hud_fade";
    private static final String KEY_REARVIEW_Y = "rearview_y";

    private static final String KEY_TIMESTAMP_WATERMARK_ENABLED = "timestamp_watermark_enabled";
    private static final String KEY_PHOTO_VIA_JPEG = "photo_via_jpeg";
    private static final String KEY_INFO_BAR = "info_bar_enabled";
    private static final String KEY_VEHICLE_STATUS = "vehicle_status_panel";
    private static final String KEY_INFO_BAR_ITEMS = "info_bar_items";
    private static final String KEY_FORCE_H264_ENCODING = "force_h264_encoding";
    private static final String KEY_LICENSE_PLATE = "license_plate";
    private static final String KEY_LICENSE_PLATE_ENABLED = "license_plate_enabled";

    private static final String KEY_IMAGE_ADJUST_ENABLED = "image_adjust_enabled";
    private static final String KEY_EXPOSURE_COMPENSATION = "exposure_compensation";
    private static final String KEY_AWB_MODE = "awb_mode";
    private static final String KEY_TONEMAP_MODE = "tonemap_mode";
    private static final String KEY_EDGE_MODE = "edge_mode";
    private static final String KEY_NOISE_REDUCTION_MODE = "noise_reduction_mode";
    private static final String KEY_EFFECT_MODE = "effect_mode";
    
    public static final int AWB_MODE_DEFAULT = -1;
    public static final int AWB_MODE_AUTO = 1;
    public static final int AWB_MODE_INCANDESCENT = 2;
    public static final int AWB_MODE_FLUORESCENT = 3;
    public static final int AWB_MODE_WARM_FLUORESCENT = 4;
    public static final int AWB_MODE_DAYLIGHT = 5;
    public static final int AWB_MODE_CLOUDY_DAYLIGHT = 6;
    public static final int AWB_MODE_TWILIGHT = 7;
    public static final int AWB_MODE_SHADE = 8;
    
    public static final int TONEMAP_MODE_DEFAULT = -1;
    public static final int TONEMAP_MODE_CONTRAST_CURVE = 0;
    public static final int TONEMAP_MODE_FAST = 1;
    public static final int TONEMAP_MODE_HIGH_QUALITY = 2;
    
    public static final int EDGE_MODE_DEFAULT = -1;
    public static final int EDGE_MODE_OFF = 0;
    public static final int EDGE_MODE_FAST = 1;
    public static final int EDGE_MODE_HIGH_QUALITY = 2;
    
    public static final int NOISE_REDUCTION_DEFAULT = -1;
    public static final int NOISE_REDUCTION_OFF = 0;
    public static final int NOISE_REDUCTION_FAST = 1;
    public static final int NOISE_REDUCTION_HIGH_QUALITY = 2;
    
    public static final int EFFECT_MODE_DEFAULT = -1;
    public static final int EFFECT_MODE_OFF = 0;
    public static final int EFFECT_MODE_MONO = 1;
    public static final int EFFECT_MODE_NEGATIVE = 2;
    public static final int EFFECT_MODE_SOLARIZE = 3;
    public static final int EFFECT_MODE_SEPIA = 4;
    public static final int EFFECT_MODE_AQUA = 6;

    public static final int FLOATING_ALPHA_DEFAULT = 95;

    public static final float DEFAULT_FLOATING_RIGHT_MARGIN_DP = 120.67f;
    public static final float DEFAULT_FLOATING_TOP_MARGIN_DP = 19.33f;

    public static int defaultFloatingX(int screenWidth, int buttonSizePx, float density) {
        return screenWidth - buttonSizePx - Math.round(DEFAULT_FLOATING_RIGHT_MARGIN_DP * density);
    }

    public static int defaultFloatingY(float density) {
        return Math.round(DEFAULT_FLOATING_TOP_MARGIN_DP * density);
    }
    
    public static final String RECORDING_MODE_MEDIA_RECORDER = "media_recorder";
    public static final String RECORDING_MODE_CODEC = "codec";
    
    public static final String BITRATE_LOW = "low";
    public static final String BITRATE_MEDIUM = "medium";
    public static final String BITRATE_HIGH = "high";
    
    private static final String KEY_CAMERA_OVERRIDE_PREFIX = "zeekr_camera_override_";
    private static final String KEY_SLOT_MAP_PREFIX = "slot_map_";


    
    private final SharedPreferences prefs;
    private final Context context;

    public AppConfig(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        com.kooo.evcam.settings.DeveloperMode.init(this.context);
        repairInvalidSettings();
    }
    
    public boolean isFirstLaunch() {
        return prefs.getBoolean(KEY_FIRST_LAUNCH, true);
    }
    
    public boolean needsSetup() {
        return isFirstLaunch() || !isLanguageChosen() || !isRailSideChosen();
    }

    public void setSetupDone() {
        prefs.edit().putBoolean(KEY_FIRST_LAUNCH, false).putBoolean(KEY_LANGUAGE_CHOSEN, true)
                .putBoolean(KEY_RAIL_SIDE_CHOSEN, true).apply();
    }


    public void setAutoStartOnBoot(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_START_ON_BOOT, enabled)
                .remove(KEY_AUTO_START_ON_BOOT_LEGACY).apply();
        AppLog.d(TAG, "开机自启动: " + (enabled ? "开" : "关"));
    }

    public static final int DEFAULT_SCREEN_OFF_WAKE_MINUTES = 60;

    public int getScreenOffWakeMinutes() {
        int minutes = readInt(KEY_SCREEN_OFF_WAKE_MINUTES, DEFAULT_SCREEN_OFF_WAKE_MINUTES);
        return minutes > 0 ? minutes : DEFAULT_SCREEN_OFF_WAKE_MINUTES;
    }

    public void setScreenOffWakeMinutes(int minutes) {
        prefs.edit().putInt(KEY_SCREEN_OFF_WAKE_MINUTES, Math.max(1, minutes)).apply();
    }

    public boolean isAutoStartOnBoot() {
        mergeAutoStartSwitches();
        return prefs.getBoolean(KEY_AUTO_START_ON_BOOT, true);
    }

    private void mergeAutoStartSwitches() {
        if (!prefs.contains(KEY_AUTO_START_ON_BOOT_LEGACY)) {
            return;
        }
        boolean on = prefs.getBoolean(KEY_AUTO_START_ON_BOOT, true)
                || prefs.getBoolean(KEY_AUTO_START_ON_BOOT_LEGACY, false);
        prefs.edit().putBoolean(KEY_AUTO_START_ON_BOOT, on)
                .remove(KEY_AUTO_START_ON_BOOT_LEGACY).apply();
        AppLog.i(TAG, "开机自启动：「保持后台运行」并入，合并结果 " + (on ? "开" : "关"));
    }
    
    public void setAutoStartRecording(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_START_RECORDING, enabled).apply();
        AppLog.d(TAG, "启动自动录制设置: " + (enabled ? "启用" : "禁用"));
    }
    
    public boolean isAutoStartRecording() {
        return prefs.getBoolean(KEY_AUTO_START_RECORDING, false);
    }
    
    public void setScreenOffRecordingEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SCREEN_OFF_RECORDING, enabled).apply();
        AppLog.d(TAG, "息屏录制设置: " + (enabled ? "启用" : "禁用"));
    }
    
    public void setUiLeftForScreenOff(boolean value) {
        if (prefs.getBoolean(KEY_UI_LEFT_FOR_SCREEN_OFF, false) == value) {
            return;
        }
        prefs.edit().putBoolean(KEY_UI_LEFT_FOR_SCREEN_OFF, value).commit();
    }

    public boolean didUiLeaveForScreenOff() {
        return prefs.getBoolean(KEY_UI_LEFT_FOR_SCREEN_OFF, false);
    }

    public String getFrontCabinInUse() {
        return prefs.getString(KEY_FRONT_CABIN_IN_USE, null);
    }

    public void setFrontCabinInUse(String profileId) {
        if (java.util.Objects.equals(getFrontCabinInUse(), profileId)) {
            return;
        }
        if (profileId == null) {
            prefs.edit().remove(KEY_FRONT_CABIN_IN_USE).commit();
        } else {
            prefs.edit().putString(KEY_FRONT_CABIN_IN_USE, profileId).commit();
        }
    }

    public boolean isScreenOffRecordingStoredOn() {
        return prefs.getBoolean(KEY_SCREEN_OFF_RECORDING, false);
    }

    public boolean isScreenOffKeepRecording() {
        return prefs.getBoolean(KEY_SCREEN_OFF_KEEP_RECORDING, true);
    }

    public void setScreenOffKeepRecording(boolean enabled) {
        prefs.edit().putBoolean(KEY_SCREEN_OFF_KEEP_RECORDING, enabled).apply();
    }

    public static final String SCREEN_OFF_FPS_FOLLOW = "follow";

    public String getScreenOffFpsChoice() {
        return readEnum(SettingsRegistry.SCREEN_OFF_FPS);
    }

    public void setScreenOffFpsChoice(String value) {
        writeEnum(SettingsRegistry.SCREEN_OFF_FPS, value);
    }

    public int getScreenOffFps() {
        String value = getScreenOffFpsChoice();
        return SCREEN_OFF_FPS_FOLLOW.equals(value) ? 0 : Integer.parseInt(value);
    }

    public boolean isFootageLockEnabled() {
        return prefs.getBoolean(KEY_FOOTAGE_LOCK, true);
    }

    public void setFootageLockEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_FOOTAGE_LOCK, enabled).apply();
    }

    public boolean isFlashLockEnabled() {
        return prefs.getBoolean(KEY_FOOTAGE_LOCK_FLASH, false);
    }

    public void setFlashLockEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_FOOTAGE_LOCK_FLASH, enabled).apply();
    }

    public boolean isHazardLockEnabled() {
        return prefs.getBoolean(KEY_FOOTAGE_LOCK_HAZARD, false);
    }

    public void setHazardLockEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_FOOTAGE_LOCK_HAZARD, enabled).apply();
    }

    public boolean isScreenOffRecordingEnabled() {
        return false;
    }

    public void setRecordingMode(String mode) {
        writeEnum(SettingsRegistry.RECORDING_MODE, mode);
        AppLog.d(TAG, "录制模式设置: " + mode);
    }
    
    public String getRecordingMode() {
        return readEnum(SettingsRegistry.RECORDING_MODE);
    }
    
    public boolean shouldUseCodecRecording() {
        String mode = getRecordingMode();
        boolean grid = com.kooo.evcam.profile.RecordSpecs.anyGridEnabled(context);
        boolean darkFps = isScreenOffKeepRecording() && getScreenOffFps() > 0;
        if (grid || isInfoBarEnabled() || darkFps) {
            if (RECORDING_MODE_MEDIA_RECORDER.equals(mode)) {
                AppLog.i(TAG, (grid ? "已选四宫格录制" : isInfoBarEnabled() ? "开着行驶信息条" : "选了熄屏后的帧率")
                        + "，忽略 MediaRecorder 模式设置，改用 MediaCodec");
            }
            return true;
        }
        if (RECORDING_MODE_CODEC.equals(mode)) {
            return true;
        } else if (RECORDING_MODE_MEDIA_RECORDER.equals(mode)) {
            return false;
        } else {
            return true;
        }
    }
    

    public static int calculateBitrate(int width, int height, int frameRate) {
        long bitrate = (long) width * height * frameRate / 10;
        return (int) bitrate;
    }
    
    public static int actualBitrate(String level, int width, int height, int frameRate) {
        int baseBitrate = calculateBitrate(width, height, frameRate);
        switch (level == null ? "" : level) {
            case BITRATE_LOW:
                return roundToHalfMbps(baseBitrate / 2);
            case BITRATE_HIGH:
                return roundToHalfMbps(baseBitrate * 3 / 2);
            case BITRATE_MEDIUM:
            default:
                return roundToHalfMbps(baseBitrate);
        }
    }
    
    private static int roundToHalfMbps(int bitrate) {
        int halfMbps = 500000;
        int rounded = ((bitrate + halfMbps / 2) / halfMbps) * halfMbps;
        return Math.max(halfMbps, Math.min(rounded, 20000000));
    }
    
    

    public static final int RECORDER_MAX_FPS = 25;

    public void setCameraOverride(String slot, String cameraId) {
        String key = KEY_CAMERA_OVERRIDE_PREFIX + slot;
        if (cameraId == null || cameraId.trim().isEmpty()) {
            prefs.edit().remove(key).apply();
        } else {
            prefs.edit().putString(key, cameraId).apply();
        }
        AppLog.d(TAG, "相机映射覆盖 " + slot + " = " + cameraId);
    }

    public String getCameraOverride(String slot) {
        String value = readString(KEY_CAMERA_OVERRIDE_PREFIX + slot, null);
        return (value == null || value.trim().isEmpty()) ? null : value;
    }

    public boolean hasCameraOverride() {
        for (String slot : CAMERA_OVERRIDE_SLOTS) {
            if (getCameraOverride(slot) != null) {
                return true;
            }
        }
        return false;
    }

    public void clearCameraOverrides() {
        SharedPreferences.Editor editor = prefs.edit();
        for (String slot : CAMERA_OVERRIDE_SLOTS) {
            editor.remove(KEY_CAMERA_OVERRIDE_PREFIX + slot);
        }
        editor.apply();
        AppLog.i(TAG, "相机映射已全部恢复自动");
    }

    public String getStoredSlotMap(String carModel) {
        return prefs.getString(KEY_SLOT_MAP_PREFIX + carModel, null);
    }

    public void setStoredSlotMap(String carModel, String encoded) {
        prefs.edit().putString(KEY_SLOT_MAP_PREFIX + carModel, encoded).apply();
    }


    private static final String[] CAMERA_OVERRIDE_SLOTS = {"front", "back", "left"};

    private static final java.util.Set<String> DEVELOPER_KEYS = developerKeys();

    private static java.util.Set<String> developerKeys() {
        java.util.Set<String> keys = new java.util.HashSet<>(java.util.Arrays.asList(
                SettingsRegistry.RECORDING_MODE.key,
                KEY_FORCE_H264_ENCODING,
                KEY_SCREEN_OFF_RECORDING,
                KEY_SCREEN_OFF_WAKE_MINUTES,
                KEY_IMAGE_ADJUST_ENABLED,
                KEY_RAW_FRAME_DUMP,
                KEY_GPU_FISHEYE_PREVIEW,
                KEY_GPU_FISHEYE_VIDEO,
                KEY_PLAYBACK_READ_DURATIONS,
                KEY_CAMERA_HOLDER_SUSPECTS,
                KEY_PHOTO_VIA_JPEG,
                KEY_STORAGE_LOCATION,
                KEY_SIDE_VIEW_BACK,
                KEY_SIDE_VIEW_UP,
                KEY_SIDE_VIEW_FOV,
                KEY_VEHICLE_STATUS,
                SettingsRegistry.FOOTAGE_AUDIO_SOURCE.key,
                SettingsRegistry.DRIVE_SOUND_EXTERIOR_ROUTE.key));
        for (String slot : CAMERA_OVERRIDE_SLOTS) {
            keys.add(KEY_CAMERA_OVERRIDE_PREFIX + slot);
        }
        return java.util.Collections.unmodifiableSet(keys);
    }

    static boolean readsAsUnset(String key, boolean developerUnlocked) {
        return !developerUnlocked && DEVELOPER_KEYS.contains(key);
    }

    private static boolean readsAsUnset(String key) {
        return readsAsUnset(key, com.kooo.evcam.settings.DeveloperMode.isUnlocked());
    }

    private static final java.util.Set<String> RUNTIME_KEYS = runtimeKeys();

    private static java.util.Set<String> runtimeKeys() {
        return java.util.Collections.unmodifiableSet(new java.util.HashSet<>(java.util.Arrays.asList(
                KEY_FIRST_LAUNCH,
                KEY_LANGUAGE_CHOSEN,
                KEY_RAIL_SIDE_CHOSEN,
                KEY_UI_LEFT_FOR_SCREEN_OFF,
                KEY_FRONT_CABIN_IN_USE,
                KEY_LAST_DETECTED_SD_PATH,
                KEY_REARVIEW_GUIDE_SEEN,
                KEY_PHOTO_VIA_JPEG_RESET)));
    }

    private static final String[] RETIRED_KEYS = {"cabins_one_shot_revert_pending", "watermark_spec_enabled",
            "relay_write_enabled", "regroup_note_seen"};

    public void forgetRetiredKeys() {
        SharedPreferences.Editor editor = null;
        for (String key : RETIRED_KEYS) {
            if (prefs.contains(key)) {
                editor = editor == null ? prefs.edit() : editor;
                editor.remove(key);
            }
        }
        if (editor != null) {
            editor.apply();
        }
    }

    public static boolean isRuntimeState(String key) {
        return key == null || RUNTIME_KEYS.contains(key) || key.startsWith(KEY_SLOT_MAP_PREFIX);
    }

    private boolean readBoolean(String key, boolean defaultValue) {
        return readsAsUnset(key) ? defaultValue : prefs.getBoolean(key, defaultValue);
    }

    private int readInt(String key, int defaultValue) {
        return readsAsUnset(key) ? defaultValue : prefs.getInt(key, defaultValue);
    }

    private String readString(String key, String defaultValue) {
        return readsAsUnset(key) ? defaultValue : prefs.getString(key, defaultValue);
    }


    private static volatile boolean settingsRepaired = false;

    private void repairInvalidSettings() {
        if (settingsRepaired) {
            return;
        }
        settingsRepaired = true;

        for (SettingSpec spec : SettingsRegistry.ALL) {
            repairEnum(spec);
        }
        resetPhotoViaJpegOnce();
        migrateSideViewAddOnsOnce();
    }

    private void migrateSideViewAddOnsOnce() {
        if (!prefs.contains(KEY_SIDE_VIEW_BLIND_SPOT_OLD) && !prefs.contains(KEY_SIDE_VIEW_DOOR_WARNING_OLD)) {
            return;
        }
        boolean blindSpot = prefs.getBoolean(KEY_SIDE_VIEW_BLIND_SPOT_OLD, false);
        SharedPreferences.Editor editor = prefs.edit()
                .remove(KEY_SIDE_VIEW_BLIND_SPOT_OLD)
                .remove(KEY_SIDE_VIEW_DOOR_WARNING_OLD);
        if (!prefs.contains(SettingsRegistry.SIDE_VIEW_MODE.key)) {
            String mode = com.kooo.evcam.zeekr.SideViewDecision.Mode.fromAddOns(blindSpot).value;
            editor.putString(SettingsRegistry.SIDE_VIEW_MODE.key, mode);
            AppLog.i(TAG, "盲区画面：两个附加项换成情境 " + mode + "（盲区提醒" + (blindSpot ? "开" : "关") + "）");
        }
        editor.apply();
    }

    private static final String KEY_PHOTO_VIA_JPEG_RESET = "photo_via_jpeg_reset_2_10_12";

    private void resetPhotoViaJpegOnce() {
        if (prefs.getBoolean(KEY_PHOTO_VIA_JPEG_RESET, false)) {
            return;
        }
        boolean wasOn = prefs.getBoolean(KEY_PHOTO_VIA_JPEG, true);
        prefs.edit().putBoolean(KEY_PHOTO_VIA_JPEG, true).putBoolean(KEY_PHOTO_VIA_JPEG_RESET, true).apply();
        if (!wasOn) {
            AppLog.i(TAG, "拍照使用 JPEG 输出：以前关着，2.10.12 起一律开（只有开发者能关），已改回开");
        }
    }

    private void repairEnum(SettingSpec spec) {
        if (!prefs.contains(spec.key)) {
            return;
        }
        String current = prefs.getString(spec.key, null);
        if (spec.isValid(current)) {
            return;
        }
        AppLog.w(TAG, spec.label + " 的存值「" + current + "」不在合法取值内，已修回默认「"
                + spec.defaultValue + "」");
        prefs.edit().putString(spec.key, spec.defaultValue).apply();
    }

    private String readEnum(SettingSpec spec) {
        return spec.offeredTo(com.kooo.evcam.settings.DeveloperMode.isUnlocked())
                .sanitize(readString(spec.key, spec.defaultValue));
    }

    private void writeEnum(SettingSpec spec, String value) {
        if (!spec.isValid(value)) {
            AppLog.w(TAG, "拒绝把不合法的值「" + value + "」写入 " + spec.label);
            return;
        }
        prefs.edit().putString(spec.key, value).apply();
    }

    public static final int REARVIEW_DEFAULT_WIDTH = 900;
    public static final int REARVIEW_DEFAULT_HEIGHT = 340;
    public static final int REARVIEW_MIN_SIZE = 120;
    private static final String KEY_REARVIEW_BUTTON_MODE = "rearview_button_mode";
    private static final String KEY_REARVIEW_CAMERA_LABEL = "rearview_camera_label";

    public boolean isRearViewCameraLabelEnabled() {
        return prefs.getBoolean(KEY_REARVIEW_CAMERA_LABEL, true);
    }

    public void setRearViewCameraLabelEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_REARVIEW_CAMERA_LABEL, enabled).apply();
    }

    public boolean isRearViewEnabled() {
        return prefs.getBoolean(KEY_REARVIEW_ENABLED, false);
    }

    public void setRearViewEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_REARVIEW_ENABLED, enabled).apply();
        AppLog.d(TAG, "超级镜子: " + (enabled ? "开" : "关"));
    }

    public int getRearViewWidth(int screenWidth) {
        return clampRearViewSize(
                prefs.getInt(KEY_REARVIEW_WIDTH, REARVIEW_DEFAULT_WIDTH), screenWidth);
    }

    public int getRearViewHeight(int screenHeight) {
        return clampRearViewSize(
                prefs.getInt(KEY_REARVIEW_HEIGHT, REARVIEW_DEFAULT_HEIGHT), screenHeight);
    }

    public void setRearViewSize(int widthPx, int heightPx, int screenWidth, int screenHeight) {
        prefs.edit()
                .putInt(KEY_REARVIEW_WIDTH, clampRearViewSize(widthPx, screenWidth))
                .putInt(KEY_REARVIEW_HEIGHT, clampRearViewSize(heightPx, screenHeight))
                .apply();
    }

    public boolean isRearViewFisheyeCorrection() {
        return prefs.getBoolean(KEY_REARVIEW_FISHEYE, false);
    }

    public void setRearViewFisheyeCorrection(boolean on) {
        prefs.edit().putBoolean(KEY_REARVIEW_FISHEYE, on).apply();
    }

    public boolean isFisheyeCorrection() {
        return prefs.getBoolean(KEY_PHOTO_FISHEYE, false);
    }

    public void setFisheyeCorrection(boolean on) {
        prefs.edit().putBoolean(KEY_PHOTO_FISHEYE, on).apply();
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onFisheyeChanged(Runnable action) {
        return onChanged(action, KEY_PHOTO_FISHEYE, KEY_PHOTO_FISHEYE_FOV,
                SettingsRegistry.FISHEYE_PROJECTION.key);
    }

    public void removeFisheyeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        removeChangeListener(listener);
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onVehicleStatusChanged(Runnable action) {
        return onChanged(action, KEY_VEHICLE_STATUS);
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onScreenOffPlanChanged(Runnable action) {
        return onChanged(action, KEY_SCREEN_OFF_RECORDING, KEY_SCREEN_OFF_KEEP_RECORDING, KEY_AUTO_START_RECORDING);
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onQuickSwitchesChanged(Runnable action) {
        return onChanged(action, KEY_REARVIEW_ENABLED, SettingsRegistry.REARVIEW_VIEWS.key, KEY_SIDE_VIEW_ENABLED,
                SettingsRegistry.SIDE_VIEW_MODE.key, KEY_DRIVE_SOUND, KEY_PHOTO_FISHEYE);
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onChanged(Runnable action, String... keys) {
        java.util.List<String> watched = java.util.Arrays.asList(keys);
        SharedPreferences.OnSharedPreferenceChangeListener listener = (changed, key) -> {
            if (watched.contains(key)) {
                action.run();
            }
        };
        prefs.registerOnSharedPreferenceChangeListener(listener);
        return listener;
    }

    public void removeChangeListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        if (listener != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(listener);
        }
    }

    public boolean isRawFrameDumpEnabled() {
        return readBoolean(KEY_RAW_FRAME_DUMP, false);
    }

    public void setRawFrameDumpEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_RAW_FRAME_DUMP, on).apply();
    }

    public static final String FOOTAGE_AUDIO_RAW = "raw";
    public static final String FOOTAGE_AUDIO_CALL = "call";

    public boolean isFootageAudioEnabled() {
        return readBoolean(KEY_FOOTAGE_AUDIO, true);
    }

    public void setFootageAudioEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_FOOTAGE_AUDIO, on).apply();
    }

    public String getFootageAudioSource() {
        return readEnum(SettingsRegistry.FOOTAGE_AUDIO_SOURCE);
    }

    public void setFootageAudioSource(String source) {
        writeEnum(SettingsRegistry.FOOTAGE_AUDIO_SOURCE, source);
    }

    public static final String DRIVE_SOUND_RPM_CONTINUOUS = "continuous";
    public static final String DRIVE_SOUND_RPM_SHIFTS = "shifts";
    public static final String DRIVE_SOUND_GEARBOX_AUTO8 = "auto8";
    public static final String DRIVE_SOUND_GEARBOX_MANUAL6 = "manual6";
    public static final String DRIVE_SOUND_STYLE_AMERICAN = "american";
    public static final String DRIVE_SOUND_STYLE_PROTOTYPE = "prototype";
    public static final String DRIVE_SOUND_STYLE_JET = "jet";
    public static final String DRIVE_SOUND_STYLE_JET_OLD = "jet_old";
    public static final String DRIVE_SOUND_STYLE_TURBO4 = "turbo4";
    public static final String DRIVE_SOUND_STYLE_ELECTRIC = "electric";
    public static final String DRIVE_SOUND_VIEW_OUTSIDE = "outside";
    public static final String DRIVE_SOUND_VIEW_CABIN = "cabin";
    public static final String DRIVE_SOUND_OUTPUT_CABIN = "cabin";
    public static final String DRIVE_SOUND_OUTPUT_OUTSIDE = "outside";
    public static final String DRIVE_SOUND_OUTPUT_BOTH = "both";
    public static final String DRIVE_SOUND_ROUTE_NOTIFY = "bus12";
    public static final String DRIVE_SOUND_ROUTE_PLAYBACK = "bus11";

    public boolean isDriveSoundEnabled() {
        return readBoolean(KEY_DRIVE_SOUND, false);
    }

    public void setDriveSoundEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_DRIVE_SOUND, on).apply();
    }

    public boolean isDriveSoundStandardEnabled() {
        return readBoolean(KEY_DRIVE_SOUND_STANDARD, false);
    }

    public void setDriveSoundStandardEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_DRIVE_SOUND_STANDARD, on).apply();
    }

    public String getDriveSoundVolume() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_VOLUME);
    }

    public void setDriveSoundVolume(String db) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_VOLUME, db);
    }

    public String getDriveSoundRpm() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_RPM);
    }

    public void setDriveSoundRpm(String mode) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_RPM, mode);
    }

    public String getDriveSoundGearbox() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_GEARBOX);
    }

    public void setDriveSoundGearbox(String gearbox) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_GEARBOX, gearbox);
    }

    public String getDriveSoundStyle() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_STYLE);
    }

    public void setDriveSoundStyle(String style) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_STYLE, style);
    }

    public String getDriveSoundView() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_VIEW);
    }

    public void setDriveSoundView(String view) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_VIEW, view);
    }

    public String getDriveSoundOutput() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_OUTPUT);
    }

    public void setDriveSoundOutput(String output) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_OUTPUT, output);
    }

    public String getDriveSoundExteriorRoute() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_EXTERIOR_ROUTE);
    }

    public void setDriveSoundExteriorRoute(String route) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_EXTERIOR_ROUTE, route);
    }

    public String getDriveSoundExteriorVolume() {
        return readEnum(SettingsRegistry.DRIVE_SOUND_EXTERIOR_VOLUME);
    }

    public void setDriveSoundExteriorVolume(String db) {
        writeEnum(SettingsRegistry.DRIVE_SOUND_EXTERIOR_VOLUME, db);
    }

    public String getAutomationRules() {
        return prefs.getString(KEY_AUTOMATION_RULES, "");
    }

    public void setAutomationRules(String json) {
        prefs.edit().putString(KEY_AUTOMATION_RULES, json == null ? "" : json).apply();
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onAutomationRulesChanged(Runnable action) {
        return onChanged(action, KEY_AUTOMATION_RULES);
    }

    public String getAutomationPlaces() {
        return prefs.getString(KEY_AUTOMATION_PLACES, "");
    }

    public void setAutomationPlaces(String json) {
        prefs.edit().putString(KEY_AUTOMATION_PLACES, json == null ? "" : json).apply();
    }

    public void setAutomationPlacesAndRules(String places, String rules) {
        prefs.edit().putString(KEY_AUTOMATION_PLACES, places == null ? "" : places)
                .putString(KEY_AUTOMATION_RULES, rules == null ? "" : rules).apply();
    }

    public SharedPreferences.OnSharedPreferenceChangeListener onAutomationPlacesChanged(Runnable action) {
        return onChanged(action, KEY_AUTOMATION_PLACES);
    }

    public boolean isGpuFisheyePreview() {
        return readBoolean(KEY_GPU_FISHEYE_PREVIEW, false);
    }

    public void setGpuFisheyePreview(boolean on) {
        prefs.edit().putBoolean(KEY_GPU_FISHEYE_PREVIEW, on).apply();
    }

    public boolean isGpuFisheyeVideo() {
        return readBoolean(KEY_GPU_FISHEYE_VIDEO, false);
    }

    public void setGpuFisheyeVideo(boolean on) {
        prefs.edit().putBoolean(KEY_GPU_FISHEYE_VIDEO, on).apply();
    }

    public boolean isPlaybackReadDurations() {
        return readBoolean(KEY_PLAYBACK_READ_DURATIONS, false);
    }

    public void setPlaybackReadDurations(boolean on) {
        prefs.edit().putBoolean(KEY_PLAYBACK_READ_DURATIONS, on).apply();
    }

    public boolean isSpeedLimitOnButton() {
        return readBoolean(KEY_SPEED_LIMIT_ON_BUTTON, false);
    }

    public void setSpeedLimitOnButton(boolean on) {
        prefs.edit().putBoolean(KEY_SPEED_LIMIT_ON_BUTTON, on).apply();
    }

    public int getClusterLimitSize() {
        return Integer.parseInt(getClusterLimitSizeValue());
    }

    public String getClusterLimitSizeValue() {
        return readEnum(SettingsRegistry.CLUSTER_LIMIT_SIZE);
    }

    public void setClusterLimitSize(String value) {
        writeEnum(SettingsRegistry.CLUSTER_LIMIT_SIZE, value);
    }

    public boolean isCameraHolderSuspectsEnabled() {
        return readBoolean(KEY_CAMERA_HOLDER_SUSPECTS, false);
    }

    public void setCameraHolderSuspectsEnabled(boolean on) {
        prefs.edit().putBoolean(KEY_CAMERA_HOLDER_SUSPECTS, on).apply();
    }

    public String getFisheyeProjection() {
        return readEnum(SettingsRegistry.FISHEYE_PROJECTION);
    }

    public void setFisheyeProjection(String projection) {
        writeEnum(SettingsRegistry.FISHEYE_PROJECTION, projection);
    }

    public float getFisheyeFov() {
        return FisheyeProjection.clampFov(
                prefs.getFloat(KEY_PHOTO_FISHEYE_FOV, FisheyeProjection.PHOTO_FOV_DEGREES),
                getFisheyeProjection());
    }

    public void setFisheyeFov(float degrees) {
        prefs.edit().putFloat(KEY_PHOTO_FISHEYE_FOV,
                FisheyeProjection.clampFov(degrees, getFisheyeProjection())).apply();
    }


    public float getRearViewFov() {
        return FisheyeProjection.clampFov(
                prefs.getFloat(KEY_REARVIEW_FOV, FisheyeProjection.DEFAULT_FOV_DEGREES),
                getFisheyeProjection());
    }

    public void setRearViewFov(float degrees) {
        prefs.edit().putFloat(KEY_REARVIEW_FOV,
                FisheyeProjection.clampFov(degrees, getFisheyeProjection())).apply();
    }

    public static int clampRearViewSize(int px, int screenLimit) {
        int max = Math.max(REARVIEW_MIN_SIZE, screenLimit);
        return Math.max(REARVIEW_MIN_SIZE, Math.min(max, px));
    }

    public float getRearViewPan() {
        return com.kooo.evcam.zeekr.RearViewGeometry.clampPan(
                prefs.getFloat(KEY_REARVIEW_PAN, com.kooo.evcam.zeekr.RearViewGeometry.DEFAULT_PAN));
    }

    public int getRearViewLane() {
        int lane = prefs.getInt(KEY_REARVIEW_LANE, com.kooo.evcam.zeekr.LaneCycle.REAR);
        return com.kooo.evcam.zeekr.LaneCycle.isOnRing(lane, getRearViewViews())
                ? lane : com.kooo.evcam.zeekr.LaneCycle.REAR;
    }

    public void setRearViewLane(int lane) {
        prefs.edit().putInt(KEY_REARVIEW_LANE, lane).apply();
    }

    public boolean isRearViewButtonMode() {
        return prefs.getBoolean(KEY_REARVIEW_BUTTON_MODE, false);
    }

    public void setRearViewButtonMode(boolean on) {
        prefs.edit().putBoolean(KEY_REARVIEW_BUTTON_MODE, on).apply();
    }

    public com.kooo.evcam.zeekr.MirrorViews getRearViewViews() {
        String key = SettingsRegistry.REARVIEW_VIEWS.key;
        if (!prefs.contains(key) && prefs.contains(KEY_REARVIEW_FRONT_REAR_LEGACY)) {
            boolean frontRear = prefs.getBoolean(KEY_REARVIEW_FRONT_REAR_LEGACY, false);
            com.kooo.evcam.zeekr.MirrorViews views = frontRear
                    ? com.kooo.evcam.zeekr.MirrorViews.FRONT_REAR : com.kooo.evcam.zeekr.MirrorViews.FOUR;
            prefs.edit().remove(KEY_REARVIEW_FRONT_REAR_LEGACY).putString(key, views.key).apply();
            return views;
        }
        return com.kooo.evcam.zeekr.MirrorViews.fromKey(readEnum(SettingsRegistry.REARVIEW_VIEWS));
    }

    public void setRearViewViews(com.kooo.evcam.zeekr.MirrorViews views) {
        writeEnum(SettingsRegistry.REARVIEW_VIEWS, views.key);
        prefs.edit().remove(KEY_REARVIEW_FRONT_REAR_LEGACY).apply();
    }

    public boolean rearViewWantsCabinRear() {
        return getRearViewViews() == com.kooo.evcam.zeekr.MirrorViews.REAR_CABIN;
    }

    public void setRearViewPan(float pan) {
        prefs.edit().putFloat(KEY_REARVIEW_PAN,
                com.kooo.evcam.zeekr.RearViewGeometry.clampPan(pan)).apply();
    }

    public int getRearViewX() {
        return prefs.getInt(KEY_REARVIEW_X, -1);
    }

    public int getRearViewY() {
        return prefs.getInt(KEY_REARVIEW_Y, -1);
    }

    public void setRearViewPosition(int x, int y) {
        prefs.edit().putInt(KEY_REARVIEW_X, x).putInt(KEY_REARVIEW_Y, y).apply();
    }

    public void resetRearViewLayout() {
        prefs.edit()
                .remove(KEY_REARVIEW_X)
                .remove(KEY_REARVIEW_Y)
                .remove(KEY_REARVIEW_FISHEYE)
                .remove(KEY_REARVIEW_FOV)
                .remove(KEY_REARVIEW_WIDTH)
                .remove(KEY_REARVIEW_HEIGHT)
                .remove(KEY_REARVIEW_PAN)
                .remove(KEY_REARVIEW_LANE)
                .remove(KEY_REARVIEW_CAMERA_LABEL)
                .apply();
        AppLog.i(TAG, "超级镜子布局已恢复默认");
    }

    public static final int SIDE_VIEW_DEFAULT_MIN_SPEED = 30;
    public static final int SIDE_VIEW_MAX_MIN_SPEED = 80;
    public static final int SIDE_VIEW_DEFAULT_BACK = 33;
    public static final int SIDE_VIEW_DEFAULT_UP = 10;
    public static final int SIDE_VIEW_DEFAULT_FOV = 90;

    public boolean isSideViewEnabled() {
        return prefs.getBoolean(KEY_SIDE_VIEW_ENABLED, false);
    }

    public void setSideViewEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SIDE_VIEW_ENABLED, enabled).apply();
        AppLog.d(TAG, "盲区画面: " + (enabled ? "开" : "关"));
    }

    public int getSideViewMinSpeed() {
        return clampInt(prefs.getInt(KEY_SIDE_VIEW_MIN_SPEED, SIDE_VIEW_DEFAULT_MIN_SPEED), 0, SIDE_VIEW_MAX_MIN_SPEED);
    }

    public void setSideViewMinSpeed(int kmh) {
        prefs.edit().putInt(KEY_SIDE_VIEW_MIN_SPEED, clampInt(kmh, 0, SIDE_VIEW_MAX_MIN_SPEED)).apply();
    }

    public int getSideViewBack() {
        int max = Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_YAW_DEGREES);
        return clampInt(readInt(KEY_SIDE_VIEW_BACK, SIDE_VIEW_DEFAULT_BACK), -max, max);
    }

    public void setSideViewBack(int degrees) {
        int max = Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_YAW_DEGREES);
        prefs.edit().putInt(KEY_SIDE_VIEW_BACK, clampInt(degrees, -max, max)).apply();
    }

    public int getSideViewUp() {
        int max = Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_PITCH_DEGREES);
        return clampInt(readInt(KEY_SIDE_VIEW_UP, SIDE_VIEW_DEFAULT_UP), -max, max);
    }

    public void setSideViewUp(int degrees) {
        int max = Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_PITCH_DEGREES);
        prefs.edit().putInt(KEY_SIDE_VIEW_UP, clampInt(degrees, -max, max)).apply();
    }

    public int getSideViewFov() {
        return clampInt(readInt(KEY_SIDE_VIEW_FOV, SIDE_VIEW_DEFAULT_FOV),
                Math.round(com.kooo.evcam.zeekr.SideViewProjection.MIN_FOV_DEGREES),
                Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_FOV_DEGREES));
    }

    public void setSideViewFov(int degrees) {
        prefs.edit().putInt(KEY_SIDE_VIEW_FOV, clampInt(degrees,
                Math.round(com.kooo.evcam.zeekr.SideViewProjection.MIN_FOV_DEGREES),
                Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_FOV_DEGREES))).apply();
    }

    public static final String SIDE_VIEW_MODE_FULL = "full";
    public static final String SIDE_VIEW_MODE_STANDARD = "standard";
    public static final String SIDE_VIEW_MODE_MINIMAL = "minimal";

    public String getSideViewMode() {
        return readEnum(SettingsRegistry.SIDE_VIEW_MODE);
    }

    public void setSideViewMode(String mode) {
        writeEnum(SettingsRegistry.SIDE_VIEW_MODE, mode);
    }

    public com.kooo.evcam.zeekr.SideViewPlacement.Spec getSideViewPlacement() {
        com.kooo.evcam.zeekr.SideViewPlacement.Spec d = com.kooo.evcam.zeekr.SideViewPlacement.Spec.DEFAULT;
        if (!prefs.contains(KEY_SIDE_VIEW_PLACE_HEIGHT)) {
            return d;
        }
        return new com.kooo.evcam.zeekr.SideViewPlacement.Spec(prefs.getInt(KEY_SIDE_VIEW_PLACE_HEIGHT, d.height),
                prefs.getInt(KEY_SIDE_VIEW_PLACE_EDGE, d.edge), prefs.getInt(KEY_SIDE_VIEW_PLACE_TOP, d.top));
    }

    public void setSideViewPlacement(com.kooo.evcam.zeekr.SideViewPlacement.Spec spec) {
        prefs.edit().putInt(KEY_SIDE_VIEW_PLACE_HEIGHT, spec.height).putInt(KEY_SIDE_VIEW_PLACE_EDGE, spec.edge)
                .putInt(KEY_SIDE_VIEW_PLACE_TOP, spec.top).apply();
    }

    public void resetSideViewPlacement() {
        prefs.edit().remove(KEY_SIDE_VIEW_PLACE_HEIGHT).remove(KEY_SIDE_VIEW_PLACE_EDGE)
                .remove(KEY_SIDE_VIEW_PLACE_TOP).apply();
    }

    public static final String SIDE_VIEW_TARGET_CENTER = "center";
    public static final String SIDE_VIEW_TARGET_HUD = "hud";
    public static final String SIDE_VIEW_TARGET_BOTH = "both";
    public static final String SIDE_VIEW_TARGET_CLUSTER = "cluster";
    public static final String SIDE_VIEW_TARGET_CENTER_CLUSTER = "center_cluster";

    public static boolean sideViewOnCenter(String target) {
        return SIDE_VIEW_TARGET_CENTER.equals(target) || SIDE_VIEW_TARGET_BOTH.equals(target)
                || SIDE_VIEW_TARGET_CENTER_CLUSTER.equals(target);
    }

    public static boolean sideViewOnHud(String target) {
        return SIDE_VIEW_TARGET_HUD.equals(target) || SIDE_VIEW_TARGET_BOTH.equals(target);
    }

    public static boolean sideViewOnCluster(String target) {
        return SIDE_VIEW_TARGET_CLUSTER.equals(target) || SIDE_VIEW_TARGET_CENTER_CLUSTER.equals(target);
    }

    public static final int HUD_MIN_HEIGHT = 30;
    public static final int HUD_MAX_HEIGHT = 100;
    public static final int HUD_DEFAULT_HEIGHT = 49;
    public static final int HUD_MIN_SHAPE = 100;
    public static final int HUD_MAX_SHAPE = 300;
    public static final int HUD_DEFAULT_SHAPE = 194;
    public static final int HUD_DEFAULT_EDGE = 11;
    public static final int HUD_DEFAULT_VERTICAL = 21;
    public static final int HUD_MIN_OPACITY = 20;
    public static final int HUD_DEFAULT_OPACITY = 100;
    public static final int HUD_MIN_CONTRAST = 100;
    public static final int HUD_MAX_CONTRAST = 300;
    public static final int HUD_DEFAULT_CONTRAST = 220;
    public static final int HUD_DEFAULT_CONTRAST_NIGHT = 100;
    public static final int HUD_MIN_NIGHT = 20;
    public static final int HUD_DEFAULT_NIGHT = 100;
    public static final int HUD_MAX_FADE = 40;
    public static final int HUD_DEFAULT_FADE = 6;

    public String getSideViewTarget() {
        return readEnum(SettingsRegistry.SIDE_VIEW_TARGET);
    }

    public void setSideViewTarget(String target) {
        writeEnum(SettingsRegistry.SIDE_VIEW_TARGET, target);
    }

    public boolean isHudMirrored() {
        return prefs.getBoolean(KEY_HUD_MIRROR, true);
    }

    public void setHudMirrored(boolean on) {
        prefs.edit().putBoolean(KEY_HUD_MIRROR, on).apply();
    }

    public int getHudHeight() {
        return clampInt(prefs.getInt(KEY_HUD_HEIGHT, HUD_DEFAULT_HEIGHT), HUD_MIN_HEIGHT, HUD_MAX_HEIGHT);
    }

    public void setHudHeight(int percent) {
        prefs.edit().putInt(KEY_HUD_HEIGHT, clampInt(percent, HUD_MIN_HEIGHT, HUD_MAX_HEIGHT)).apply();
    }

    public int getHudShape() {
        return clampInt(prefs.getInt(KEY_HUD_SHAPE, HUD_DEFAULT_SHAPE), HUD_MIN_SHAPE, HUD_MAX_SHAPE);
    }

    public void setHudShape(int percent) {
        prefs.edit().putInt(KEY_HUD_SHAPE, clampInt(percent, HUD_MIN_SHAPE, HUD_MAX_SHAPE)).apply();
    }

    public int getHudEdge() {
        return clampInt(prefs.getInt(KEY_HUD_EDGE, HUD_DEFAULT_EDGE), 0, 100);
    }

    public void setHudEdge(int percent) {
        prefs.edit().putInt(KEY_HUD_EDGE, clampInt(percent, 0, 100)).apply();
    }

    public int getHudVertical() {
        return clampInt(prefs.getInt(KEY_HUD_VERTICAL, HUD_DEFAULT_VERTICAL), 0, 100);
    }

    public void setHudVertical(int percent) {
        prefs.edit().putInt(KEY_HUD_VERTICAL, clampInt(percent, 0, 100)).apply();
    }

    public int getHudOpacity() {
        return clampInt(prefs.getInt(KEY_HUD_OPACITY, HUD_DEFAULT_OPACITY), HUD_MIN_OPACITY, 100);
    }

    public void setHudOpacity(int percent) {
        prefs.edit().putInt(KEY_HUD_OPACITY, clampInt(percent, HUD_MIN_OPACITY, 100)).apply();
    }

    public int getHudContrast() {
        return clampInt(prefs.getInt(KEY_HUD_CONTRAST, HUD_DEFAULT_CONTRAST), HUD_MIN_CONTRAST, HUD_MAX_CONTRAST);
    }

    public void setHudContrast(int percent) {
        prefs.edit().putInt(KEY_HUD_CONTRAST, clampInt(percent, HUD_MIN_CONTRAST, HUD_MAX_CONTRAST)).apply();
    }

    public int getHudContrastNight() {
        return clampInt(prefs.getInt(KEY_HUD_CONTRAST_NIGHT, HUD_DEFAULT_CONTRAST_NIGHT),
                HUD_MIN_CONTRAST, HUD_MAX_CONTRAST);
    }

    public void setHudContrastNight(int percent) {
        prefs.edit().putInt(KEY_HUD_CONTRAST_NIGHT, clampInt(percent, HUD_MIN_CONTRAST, HUD_MAX_CONTRAST)).apply();
    }

    public int getHudContrast(boolean night) {
        return night ? getHudContrastNight() : getHudContrast();
    }

    public int getHudNight() {
        return clampInt(prefs.getInt(KEY_HUD_NIGHT, HUD_DEFAULT_NIGHT), HUD_MIN_NIGHT, 100);
    }

    public void setHudNight(int percent) {
        prefs.edit().putInt(KEY_HUD_NIGHT, clampInt(percent, HUD_MIN_NIGHT, 100)).apply();
    }

    public int getHudFade() {
        return clampInt(prefs.getInt(KEY_HUD_FADE, HUD_DEFAULT_FADE), 0, HUD_MAX_FADE);
    }

    public void setHudFade(int percent) {
        prefs.edit().putInt(KEY_HUD_FADE, clampInt(percent, 0, HUD_MAX_FADE)).apply();
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public void setCarModel(String carModel) {
        writeEnum(SettingsRegistry.CAR_MODEL, carModel);
        AppLog.d(TAG, "车型设置: " + carModel);
    }
    
    public String getLanguageMode() {
        return readEnum(SettingsRegistry.LANGUAGE);
    }

    public void setLanguageMode(String mode) {
        writeEnum(SettingsRegistry.LANGUAGE, mode);
    }

    public String getActionRailSide() {
        return readEnum(SettingsRegistry.ACTION_RAIL_SIDE);
    }

    public void setActionRailSide(String side) {
        writeEnum(SettingsRegistry.ACTION_RAIL_SIDE, side);
    }

    public String getKnobPanel() {
        return readEnum(SettingsRegistry.KNOB_PANEL);
    }

    public void setKnobPanel(String value) {
        writeEnum(SettingsRegistry.KNOB_PANEL, value);
    }

    public boolean isRailSideChosen() {
        return prefs.getBoolean(KEY_RAIL_SIDE_CHOSEN, false);
    }

    public void setRailSideChosen() {
        prefs.edit().putBoolean(KEY_RAIL_SIDE_CHOSEN, true).apply();
    }

    public boolean isRearViewGuideSeen() {
        return prefs.getBoolean(KEY_REARVIEW_GUIDE_SEEN, false);
    }

    public void setRearViewGuideSeen() {
        prefs.edit().putBoolean(KEY_REARVIEW_GUIDE_SEEN, true).apply();
    }

    public boolean isUpdateBetaEnabled() {
        return prefs.getBoolean(KEY_UPDATE_BETA, true);
    }

    public void setUpdateBetaEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_UPDATE_BETA, enabled).apply();
    }

    public boolean isUpdateAlphaEnabled() {
        return prefs.getBoolean(KEY_UPDATE_ALPHA, false);
    }

    public void setUpdateAlphaEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_UPDATE_ALPHA, enabled).apply();
    }

    public boolean isReduceMotionWhileRecording() {
        return prefs.getBoolean(KEY_REDUCE_MOTION_RECORDING, false);
    }

    public void setReduceMotionWhileRecording(boolean on) {
        prefs.edit().putBoolean(KEY_REDUCE_MOTION_RECORDING, on).apply();
    }

    public boolean isLanguageChosen() {
        return prefs.getBoolean(KEY_LANGUAGE_CHOSEN, false);
    }

    public void setLanguageChosen() {
        prefs.edit().putBoolean(KEY_LANGUAGE_CHOSEN, true).apply();
    }

    public String getCarModel() {
        return readEnum(SettingsRegistry.CAR_MODEL);
    }



    public String getCameraName(Context uiContext, String position) {
        Integer fixed = CameraNames.roleResFor(uiContext, position);
        return fixed != null ? uiContext.getString(fixed) : CameraNames.of(uiContext, position);
    }


    public void setStorageLocation(String location) {
        prefs.edit().putString(KEY_STORAGE_LOCATION, location).apply();
        AppLog.d(TAG, "存储位置设置: " + location);
    }
    
    public String getStorageLocation() {
        return readString(KEY_STORAGE_LOCATION, STORAGE_EXTERNAL_SD);
    }
    
    public boolean isUsingExternalSdCard() {
        return STORAGE_EXTERNAL_SD.equals(getStorageLocation());
    }
    
    public void setCustomSdCardPath(String path) {
        if (path == null || path.trim().isEmpty()) {
            prefs.edit().remove(KEY_CUSTOM_SD_CARD_PATH).apply();
            AppLog.d(TAG, "清除自定义U盘路径，使用自动检测");
        } else {
            prefs.edit().putString(KEY_CUSTOM_SD_CARD_PATH, path.trim()).apply();
            AppLog.d(TAG, "设置自定义U盘路径: " + path.trim());
        }
    }
    
    public String getCustomSdCardPath() {
        String path = prefs.getString(KEY_CUSTOM_SD_CARD_PATH, null);
        if (path != null && path.trim().isEmpty()) {
            return null;
        }
        return path;
    }
    
        
    public void setLastDetectedSdPath(String path) {
        if (path == null || path.trim().isEmpty()) {
            prefs.edit().remove(KEY_LAST_DETECTED_SD_PATH).apply();
        } else {
            prefs.edit().putString(KEY_LAST_DETECTED_SD_PATH, path.trim()).apply();
            AppLog.d(TAG, "缓存U盘路径: " + path.trim());
        }
    }
    
    public String getLastDetectedSdPath() {
        return prefs.getString(KEY_LAST_DETECTED_SD_PATH, null);
    }
    
    public void setFloatingWindowAlpha(int alpha) {
        prefs.edit().putInt(KEY_FLOATING_WINDOW_ALPHA, alpha).apply();
        AppLog.d(TAG, "悬浮窗透明度设置: " + alpha + "%");
    }
    
    public int getFloatingWindowAlpha() {
        return prefs.getInt(KEY_FLOATING_WINDOW_ALPHA, FLOATING_ALPHA_DEFAULT);
    }
    
    public void setVideoStorageLimitGb(int limitGb) {
        prefs.edit().putInt(KEY_VIDEO_STORAGE_LIMIT_GB, limitGb).apply();
        AppLog.d(TAG, "视频存储限制设置: " + limitGb + " GB");
    }
    
    public int getVideoStorageLimitGb() {
        return prefs.getInt(KEY_VIDEO_STORAGE_LIMIT_GB, 10);
    }
    
    public void setPhotoStorageLimitGb(int limitGb) {
        prefs.edit().putInt(KEY_PHOTO_STORAGE_LIMIT_GB, limitGb).apply();
        AppLog.d(TAG, "图片存储限制设置: " + limitGb + " GB");
    }
    
    public int getPhotoStorageLimitGb() {
        return prefs.getInt(KEY_PHOTO_STORAGE_LIMIT_GB, 10);
    }
    
        
    public void setRecordingStatsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_RECORDING_STATS_ENABLED, enabled).apply();
        AppLog.d(TAG, "录制状态显示设置: " + (enabled ? "显示" : "隐藏"));
    }
    
    public boolean isRecordingStatsEnabled() {
        return prefs.getBoolean(KEY_RECORDING_STATS_ENABLED, false);
    }
    
    public void setTimestampWatermarkEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_TIMESTAMP_WATERMARK_ENABLED, enabled).apply();
        AppLog.d(TAG, "时间角标设置: " + (enabled ? "启用" : "禁用"));
    }
    
    public String getLicensePlate() {
        if (!prefs.getBoolean(KEY_LICENSE_PLATE_ENABLED, false)) {
            return "";
        }
        return LicensePlate.sanitize(prefs.getString(KEY_LICENSE_PLATE, ""));
    }

    public String getLicensePlateRaw() {
        return LicensePlate.sanitize(prefs.getString(KEY_LICENSE_PLATE, ""));
    }

    public void setLicensePlate(String value) {
        String clean = LicensePlate.sanitize(value);
        prefs.edit().putString(KEY_LICENSE_PLATE, clean).apply();
        AppLog.i(TAG, "车牌号设为 " + (clean.isEmpty() ? "（空）" : clean));
    }

    public boolean isForceH264Encoding() {
        return readBoolean(KEY_FORCE_H264_ENCODING, false);
    }

    public void setForceH264Encoding(boolean enabled) {
        prefs.edit().putBoolean(KEY_FORCE_H264_ENCODING, enabled).apply();
        AppLog.d(TAG, "强制 H.264 编码: " + (enabled ? "启用" : "禁用"));
    }

    public boolean isPhotoViaJpegEnabled() {
        return readBoolean(KEY_PHOTO_VIA_JPEG, true);
    }

    public void setPhotoViaJpegEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_PHOTO_VIA_JPEG, enabled).apply();
        AppLog.i(TAG, "拍照通道: " + (enabled ? "相机 JPEG 输出" : "抓预览画面"));
    }

    public boolean isInfoBarEnabled() {
        return prefs.getBoolean(KEY_INFO_BAR, false);
    }

    public void setInfoBarEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_INFO_BAR, enabled).apply();
        AppLog.i(TAG, "行驶信息条: " + (enabled ? "开" : "关"));
    }

    public boolean isVehicleStatusEnabled() {
        return readBoolean(KEY_VEHICLE_STATUS, false);
    }

    public void setVehicleStatusEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_VEHICLE_STATUS, enabled).apply();
    }

    public java.util.Set<String> getInfoBarItems() {
        java.util.Set<String> saved = prefs.getStringSet(KEY_INFO_BAR_ITEMS, null);
        return saved == null ? com.kooo.evcam.telemetry.InfoBarLayout.defaultSelection()
                : new java.util.LinkedHashSet<>(saved);
    }

    public void setInfoBarItems(java.util.Set<String> items) {
        prefs.edit().putStringSet(KEY_INFO_BAR_ITEMS, new java.util.HashSet<>(items)).apply();
        AppLog.i(TAG, "信息条显示项: " + items);
    }

    public boolean isLicensePlateEnabled() {
        return prefs.getBoolean(KEY_LICENSE_PLATE_ENABLED, false);
    }

    public void setLicensePlateEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_LICENSE_PLATE_ENABLED, enabled).apply();
    }

    public boolean isTimestampWatermarkEnabled() {
        return prefs.getBoolean(KEY_TIMESTAMP_WATERMARK_ENABLED, true);
    }

    public void setImageAdjustEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_IMAGE_ADJUST_ENABLED, enabled).apply();
        AppLog.d(TAG, "亮度/降噪调节设置: " + (enabled ? "启用" : "禁用"));
    }
    
    public boolean isImageAdjustEnabled() {
        return readBoolean(KEY_IMAGE_ADJUST_ENABLED, false);
    }
    
    public void setExposureCompensation(int value) {
        prefs.edit().putInt(KEY_EXPOSURE_COMPENSATION, value).apply();
        AppLog.d(TAG, "曝光补偿设置: " + value);
    }
    
    public int getExposureCompensation() {
        return prefs.getInt(KEY_EXPOSURE_COMPENSATION, 0);
    }
    
    public void setAwbMode(int mode) {
        prefs.edit().putInt(KEY_AWB_MODE, mode).apply();
        AppLog.d(TAG, "白平衡模式设置: " + mode);
    }
    
    public int getAwbMode() {
        return prefs.getInt(KEY_AWB_MODE, AWB_MODE_DEFAULT);
    }
    
    public void setTonemapMode(int mode) {
        prefs.edit().putInt(KEY_TONEMAP_MODE, mode).apply();
        AppLog.d(TAG, "色调映射模式设置: " + mode);
    }
    
    public int getTonemapMode() {
        return prefs.getInt(KEY_TONEMAP_MODE, TONEMAP_MODE_DEFAULT);
    }
    
    public void setEdgeMode(int mode) {
        prefs.edit().putInt(KEY_EDGE_MODE, mode).apply();
        AppLog.d(TAG, "边缘增强模式设置: " + mode);
    }
    
    public int getEdgeMode() {
        return prefs.getInt(KEY_EDGE_MODE, EDGE_MODE_DEFAULT);
    }
    
    public void setNoiseReductionMode(int mode) {
        prefs.edit().putInt(KEY_NOISE_REDUCTION_MODE, mode).apply();
        AppLog.d(TAG, "降噪模式设置: " + mode);
    }
    
    public int getNoiseReductionMode() {
        return prefs.getInt(KEY_NOISE_REDUCTION_MODE, NOISE_REDUCTION_DEFAULT);
    }
    
    public void setEffectMode(int mode) {
        prefs.edit().putInt(KEY_EFFECT_MODE, mode).apply();
        AppLog.d(TAG, "特效模式设置: " + mode);
    }
    
    public int getEffectMode() {
        return prefs.getInt(KEY_EFFECT_MODE, EFFECT_MODE_DEFAULT);
    }


    public void resetImageAdjustParams() {
        prefs.edit()
            .putInt(KEY_EXPOSURE_COMPENSATION, 0)
            .putInt(KEY_AWB_MODE, AWB_MODE_DEFAULT)
            .putInt(KEY_TONEMAP_MODE, TONEMAP_MODE_DEFAULT)
            .putInt(KEY_EDGE_MODE, EDGE_MODE_DEFAULT)
            .putInt(KEY_NOISE_REDUCTION_MODE, NOISE_REDUCTION_DEFAULT)
            .putInt(KEY_EFFECT_MODE, EFFECT_MODE_DEFAULT)
            .apply();
        AppLog.d(TAG, "亮度/降噪调节参数已重置为默认值");
    }
    
    public static String getAwbModeDisplayName(Context context, int mode) {
        switch (mode) {
            case AWB_MODE_DEFAULT: return context.getString(R.string.adj_default);
            case AWB_MODE_AUTO: return context.getString(R.string.awb_auto);
            case AWB_MODE_INCANDESCENT: return context.getString(R.string.awb_incandescent);
            case AWB_MODE_FLUORESCENT: return context.getString(R.string.awb_fluorescent);
            case AWB_MODE_WARM_FLUORESCENT: return context.getString(R.string.awb_warm_fluorescent);
            case AWB_MODE_DAYLIGHT: return context.getString(R.string.awb_daylight);
            case AWB_MODE_CLOUDY_DAYLIGHT: return context.getString(R.string.awb_cloudy);
            case AWB_MODE_TWILIGHT: return context.getString(R.string.awb_twilight);
            case AWB_MODE_SHADE: return context.getString(R.string.awb_shade);
            default: return "—";
        }
    }
    
    public static String getTonemapModeDisplayName(Context context, int mode) {
        switch (mode) {
            case TONEMAP_MODE_DEFAULT: return context.getString(R.string.adj_default);
            case TONEMAP_MODE_CONTRAST_CURVE: return context.getString(R.string.tonemap_contrast_curve);
            case TONEMAP_MODE_FAST: return context.getString(R.string.mode_fast);
            case TONEMAP_MODE_HIGH_QUALITY: return context.getString(R.string.mode_high_quality);
            default: return "—";
        }
    }
    
    public static String getEdgeModeDisplayName(Context context, int mode) {
        switch (mode) {
            case EDGE_MODE_DEFAULT: return context.getString(R.string.adj_default);
            case EDGE_MODE_OFF: return context.getString(R.string.mode_off);
            case EDGE_MODE_FAST: return context.getString(R.string.mode_fast);
            case EDGE_MODE_HIGH_QUALITY: return context.getString(R.string.mode_high_quality);
            default: return "—";
        }
    }
    
    public static String getNoiseReductionModeDisplayName(Context context, int mode) {
        switch (mode) {
            case NOISE_REDUCTION_DEFAULT: return context.getString(R.string.adj_default);
            case NOISE_REDUCTION_OFF: return context.getString(R.string.mode_off);
            case NOISE_REDUCTION_FAST: return context.getString(R.string.mode_fast);
            case NOISE_REDUCTION_HIGH_QUALITY: return context.getString(R.string.mode_high_quality);
            default: return "—";
        }
    }
    
    public static String getEffectModeDisplayName(Context context, int mode) {
        switch (mode) {
            case EFFECT_MODE_DEFAULT: return context.getString(R.string.adj_default);
            case EFFECT_MODE_OFF: return context.getString(R.string.mode_off);
            case EFFECT_MODE_MONO: return context.getString(R.string.effect_mono);
            case EFFECT_MODE_NEGATIVE: return context.getString(R.string.effect_negative);
            case EFFECT_MODE_SOLARIZE: return context.getString(R.string.effect_solarize);
            case EFFECT_MODE_SEPIA: return context.getString(R.string.effect_sepia);
            case EFFECT_MODE_AQUA: return context.getString(R.string.effect_aqua);
            default: return "—";
        }
    }


    private static final String KEY_FLOATING_TAP_ACTION = "floating_tap_action";
    private static final String KEY_FLOATING_LONG_PRESS_ACTION = "floating_long_press_action";
    private static final String KEY_FLOATING_DURATION_VISIBLE = "floating_duration_visible";
    private static final String KEY_FLOATING_LOCKED = "floating_position_locked";

    public boolean isFloatingPositionLocked() {
        return prefs.getBoolean(KEY_FLOATING_LOCKED, false);
    }

    public void setFloatingPositionLocked(boolean locked) {
        prefs.edit().putBoolean(KEY_FLOATING_LOCKED, locked).apply();
    }

    public String getFloatingTapAction() {
        return prefs.getString(KEY_FLOATING_TAP_ACTION,
                com.kooo.evcam.overlay.FloatingAction.OPEN_APP.key);
    }

    public void setFloatingTapAction(String key) {
        prefs.edit().putString(KEY_FLOATING_TAP_ACTION, key).apply();
    }

    public String getFloatingLongPressAction() {
        return prefs.getString(KEY_FLOATING_LONG_PRESS_ACTION,
                com.kooo.evcam.overlay.FloatingAction.OPEN_APP.key);
    }

    public void setFloatingLongPressAction(String key) {
        prefs.edit().putString(KEY_FLOATING_LONG_PRESS_ACTION, key).apply();
    }

    public boolean isFloatingDurationVisible() {
        return prefs.getBoolean(KEY_FLOATING_DURATION_VISIBLE, false);
    }

    public void setFloatingDurationVisible(boolean visible) {
        prefs.edit().putBoolean(KEY_FLOATING_DURATION_VISIBLE, visible).apply();
    }


    private static final String KEY_SMART_BUTTONS = "smart_buttons";
    private static final String KEY_SMART_BUTTONS_ENABLED = "smart_buttons_enabled";
    private static final String KEY_SMART_BUTTON_ACTION_PREFIX = "smart_button_action.";
    private static final String KEY_SMART_BUTTON_NAME_PREFIX = "smart_button_name.";
    private static final String KEY_X_KNOBS = "x_knobs";
    private static final String KEY_X_KNOB_ACTION_PREFIX = "x_knob_action.";
    private static final String KEY_X_KNOB_NAME_PREFIX = "x_knob_name.";
    private static final String KEY_X_KNOB_TURN_PREFIX = "x_knob_turn.";
    private static final String KEY_X_KNOB_EXCLUSIVE_PREFIX = "x_knob_exclusive.";
    private static final String KEY_X_KNOB_HOME_PREFIX = "x_knob_home.";

    private static boolean knob(com.kooo.evcam.button.Accessory kind) {
        return kind == com.kooo.evcam.button.Accessory.KNOB;
    }

    public boolean isAccessoriesEnabled() {
        return prefs.getBoolean(KEY_SMART_BUTTONS_ENABLED, true);
    }

    public void setAccessoriesEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SMART_BUTTONS_ENABLED, enabled).apply();
    }

    public java.util.List<String> getAccessories(com.kooo.evcam.button.Accessory kind) {
        String joined = prefs.getString(knob(kind) ? KEY_X_KNOBS : KEY_SMART_BUTTONS, "");
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String address : joined.split(",")) {
            if (!address.trim().isEmpty() && !out.contains(address.trim())) {
                out.add(address.trim());
            }
        }
        return out;
    }

    public void addAccessory(com.kooo.evcam.button.Accessory kind, String address) {
        java.util.List<String> bound = getAccessories(kind);
        if (address == null || bound.contains(address)) {
            return;
        }
        bound.add(address);
        prefs.edit().putString(knob(kind) ? KEY_X_KNOBS : KEY_SMART_BUTTONS, String.join(",", bound)).apply();
    }

    public void removeAccessory(com.kooo.evcam.button.Accessory kind, String address) {
        java.util.List<String> bound = getAccessories(kind);
        bound.remove(address);
        SharedPreferences.Editor editor = prefs.edit()
                .putString(knob(kind) ? KEY_X_KNOBS : KEY_SMART_BUTTONS, String.join(",", bound))
                .remove(nameKey(kind, address))
                .remove(KEY_X_KNOB_TURN_PREFIX + address)
                .remove(KEY_X_KNOB_EXCLUSIVE_PREFIX + address)
                .remove(KEY_X_KNOB_HOME_PREFIX + address);
        for (int gesture : kind.actionGestures()) {
            editor.remove(actionKey(kind, address, gesture));
        }
        editor.apply();
    }

    public String getAccessoryName(com.kooo.evcam.button.Accessory kind, String address) {
        Object stored = prefs.getAll().get(nameKey(kind, address));
        return stored instanceof String ? com.kooo.evcam.button.DeviceLabel.clean((String) stored) : "";
    }

    public void setAccessoryName(com.kooo.evcam.button.Accessory kind, String address, String name) {
        String clean = com.kooo.evcam.button.DeviceLabel.clean(name);
        SharedPreferences.Editor editor = prefs.edit();
        if (clean.isEmpty()) {
            editor.remove(nameKey(kind, address));
        } else {
            editor.putString(nameKey(kind, address), clean);
        }
        editor.apply();
    }

    public String getAccessoryAction(com.kooo.evcam.button.Accessory kind, String address, int gesture) {
        return prefs.getString(actionKey(kind, address, gesture), com.kooo.evcam.button.ButtonAction.NONE.key);
    }

    public void setAccessoryAction(com.kooo.evcam.button.Accessory kind, String address, int gesture, String key) {
        prefs.edit().putString(actionKey(kind, address, gesture), key).apply();
    }

    private static String actionKey(com.kooo.evcam.button.Accessory kind, String address, int gesture) {
        return (knob(kind) ? KEY_X_KNOB_ACTION_PREFIX : KEY_SMART_BUTTON_ACTION_PREFIX) + address + "." + gesture;
    }

    private static String nameKey(com.kooo.evcam.button.Accessory kind, String address) {
        return (knob(kind) ? KEY_X_KNOB_NAME_PREFIX : KEY_SMART_BUTTON_NAME_PREFIX) + address;
    }

    public com.kooo.evcam.button.KnobTurn getKnobTurn(String address) {
        return com.kooo.evcam.button.KnobTurn.fromKey(prefs.getString(KEY_X_KNOB_TURN_PREFIX + address,
                com.kooo.evcam.button.KnobTurn.VOLUME.key));
    }

    public void setKnobTurn(String address, com.kooo.evcam.button.KnobTurn turn) {
        prefs.edit().putString(KEY_X_KNOB_TURN_PREFIX + address, turn.key).apply();
    }

    public boolean isKnobExclusive(String address) {
        return prefs.getBoolean(KEY_X_KNOB_EXCLUSIVE_PREFIX + address, false);
    }

    public void setKnobExclusive(String address, boolean on) {
        prefs.edit().putBoolean(KEY_X_KNOB_EXCLUSIVE_PREFIX + address, on).apply();
    }

    public java.util.List<com.kooo.evcam.button.KnobTurn> getKnobHome(String address) {
        String joined = prefs.getString(KEY_X_KNOB_HOME_PREFIX + address, null);
        java.util.List<com.kooo.evcam.button.KnobTurn> out = new java.util.ArrayList<>();
        if (joined != null) {
            java.util.List<String> keys = java.util.Arrays.asList(joined.split(","));
            for (com.kooo.evcam.button.KnobTurn turn : com.kooo.evcam.button.KnobTurn.values()) {
                if (turn != com.kooo.evcam.button.KnobTurn.NONE && keys.contains(turn.key)) {
                    out.add(turn);
                }
            }
        }
        return out.isEmpty() ? new java.util.ArrayList<>(com.kooo.evcam.button.KnobTurn.home()) : out;
    }

    public void setKnobHome(String address, java.util.Collection<com.kooo.evcam.button.KnobTurn> turns) {
        java.util.List<String> keys = new java.util.ArrayList<>();
        for (com.kooo.evcam.button.KnobTurn turn : turns) {
            keys.add(turn.key);
        }
        prefs.edit().putString(KEY_X_KNOB_HOME_PREFIX + address, String.join(",", keys)).apply();
    }

    private static final String KEY_RECORDING_FLOATING_ENABLED = "recording_floating_enabled";
    private static final String KEY_RECORDING_FLOATING_BUTTON_SIZE = "recording_floating_button_size";
    private static final String KEY_RECORDING_FLOATING_TIME_TEXT_SIZE = "recording_floating_time_text_size";
    private static final String KEY_RECORDING_FLOATING_X = "recording_floating_x";
    private static final String KEY_RECORDING_FLOATING_Y = "recording_floating_y";
    private static final boolean DEFAULT_RECORDING_FLOATING_ENABLED = true;
    private static final int DEFAULT_BUTTON_SIZE_DP = 92;
    private static final int DEFAULT_TIME_TEXT_SIZE_SP = 14;

    public boolean isRecordingFloatingEnabled() {
        return prefs.getBoolean(KEY_RECORDING_FLOATING_ENABLED, DEFAULT_RECORDING_FLOATING_ENABLED);
    }

    public void setRecordingFloatingEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_RECORDING_FLOATING_ENABLED, enabled).apply();
        AppLog.d(TAG, "录制悬浮按钮设置: " + (enabled ? "启用" : "禁用"));
    }

    public int getRecordingFloatingButtonSizeDp() {
        return prefs.getInt(KEY_RECORDING_FLOATING_BUTTON_SIZE, DEFAULT_BUTTON_SIZE_DP);
    }

    public void setRecordingFloatingButtonSizeDp(int sizeDp) {
        prefs.edit().putInt(KEY_RECORDING_FLOATING_BUTTON_SIZE, sizeDp).apply();
        AppLog.d(TAG, "录制悬浮按钮大小设置: " + sizeDp + "dp");
    }

    public int getRecordingFloatingTimeTextSizeSp() {
        return prefs.getInt(KEY_RECORDING_FLOATING_TIME_TEXT_SIZE, DEFAULT_TIME_TEXT_SIZE_SP);
    }

    public void setRecordingFloatingPosition(int x, int y) {
        prefs.edit()
                .putInt(KEY_RECORDING_FLOATING_X, x)
                .putInt(KEY_RECORDING_FLOATING_Y, y)
                .apply();
    }

    public int getRecordingFloatingX() {
        return prefs.getInt(KEY_RECORDING_FLOATING_X, -1);
    }

    public int getRecordingFloatingY() {
        return prefs.getInt(KEY_RECORDING_FLOATING_Y, -1);
    }

    public void resetRecordingFloatingLayout() {
        prefs.edit()
                .remove(KEY_RECORDING_FLOATING_X)
                .remove(KEY_RECORDING_FLOATING_Y)
                .remove(KEY_RECORDING_FLOATING_BUTTON_SIZE)
                .remove(KEY_RECORDING_FLOATING_TIME_TEXT_SIZE)
                .apply();
        AppLog.i(TAG, "录制悬浮按钮布局已恢复默认");
    }

    public void setRecordingFloatingTimeTextSizeSp(int sizeSp) {
        prefs.edit().putInt(KEY_RECORDING_FLOATING_TIME_TEXT_SIZE, sizeSp).apply();
        AppLog.d(TAG, "录制悬浮按钮时间文字大小设置: " + sizeSp + "sp");
    }

}
