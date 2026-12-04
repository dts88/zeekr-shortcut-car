/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.graphics.Matrix;
import android.graphics.RectF;

public final class LaneSurfaceMatrix {

    private LaneSurfaceMatrix() {
    }

    public static boolean build(Matrix out, int viewWidth, int viewHeight,
                                int bufferWidth, int bufferHeight,
                                int rotation, boolean mirrored,
                                float cropTop, float cropBottom, float cropLeft, float cropRight,
                                float scaleX, float scaleY,
                                float translateX, float translateY, String fit) {
        out.reset();
        if (viewWidth <= 0 || viewHeight <= 0) {
            return false;
        }
        float squash = 1f;
        if (bufferWidth > 0 && bufferHeight > 0) {
            squash = ((float) bufferWidth / bufferHeight)
                    * ((float) viewHeight / viewWidth);
        }
        int turn = LaneOrientation.normalise(rotation);
        boolean quarterTurn = LaneOrientation.quarterTurn(turn);
        boolean crop = LaneOrientation.CROP_SUPPORTED;
        LaneOrientation o = LaneOrientation.sourceSpace(turn,
                crop ? cropTop : 0f, crop ? cropBottom : 0f,
                crop ? cropLeft : 0f, crop ? cropRight : 0f,
                scaleX, scaleY, translateX, translateY);

        boolean cropped = o.cropTop != 0f || o.cropBottom != 0f
                || o.cropLeft != 0f || o.cropRight != 0f;
        boolean zoomed = o.scaleX != 1f || o.scaleY != 1f;
        boolean panned = o.translateX != 0f || o.translateY != 0f;
        boolean fills = com.kooo.evcam.profile.LaneLayout.FILL.equals(fit);
        if (turn == 0 && !mirrored && !cropped && !zoomed && !panned && !fills) {
            return false;
        }

        float keepX = 1f - clampFraction(o.cropLeft) - clampFraction(o.cropRight);
        float keepY = 1f - clampFraction(o.cropTop) - clampFraction(o.cropBottom);
        if (keepX <= 0.01f || keepY <= 0.01f) {
            keepX = 1f;
            keepY = 1f;
        }
        float left = clampFraction(o.cropLeft) * viewWidth;
        float top = clampFraction(o.cropTop) * viewHeight;
        RectF window = new RectF(left, top,
                left + keepX * viewWidth, top + keepY * viewHeight);

        float safeScaleX = o.scaleX > 0.05f ? o.scaleX : 1f;
        float safeScaleY = o.scaleY > 0.05f ? o.scaleY : 1f;
        if (safeScaleX != 1f || safeScaleY != 1f) {
            float cx = window.centerX();
            float cy = window.centerY();
            float halfW = window.width() / 2f / safeScaleX;
            float halfH = window.height() / 2f / safeScaleY;
            window.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        }
        if (o.translateX != 0f || o.translateY != 0f) {
            window.offset(-o.translateX * window.width(), -o.translateY * window.height());
        }
        if (window.width() <= 0f || window.height() <= 0f) {
            return false;
        }

        float pictureAspect = window.width() / window.height() * squash;
        float shownAspect = quarterTurn ? 1f / pictureAspect : pictureAspect;
        float viewAspect = (float) viewWidth / viewHeight;
        float destWidth = viewWidth;
        float destHeight = viewHeight;
        if (com.kooo.evcam.profile.LaneLayout.FILL.equals(fit)) {
            if (shownAspect > viewAspect) {
                float keep = viewAspect / shownAspect;
                float centre = quarterTurn ? window.centerY() : window.centerX();
                float half = (quarterTurn ? window.height() : window.width()) / 2f * keep;
                if (quarterTurn) {
                    window.top = centre - half;
                    window.bottom = centre + half;
                } else {
                    window.left = centre - half;
                    window.right = centre + half;
                }
            } else if (shownAspect < viewAspect) {
                float keep = shownAspect / viewAspect;
                float centre = quarterTurn ? window.centerX() : window.centerY();
                float half = (quarterTurn ? window.width() : window.height()) / 2f * keep;
                if (quarterTurn) {
                    window.left = centre - half;
                    window.right = centre + half;
                } else {
                    window.top = centre - half;
                    window.bottom = centre + half;
                }
            }
        } else {
            if (shownAspect < viewAspect) {
                destWidth = viewHeight * shownAspect;
            } else if (shownAspect > viewAspect) {
                destHeight = viewWidth / shownAspect;
            }
        }
        float cx = viewWidth / 2f;
        float cy = viewHeight / 2f;
        RectF dest = new RectF(cx - destWidth / 2f, cy - destHeight / 2f,
                cx + destWidth / 2f, cy + destHeight / 2f);
        if (quarterTurn) {
            float halfW = dest.height() / 2f;
            float halfH = dest.width() / 2f;
            dest.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
        }

        out.setRectToRect(window, dest, Matrix.ScaleToFit.FILL);
        if (turn != 0) {
            out.postRotate(turn, cx, cy);
        }
        if (mirrored) {
            out.postScale(-1f, 1f, cx, cy);
        }
        return true;
    }

    private static float clampFraction(float value) {
        return value < 0f ? 0f : (value > 0.9f ? 0.9f : value);
    }
}
