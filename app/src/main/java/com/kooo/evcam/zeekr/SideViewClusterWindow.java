/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import com.kooo.evcam.AppConfig;

/**
 * 盲区画面在仪表上的窗口（项目所有者 2026-12-01，ui-spec §九「仪表上的画面」）：和 HUD 那个（{@link SideViewHudWindow}）
 * 同一个窗口结构 —— 铺满那块屏的透明 Presentation、一块画布、两侧各一份画面 —— 只换了几处：
 *
 * <ul>
 *   <li>窗口照 Lab 在车上验证过的开法（findings §2.171）：铺满仪表那块屏、透明主题、窗口从屏的 (0, 0) 起；画面只画在导航地图卡那一块（{@link ClusterScreen#MAP_LEFT} …，整块屏只有那一块看得见）。4.25.0 窗口只开在地图卡那么大、摆在那里，项目所有者 2026-12-02 上车什么也没看到，所以改回 Lab 的开法；</li>
 *   <li>画面铺满地图卡、位置固定，没有可调的设置；</li>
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

    /** 画面铺满地图卡那一块（窗口铺满整块屏、从屏的 (0, 0) 起）。 */
    @Override
    protected HudPicture.Rect pictureRect(int width, int height, int side) {
        return new HudPicture.Rect(ClusterScreen.MAP_LEFT, ClusterScreen.MAP_TOP, ClusterScreen.MAP_WIDTH,
                ClusterScreen.MAP_HEIGHT);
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

    /** 铺满整块屏、从屏的 (0, 0) 起（同 Lab 的开法）。 */
    @Override
    protected void placeWindow(Window window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    /** 透明、没有标题栏的主题（同 Lab 的开法）。 */
    @Override
    protected int presentationTheme() {
        return android.R.style.Theme_Translucent_NoTitleBar;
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
