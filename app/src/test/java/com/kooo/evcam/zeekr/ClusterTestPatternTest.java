/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import com.kooo.evcam.screens.Shots;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;

/** 仪表测试图（开发者选项，项目所有者 2026-12-02）：仪表那块屏原大的样子；格线每 100 像素一条，不画在边上。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ClusterTestPatternTest {

    @Test
    public void linesEveryHundredPixelsInsideTheEdges() {
        assertArrayEquals(new int[]{100, 200, 300, 400, 500}, ClusterTestPattern.lines(536, 100));
        assertArrayEquals(new int[]{100, 200, 300, 400}, ClusterTestPattern.lines(500, 100));
        assertArrayEquals(new int[0], ClusterTestPattern.lines(0, 100));
    }

    @Test
    public void theGridAtClusterSize() {
        Context context = RuntimeEnvironment.getApplication();
        int w = ClusterScreen.WIDTH;
        int h = ClusterScreen.HEIGHT;
        ClusterTestPattern.Grid grid = new ClusterTestPattern.Grid(context);
        grid.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        grid.layout(0, 0, w, h);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xFF1C2530);
        grid.draw(canvas);
        File file = Shots.save(bitmap, "cluster-test-pattern");
        assertTrue(file + " 是空的", file.length() > 10_000);
    }
}
