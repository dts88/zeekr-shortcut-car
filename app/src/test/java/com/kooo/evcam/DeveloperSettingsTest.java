/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DeveloperSettingsTest {

    private static final Map<String, List<String>> ROWS = new LinkedHashMap<>();
    private static final Map<String, List<String>> OUTSIDE = new LinkedHashMap<>();
    private static final List<String> NONE = Collections.emptyList();

    static {
        ROWS.put("pref_recording_mode", Arrays.asList("recording_mode"));
        ROWS.put("pref_force_h264", Arrays.asList("force_h264_encoding"));
        ROWS.put("pref_watermark_brand", NONE);
        ROWS.put("pref_vehicle_status", Arrays.asList("vehicle_status_panel"));
        ROWS.put("pref_image_adjust", Arrays.asList("image_adjust_enabled"));
        ROWS.put("pref_camera_mapping", Arrays.asList("zeekr_camera_override_front",
                "zeekr_camera_override_back", "zeekr_camera_override_left"));
        ROWS.put("pref_permissions", NONE);
        ROWS.put("pref_raw_frame_dump", Arrays.asList("raw_frame_dump"));
        ROWS.put("pref_gpu_fisheye_preview", Arrays.asList("gpu_fisheye_preview"));
        ROWS.put("pref_gpu_fisheye_video", Arrays.asList("gpu_fisheye_video"));
        ROWS.put("pref_camera_holder_suspects", Arrays.asList("camera_holder_suspects"));
        ROWS.put("pref_side_view_calibration", Arrays.asList("side_view_back", "side_view_up", "side_view_fov"));
        ROWS.put("pref_playback_read_durations", Arrays.asList("playback_read_durations"));
        ROWS.put("pref_repair_mp4", NONE);
        ROWS.put("pref_archive", NONE);
        ROWS.put("pref_developer_note", NONE);

        ROWS.put("pref_photo_via_jpeg", Arrays.asList("photo_via_jpeg"));
        ROWS.put("pref_footage_audio_source", Arrays.asList("footage_audio_source"));
        ROWS.put("pref_drive_sound_exterior_route", Arrays.asList("drive_sound_exterior_route"));

        OUTSIDE.put("pref_storage_location", Arrays.asList("storage_location"));
    }

    private static final List<String> ORDINARY = Arrays.asList(
            "screen_off_keep_recording", "auto_start_recording", "footage_lock",
            "footage_audio", "drive_sound", "drive_sound_volume",
            "drive_sound_style", "drive_sound_output",
            "drive_sound_view", "drive_sound_rpm", "drive_sound_gearbox",
            "drive_sound_exterior_volume", "drive_sound_standard", "automation_rules",
            "video_storage_limit_gb", "photo_storage_limit_gb", "custom_sd_card_path",
            "exposure_compensation", "awb_mode", "car_model", "side_view_enabled", "side_view_min_speed",
            "side_view_mode", "side_view_place_height", "side_view_place_edge",
            "side_view_place_top",
            "speed_limit_on_button");

    private static final Pattern KEY = Pattern.compile("android:key=\"([^\"]+)\"");

    @Test
    public void everyRowOfTheDeveloperSectionIsAccountedFor() throws IOException {
        Set<String> rows = developerSectionRows();
        assumeTrue("读不到 preferences.xml 的开发者选项分区，跳过", !rows.isEmpty());

        Set<String> unknown = new TreeSet<>(rows);
        unknown.removeAll(ROWS.keySet());
        assertTrue("开发者选项分区里这几行没写它存在哪个键：把键加进 AppConfig.DEVELOPER_KEYS，"
                + "再写进这里的 ROWS（只是动作的写 NONE）: " + unknown, unknown.isEmpty());

        Set<String> gone = new TreeSet<>(ROWS.keySet());
        gone.removeAll(rows);
        assertTrue("这几行已经不在开发者选项分区里了，从 ROWS 里拿掉（键也从 DEVELOPER_KEYS 里拿掉）: "
                + gone, gone.isEmpty());
    }

    @Test
    public void developerSettingsReadAsUnsetOnlyWhileLocked() {
        for (Map<String, List<String>> group : Arrays.asList(ROWS, OUTSIDE)) {
            for (Map.Entry<String, List<String>> row : group.entrySet()) {
                for (String key : row.getValue()) {
                    assertTrue(row.getKey() + "（" + key + "）关着开发者选项时应当按没存过算",
                            AppConfig.readsAsUnset(key, false));
                    assertFalse(row.getKey() + "（" + key + "）开着开发者选项时应当照常读",
                            AppConfig.readsAsUnset(key, true));
                }
            }
        }
    }

    @Test
    public void ordinarySettingsAreNeverHidden() {
        for (String key : ORDINARY) {
            assertFalse(key + " 不归开发者选项管", AppConfig.readsAsUnset(key, false));
            assertFalse(key + " 不归开发者选项管", AppConfig.readsAsUnset(key, true));
        }
    }

    private static Set<String> developerSectionRows() throws IOException {
        Set<String> rows = new LinkedHashSet<>();
        File module = findModuleRoot();
        if (module == null) {
            return rows;
        }
        String xml = new String(Files.readAllBytes(
                new File(module, "src/main/res/xml/preferences.xml").toPath()), StandardCharsets.UTF_8);
        xml = xml.replaceAll("(?s)<!--.*?-->", "");
        int start = xml.indexOf("android:key=\"screen_developer\"");
        int end = start < 0 ? -1 : sectionEnd(xml, start);
        if (end < 0) {
            return rows;
        }
        Matcher matcher = KEY.matcher(xml.substring(start, end));
        while (matcher.find()) {
            if (!"screen_developer".equals(matcher.group(1))) {
                rows.add(matcher.group(1));
            }
        }
        return rows;
    }

    private static int sectionEnd(String xml, int start) {
        int depth = 1;
        int at = start;
        while (true) {
            int open = xml.indexOf("<PreferenceScreen", at);
            int close = xml.indexOf("</PreferenceScreen>", at);
            if (close < 0) {
                return -1;
            }
            if (open >= 0 && open < close) {
                depth++;
                at = open + 1;
            } else {
                depth--;
                if (depth == 0) {
                    return close;
                }
                at = close + 1;
            }
        }
    }

    private static File findModuleRoot() {
        File dir = new File(System.getProperty("user.dir", "."));
        for (int i = 0; i < 4 && dir != null; i++) {
            if (new File(dir, "src/main/res/xml/preferences.xml").isFile()) {
                return dir;
            }
            File app = new File(dir, "app");
            if (new File(app, "src/main/res/xml/preferences.xml").isFile()) {
                return app;
            }
            dir = dir.getParentFile();
        }
        return null;
    }
}
