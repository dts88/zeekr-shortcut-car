/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class SideViewFrames {

    public static final int NO_FRAME = 0;
    public static final int LEFT_FRAME = 1;
    public static final int RIGHT_FRAME = 2;

    private SideViewFrames() {
    }

    public static final class Grab {
        public final int frame;
        public final int part;

        Grab(int frame, int part) {
            this.frame = frame;
            this.part = part;
        }

        public boolean any() {
            return frame != NO_FRAME && part != RearViewFrameModel.NONE;
        }
    }

    public static SideViewPlacement.Rect right(SideViewPlacement.Rect left, int boundsWidth) {
        return SideViewPlacement.mirror(left, boundsWidth);
    }

    public static Grab hit(SideViewPlacement.Rect left, int boundsWidth, float px, float py, float reach) {
        SideViewPlacement.Rect right = right(left, boundsWidth);
        int onLeft = RearViewFrameModel.hit(frame(left), px, py, reach);
        int onRight = RearViewFrameModel.hit(frame(right), px, py, reach);
        boolean leftEdge = onLeft != RearViewFrameModel.NONE && onLeft != RearViewFrameModel.MOVE;
        boolean rightEdge = onRight != RearViewFrameModel.NONE && onRight != RearViewFrameModel.MOVE;
        if (leftEdge && rightEdge) {
            return closer(left, right, px, py) ? new Grab(LEFT_FRAME, onLeft) : new Grab(RIGHT_FRAME, onRight);
        }
        if (leftEdge) {
            return new Grab(LEFT_FRAME, onLeft);
        }
        if (rightEdge) {
            return new Grab(RIGHT_FRAME, onRight);
        }
        if (onLeft == RearViewFrameModel.MOVE && onRight == RearViewFrameModel.MOVE) {
            return closer(left, right, px, py) ? new Grab(LEFT_FRAME, onLeft) : new Grab(RIGHT_FRAME, onRight);
        }
        if (onLeft == RearViewFrameModel.MOVE) {
            return new Grab(LEFT_FRAME, onLeft);
        }
        if (onRight == RearViewFrameModel.MOVE) {
            return new Grab(RIGHT_FRAME, onRight);
        }
        return new Grab(NO_FRAME, RearViewFrameModel.NONE);
    }

    public static SideViewPlacement.Rect drag(SideViewPlacement.Rect start, Grab grab, float dx, float dy,
                                              int boundsWidth, int boundsHeight) {
        if (!grab.any()) {
            return start;
        }
        int part = grab.part;
        if (grab.frame == RIGHT_FRAME) {
            dx = -dx;
            part = swapSides(part);
        }
        if (part == RearViewFrameModel.MOVE) {
            return fit(Math.round(start.left + dx), Math.round(start.top + dy), start.height, boundsWidth, boundsHeight);
        }
        return resize(start, part, dx, dy, boundsWidth, boundsHeight);
    }

    public static SideViewPlacement.Rect pinch(SideViewPlacement.Rect start, float anchorX, float anchorY,
                                               float focusX, float focusY, float scale,
                                               int boundsWidth, int boundsHeight) {
        int height = Math.round(start.height * scale);
        int width = Math.round(height * SideViewPlacement.ASPECT);
        return fit(Math.round(focusX - anchorX * width), Math.round(focusY - anchorY * height), height,
                boundsWidth, boundsHeight);
    }

    public static SideViewPlacement.Rect fit(int x, int y, int height, int boundsWidth, int boundsHeight) {
        int w = Math.max(1, boundsWidth);
        int h = Math.max(1, boundsHeight);
        int maxHeight = Math.max(1, Math.min(h, (int) Math.floor(w / SideViewPlacement.ASPECT)));
        int minHeight = Math.min(maxHeight, Math.max(1, Math.round(h * SideViewPlacement.MIN_HEIGHT_PERMILLE / 1000f)));
        int fittedHeight = Math.max(minHeight, Math.min(maxHeight, height));
        int fittedWidth = Math.min(w, Math.round(fittedHeight * SideViewPlacement.ASPECT));
        int left = Math.max(0, Math.min(x, SideViewPlacement.maxEdge(w, fittedWidth)));
        int top = Math.max(0, Math.min(y, h - fittedHeight));
        return new SideViewPlacement.Rect(left, top, fittedWidth, fittedHeight);
    }

    private static SideViewPlacement.Rect resize(SideViewPlacement.Rect start, int part, float dx, float dy,
                                                 int boundsWidth, int boundsHeight) {
        int w = Math.max(1, boundsWidth);
        int h = Math.max(1, boundsHeight);
        boolean dragLeft = (part & RearViewFrameModel.LEFT) != 0;
        boolean dragRight = (part & RearViewFrameModel.RIGHT) != 0;
        boolean dragTop = (part & RearViewFrameModel.TOP) != 0;
        boolean dragBottom = (part & RearViewFrameModel.BOTTOM) != 0;
        float growX = dragLeft ? -dx : dx;
        float growY = dragTop ? -dy : dy;
        float wantHeight;
        if ((dragLeft || dragRight) && (dragTop || dragBottom)) {
            float diagonal = (float) Math.sqrt((float) start.width * start.width + (float) start.height * start.height);
            float along = (growX * start.width + growY * start.height) / diagonal;
            wantHeight = start.height * (diagonal + along) / diagonal;
        } else if (dragLeft || dragRight) {
            wantHeight = (start.width + growX) / SideViewPlacement.ASPECT;
        } else {
            wantHeight = start.height + growY;
        }
        float cx = start.left + start.width / 2f;
        float cy = start.top + start.height / 2f;
        float capWidth = dragLeft ? start.right() : dragRight ? w - 2f * start.left : 2f * cx;
        float capHeight = dragTop ? start.bottom() : dragBottom ? h - start.top : 2f * Math.min(cy, h - cy);
        wantHeight = Math.min(wantHeight, Math.min(capHeight, capWidth / SideViewPlacement.ASPECT));
        SideViewPlacement.Rect sized = fit(start.left, start.top, Math.round(wantHeight), w, h);
        float x = dragLeft ? start.right() - sized.width : dragRight ? start.left : cx - sized.width / 2f;
        float y = dragTop ? start.bottom() - sized.height : dragBottom ? start.top : cy - sized.height / 2f;
        return fit(Math.round(x), Math.round(y), sized.height, w, h);
    }

    private static int swapSides(int part) {
        int out = part & ~(RearViewFrameModel.LEFT | RearViewFrameModel.RIGHT);
        if ((part & RearViewFrameModel.LEFT) != 0) {
            out |= RearViewFrameModel.RIGHT;
        }
        if ((part & RearViewFrameModel.RIGHT) != 0) {
            out |= RearViewFrameModel.LEFT;
        }
        return out;
    }

    private static boolean closer(SideViewPlacement.Rect left, SideViewPlacement.Rect right, float px, float py) {
        return distance(left, px, py) <= distance(right, px, py);
    }

    private static float distance(SideViewPlacement.Rect r, float px, float py) {
        float cx = r.left + r.width / 2f;
        float cy = r.top + r.height / 2f;
        return (px - cx) * (px - cx) + (py - cy) * (py - cy);
    }

    private static RearViewFrameModel.Frame frame(SideViewPlacement.Rect r) {
        return new RearViewFrameModel.Frame(r.left, r.top, r.width, r.height);
    }
}
