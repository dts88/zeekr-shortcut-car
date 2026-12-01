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
import android.graphics.PorterDuff;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.blackbox.BlackBox;

/**
 * 仪表测试图（开发者选项，项目所有者 2026-12-02）：照 Lab 多屏探测的测试图（findings §2.171），在仪表那块屏（{@link ClusterScreen}）上
 * 开一个铺满整块屏的透明窗口，画满屏网格：外框、每 {@link #STEP} 像素一条线、每个交点标坐标、正中十字，地图卡的位置画成黄色虚线框。
 * 用来看这块屏此刻透出来的是哪一块，以及我们的窗口画不画得上去。
 *
 * <p>两段，各 {@link #PHASE_MS}：第一段静止（同 Lab：画一次就不再重画）；第二段换成不断刷新的画布（{@link TextureView}，
 * 每 {@link #FRAME_MS} 画一帧，地图卡里有一块来回走的方块和秒数）—— 盲区画面在仪表上就是这样一块一直在刷新的画布，
 * Lab 的测试图测不到这一点（Lab 12-02 的提醒）。地图卡里写着此刻是哪一段。</p>
 *
 * <p>窗口和盲区画面在仪表上那个一样开法（{@link SideViewClusterWindow}：透明主题、从屏的 (0, 0) 起、铺满），每一段实际落在屏上哪里、
 * 第二段画了几帧都记进黑匣子。开着时再点从头来。只在主线程上用。</p>
 */
public final class ClusterTestPattern {

    private static final String TAG = "ClusterTestPattern";
    /** 每一段开多久（Lab 当时开了 10 / 20 秒）。 */
    static final long PHASE_MS = 20_000L;
    /** 第二段多久画一帧。 */
    static final long FRAME_MS = 33L;
    /** 格线的间隔（像素）。 */
    static final int STEP = 100;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable SECOND = ClusterTestPattern::refreshing;
    private static final Runnable CLOSE = ClusterTestPattern::close;
    private static Presentation showing;
    private static FrameLayout root;
    private static Refresher refresher;
    private static int displayId;

    private ClusterTestPattern() {
    }

