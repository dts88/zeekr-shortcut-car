/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class RearViewTouchModel {

    public enum Zone {
        MOVE_WINDOW,
        ADJUST_CROP
    }

    public enum Dock {
        NONE, LEFT, RIGHT
    }

    private RearViewTouchModel() {
    }

    public static Zone zoneFor(float x, int viewWidth) {
        if (viewWidth <= 0) {
            return Zone.MOVE_WINDOW;
        }
        float third = viewWidth / 3f;
        return (x >= third && x < third * 2f) ? Zone.ADJUST_CROP : Zone.MOVE_WINDOW;
    }

    public static Dock dockedAt(int x, int width, int screenW) {
        if (width <= 0 || screenW <= 0) {
            return Dock.NONE;
        }
        if (x < 0) {
            return Dock.LEFT;
        }
        if (x + width > screenW) {
            return Dock.RIGHT;
        }
        return Dock.NONE;
    }

    public static int flushX(Dock dock, int width, int screenW) {
        switch (dock) {
            case LEFT:
                return 0;
            case RIGHT:
                return screenW - width;
            default:
                return 0;
        }
    }

    public static boolean shouldUndock(Dock dock, float dx, float velocityX,
                                       int minDistancePx, float minFlingVelocity) {
        if (dock == Dock.NONE) {
            return false;
        }
        float inward = dock == Dock.RIGHT ? -dx : dx;
        float inwardVelocity = dock == Dock.RIGHT ? -velocityX : velocityX;
        if (inward >= minDistancePx) {
            return true;
        }
        return minFlingVelocity > 0 && inwardVelocity >= minFlingVelocity;
    }

    public static long glideDurationMs(int distancePx, float velocityPxPerSec,
                                       long minMs, long maxMs) {
        int distance = Math.abs(distancePx);
        if (distance == 0) {
            return minMs;
        }
        float speed = Math.abs(velocityPxPerSec);
        if (speed < 1f) {
            speed = DEFAULT_GLIDE_SPEED;
        }
        long duration = (long) (distance * 1000f / speed);
        return Math.max(minMs, Math.min(maxMs, duration));
    }

    private static final float DEFAULT_GLIDE_SPEED = 2600f;

    public static final class PinchResult {
        public final int x;
        public final int y;
        public final int width;
        public final int height;

        PinchResult(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    public static PinchResult pinch(int startX, int startY, int startWidth, int startHeight,
                                    float anchorRatioX, float anchorRatioY,
                                    float focusX, float focusY, float rawFactor,
                                    int minSize, int screenWidth, int screenHeight) {
        if (startWidth <= 0 || startHeight <= 0) {
            return new PinchResult(startX, startY, startWidth, startHeight);
        }
        float smallest = Math.max((float) minSize / startWidth, (float) minSize / startHeight);
        float largest = Math.min((float) Math.max(screenWidth, minSize) / startWidth,
                (float) Math.max(screenHeight, minSize) / startHeight);
        largest = Math.max(largest, smallest);
        float factor = Math.max(smallest, Math.min(largest, rawFactor));

        int width = Math.round(startWidth * factor);
        int height = Math.round(startHeight * factor);
        int x = Math.round(focusX - anchorRatioX * width);
        int y = Math.round(focusY - anchorRatioY * height);
        return new PinchResult(x, y, width, height);
    }

    public static boolean isHorizontalIntent(float dx, float dy) {
        return Math.abs(dx) > Math.abs(dy);
    }

    public static boolean isDeliberateSwipe(float dx, float velocityX,
                                            int minDistancePx, float minFlingVelocity) {
        if (Math.abs(dx) >= minDistancePx) {
            return true;
        }
        return minFlingVelocity > 0
                && Math.abs(velocityX) >= minFlingVelocity
                && Math.signum(velocityX) == Math.signum(dx)
                && dx != 0f;
    }

    public static float panShiftForDrag(float dy, int viewHeight, float headroom) {
        if (viewHeight <= 0 || headroom <= 0f) {
            return 0f;
        }
        return -(dy / viewHeight);
    }

    public static final float DOCK_OFFSCREEN_FRACTION = 0.5f;

    public static Dock deliberateDock(int windowX, int width, int screenW,
                                      float velocityX, float minFlingVelocity) {
        if (screenW <= 0 || width <= 0) {
            return Dock.NONE;
        }
        int offLeft = Math.max(0, -windowX);
        int offRight = Math.max(0, windowX + width - screenW);

        if (offLeft == 0 && offRight == 0) {
            return Dock.NONE;
        }

        float needed = width * DOCK_OFFSCREEN_FRACTION;
        if (offLeft >= needed) {
            return Dock.LEFT;
        }
        if (offRight >= needed) {
            return Dock.RIGHT;
        }

        if (minFlingVelocity > 0) {
            if (velocityX <= -minFlingVelocity && offLeft > 0) {
                return Dock.LEFT;
            }
            if (velocityX >= minFlingVelocity && offRight > 0) {
                return Dock.RIGHT;
            }
        }
        return Dock.NONE;
    }

    public static int dockedX(Dock dock, int windowX, int width, int screenW, int peekWidth) {
        switch (dock) {
            case LEFT:
                return peekWidth - width;
            case RIGHT:
                return screenW - peekWidth;
            default:
                return windowX;
        }
    }


    public static int clampX(int x, int width, int screenW, int peekWidth) {
        if (width >= screenW) {
            return Math.max(screenW - width, Math.min(0, x));
        }
        int min = peekWidth - width;
        int max = screenW - peekWidth;
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, x));
    }

    public static int clampY(int y, int height, int screenH) {
        int max = screenH - height;
        if (max < 0) {
            return 0;
        }
        return Math.max(0, Math.min(max, y));
    }
}
