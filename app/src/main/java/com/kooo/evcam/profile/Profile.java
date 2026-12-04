/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Profile {

    public static final String PRESET_COMPOSITE = "zeekr_7x";

    public static final String PRESET_COMPOSITE_MULTI = "zeekr_7x_multi";

    public String id = PRESET_COMPOSITE;

    public String name = "";

    public QualityPreset quality = QualityPreset.BALANCED;

    public final List<CameraProfile> cameras = new ArrayList<>();

    public CameraProfile camera(String role) {
        for (CameraProfile camera : cameras) {
            if (camera.role.equals(role)) {
                return camera;
            }
        }
        return null;
    }

    public Map<String, String> toMap() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("name", name);
        out.put("quality", quality.key);
        StringBuilder roles = new StringBuilder();
        for (CameraProfile camera : cameras) {
            if (roles.length() > 0) {
                roles.append(',');
            }
            roles.append(camera.role);
        }
        out.put("roles", roles.toString());

        for (CameraProfile camera : cameras) {
            String base = "cam." + camera.role + ".";
            out.put(base + "enabled", String.valueOf(camera.enabled));
            putAll(out, base + "preview.", camera.preview.toMap());
            putAll(out, base + "record.", camera.record.toMap());
            putAll(out, base + "photo.", camera.photo.toMap());
            out.put(base + "lanes", String.valueOf(camera.lanes.size()));
            for (int i = 0; i < camera.lanes.size(); i++) {
                putAll(out, base + "lane." + i + ".", camera.lanes.get(i).toMap());
            }
        }
        return out;
    }

    public static Profile fromMap(Map<String, String> values) {
        Profile profile = new Profile();
        if (values == null || values.isEmpty()) {
            return profile;
        }
        profile.id = value(values, "id", PRESET_COMPOSITE);
        profile.name = value(values, "name", "");

        String roles = value(values, "roles", "");
        if (roles.isEmpty()) {
            return profile;
        }
        for (String role : roles.split(",")) {
            if (role.isEmpty()) {
                continue;
            }
            String base = "cam." + role + ".";
            CameraProfile camera = new CameraProfile(role);
            camera.enabled = !"false".equals(values.get(base + "enabled"));
            camera.preview = StreamSpec.fromMap(slice(values, base + "preview."));
            camera.record = StreamSpec.fromMap(slice(values, base + "record."));
            camera.photo = StreamSpec.fromMap(slice(values, base + "photo."));

            int lanes = 0;
            try {
                lanes = Integer.parseInt(value(values, base + "lanes", "0"));
            } catch (NumberFormatException e) {
                lanes = 0;
            }
            for (int i = 0; i < lanes; i++) {
                camera.lanes.add(LaneLayout.fromMap(slice(values, base + "lane." + i + ".")));
            }
            profile.cameras.add(camera);
        }
        String quality = values.get("quality");
        profile.quality = quality != null
                ? QualityPreset.fromKey(quality) : QualityPreset.inferredFrom(profile);
        return profile;
    }

    private static void putAll(Map<String, String> out, String prefix, Map<String, String> src) {
        for (Map.Entry<String, String> entry : src.entrySet()) {
            out.put(prefix + entry.getKey(), entry.getValue());
        }
    }

    private static Map<String, String> slice(Map<String, String> values, String prefix) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                out.put(entry.getKey().substring(prefix.length()), entry.getValue());
            }
        }
        return out;
    }

    private static String value(Map<String, String> values, String key, String fallback) {
        String value = values.get(key);
        return value == null ? fallback : value;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("配置 ").append(id);
        if (!name.isEmpty()) {
            sb.append("（").append(name).append("）");
        }
        sb.append('\n');
        sb.append("  画质档 ").append(quality.key).append('\n');
        for (CameraProfile camera : cameras) {
            sb.append("  ").append(camera);
        }
        return sb.toString();
    }
}
