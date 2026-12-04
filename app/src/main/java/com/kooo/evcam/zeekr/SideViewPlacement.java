/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class SideViewPlacement {

    static final int HEIGHT_PERCENT = 33;
    static final int EDGE_PERCENT = 3;
    static final float ASPECT = 2.2f;
    static final int MIN_HEIGHT_PERMILLE = 120;

    private SideViewPlacement() {
    }

    public static final class Rect {
        public final int left;
        public final int top;
        public final int width;
        public final int height;

        Rect(int left, int top, int width, int height) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }

        public int right() {
            return left + width;
        }

        public int bottom() {
            return top + height;
        }
    }

    public static final class Spec {
        public static final Spec DEFAULT = new Spec(HEIGHT_PERCENT * 10, EDGE_PERCENT * 10, -1);

        public final int height;
        public final int edge;
        public final int top;

        public Spec(int height, int edge, int top) {
            this.height = height;
            this.edge = edge;
            this.top = top;
        }

        public boolean isDefault() {
            return height == DEFAULT.height && edge == DEFAULT.edge && top == DEFAULT.top;
        }
    }

    public static Rect compute(int screenWidth, int screenHeight, int lane) {
        return compute(screenWidth, screenHeight, lane, Spec.DEFAULT);
    }

    public static Rect compute(int screenWidth, int screenHeight, int lane, Spec spec) {
        Rect left = left(screenWidth, screenHeight, spec);
        return lane == LaneCycle.LEFT ? left : mirror(left, Math.max(1, screenWidth));
    }

    static Rect left(int screenWidth, int screenHeight, Spec spec) {
        int w = Math.max(1, screenWidth);
        int h = Math.max(1, screenHeight);
        int permille = Math.max(MIN_HEIGHT_PERMILLE, Math.min(1000, spec.height));
        int height = Math.max(1, Math.round(h * permille / 1000f));
        int width = Math.round(height * ASPECT);
        if (width > w) {
            width = w;
            height = Math.max(1, Math.min(height, Math.round(w / ASPECT)));
        }
        int edge = Math.max(0, Math.min(Math.round(w * Math.max(0, spec.edge) / 1000f), maxEdge(w, width)));
        int top = spec.top < 0 ? Math.max(0, (h - height) / 2)
                : Math.max(0, Math.min(Math.round(h * spec.top / 1000f), h - height));
        return new Rect(edge, top, width, height);
    }

    static int maxEdge(int screenWidth, int width) {
        return Math.max(0, (screenWidth - width) / 2);
    }

    static Rect mirror(Rect r, int screenWidth) {
        return new Rect(screenWidth - r.left - r.width, r.top, r.width, r.height);
    }

    static Spec toSpec(int screenWidth, int screenHeight, Rect left) {
        int w = Math.max(1, screenWidth);
        int h = Math.max(1, screenHeight);
        return new Spec(Math.round(left.height * 1000f / h), Math.round(left.left * 1000f / w),
                Math.round(left.top * 1000f / h));
    }
}
