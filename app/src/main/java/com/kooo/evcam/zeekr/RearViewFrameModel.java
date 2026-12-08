/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class RearViewFrameModel {

    public static final int NONE = 0;
    public static final int LEFT = 1;
    public static final int TOP = 2;
    public static final int RIGHT = 4;
    public static final int BOTTOM = 8;
    public static final int MOVE = 16;

    private RearViewFrameModel() {
    }

    public static final class Frame {
        public final int x;
        public final int y;
        public final int width;
        public final int height;

        public Frame(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }
    }

    public static int hit(Frame frame, float px, float py, float reach) {
        if (px < frame.x - reach || px > frame.right() + reach
                || py < frame.y - reach || py > frame.bottom() + reach) {
            return NONE;
        }
        float insideX = Math.min(reach, frame.width / 4f);
        float insideY = Math.min(reach, frame.height / 4f);
        float toLeft = px - frame.x;
        float toRight = frame.right() - px;
        float toTop = py - frame.y;
        float toBottom = frame.bottom() - py;
        int grab = NONE;
        if (toLeft <= insideX && toLeft <= toRight) {
            grab |= LEFT;
        } else if (toRight <= insideX) {
            grab |= RIGHT;
        }
        if (toTop <= insideY && toTop <= toBottom) {
            grab |= TOP;
        } else if (toBottom <= insideY) {
            grab |= BOTTOM;
        }
        if (grab != NONE) {
            return grab;
        }
        return toLeft >= 0 && toRight >= 0 && toTop >= 0 && toBottom >= 0 ? MOVE : NONE;
    }

    public static Frame resize(Frame start, int grab, float dx, float dy, int minSize,
                               int maxWidth, int maxHeight, int boundsWidth, int boundsHeight) {
        int left = start.x;
        int top = start.y;
        int right = start.right();
        int bottom = start.bottom();
        if ((grab & LEFT) != 0) {
            left = clamp(Math.round(start.x + dx),
                    Math.max(0, right - maxWidth), right - minSize);
        } else if ((grab & RIGHT) != 0) {
            right = clamp(Math.round(start.right() + dx),
                    left + minSize, Math.min(boundsWidth, left + maxWidth));
        }
        if ((grab & TOP) != 0) {
            top = clamp(Math.round(start.y + dy),
                    Math.max(0, bottom - maxHeight), bottom - minSize);
        } else if ((grab & BOTTOM) != 0) {
            bottom = clamp(Math.round(start.bottom() + dy),
                    top + minSize, Math.min(boundsHeight, top + maxHeight));
        }
        return new Frame(left, top, right - left, bottom - top);
    }

    public static Frame move(Frame start, float dx, float dy, int boundsWidth, int boundsHeight) {
        return keepInside(Math.round(start.x + dx), Math.round(start.y + dy),
                start.width, start.height, boundsWidth, boundsHeight);
    }

    public static Frame keepInside(int x, int y, int width, int height, int boundsWidth, int boundsHeight) {
        int w = Math.max(0, Math.min(width, boundsWidth));
        int h = Math.max(0, Math.min(height, boundsHeight));
        return new Frame(clamp(x, 0, boundsWidth - w), clamp(y, 0, boundsHeight - h), w, h);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
