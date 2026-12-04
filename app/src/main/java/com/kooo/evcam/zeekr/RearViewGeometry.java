/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import java.util.Locale;

public final class RearViewGeometry {

    public static final int REAR_CELL = 1;

    public static final float DEFAULT_PAN = 0.5f;

    private RearViewGeometry() {
    }

    public static float visibleFractionForFov(float fovDegrees) {
        float fov = FisheyeProjection.clampFov(fovDegrees, FisheyeProjection.PROJECTION_CYLINDRICAL);
        return Math.max(0.05f, Math.min(1f, fov / 180f));
    }

    public static float clampPan(float pan) {
        return Math.max(0f, Math.min(1f, pan));
    }

    public static final class Viewport {
        public final float x;
        public final float y;
        public final float width;
        public final float height;

        Viewport(float x, float y, float width, float height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public static Viewport full() {
            return new Viewport(0f, 0f, 1f, 1f);
        }

        public static Viewport forWindow(int windowWidth, int windowHeight, float pan) {
            return forWindow(windowWidth, windowHeight, pan, 1f);
        }

        public static Viewport forWindow(int windowWidth, int windowHeight,
                                         float pan, float visibleFraction) {
            if (windowWidth <= 0 || windowHeight <= 0) {
                return full();
            }
            float aspect = (float) windowWidth / windowHeight;

            float width = aspect >= 1f ? 1f : aspect;
            float height = aspect >= 1f ? 1f / aspect : 1f;

            float fraction = Math.max(0.05f, Math.min(1f, visibleFraction));
            width *= fraction;
            height *= fraction;

            float x = (1f - width) / 2f;
            float y = clampPan(pan) * (1f - height);
            return new Viewport(x, y, width, height);
        }

        public float verticalHeadroom() {
            return 1f - height;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "Viewport[%.3f,%.3f %.3fx%.3f]", x, y, width, height);
        }
    }

    public static final class ShaderRects {
        public final float laneOffsetX;
        public final float laneOffsetY;
        public final float laneScaleX;
        public final float laneScaleY;
        public final float viewOffsetX;
        public final float viewOffsetY;
        public final float viewScaleX;
        public final float viewScaleY;

        ShaderRects(float laneOffsetX, float laneOffsetY, float laneScaleX, float laneScaleY,
                    float viewOffsetX, float viewOffsetY, float viewScaleX, float viewScaleY) {
            this.laneOffsetX = laneOffsetX;
            this.laneOffsetY = laneOffsetY;
            this.laneScaleX = laneScaleX;
            this.laneScaleY = laneScaleY;
            this.viewOffsetX = viewOffsetX;
            this.viewOffsetY = viewOffsetY;
            this.viewScaleX = viewScaleX;
            this.viewScaleY = viewScaleY;
        }

        @Override
        public String toString() {
            return String.format(Locale.US,
                    "ShaderRects[lane %.3f,%.3f +%.3fx%.3f | view %.3f,%.3f +%.3fx%.3f]",
                    laneOffsetX, laneOffsetY, laneScaleX, laneScaleY,
                    viewOffsetX, viewOffsetY, viewScaleX, viewScaleY);
        }
    }

    public static ShaderRects toShaderRects(CompositeStreamGeometry.Plan plan,
                                            int laneIndex, Viewport viewport) {
        Viewport effective = viewport != null ? viewport : Viewport.full();
        float laneX = 0f;
        float laneY = 0f;
        float laneW = 1f;
        float laneH = 1f;

        if (plan != null && plan.isComposite()
                && laneIndex >= 0 && laneIndex < plan.laneCount()) {
            CompositeStreamGeometry.Lane lane = plan.lane(laneIndex);
            laneX = lane.u0;
            laneY = lane.v0;
            laneW = lane.u1 - lane.u0;
            laneH = lane.v1 - lane.v0;
        }

        return new ShaderRects(
                laneX, laneY, laneW, laneH,
                effective.x, effective.y, effective.width, effective.height);
    }

    public static float[] combinedSourceRect(CompositeStreamGeometry.Plan plan,
                                             int laneIndex, Viewport viewport) {
        ShaderRects r = toShaderRects(plan, laneIndex, viewport);
        return new float[]{
                r.laneOffsetX + r.viewOffsetX * r.laneScaleX,
                r.laneOffsetY + r.viewOffsetY * r.laneScaleY,
                r.viewScaleX * r.laneScaleX,
                r.viewScaleY * r.laneScaleY,
        };
    }

}
