/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import java.util.ArrayList;
import java.util.List;

public final class CameraProfile {

    public static final String ROLE_COMPOSITE = "composite";

    public static final String ROLE_CABIN_1 = "cabin1";
    public static final String ROLE_CABIN_2 = "cabin2";

    public static final boolean CABIN_MIRRORED_BY_DEFAULT = true;

    public String role = ROLE_COMPOSITE;

    public boolean enabled = true;

    public StreamSpec preview = StreamSpec.preview(StreamSpec.RESOLUTION_AUTO);
    public StreamSpec record = new StreamSpec();
    public StreamSpec photo = StreamSpec.photo(StreamSpec.RESOLUTION_MAX, 95);

    public final List<LaneLayout> lanes = new ArrayList<>();

    public CameraProfile(String role) {
        this.role = role;
    }

    public CameraProfile() {
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(role).append(enabled ? "" : "（未启用）").append('\n');
        sb.append("    预览  ").append(preview.resolution).append('\n');
        sb.append("    录制  ").append(record).append('\n');
        sb.append("    拍照  ").append(photo.resolution)
                .append("  质量 ").append(photo.jpegQuality).append('\n');
        for (LaneLayout lane : lanes) {
            sb.append("    摆放  ").append(lane).append('\n');
        }
        return sb.toString();
    }
}
