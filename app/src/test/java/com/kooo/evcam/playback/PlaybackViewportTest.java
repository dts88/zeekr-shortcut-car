/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlaybackViewportTest {

    private static final float TOLERANCE = 0.01f;

    private static final int VIEW_W = 1600;
    private static final int VIEW_H = 900;
    private static final int VIDEO = 2560;

    @Test
    public void tapsMapToTheExpectedQuadrant() {
        assertEquals(0, PlaybackViewport.cellAt(10, 10, VIEW_W, VIEW_H));
        assertEquals(1, PlaybackViewport.cellAt(VIEW_W - 10, 10, VIEW_W, VIEW_H));
        assertEquals(2, PlaybackViewport.cellAt(10, VIEW_H - 10, VIEW_W, VIEW_H));
        assertEquals(3, PlaybackViewport.cellAt(VIEW_W - 10, VIEW_H - 10, VIEW_W, VIEW_H));
    }

    @Test
    public void theExactCentreBelongsToOneQuadrant() {
        assertEquals(3, PlaybackViewport.cellAt(VIEW_W / 2f, VIEW_H / 2f, VIEW_W, VIEW_H));
    }

    @Test
    public void anInvalidViewYieldsNoCell() {
        assertEquals(PlaybackViewport.NO_CELL, PlaybackViewport.cellAt(10, 10, 0, 0));
        assertNull(PlaybackViewport.transformRects(PlaybackViewport.NO_CELL, 0, 0, VIEW_W, VIEW_H));
        assertNull(PlaybackViewport.transformRects(PlaybackViewport.NO_CELL, VIDEO, VIDEO, 0, 0));
        assertNull(PlaybackViewport.imageRects(PlaybackViewport.NO_CELL, 0, 0, VIEW_W, VIEW_H));
        assertNull(PlaybackViewport.imageRects(PlaybackViewport.NO_CELL, VIDEO, VIDEO, 0, 0));
    }

    @Test
    public void tapsOutsideThePictureBelongToNoCell() {
        assertEquals("左黑边不算", PlaybackViewport.NO_CELL,
                PlaybackViewport.cellAtInPicture(10, 450, VIDEO, VIDEO, VIEW_W, VIEW_H));
        assertEquals("右黑边不算", PlaybackViewport.NO_CELL,
                PlaybackViewport.cellAtInPicture(VIEW_W - 10, 450, VIDEO, VIDEO, VIEW_W, VIEW_H));
        assertEquals("尺寸不知道时不算", PlaybackViewport.NO_CELL,
                PlaybackViewport.cellAtInPicture(800, 450, 0, 0, VIEW_W, VIEW_H));
    }

    @Test
    public void tapsInsideThePictureMapToTheirLane() {
        assertEquals(0, PlaybackViewport.cellAtInPicture(360, 10, VIDEO, VIDEO, VIEW_W, VIEW_H));
        assertEquals(1, PlaybackViewport.cellAtInPicture(1240, 10, VIDEO, VIDEO, VIEW_W, VIEW_H));
        assertEquals(2, PlaybackViewport.cellAtInPicture(360, 890, VIDEO, VIDEO, VIEW_W, VIEW_H));
        assertEquals(3, PlaybackViewport.cellAtInPicture(1240, 890, VIDEO, VIDEO, VIEW_W, VIEW_H));
    }

    @Test
    public void theBandsFollowTheViewsShape() {
        int wide = 600;
        int tall = 1000;
        assertEquals("上黑边不算", PlaybackViewport.NO_CELL,
                PlaybackViewport.cellAtInPicture(300, 10, VIDEO, VIDEO, wide, tall));
        assertEquals("正中偏上一点点算左上", 0,
                PlaybackViewport.cellAtInPicture(299, 299, VIDEO, VIDEO, wide, tall));
    }

    @Test
    public void imageRectsSourceTheImagesOwnPixels() {
        float[] r = PlaybackViewport.imageRects(3, VIDEO, VIDEO, VIEW_W, VIEW_H);
        assertEquals("右下那一格从图片正中间开始", VIDEO / 2f, r[0], TOLERANCE);
        assertEquals(VIDEO / 2f, r[1], TOLERANCE);
        assertEquals("一直到图片的右下角", VIDEO, r[2], TOLERANCE);
        assertEquals(VIDEO, r[3], TOLERANCE);
    }

    @Test
    public void zoomingAnImageCellActuallyEnlargesIt() {
        float[] whole = PlaybackViewport.imageRects(
                PlaybackViewport.NO_CELL, VIDEO, VIDEO, VIEW_W, VIEW_H);
        float wholeScale = (whole[6] - whole[4]) / (whole[2] - whole[0]);
        for (int cell = 0; cell < PlaybackViewport.CELL_COUNT; cell++) {
            float[] zoomed = PlaybackViewport.imageRects(cell, VIDEO, VIDEO, VIEW_W, VIEW_H);
            float scale = (zoomed[6] - zoomed[4]) / (zoomed[2] - zoomed[0]);
            assertEquals("第 " + cell + " 格应当正好放大一倍", wholeScale * 2f, scale, TOLERANCE);
        }
    }

    @Test
    public void zoomingAnImageKeepsTheSameDestination() {
        float[] whole = PlaybackViewport.imageRects(
                PlaybackViewport.NO_CELL, VIDEO, VIDEO, VIEW_W, VIEW_H);
        for (int cell = 0; cell < PlaybackViewport.CELL_COUNT; cell++) {
            float[] zoomed = PlaybackViewport.imageRects(cell, VIDEO, VIDEO, VIEW_W, VIEW_H);
            for (int i = 4; i < 8; i++) {
                assertEquals("目标矩形不该动", whole[i], zoomed[i], TOLERANCE);
            }
        }
    }

    @Test
    public void theTwoViewportsDoNotShareACoordinateSpace() {
        float[] forTexture = PlaybackViewport.transformRects(3, VIDEO, VIDEO, VIEW_W, VIEW_H);
        float[] forImage = PlaybackViewport.imageRects(3, VIDEO, VIDEO, VIEW_W, VIEW_H);
        assertNotEquals("TextureView 那套的源是视图坐标", forImage[0], forTexture[0], TOLERANCE);
        assertEquals("视图坐标里右下格从视图中线起", VIEW_W / 2f, forTexture[0], TOLERANCE);
    }

    @Test
    public void aSquareVideoIsLetterboxedRatherThanStretched() {
        float[] r = PlaybackViewport.transformRects(
                PlaybackViewport.NO_CELL, VIDEO, VIDEO, VIEW_W, VIEW_H);
        float destWidth = r[6] - r[4];
        float destHeight = r[7] - r[5];
        assertEquals("方形视频的目标区域也应当是方的", destHeight, destWidth, TOLERANCE);
        assertEquals("高度应当吃满视图", VIEW_H, destHeight, TOLERANCE);
        assertTrue("左右应当有黑边", r[4] > 0);
        assertEquals("应当左右居中", r[4], VIEW_W - r[6], TOLERANCE);
    }

    @Test
    public void theWholePictureSourcesTheEntireView() {
        float[] r = PlaybackViewport.transformRects(
                PlaybackViewport.NO_CELL, VIDEO, VIDEO, VIEW_W, VIEW_H);
        assertEquals(0f, r[0], TOLERANCE);
        assertEquals(0f, r[1], TOLERANCE);
        assertEquals(VIEW_W, r[2], TOLERANCE);
        assertEquals(VIEW_H, r[3], TOLERANCE);
    }

    @Test
    public void eachQuadrantSourcesItsOwnCorner() {
        float halfWidth = VIEW_W / 2f;
        float halfHeight = VIEW_H / 2f;
        float[][] expected = {
                {0, 0}, {halfWidth, 0}, {0, halfHeight}, {halfWidth, halfHeight},
        };
        for (int cell = 0; cell < PlaybackViewport.CELL_COUNT; cell++) {
            float[] r = PlaybackViewport.transformRects(cell, VIDEO, VIDEO, VIEW_W, VIEW_H);
            assertEquals("格 " + cell + " 左边界", expected[cell][0], r[0], TOLERANCE);
            assertEquals("格 " + cell + " 上边界", expected[cell][1], r[1], TOLERANCE);
            assertEquals("格 " + cell + " 宽", halfWidth, r[2] - r[0], TOLERANCE);
            assertEquals("格 " + cell + " 高", halfHeight, r[3] - r[1], TOLERANCE);
        }
    }

    @Test
    public void zoomingKeepsTheSameDestination() {
        float[] whole = PlaybackViewport.transformRects(
                PlaybackViewport.NO_CELL, VIDEO, VIDEO, VIEW_W, VIEW_H);
        for (int cell = 0; cell < PlaybackViewport.CELL_COUNT; cell++) {
            float[] zoomed = PlaybackViewport.transformRects(cell, VIDEO, VIDEO, VIEW_W, VIEW_H);
            for (int i = 4; i < 8; i++) {
                assertEquals("格 " + cell + " 目标矩形应与整幅一致", whole[i], zoomed[i], TOLERANCE);
            }
        }
    }

    @Test
    public void aWideVideoIsLetterboxedTopAndBottom() {
        float[] r = PlaybackViewport.transformRects(
                PlaybackViewport.NO_CELL, 1920, 1080, 800, 800);
        assertEquals("宽度应当吃满视图", 800f, r[6] - r[4], TOLERANCE);
        assertTrue("上下应当有黑边", r[5] > 0);
        assertEquals("应当上下居中", r[5], 800 - r[7], TOLERANCE);
        assertEquals("应当保持 16:9", 16f / 9f, (r[6] - r[4]) / (r[7] - r[5]), 0.01f);
    }

    @Test
    public void aMatchingAspectFillsTheView() {
        float[] r = PlaybackViewport.transformRects(
                PlaybackViewport.NO_CELL, VIDEO, VIDEO, 900, 900);
        assertEquals(0f, r[4], TOLERANCE);
        assertEquals(0f, r[5], TOLERANCE);
        assertEquals(900f, r[6], TOLERANCE);
        assertEquals(900f, r[7], TOLERANCE);
    }

    @Test
    public void onlySquareCellsCountAsFourFisheyeLanes() {
        assertTrue(PlaybackViewport.hasSquareCells(2560, 2560));
        assertTrue(PlaybackViewport.hasSquareCells(2560, 2500));
        assertFalse(PlaybackViewport.hasSquareCells(3840, 2160));
        assertFalse(PlaybackViewport.hasSquareCells(1920, 1080));
        assertFalse(PlaybackViewport.hasSquareCells(0, 0));
        assertFalse(PlaybackViewport.hasSquareCells(2560, -1));
    }

    @Test
    public void anInfoBarUnderTheGridIsRecognisedByItsGeometry() {
        assertEquals(0, PlaybackViewport.infoBarInset(2560, 2560, true));
        assertEquals(0, PlaybackViewport.infoBarInset(2560, 2570, true));
        assertEquals(100, PlaybackViewport.infoBarInset(2560, 2660, true));
        assertEquals(100, PlaybackViewport.infoBarInset(2560, 2670, true));
        assertEquals(100, PlaybackViewport.infoBarInset(1280, 1385, true));
        assertEquals("整幅录像没有格子可比", 0, PlaybackViewport.infoBarInset(1920, 1180, false));
        assertEquals(0, PlaybackViewport.infoBarInset(0, 0, true));
    }

    @Test
    public void cellsAboveAnInfoBarStopAtTheBar() {
        float[] r = PlaybackViewport.transformRects(2, 2560, 2660, 100, 2560, 2660);
        assertEquals(0f, r[0], TOLERANCE);
        assertEquals(1280f, r[1], TOLERANCE);
        assertEquals(1280f, r[2], TOLERANCE);
        assertEquals(2560f, r[3], TOLERANCE);
        assertEquals(PlaybackViewport.NO_CELL,
                PlaybackViewport.cellAtInPicture(100, 2620, 2560, 2660, 100, 2560, 2660));
        assertEquals(2, PlaybackViewport.cellAtInPicture(100, 2000, 2560, 2660, 100, 2560, 2660));
        assertEquals(1, PlaybackViewport.cellAtInPicture(2000, 100, 2560, 2660, 100, 2560, 2660));
        float[] plain = PlaybackViewport.transformRects(2, 2560, 2560, 0, 2560, 2560);
        assertEquals(1280f, plain[1], TOLERANCE);
        assertEquals(2560f, plain[3], TOLERANCE);
    }
}
