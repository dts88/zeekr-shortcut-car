/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.blackbox.BlackBox;

/**
 * 仪表测试图（开发者选项，项目所有者 2026-12-02）：照 Lab 多屏探测的测试图（findings §2.171），在仪表那块屏（{@link ClusterScreen}）上
 * 开一个铺满整块屏的透明窗口，画满屏网格 {@link #SHOW_MS} 毫秒：外框、每 {@link #STEP} 像素一条线、每个交点标坐标、正中十字，
 * 地图卡的位置画成黄色虚线框。用来看这块屏此刻透出来的是哪一块（仪表的布局不同，透出来的地方可能不同），以及我们的窗口画不画得上去。
 *
 * <p>窗口和盲区画面在仪表上那个一样开法（{@link SideViewClusterWindow}：透明主题、从屏的 (0, 0) 起、铺满），实际落在屏上哪里记进黑匣子。
 * 开着时再点从头算。只在主线程上用。</p>
 */
public final class ClusterTestPattern {

    private static final String TAG = "ClusterTestPattern";
    /** 开多久（Lab 当时开了 10 / 20 秒）。 */
    static final long SHOW_MS = 20_000L;
    /** 格线的间隔（像素）。 */
    static final int STEP = 100;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable CLOSE = ClusterTestPattern::close;
    private static Presentation showing;

    private ClusterTestPattern() {
    }

    /** 开 {@link #SHOW_MS}；开着时再点从头算。找不到仪表那块屏时说一句。 */
    public static void show(Context context) {
        Context app = context.getApplicationContext();
        close();
        Display display = ClusterScreen.find(app);
        if (display == null) {
            BlackBox.note("仪表测试图：找不到仪表那块屏");
            Toast.makeText(app, R.string.dev_cluster_test_none, Toast.LENGTH_SHORT).show();
            return;
        }
        int id = display.getDisplayId();
        try {
            Presentation p = new Presentation(app, display, android.R.style.Theme_Translucent_NoTitleBar);
            Grid grid = new Grid(p.getContext());
            Window window = p.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            }
            p.setContentView(grid);
            p.setCancelable(false);
            p.show();
            showing = p;
            grid.post(() -> {
                int[] at = new int[2];
                grid.getLocationOnScreen(at);
                BlackBox.note("仪表测试图：屏 " + id + " 上 (" + at[0] + ", " + at[1] + ") 起，" + grid.getWidth() + "×"
                        + grid.getHeight() + "，开 " + SHOW_MS / 1000 + " 秒");
            });
            MAIN.postDelayed(CLOSE, SHOW_MS);
        } catch (Throwable t) {
            AppLog.e(TAG, "仪表测试图开不了（屏 " + id + "）", t);
            BlackBox.note("仪表测试图：开不了（屏 " + id + "）：" + t);
            close();
        }
    }

    private static void close() {
        MAIN.removeCallbacks(CLOSE);
        Presentation p = showing;
        showing = null;
        if (p != null) {
            try {
                p.dismiss();
            } catch (Exception e) {
                AppLog.w(TAG, "仪表测试图收起失败: " + e);
            }
        }
    }

    /** 这条边上每隔 {@code step} 一条格线的位置（不含 0 和边：边上有外框）。 */
    static int[] lines(int size, int step) {
        int n = size <= 0 ? 0 : (size - 1) / step;
        int[] at = new int[n];
        for (int i = 0; i < n; i++) {
            at[i] = (i + 1) * step;
        }
        return at;
    }

    /** 满屏网格：透明底，外框、格线、交点坐标、正中十字，地图卡黄色虚线框。 */
    static final class Grid extends View {

        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint map = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);

        Grid(Context context) {
            super(context);
            line.setColor(Color.WHITE);
            line.setStrokeWidth(2f);
            frame.setColor(Color.WHITE);
            frame.setStyle(Paint.Style.STROKE);
            frame.setStrokeWidth(4f);
            cross.setColor(0xFFFF5A5F);
            cross.setStrokeWidth(4f);
            map.setColor(0xFFFFD54F);
            map.setStyle(Paint.Style.STROKE);
            map.setStrokeWidth(5f);
            map.setPathEffect(new DashPathEffect(new float[]{24f, 14f}, 0f));
            text.setColor(Color.WHITE);
            text.setTextSize(20f);
            halo.setColor(Color.BLACK);
            halo.setTextSize(20f);
            halo.setStyle(Paint.Style.STROKE);
            halo.setStrokeWidth(4f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            canvas.drawRect(2f, 2f, w - 2f, h - 2f, frame);
            int[] xs = lines(w, STEP);
            int[] ys = lines(h, STEP);
            for (int x : xs) {
                canvas.drawLine(x, 0, x, h, line);
            }
            for (int y : ys) {
                canvas.drawLine(0, y, w, y, line);
            }
            for (int x : xs) {
                for (int y : ys) {
                    label(canvas, x + "," + y, x + 5, y - 6);
                }
            }
            float cx = w / 2f;
            float cy = h / 2f;
            canvas.drawLine(cx - 60, cy, cx + 60, cy, cross);
            canvas.drawLine(cx, cy - 60, cx, cy + 60, cross);
            canvas.drawRect(ClusterScreen.MAP_LEFT, ClusterScreen.MAP_TOP,
                    ClusterScreen.MAP_LEFT + ClusterScreen.MAP_WIDTH, ClusterScreen.MAP_TOP + ClusterScreen.MAP_HEIGHT, map);
            text.setColor(0xFFFFD54F);
            label(canvas, "map " + ClusterScreen.MAP_WIDTH + "x" + ClusterScreen.MAP_HEIGHT + " @ " + ClusterScreen.MAP_LEFT
                    + "," + ClusterScreen.MAP_TOP, ClusterScreen.MAP_LEFT + 10, ClusterScreen.MAP_TOP + 30);
            text.setColor(Color.WHITE);
            label(canvas, w + "x" + h, 10, h - 12);
        }

        private void label(Canvas canvas, String s, float x, float y) {
            canvas.drawText(s, x, y, halo);
            canvas.drawText(s, x, y, text);
        }
    }
}
