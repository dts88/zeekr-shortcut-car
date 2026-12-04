/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class FisheyeProjection {

    public static final float DEFAULT_FOV_DEGREES = 110f;
    public static final float MIN_FOV_DEGREES = 90f;
    public static final float MAX_FOV_DEGREES = 140f;

    public static final String PROJECTION_RECTILINEAR = "rectilinear";

    public static final String PROJECTION_CYLINDRICAL = "cylindrical";

    public static final String PROJECTION_STEREOGRAPHIC = "stereographic";

    public static final float MAX_CYLINDRICAL_FOV_DEGREES = 180f;

    public static final float PHOTO_FOV_DEGREES = 140f;

    public static final float DEFAULT_CENTER_X = 0.5f;
    public static final float DEFAULT_CENTER_Y = 0.5f;

    public static final int MESH_DIVISIONS = 10;

    private static final float EPSILON = 1e-5f;

    private FisheyeProjection() {
    }

    public static float clampFov(float degrees) {
        return Math.max(MIN_FOV_DEGREES, Math.min(MAX_FOV_DEGREES, degrees));
    }

    public static float maxFovFor(String projection) {
        return PROJECTION_RECTILINEAR.equals(projection) || projection == null
                ? MAX_FOV_DEGREES : MAX_CYLINDRICAL_FOV_DEGREES;
    }

    public static float clampFov(float degrees, String projection) {
        return Math.max(MIN_FOV_DEGREES, Math.min(maxFovFor(projection), degrees));
    }

    public static void sourcePoint(float x, float y, float fovDegrees, String projection,
                                   float[] out, int offset) {
        if (PROJECTION_CYLINDRICAL.equals(projection)) {
            cylindricalSourcePoint(x, y, fovDegrees, out, offset);
            return;
        }
        if (PROJECTION_STEREOGRAPHIC.equals(projection)) {
            stereographicSourcePoint(x, y, fovDegrees, out, offset);
            return;
        }
        sourcePoint(x, y, fovDegrees, out, offset);
    }

    public static void stereographicSourcePoint(float x, float y, float fovDegrees,
                                                float[] out, int offset) {
        double halfFov = Math.toRadians(clampFov(fovDegrees, PROJECTION_STEREOGRAPHIC) / 2.0);
        double edge = Math.tan(halfFov / 2.0);
        double dx = (x * 2.0 - 1.0) * edge;
        double dy = (y * 2.0 - 1.0) * edge;
        double planeRadius = Math.hypot(dx, dy);
        if (planeRadius < EPSILON) {
            out[offset] = DEFAULT_CENTER_X;
            out[offset + 1] = DEFAULT_CENTER_Y;
            return;
        }
        double angle = 2.0 * Math.atan(planeRadius);
        float sourceRadius = (float) (angle / (Math.PI / 2.0));
        out[offset] = clamp01((float) (DEFAULT_CENTER_X + dx / planeRadius * sourceRadius * 0.5));
        out[offset + 1] = clamp01((float) (DEFAULT_CENTER_Y + dy / planeRadius * sourceRadius * 0.5));
    }

    public static void cylindricalSourcePoint(float x, float y, float fovDegrees,
                                              float[] out, int offset) {
        double halfFov = Math.toRadians(clampFov(fovDegrees, PROJECTION_CYLINDRICAL) / 2.0);
        double azimuth = (x * 2.0 - 1.0) * halfFov;
        double height = (y * 2.0 - 1.0) * halfFov;

        double sinAzimuth = Math.sin(azimuth);
        double cosAzimuth = Math.cos(azimuth);
        double norm = Math.sqrt(1.0 + height * height);
        double cosAngle = Math.max(-1.0, Math.min(1.0, cosAzimuth / norm));
        float sourceRadius = (float) (Math.acos(cosAngle) / (Math.PI / 2.0));

        double planar = Math.sqrt(sinAzimuth * sinAzimuth + height * height);
        double directionX = planar > EPSILON ? sinAzimuth / planar : 0.0;
        double directionY = planar > EPSILON ? height / planar : 0.0;

        out[offset] = clamp01((float) (DEFAULT_CENTER_X + directionX * sourceRadius * 0.5));
        out[offset + 1] = clamp01((float) (DEFAULT_CENTER_Y + directionY * sourceRadius * 0.5));
    }

    public static void sourcePoint(float x, float y, float fovDegrees,
                                   float centerX, float centerY,
                                   float[] out, int offset) {
        float halfFovTangent = halfFovTangent(fovDegrees);
        float planeX = (x * 2f - 1f) * halfFovTangent;
        float planeY = (y * 2f - 1f) * halfFovTangent;

        float planeRadius = (float) Math.hypot(planeX, planeY);
        float sourceRadius = sourceRadius(planeRadius);

        float directionX = planeRadius > EPSILON ? planeX / planeRadius : 0f;
        float directionY = planeRadius > EPSILON ? planeY / planeRadius : 0f;

        out[offset] = clamp01(centerX + directionX * sourceRadius * 0.5f);
        out[offset + 1] = clamp01(centerY + directionY * sourceRadius * 0.5f);
    }

    public static void sourcePoint(float x, float y, float fovDegrees, float[] out, int offset) {
        sourcePoint(x, y, fovDegrees, DEFAULT_CENTER_X, DEFAULT_CENTER_Y, out, offset);
    }

    public static float halfFovTangent(float fovDegrees) {
        return (float) Math.tan(Math.toRadians(clampFov(fovDegrees)) / 2.0);
    }

    public static float sourceRadius(float planeRadius) {
        return (float) (Math.atan(planeRadius) / (Math.PI / 2.0));
    }

    public static int shaderProjectionCode(String projection) {
        if (PROJECTION_CYLINDRICAL.equals(projection)) {
            return 1;
        }
        if (PROJECTION_STEREOGRAPHIC.equals(projection)) {
            return 2;
        }
        return 0;
    }

    public static float shaderParameter(float fovDegrees, String projection) {
        int code = shaderProjectionCode(projection);
        String effective = code == 1 ? PROJECTION_CYLINDRICAL
                : code == 2 ? PROJECTION_STEREOGRAPHIC : PROJECTION_RECTILINEAR;
        double halfFov = Math.toRadians(clampFov(fovDegrees, effective) / 2.0);
        if (code == 1) {
            return (float) halfFov;
        }
        if (code == 2) {
            return (float) Math.tan(halfFov / 2.0);
        }
        return (float) Math.tan(halfFov);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
