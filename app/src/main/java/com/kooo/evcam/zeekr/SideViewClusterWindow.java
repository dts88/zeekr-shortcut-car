/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.view.Display;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;

import com.kooo.evcam.AppConfig;

/**
 * 盲区画面在仪表上的窗口（项目所有者 2026-12-01，ui-spec §九「仪表上的画面」）：和 HUD 那个（{@link SideViewHudWindow}）
 * 同一个窗口结构 —— 透明的 Presentation、一块画布、两侧各一份画面 —— 只换了几处：
 *
 * <ul>
 *   <li>开在仪表那块屏的导航地图卡上（{@link ClusterScreen#MAP_LEFT} …，整块屏只有那一块看得见），窗口就那么大；</li>
 *   <li>画面铺满整个窗口、位置固定，没有可调的设置；</li>
 *   <li>和中控屏上的画面一样：不过对比度曲线、不左右翻转、四边不渐隐，显示着时不透明。</li>
 * </ul>
 *
 * <p>一次只显示一侧：服务只把优先的那一侧交给它（两侧同时亮时转向灯那一侧 &gt; 先亮的 &gt; 淡出中的），换侧时收起另一侧。
 * 显示没显示告诉 {@link ClusterScreen}：画面盖住整块地图卡，限速角标这时让开。</p>
 */
public class SideViewClusterWindow extends SideViewHudWindow {

    public SideViewClusterWindow(Context context, AppConfig appConfig, Display display) {
        super(context, appConfig, display);
    }

    @Override
    protected boolean cluster() {
        return true;
    }

    @Override
    protected HudPicture.Rect pictureRect(int width, int height, int side) {
        return new HudPicture.Rect(0, 0, width, height);
    }

    @Override
    protected int contrast(boolean night) {
        return 100;
    }

    @Override
    protected boolean mirror() {
        return false;
    }

    @Override
    protected int edgeFade() {
        return 0;
    }

    @Override
    protected float opacity(boolean night) {
        return 1f;
    }

    /** 窗口只开在地图卡那一块上。 */
    @Override
    protected void placeWindow(Window window) {
        window.setGravity(Gravity.TOP | Gravity.LEFT);
        WindowManager.LayoutParams attrs = window.getAttributes();
        attrs.x = ClusterScreen.MAP_LEFT;
        attrs.y = ClusterScreen.MAP_TOP;
        attrs.width = ClusterScreen.MAP_WIDTH;
        attrs.height = ClusterScreen.MAP_HEIGHT;
        window.setAttributes(attrs);
    }

    @Override
    public void attachHidden(int side) {
        super.attachHidden(side);
        report();
    }

    @Override
    public void show(int side) {
        super.show(side);
        report();
    }

    @Override
    public void conceal(int side) {
        super.conceal(side);
        report();
    }

    @Override
    public void detach() {
        super.detach();
        report();
    }

    private void report() {
        ClusterScreen.setSideViewShowing(isShowing());
    }
}
