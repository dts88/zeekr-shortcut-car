/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

public final class ProfileResolution {

    public static final class Size {
        public final int width;
        public final int height;

        Size(int width, int height) {
            this.width = width;
            this.height = height;
        }

        public boolean specified() {
            return width > 0 && height > 0;
        }

        @Override
        public String toString() {
            return specified() ? width + "x" + height : "不指定";
        }
    }

    public static final Size UNSPECIFIED = new Size(0, 0);

    private ProfileResolution() {
    }

    public static Size resolve(String intent, int[] probed, int[] declaredMax) {
        if (intent == null || intent.isEmpty() || StreamSpec.RESOLUTION_AUTO.equals(intent)) {
            return probed != null ? new Size(probed[0], probed[1]) : UNSPECIFIED;
        }
        if (StreamSpec.RESOLUTION_MAX.equals(intent)) {
            return declaredMax != null ? new Size(declaredMax[0], declaredMax[1]) : UNSPECIFIED;
        }
        int[] parsed = parse(intent);
        return parsed != null ? new Size(parsed[0], parsed[1]) : UNSPECIFIED;
    }

    public static int[] parse(String text) {
        if (text == null) {
            return null;
        }
        int split = text.indexOf('x');
        if (split <= 0 || split >= text.length() - 1) {
            return null;
        }
        try {
            int width = Integer.parseInt(text.substring(0, split).trim());
            int height = Integer.parseInt(text.substring(split + 1).trim());
            return width > 0 && height > 0 ? new int[]{width, height} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
