/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static com.kooo.evcam.settings.SettingSpec.entry;

import com.kooo.evcam.R;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class SettingsRegistry {

    private SettingsRegistry() {
    }

    public static final SettingSpec RECORDING_MODE = SettingSpec.of(
            "recording_mode", "录制模式", "auto",
            entry("auto", "自动（推荐）", R.string.opt_mode_auto),
            entry("media_recorder", "MediaRecorder"),
            entry("codec", "MediaCodec"));

    public static final SettingSpec CAR_MODEL = SettingSpec.of(
            "car_model", "车型", "zeekr_7x",
            entry("zeekr_7x", "极氪7X（环视合成流）", R.string.opt_model_zeekr),
            entry("zeekr_7x_multi", "极氪7X（环视 + 前后座舱）", R.string.opt_model_zeekr_multi));

    public static final SettingSpec LANGUAGE = SettingSpec.of(
            "language", "语言", "auto",
            entry("auto", "跟随系统", R.string.lang_auto),
            entry("zh", "中文", R.string.lang_zh),
            entry("en", "English", R.string.lang_en),
            entry("ms", "Bahasa Melayu", R.string.lang_ms),
            entry("ar", "العربية", R.string.lang_ar));

    public static final SettingSpec FISHEYE_PROJECTION = SettingSpec.of(
            "fisheye_projection", "鱼眼校正方式", "rectilinear",
            entry("rectilinear", "直线投影", R.string.opt_projection_rectilinear),
            entry("cylindrical", "柱面投影", R.string.opt_projection_cylindrical),
            entry("stereographic", "立体投影", R.string.opt_projection_stereographic));

    public static final SettingSpec ACTION_RAIL_SIDE = SettingSpec.of(
            "action_rail_side", "操作按钮位置", "right",
            entry("right", "右侧", R.string.opt_rail_right),
            entry("left", "左侧", R.string.opt_rail_left));

    public static final SettingSpec KNOB_PANEL = SettingSpec.of(
            "x_knob_panel", "X旋钮浮窗", "top",
            entry("top", "顶部", R.string.opt_knob_panel_top),
            entry("side", "主驾侧", R.string.opt_knob_panel_side));

    public static final SettingSpec REARVIEW_VIEWS = SettingSpec.of(
            "rearview_views", "切换范围", "four",
            entry("four", "四向", R.string.opt_views_four),
            entry("front_rear", "前后", R.string.opt_views_front_rear),
            entry("rear_cabin", "后视 + 后座舱", R.string.opt_views_rear_cabin));

    public static final SettingSpec SIDE_VIEW_TARGET = SettingSpec.of(
            "side_view_target", "显示位置", com.kooo.evcam.AppConfig.SIDE_VIEW_TARGET_BOTH,
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_TARGET_CENTER, "中控屏", R.string.opt_side_view_target_center),
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_TARGET_HUD, "HUD", R.string.opt_side_view_target_hud),
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_TARGET_CLUSTER, "仪表", R.string.opt_side_view_target_cluster),
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_TARGET_BOTH, "中控屏和 HUD", R.string.opt_side_view_target_both),
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_TARGET_CENTER_CLUSTER, "中控屏和仪表",
                    R.string.opt_side_view_target_center_cluster));

    public static final SettingSpec CLUSTER_LIMIT_SIZE = SettingSpec.of(
            "cluster_limit_size", "仪表上的限速大小", "100",
            entry("80", "80"),
            entry("100", "100"),
            entry("120", "120"),
            entry("140", "140"));

    public static final SettingSpec SIDE_VIEW_MODE = SettingSpec.of(
            "side_view_mode", "盲区画面情境", com.kooo.evcam.AppConfig.SIDE_VIEW_MODE_STANDARD,
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_MODE_FULL, "丰富", R.string.opt_side_view_mode_full),
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_MODE_STANDARD, "标准", R.string.opt_side_view_mode_standard),
            entry(com.kooo.evcam.AppConfig.SIDE_VIEW_MODE_MINIMAL, "简洁", R.string.opt_side_view_mode_minimal));

    public static final SettingSpec FOOTAGE_AUDIO_SOURCE = SettingSpec.of(
            "footage_audio_source", "麦克风来源", com.kooo.evcam.AppConfig.FOOTAGE_AUDIO_RAW,
            entry(com.kooo.evcam.AppConfig.FOOTAGE_AUDIO_RAW, "原始（VOICE_RECOGNITION）",
                    R.string.set_footage_audio_source_raw),
            entry(com.kooo.evcam.AppConfig.FOOTAGE_AUDIO_CALL, "通话（VOICE_COMMUNICATION）",
                    R.string.set_footage_audio_source_call));

    public static final SettingSpec SCREEN_OFF_FPS = SettingSpec.of(
            "screen_off_fps", "熄屏后的帧率", com.kooo.evcam.AppConfig.SCREEN_OFF_FPS_FOLLOW,
            entry(com.kooo.evcam.AppConfig.SCREEN_OFF_FPS_FOLLOW, "跟随视频流配置", R.string.opt_screen_off_fps_follow),
            entry("10", "10 fps"),
            entry("3", "3 fps"));

    public static final SettingSpec DRIVE_SOUND_VOLUME = SettingSpec.of(
            "drive_sound_volume", "声浪音量", "0",
            entry("-6", "−6 dB"),
            entry("-3", "−3 dB"),
            entry("0", "0 dB"));

    public static final SettingSpec DRIVE_SOUND_RPM = SettingSpec.of(
            "drive_sound_rpm", "转速变化方式", com.kooo.evcam.AppConfig.DRIVE_SOUND_RPM_CONTINUOUS,
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_RPM_CONTINUOUS, "连续", R.string.dev_drive_sound_rpm_continuous),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_RPM_SHIFTS, "模拟换挡", R.string.dev_drive_sound_rpm_shifts));

    public static final SettingSpec DRIVE_SOUND_GEARBOX = SettingSpec.of(
            "drive_sound_gearbox", "变速箱", com.kooo.evcam.AppConfig.DRIVE_SOUND_GEARBOX_AUTO8,
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_GEARBOX_AUTO8, "8 速自动", R.string.dev_drive_sound_gearbox_auto8),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_GEARBOX_MANUAL6, "6 速手动", R.string.dev_drive_sound_gearbox_manual6));

    public static final SettingSpec DRIVE_SOUND_STYLE = SettingSpec.of(
            "drive_sound_style", "声音风格", com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_AMERICAN,
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_AMERICAN, "美式 V8", R.string.dev_drive_sound_style_american),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_PROTOTYPE, "试制 V8", R.string.dev_drive_sound_style_prototype)
                    .forDevelopers(),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_JET, "超音速", R.string.dev_drive_sound_style_jet).forDevelopers(),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_JET_OLD, "超音速（旧版）", R.string.dev_drive_sound_style_jet_old),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_TURBO4, "涡轮四缸", R.string.dev_drive_sound_style_turbo4)
                    .forDevelopers(),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_ELECTRIC, "电动概念车", R.string.dev_drive_sound_style_electric)
                    .forDevelopers());

    public static final SettingSpec DRIVE_SOUND_VIEW = SettingSpec.of(
            "drive_sound_view", "听感", com.kooo.evcam.AppConfig.DRIVE_SOUND_VIEW_CABIN,
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_VIEW_OUTSIDE, "车外", R.string.dev_drive_sound_view_outside),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_VIEW_CABIN, "车内", R.string.dev_drive_sound_view_cabin));

    public static final SettingSpec DRIVE_SOUND_OUTPUT = SettingSpec.of(
            "drive_sound_output", "播放喇叭", com.kooo.evcam.AppConfig.DRIVE_SOUND_OUTPUT_CABIN,
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_OUTPUT_CABIN, "车内喇叭", R.string.dev_drive_sound_output_cabin),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_OUTPUT_OUTSIDE, "车外喇叭", R.string.dev_drive_sound_output_outside),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_OUTPUT_BOTH, "车内和车外", R.string.dev_drive_sound_output_both));

    public static final SettingSpec DRIVE_SOUND_EXTERIOR_ROUTE = SettingSpec.of(
            "drive_sound_exterior_route", "车外线路", com.kooo.evcam.AppConfig.DRIVE_SOUND_ROUTE_NOTIFY,
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_ROUTE_NOTIFY, "BUS12（外部通知）", R.string.dev_drive_sound_route_notify),
            entry(com.kooo.evcam.AppConfig.DRIVE_SOUND_ROUTE_PLAYBACK, "BUS11（外部播放）", R.string.dev_drive_sound_route_playback));

    public static final SettingSpec DRIVE_SOUND_EXTERIOR_VOLUME = SettingSpec.of(
            "drive_sound_exterior_volume", "车外音量", "12",
            entry("0", "0 dB"),
            entry("6", "+6 dB"),
            entry("12", "+12 dB"),
            entry("18", "+18 dB"));

    public static final List<SettingSpec> ALL = Collections.unmodifiableList(Arrays.asList(
            RECORDING_MODE,
            CAR_MODEL,
            LANGUAGE,
            FISHEYE_PROJECTION,
            ACTION_RAIL_SIDE,
            KNOB_PANEL,
            REARVIEW_VIEWS,
            SIDE_VIEW_TARGET,
            SIDE_VIEW_MODE,
            CLUSTER_LIMIT_SIZE,
            FOOTAGE_AUDIO_SOURCE,
            SCREEN_OFF_FPS,
            DRIVE_SOUND_VOLUME,
            DRIVE_SOUND_RPM,
            DRIVE_SOUND_GEARBOX,
            DRIVE_SOUND_STYLE,
            DRIVE_SOUND_VIEW,
            DRIVE_SOUND_OUTPUT,
            DRIVE_SOUND_EXTERIOR_ROUTE,
            DRIVE_SOUND_EXTERIOR_VOLUME));
}
