/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import java.util.Locale;

public final class CompositeStreamGeometry {

    public static final int LANE_COUNT = 4;

    private static final float STRIP_RATIO_THRESHOLD = 3.2f;

    private static final float MAX_BAND_FRACTION = 0.125f;

    private static final int BAND_COUNT = LANE_COUNT + 1;

    private CompositeStreamGeometry() {
    }

    public enum Stacking {
        VERTICAL,
        HORIZONTAL,
        NOT_COMPOSITE
    }

    public static final class Lane {
        public final int index;
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final float u0;
        public final float v0;
        public final float u1;
        public final float v1;

        Lane(int index, int x, int y, int width, int height, int frameWidth, int frameHeight) {
            this.index = index;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.u0 = (float) x / frameWidth;
            this.v0 = (float) y / frameHeight;
            this.u1 = (float) (x + width) / frameWidth;
            this.v1 = (float) (y + height) / frameHeight;
        }

        public float aspect() {
            return height == 0 ? 0f : (float) width / height;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "Lane%d[%d,%d %dx%d]", index, x, y, width, height);
        }
    }

    public static final class Plan {
        public final Stacking stacking;
        public final int frameWidth;
        public final int frameHeight;
        public final int laneSizePx;
        public final int bandPx;
        public final boolean bandsDetected;
        public final Lane[] lanes;
        public final String note;

        Plan(Stacking stacking, int frameWidth, int frameHeight, int laneSizePx,
             int bandPx, boolean bandsDetected, Lane[] lanes, String note) {
            this.stacking = stacking;
            this.frameWidth = frameWidth;
            this.frameHeight = frameHeight;
            this.laneSizePx = laneSizePx;
            this.bandPx = bandPx;
            this.bandsDetected = bandsDetected;
            this.lanes = lanes;
            this.note = note;
        }

        public boolean isComposite() {
            return stacking != Stacking.NOT_COMPOSITE;
        }

        public int laneCount() {
            return lanes.length;
        }

        public Lane lane(int index) {
            return lanes[index];
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "%dx%d %s lane=%dpx band=%dpx (%s)",
                    frameWidth, frameHeight, stacking, laneSizePx, bandPx, note);
        }
    }

    public static boolean looksLikeComposite(int frameWidth, int frameHeight) {
        return looksLikeComposite(null, frameWidth, frameHeight);
    }

    public static boolean looksLikeComposite(String cameraId, int frameWidth, int frameHeight) {
        return detectStacking(cameraId, frameWidth, frameHeight) != Stacking.NOT_COMPOSITE;
    }

    public static boolean looksLikeCompositeByRatio(int frameWidth, int frameHeight) {
        if (frameWidth <= 0 || frameHeight <= 0) {
            return false;
        }
        return (float) frameWidth / frameHeight >= STRIP_RATIO_THRESHOLD
                || (float) frameHeight / frameWidth >= STRIP_RATIO_THRESHOLD;
    }

    public static Plan analyse(String cameraId, int frameWidth, int frameHeight) {
        return analyse(frameWidth, frameHeight,
                detectStacking(cameraId, frameWidth, frameHeight));
    }

    public static Stacking detectStacking(String cameraId, int frameWidth, int frameHeight) {
        return StreamLayoutTable.stackingFor(cameraId, frameWidth, frameHeight);
    }

    static Stacking detectStacking(int frameWidth, int frameHeight) {
        return detectStacking(null, frameWidth, frameHeight);
    }

    private static Plan analyse(int frameWidth, int frameHeight, Stacking stacking) {
        if (frameWidth <= 0) {
            throw new IllegalArgumentException("frameWidth must be positive, got " + frameWidth);
        }
        if (frameHeight <= 0) {
            throw new IllegalArgumentException("frameHeight must be positive, got " + frameHeight);
        }
        if (stacking == Stacking.NOT_COMPOSITE) {
            Lane[] single = {new Lane(0, 0, 0, frameWidth, frameHeight, frameWidth, frameHeight)};
            return new Plan(stacking, frameWidth, frameHeight, Math.min(frameWidth, frameHeight),
                    0, false, single, frameWidth + "x" + frameHeight + " 不在已知的合成流尺寸里，按单画面处理");
        }

        boolean vertical = stacking == Stacking.VERTICAL;
        int along = vertical ? frameHeight : frameWidth;
        int across = vertical ? frameWidth : frameHeight;

        Split split = splitAlongAxis(along, across);
        Lane[] lanes = new Lane[LANE_COUNT];
        for (int i = 0; i < LANE_COUNT; i++) {
            int start = split.startOf(i);
            int size = split.laneSize;

            int x;
            int y;
            int w;
            int h;
            if (vertical) {
                x = 0;
                y = start;
                w = frameWidth;
                h = size;
            } else {
                x = start;
                y = 0;
                w = size;
                h = frameHeight;
            }

            lanes[i] = new Lane(i, x, y, w, h, frameWidth, frameHeight);
        }

        String note = split.bandsDetected
                ? String.format(Locale.US, "识别到 %d 条 %dpx 分隔带，画面边长 %dpx",
                        BAND_COUNT, split.bandPx, split.laneSize)
                : String.format(Locale.US, "未匹配分隔带排布（余量 %dpx），按 %d 等分回退",
                        along - across * LANE_COUNT, LANE_COUNT);
        return new Plan(stacking, frameWidth, frameHeight, split.laneSize,
                split.bandPx, split.bandsDetected, lanes, note);
    }

    private static Split splitAlongAxis(int along, int across) {
        int slack = along - across * LANE_COUNT;
        boolean plausible = slack >= 0 && slack <= across * MAX_BAND_FRACTION;
        if (plausible) {
            return new Split(across, slack / BAND_COUNT, true);
        }
        return new Split(along / LANE_COUNT, 0, false);
    }

    private static final class Split {
        final int laneSize;
        final int bandPx;
        final boolean bandsDetected;

        Split(int laneSize, int bandPx, boolean bandsDetected) {
            this.laneSize = laneSize;
            this.bandPx = bandPx;
            this.bandsDetected = bandsDetected;
        }

        int startOf(int index) {
            if (bandsDetected) {
                return bandPx + index * (laneSize + bandPx);
            }
            return index * laneSize;
        }
    }
}
