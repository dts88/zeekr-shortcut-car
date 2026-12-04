/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

public final class PlaybackViewport {

    public static final int NO_CELL = -1;

    public static final int CELL_COUNT = 4;

    public static final int INFO_BAR_HEIGHT = 100;

    private PlaybackViewport() {
    }

    public static int infoBarInset(int videoWidth, int videoHeight, boolean grid) {
        if (!grid || videoWidth <= 0 || videoHeight <= INFO_BAR_HEIGHT) {
            return 0;
        }
        float asIs = Math.abs(cellRatio(videoWidth, videoHeight) - 1f);
        float withoutBar = Math.abs(cellRatio(videoWidth, videoHeight - INFO_BAR_HEIGHT) - 1f);
        return withoutBar < asIs && hasSquareCells(videoWidth, videoHeight - INFO_BAR_HEIGHT)
                ? INFO_BAR_HEIGHT : 0;
    }

    private static float cellRatio(int width, int height) {
        return ((float) width / 2f) / ((float) height / 2f);
    }

    public static int cellAt(float x, float y, int viewWidth, int viewHeight) {
        if (viewWidth <= 0 || viewHeight <= 0) {
            return NO_CELL;
        }
        int column = x < viewWidth / 2f ? 0 : 1;
        int row = y < viewHeight / 2f ? 0 : 1;
        return row * 2 + column;
    }

    public static int cellAtInPicture(float x, float y, int imageWidth, int imageHeight,
                                      int viewWidth, int viewHeight) {
        return cellAtInPicture(x, y, imageWidth, imageHeight, 0, viewWidth, viewHeight);
    }

    public static int cellAtInPicture(float x, float y, int imageWidth, int imageHeight,
                                      int bottomInset, int viewWidth, int viewHeight) {
        float[] r = imageRects(NO_CELL, imageWidth, imageHeight, viewWidth, viewHeight);
        if (r == null) {
            return NO_CELL;
        }
        float left = r[4];
        float top = r[5];
        float right = r[6];
        float bottom = r[7];
        float contentBottom = top + (bottom - top) * contentFraction(imageHeight, bottomInset);
        if (x < left || x > right || y < top || y > contentBottom) {
            return NO_CELL;
        }
        int column = x < (left + right) / 2f ? 0 : 1;
        int row = y < (top + contentBottom) / 2f ? 0 : 1;
        return row * 2 + column;
    }

    private static float contentFraction(int height, int bottomInset) {
        if (height <= 0 || bottomInset <= 0 || bottomInset >= height) {
            return 1f;
        }
        return (float) (height - bottomInset) / height;
    }

    public static float[] transformRects(int cell, int videoWidth, int videoHeight,
                                         int viewWidth, int viewHeight) {
        return transformRects(cell, videoWidth, videoHeight, 0, viewWidth, viewHeight);
    }

    public static float[] transformRects(int cell, int videoWidth, int videoHeight,
                                         int bottomInset, int viewWidth, int viewHeight) {
        if (videoWidth <= 0 || videoHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return null;
        }

        float srcLeft = 0f;
        float srcTop = 0f;
        float srcRight = viewWidth;
        float srcBottom = viewHeight;
        float sourceAspect = (float) videoWidth / videoHeight;

        if (cell >= 0 && cell < CELL_COUNT) {
            int column = cell % 2;
            int row = cell / 2;
            float fraction = contentFraction(videoHeight, bottomInset);
            float halfWidth = viewWidth / 2f;
            float halfHeight = viewHeight * fraction / 2f;
            srcLeft = column * halfWidth;
            srcTop = row * halfHeight;
            srcRight = srcLeft + halfWidth;
            srcBottom = srcTop + halfHeight;
            sourceAspect = ((float) videoWidth / 2f) / ((videoHeight * fraction) / 2f);
        }

        float[] dest = destRect(sourceAspect, viewWidth, viewHeight);
        return new float[]{
                srcLeft, srcTop, srcRight, srcBottom,
                dest[0], dest[1], dest[2], dest[3],
        };
    }

    public static float[] imageRects(int cell, int imageWidth, int imageHeight,
                                     int viewWidth, int viewHeight) {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return null;
        }
        float srcLeft = 0f;
        float srcTop = 0f;
        float srcRight = imageWidth;
        float srcBottom = imageHeight;
        if (cell >= 0 && cell < CELL_COUNT) {
            int column = cell % 2;
            int row = cell / 2;
            float halfWidth = imageWidth / 2f;
            float halfHeight = imageHeight / 2f;
            srcLeft = column * halfWidth;
            srcTop = row * halfHeight;
            srcRight = srcLeft + halfWidth;
            srcBottom = srcTop + halfHeight;
        }
        float[] dest = destRect((srcRight - srcLeft) / (srcBottom - srcTop),
                viewWidth, viewHeight);
        return new float[]{
                srcLeft, srcTop, srcRight, srcBottom,
                dest[0], dest[1], dest[2], dest[3],
        };
    }

    public static boolean hasSquareCells(int width, int height) {
        if (width <= 0 || height <= 0) {
            return false;
        }
        float ratio = ((float) width / 2f) / ((float) height / 2f);
        return ratio >= 0.96f && ratio <= 1.04f;
    }

    private static float[] destRect(float sourceAspect, int viewWidth, int viewHeight) {
        float viewAspect = (float) viewWidth / viewHeight;
        float destWidth;
        float destHeight;
        if (sourceAspect > viewAspect) {
            destWidth = viewWidth;
            destHeight = viewWidth / sourceAspect;
        } else {
            destHeight = viewHeight;
            destWidth = viewHeight * sourceAspect;
        }
        float destLeft = (viewWidth - destWidth) / 2f;
        float destTop = (viewHeight - destHeight) / 2f;
        return new float[]{destLeft, destTop, destLeft + destWidth, destTop + destHeight};
    }
}
