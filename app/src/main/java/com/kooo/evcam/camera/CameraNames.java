/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;

import com.kooo.evcam.R;

public final class CameraNames {

    public static final String[] POSITIONS = {"front", "back", "left", "right"};

    private CameraNames() {
    }

    public static String of(Context context, String position) {
        int res = labelRes(position);
        return res == 0 ? String.valueOf(position) : context.getString(res);
    }

    public static String ofSlot(Context context, String position) {
        Integer res = roleResFor(context, position);
        return res == null ? of(context, position) : context.getString(res);
    }

    public static Integer roleResFor(Context context, String position) {
        try {
            String role = com.kooo.evcam.profile.ProfileSizes.roleForCameraKey(position);
            if (role != null
                    && new com.kooo.evcam.profile.ProfileStore(context)
                            .current().camera(role) != null) {
                return roleRes(role);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static int roleRes(String role) {
        if (com.kooo.evcam.profile.CameraProfile.ROLE_CABIN_1.equals(role)) {
            return R.string.slot_cabin_front;
        }
        if (com.kooo.evcam.profile.CameraProfile.ROLE_CABIN_2.equals(role)) {
            return R.string.slot_cabin_rear;
        }
        return R.string.lane_surround;
    }

    public static String ofLane(Context context, int lane) {
        if (lane < 0 || lane >= POSITIONS.length) {
            return String.valueOf(lane);
        }
        return of(context, POSITIONS[lane]);
    }

    private static int labelRes(String position) {
        if (position == null) {
            return 0;
        }
        switch (position) {
            case "front":
                return R.string.zeekr_lane_front;
            case "back":
                return R.string.zeekr_lane_back;
            case "left":
                return R.string.zeekr_lane_left;
            case "right":
                return R.string.zeekr_lane_right;
            default:
                return 0;
        }
    }
}