    /** 从第一段开始；开着时再点从头来。找不到仪表那块屏时说一句。 */
    public static void show(Context context) {
        Context app = context.getApplicationContext();
        close();
        Display display = ClusterScreen.find(app);
        if (display == null) {
            BlackBox.note("仪表测试图：找不到仪表那块屏");
            Toast.makeText(app, R.string.dev_cluster_test_none, Toast.LENGTH_SHORT).show();
            return;
        }
        displayId = display.getDisplayId();
        try {
            Presentation p = new Presentation(app, display, android.R.style.Theme_Translucent_NoTitleBar);
            FrameLayout frame = new FrameLayout(p.getContext());
            frame.setBackgroundColor(Color.TRANSPARENT);
            Grid grid = new Grid(p.getContext());
            frame.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            Window window = p.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            }
            p.setContentView(frame);
            p.setCancelable(false);
            p.show();
            showing = p;
            root = frame;
            noteWhere(grid, 1);
            MAIN.postDelayed(SECOND, PHASE_MS);
            MAIN.postDelayed(CLOSE, 2 * PHASE_MS);
        } catch (Throwable t) {
            AppLog.e(TAG, "仪表测试图开不了（屏 " + displayId + "）", t);
            BlackBox.note("仪表测试图：开不了（屏 " + displayId + "）：" + t);
            close();
        }
    }

    /** 第二段：同一个窗口里换成不断刷新的画布（TextureView），和盲区画面一样。 */
    private static void refreshing() {
        FrameLayout frame = root;
        if (frame == null) {
            return;
        }
        frame.removeAllViews();
        TextureView texture = new TextureView(frame.getContext());
        texture.setOpaque(false);
        Refresher r = new Refresher();
        texture.setSurfaceTextureListener(r);
        refresher = r;
        frame.addView(texture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        noteWhere(texture, 2);
    }

    private static void close() {
        MAIN.removeCallbacks(SECOND);
        MAIN.removeCallbacks(CLOSE);
        Refresher r = refresher;
        refresher = null;
        if (r != null) {
            r.stop();
            BlackBox.note("仪表测试图：第二段一共画了 " + r.frames + " 帧");
        }
        root = null;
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

    /** 这一段的画面实际落在屏上哪里、多大（排好了再量）。 */
    private static void noteWhere(View view, int phase) {
        int id = displayId;
        view.post(() -> {
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            BlackBox.note("仪表测试图：" + (phase == 1 ? "第一段（静止）" : "第二段（不断刷新的画布）") + "，屏 " + id
                    + " 上 (" + at[0] + ", " + at[1] + ") 起，" + view.getWidth() + "×" + view.getHeight()
                    + "，开 " + PHASE_MS / 1000 + " 秒");
        });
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

    /** 第一段：静止的网格，画一次。 */
    static final class Grid extends View {

        private final Pattern pattern = new Pattern();

        Grid(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            pattern.draw(canvas, getWidth(), getHeight(), 1, 0L);
        }
    }

    /** 第二段：画布好了就每 {@link #FRAME_MS} 画一帧，画布没了、收起就停。 */
    static final class Refresher implements TextureView.SurfaceTextureListener, Runnable {

        private final Pattern pattern = new Pattern();
        private Surface surface;
        private int width;
        private int height;
        private long startedAt;
        int frames;

        @Override
        public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
            surface = new Surface(st);
            width = w;
            height = h;
            startedAt = SystemClock.uptimeMillis();
            MAIN.post(this);
        }

        @Override
        public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
            width = w;
            height = h;
        }

        @Override
        public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
            stop();
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(SurfaceTexture st) {
        }

        @Override
        public void run() {
            Surface s = surface;
            if (s == null) {
                return;
            }
            Canvas canvas = null;
            try {
                canvas = s.lockHardwareCanvas();
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
                pattern.draw(canvas, width, height, 2, SystemClock.uptimeMillis() - startedAt);
                frames++;
            } catch (RuntimeException e) {
                AppLog.w(TAG, "仪表测试图第二段画不了: " + e);
                stop();
                return;
            } finally {
                if (canvas != null) {
                    try {
                        s.unlockCanvasAndPost(canvas);
                    } catch (RuntimeException ignored) {
                        // 画布刚被收走
                    }
                }
            }
            MAIN.postDelayed(this, FRAME_MS);
        }

        void stop() {
            MAIN.removeCallbacks(this);
            Surface s = surface;
            surface = null;
            if (s != null) {
                s.release();
            }
        }
    }

    /** 网格的画法（两段共用）：外框、格线、交点坐标、正中十字、地图卡黄框、地图卡里写着第几段；第二段多一块来回走的方块和秒数。 */
    static final class Pattern {

        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint map = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint block = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);

        Pattern() {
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
            block.setColor(0xFFE040FB);
            halo.setColor(Color.BLACK);
            halo.setStyle(Paint.Style.STROKE);
            halo.setStrokeWidth(4f);
        }

        /**
         * @param phase     1 静止，2 不断刷新
         * @param elapsedMs 第二段开始了多久（方块走到哪、写几秒）
         */
        void draw(Canvas canvas, int w, int h, int phase, long elapsedMs) {
            canvas.drawRect(2f, 2f, w - 2f, h - 2f, frame);
            int[] xs = lines(w, STEP);
            int[] ys = lines(h, STEP);
            for (int x : xs) {
                canvas.drawLine(x, 0, x, h, line);
            }
            for (int y : ys) {
                canvas.drawLine(0, y, w, y, line);
            }
            size(20f);
            text.setColor(Color.WHITE);
            for (int x : xs) {
                for (int y : ys) {
                    label(canvas, x + "," + y, x + 5, y - 6);
                }
            }
            float cx = w / 2f;
            float cy = h / 2f;
            canvas.drawLine(cx - 60, cy, cx + 60, cy, cross);
            canvas.drawLine(cx, cy - 60, cx, cy + 60, cross);
            int left = ClusterScreen.MAP_LEFT;
            int top = ClusterScreen.MAP_TOP;
            int right = left + ClusterScreen.MAP_WIDTH;
            int bottom = top + ClusterScreen.MAP_HEIGHT;
            if (phase == 2) {
                // 来回走的方块：2 秒走一趟，看得出画面在动
                float span = ClusterScreen.MAP_WIDTH - 120f;
                float t = (elapsedMs % 4000L) / 2000f;
                float x = left + 30f + span * (t <= 1f ? t : 2f - t);
                canvas.drawRect(x, bottom - 110f, x + 60f, bottom - 50f, block);
            }
            canvas.drawRect(left, top, right, bottom, map);
            text.setColor(0xFFFFD54F);
            size(20f);
            label(canvas, "map " + ClusterScreen.MAP_WIDTH + "x" + ClusterScreen.MAP_HEIGHT + " @ " + left + "," + top,
                    left + 10, top + 30);
            size(40f);
            label(canvas, phase == 1 ? "1/2 still" : String.format(java.util.Locale.US, "2/2 refreshing %.1fs",
                    elapsedMs / 1000f), left + 10, top + 80);
            text.setColor(Color.WHITE);
            size(20f);
            label(canvas, w + "x" + h, 10, h - 12);
        }

        private void size(float px) {
            text.setTextSize(px);
            halo.setTextSize(px);
        }

        private void label(Canvas canvas, String s, float x, float y) {
            canvas.drawText(s, x, y, halo);
            canvas.drawText(s, x, y, text);
        }
    }
}
