/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class StreamLayoutTable {

    private static volatile String compositeCameraId;

    private StreamLayoutTable() {
    }

    public static void setCompositeCameraId(String cameraId) {
        String old = compositeCameraId;
        compositeCameraId = cameraId;
        if (old == null ? cameraId != null : !old.equals(cameraId)) {
            com.kooo.evcam.AppLog.i("StreamLayoutTable", "composite camera " + old + " -> "
                    + cameraId + ", set by" + callers());
        }
    }

    private static String callers() {
        StringBuilder out = new StringBuilder();
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        for (int i = 0; i < stack.length; i++) {
            if ("setCompositeCameraId".equals(stack[i].getMethodName())) {
                for (int j = i + 1; j < Math.min(stack.length, i + 3); j++) {
                    out.append(' ').append(stack[j]);
                }
                break;
            }
        }
        return out.toString();
    }

    public static String compositeCameraId() {
        return compositeCameraId;
    }

    public static CompositeStreamGeometry.Stacking stackingFor(String cameraId,
                                                               int width, int height) {
        if (width <= 0 || height <= 0 || !isCompositeCamera(cameraId)) {
            return CompositeStreamGeometry.Stacking.NOT_COMPOSITE;
        }
        return CompositeStreamGeometry.Stacking.VERTICAL;
    }

    private static boolean isCompositeCamera(String cameraId) {
        String composite = compositeCameraId;
        return composite != null && composite.equals(cameraId);
    }

    public static void reset() {
        compositeCameraId = null;
    }
}
