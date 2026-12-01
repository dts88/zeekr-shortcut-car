/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.service;

import android.app.Presentation;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.zeekr.ClusterScreen;

/**
 * 仪表上的限速角标（项目所有者 2026-12-01，ui-spec §八）：悬浮按钮中间写着限速时，仪表导航地图卡（{@link ClusterScreen}）的
 * 左上角也画一个。和悬浮按钮同一份状态（{@link RecordingFloatingService.RecordingButtonView#setMirror}），画法是按钮的角标那一种：
 * 没有方底和阴影，圈里填按钮的底色，圈的外沿贴着地图卡的左上角。没有限速、盲区画面在仪表上显示着时不显示。
 *
 * <p>窗口是仪表那块屏上一个透明的 {@link Presentation}，只有角标那么大，摆在地图卡的左上角，不接触摸。有限速要显示而还没挂上时
 * 才去找仪表、挂窗口；找不到、挂不上过一会儿再试（{@link #RETRY_MS}）；系统收掉了（那块屏没了）下一次照样重挂。
 * 不该显示时窗口留着、角标藏起来。只在主线程上用。不写限速值进日志。</p>
 */
final class ClusterLimitBadge implements RecordingFloatingService.RecordingButtonView.Mirror, ClusterScreen.Listener {

    private static final String TAG = "ClusterLimitBadge";
    /** 找不到仪表、挂不上时多久再试。 */
    private static final long RETRY_MS = 5000L;

    private final Context context;
    private final int size;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = this::sync;
    private Presentation presentation;
    private RecordingFloatingService.RecordingButtonView view;
    private boolean recording;
    private boolean waiting;
    private float progress;
    private String limit;
    private boolean stopped;

    /** @param size 边长（仪表那块屏上的像素）：临时设置（{@code AppConfig#getClusterLimitSize}） */
    ClusterLimitBadge(Context context, int size) {
        this.context = context;
        this.size = size;
        ClusterScreen.addListener(this);
    }

    int size() {
        return size;
    }

    @Override
    public void setRecording(boolean recording, boolean waiting) {
        this.recording = recording;
        this.waiting = waiting;
        if (view != null) {
            view.setRecording(recording, waiting);
        }
    }

    @Override
    public void setProgress(float value) {
        progress = value;
        if (view != null) {
            view.setProgress(value);
        }
    }

    @Override
    public void setLimit(String text) {
        limit = text;
        sync();
    }

    @Override
    public void onSideViewShowing(boolean showing) {
        sync();
    }

    /** 该显示就显示（没挂就挂上），不该显示就藏起来（窗口留着，透明）。 */
    private void sync() {
        handler.removeCallbacks(retry);
        if (stopped) {
            return;
        }
        boolean want = limit != null && !ClusterScreen.sideViewShowing();
        if (want && !attached()) {
            attach();
            if (!attached()) {
                handler.postDelayed(retry, RETRY_MS);
            }
        }
        if (view != null) {
            view.setLimit(limit);
            view.setVisibility(want ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private boolean attached() {
        return presentation != null && presentation.isShowing();
    }

    private void attach() {
        dismiss();
        Display display = ClusterScreen.find(context);
        if (display == null) {
            return;
        }
        try {
            Presentation p = new Presentation(context, display);
            RecordingFloatingService.RecordingButtonView v =
                    new RecordingFloatingService.RecordingButtonView(p.getContext(), size, true);
            v.setRecording(recording, waiting);
            v.setProgress(progress);
            v.setLimit(limit);
            FrameLayout frame = new FrameLayout(p.getContext());
            frame.setBackgroundColor(0);
            frame.addView(v, new FrameLayout.LayoutParams(size, size));
            p.setContentView(frame);
            Window window = p.getWindow();
            if (window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setBackgroundDrawable(new ColorDrawable(0));
                window.setGravity(Gravity.TOP | Gravity.LEFT);
                WindowManager.LayoutParams attrs = window.getAttributes();
                attrs.x = ClusterScreen.MAP_LEFT;
                attrs.y = ClusterScreen.MAP_TOP;
                attrs.width = size;
                attrs.height = size;
                window.setAttributes(attrs);
            }
            p.show();
            presentation = p;
            view = v;
            AppLog.i(TAG, "仪表限速角标：挂上（屏 " + display.getDisplayId() + "，边长 " + size + " 像素）");
        } catch (Throwable t) {
            AppLog.e(TAG, "仪表限速角标：挂不上（屏 " + display.getDisplayId() + "）", t);
            dismiss();
        }
    }

    /** 收掉（悬浮按钮显示限速关了、按钮收起、改了大小）：不再挂。 */
    void stop() {
        stopped = true;
        handler.removeCallbacks(retry);
        ClusterScreen.removeListener(this);
        dismiss();
    }

    private void dismiss() {
        Presentation p = presentation;
        presentation = null;
        view = null;
        if (p != null) {
            try {
                p.dismiss();
            } catch (Exception e) {
                AppLog.w(TAG, "仪表限速角标收起失败: " + e);
            }
        }
    }
}
