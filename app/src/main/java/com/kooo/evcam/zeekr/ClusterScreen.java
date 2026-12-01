/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.view.Display;

import java.util.ArrayList;
import java.util.List;

/**
 * 仪表那块屏，和上面看得见的那一块（项目所有者 2026-12-01：限速角标、盲区画面放到仪表上；ui-spec §九「仪表上的画面」）。
 *
 * <h3>规则（Lab findings §2.171，2026-12-01 车测）</h3>
 *
 * <ul>
 *   <li>仪表是一块安卓副屏：不是主屏、真实尺寸 2560×536（7X 上是 id 2）；关着的不算。只按尺寸找，找不到就是没有
 *       （不像 HUD 那样退到某个 id：宁可不画，也不往别的屏上画）。</li>
 *   <li>整块屏上只有导航地图卡那一块（{@link #MAP_LEFT} …，约 500×340，左上角在 (1750, 116)）透出我们画的东西，而且要仪表
 *       正在显示地图卡；换成没有地图卡的布局就什么也看不见，这边也知道不了。位置是照片目测的，可能差十几像素。</li>
 *   <li>Presentation、悬浮窗都画得上去，开页面看不到。</li>
 * </ul>
 *
 * <h3>地图卡这一块谁在用</h3>
 *
 * <p>限速角标（{@code service.ClusterLimitBadge}）在左上角，盲区画面（{@link SideViewClusterWindow}）铺满整块：画面显示着时
 * 角标让开（{@link #setSideViewShowing}）。这份状态和监听只在主线程上碰。找屏的判断是纯 Java，见 {@code ClusterScreenTest}。</p>
 */
public final class ClusterScreen {

    /** 找不到。 */
    public static final int NONE = -1;

    static final int WIDTH = 2560;
    static final int HEIGHT = 536;

    /** 导航地图卡在仪表那块屏上的位置和大小（像素）。 */
    public static final int MAP_LEFT = 1750;
    public static final int MAP_TOP = 116;
    public static final int MAP_WIDTH = 500;
    public static final int MAP_HEIGHT = 340;

    /** 盲区画面在仪表上显示了、收起了（限速角标据此让开、回来）。 */
    public interface Listener {
        void onSideViewShowing(boolean showing);
    }

    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static boolean sideViewShowing;

    private ClusterScreen() {
    }

    /** @return 仪表那块屏的 id，找不到是 {@link #NONE} */
    public static int find(List<HudScreen.Candidate> displays) {
        for (HudScreen.Candidate c : displays) {
            if (c.on && c.id != HudScreen.DEFAULT_DISPLAY_ID && c.width == WIDTH && c.height == HEIGHT) {
                return c.id;
            }
        }
        return NONE;
    }

    /** 此刻的仪表那块屏；找不到是 null。要一次 DisplayManager 调用，调用方自己控制多久问一次。 */
    public static Display find(Context context) {
        Display[] displays = HudScreen.displays(context);
        int id = find(HudScreen.candidates(displays));
        if (id == NONE) {
            return null;
        }
        for (Display d : displays) {
            if (d.getDisplayId() == id) {
                return d;
            }
        }
        return null;
    }

    /** 盲区画面此刻在仪表上显示着。 */
    public static boolean sideViewShowing() {
        return sideViewShowing;
    }

    /** 盲区画面在仪表上显示了、收起了（{@link SideViewClusterWindow}）：变了才告诉听的人。 */
    public static void setSideViewShowing(boolean showing) {
        if (sideViewShowing == showing) {
            return;
        }
        sideViewShowing = showing;
        for (Listener listener : new ArrayList<>(LISTENERS)) {
            listener.onSideViewShowing(showing);
        }
    }

    public static void addListener(Listener listener) {
        if (!LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }
}
