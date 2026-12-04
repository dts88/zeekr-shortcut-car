/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.Locale;

public final class FpsRangePicker {

    private FpsRangePicker() {
    }

    public static final class Choice {
        public final int lower;
        public final int upper;

        public Choice(int lower, int upper) {
            this.lower = lower;
            this.upper = upper;
        }

        public boolean isFixed() {
            return lower == upper;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Choice)) {
                return false;
            }
            Choice that = (Choice) other;
            return lower == that.lower && upper == that.upper;
        }

        @Override
        public int hashCode() {
            return lower * 31 + upper;
        }

        @Override
        public String toString() {
            return String.format(Locale.US, "[%d,%d]", lower, upper);
        }
    }

    public static Choice pick(int[][] ranges, int targetFps) {
        if (ranges == null || ranges.length == 0 || targetFps <= 0) {
            return null;
        }

        Choice fixed = null;
        Choice containing = null;
        Choice nearest = null;
        int nearestDistance = Integer.MAX_VALUE;

        for (int[] range : ranges) {
            if (range == null || range.length < 2) {
                continue;
            }
            int lower = Math.min(range[0], range[1]);
            int upper = Math.max(range[0], range[1]);
            if (upper <= 0) {
                continue;
            }
            Choice candidate = new Choice(lower, upper);

            if (lower == targetFps && upper == targetFps) {
                fixed = candidate;
            }
            if (lower <= targetFps && targetFps <= upper) {
                if (containing == null || lower > containing.lower) {
                    containing = candidate;
                }
            }
            int distance = Math.abs(upper - targetFps);
            if (distance < nearestDistance
                    || (distance == nearestDistance && nearest != null && lower > nearest.lower)) {
                nearestDistance = distance;
                nearest = candidate;
            }
        }

        if (fixed != null) {
            return fixed;
        }
        if (containing != null) {
            return containing;
        }
        return nearest;
    }
}
