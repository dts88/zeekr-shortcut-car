/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.util.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class ZeekrCompositeProfile {

    public static final String CAR_MODEL = "zeekr_7x";

    private static final int[][] KNOWN_SIZES = {
            {1280, 5140},
    };

    public static final int RECOMMENDED_BITRATE_BPS = 28_000_000;

    public static final int ECONOMY_BITRATE_BPS = 14_000_000;

    public static final int RECOMMENDED_FPS = 20;

    private ZeekrCompositeProfile() {
    }

    public static Size selectCompositeSize(Size[] declaredSizes) {
        if (declaredSizes == null || declaredSizes.length == 0) {
            return null;
        }
        int[][] pairs = new int[declaredSizes.length][2];
        for (int i = 0; i < declaredSizes.length; i++) {
            Size declared = declaredSizes[i];
            pairs[i][0] = declared == null ? 0 : declared.getWidth();
            pairs[i][1] = declared == null ? 0 : declared.getHeight();
        }
        int index = selectCompositeIndex(pairs);
        return index < 0 ? null : declaredSizes[index];
    }

    static int selectCompositeIndex(int[][] declared) {
        if (declared == null) {
            return -1;
        }

        for (int[] known : KNOWN_SIZES) {
            for (int i = 0; i < declared.length; i++) {
                if (declared[i] != null
                        && declared[i][0] == known[0]
                        && declared[i][1] == known[1]) {
                    return i;
                }
            }
        }

        int best = -1;
        long bestArea = -1L;
        for (int i = 0; i < declared.length; i++) {
            int[] size = declared[i];
            if (size == null || !CompositeStreamGeometry.looksLikeCompositeByRatio(size[0], size[1])) {
                continue;
            }
            long area = (long) size[0] * size[1];
            if (area > bestArea) {
                bestArea = area;
                best = i;
            }
        }
        return best;
    }

    public static List<Size> listCompositeCandidates(Size[] declaredSizes) {
        List<Size> candidates = new ArrayList<>();
        if (declaredSizes == null) {
            return candidates;
        }
        for (Size declared : declaredSizes) {
            if (declared != null
                    && CompositeStreamGeometry.looksLikeCompositeByRatio(
                            declared.getWidth(), declared.getHeight())) {
                candidates.add(declared);
            }
        }
        Collections.sort(candidates, new Comparator<Size>() {
            @Override
            public int compare(Size a, Size b) {
                long areaA = (long) a.getWidth() * a.getHeight();
                long areaB = (long) b.getWidth() * b.getHeight();
                return Long.compare(areaB, areaA);
            }
        });
        return candidates;
    }

    public static int recommendedBitrate(Size size) {
        if (size == null) {
            return RECOMMENDED_BITRATE_BPS;
        }
        long pixels = (long) size.getWidth() * size.getHeight();
        long reference = 1280L * 5140L;
        long scaled = RECOMMENDED_BITRATE_BPS * pixels / reference;
        return (int) Math.max(6_000_000L, Math.min(40_000_000L, scaled));
    }

    public static boolean isKnownSize(Size size) {
        if (size == null) {
            return false;
        }
        for (int[] known : KNOWN_SIZES) {
            if (size.getWidth() == known[0] && size.getHeight() == known[1]) {
                return true;
            }
        }
        return false;
    }

    public static String describe(Size size) {
        if (size == null) {
            return "未检测到合成流";
        }
        CompositeStreamGeometry.Plan plan =
                CompositeStreamGeometry.analyse(StreamLayoutTable.compositeCameraId(), size.getWidth(), size.getHeight());
        String origin = isKnownSize(size) ? "已知实测尺寸" : "按长宽比推断";
        return size.getWidth() + "x" + size.getHeight() + "（" + origin + "）\n" + plan.note;
    }
}
