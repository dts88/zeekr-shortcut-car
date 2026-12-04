/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class SideViewProjection {

    public static final float MIN_FOV_DEGREES = 60f;
    public static final float MAX_FOV_DEGREES = 130f;
    public static final float MAX_YAW_DEGREES = 80f;
    public static final float MAX_PITCH_DEGREES = 60f;

    private static final double EPSILON = 1e-9;

    private SideViewProjection() {
    }

    static final class Rays {
        private final double cp, sp, cy, sy;

        Rays(float backDegrees, float upDegrees, int lane) {
            double pitch = Math.toRadians(clamp(upDegrees, -MAX_PITCH_DEGREES, MAX_PITCH_DEGREES));
            cp = Math.cos(pitch);
            sp = Math.sin(pitch);
            double towardRear = lane == LaneCycle.RIGHT ? 1.0 : -1.0;
            double yaw = Math.toRadians(clamp(backDegrees, -MAX_YAW_DEGREES, MAX_YAW_DEGREES)) * towardRear;
            cy = Math.cos(yaw);
            sy = Math.sin(yaw);
        }

        void map(float u, float v, double t, float aspectRatio, float[] out, int offset) {
            double x = (u * 2.0 - 1.0) * t;
            double aspect = Float.isFinite(aspectRatio) && aspectRatio > 0f ? aspectRatio : 1.0;
            double y = (v * 2.0 - 1.0) * t / aspect;
            double z = 1.0;

            double y1 = y * cp - z * sp;
            double z1 = y * sp + z * cp;

            double x2 = x * cy + z1 * sy;
            double z2 = -x * sy + z1 * cy;
            double y2 = y1;

            double length = Math.sqrt(x2 * x2 + y2 * y2 + z2 * z2);
            double angle = Math.acos(Math.max(-1.0, Math.min(1.0, z2 / length)));
            double planar = Math.hypot(x2, y2);
            double dirX = planar > EPSILON ? x2 / planar : 0.0;
            double dirY = planar > EPSILON ? y2 / planar : 0.0;
            double radius = angle / (Math.PI / 2.0) * 0.5;
            out[offset] = (float) (0.5 + dirX * radius);
            out[offset + 1] = (float) (0.5 + dirY * radius);
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
