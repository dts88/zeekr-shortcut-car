/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 仪表那块屏（Lab findings §2.171）：不是主屏、真实尺寸 2560×536、开着；只按尺寸找，找不到就是没有。
 * 地图卡在那块屏里面；盲区画面显示了、收起了，变了才告诉听的人（限速角标据此让开）。
 */
public class ClusterScreenTest {

    private static HudScreen.Candidate display(int id, int width, int height, boolean on) {
        return new HudScreen.Candidate(id, width, height, on);
    }

    @After
    public void reset() {
        ClusterScreen.setSideViewShowing(false);
    }

    @Test
    public void theClusterIsThe2560By536Display() {
        assertEquals(2, ClusterScreen.find(Arrays.asList(display(0, 3200, 2000, true), display(2, 2560, 536, true),
                display(3, 1440, 480, true))));
    }

    @Test
    public void notTheMainDisplayNotWhenOffAndNoFallback() {
        assertEquals("主屏不算", ClusterScreen.NONE, ClusterScreen.find(Arrays.asList(display(0, 2560, 536, true))));
        assertEquals("关着的不算", ClusterScreen.NONE, ClusterScreen.find(Arrays.asList(display(2, 2560, 536, false))));
        assertEquals("尺寸不对就是没有，不退到哪个 id", ClusterScreen.NONE,
                ClusterScreen.find(Arrays.asList(display(2, 1920, 720, true), display(3, 1440, 480, true))));
        assertEquals("HUD 照旧找得到，不是仪表", 3,
                HudScreen.find(Arrays.asList(display(2, 2560, 536, true), display(3, 1440, 480, true))));
    }

    @Test
    public void theMapCardIsOnTheCluster() {
        assertTrue(ClusterScreen.MAP_LEFT >= 0 && ClusterScreen.MAP_LEFT + ClusterScreen.MAP_WIDTH <= ClusterScreen.WIDTH);
        assertTrue(ClusterScreen.MAP_TOP >= 0 && ClusterScreen.MAP_TOP + ClusterScreen.MAP_HEIGHT <= ClusterScreen.HEIGHT);
    }

    /** 盲区画面占满地图卡、往外多一圈（项目所有者 2026-12-02），不出屏。 */
    @Test
    public void theSideViewCoversTheMapCardWithAMargin() {
        HudPicture.Rect r = ClusterScreen.sideViewRect(ClusterScreen.WIDTH, ClusterScreen.HEIGHT);
        assertTrue(r.left <= ClusterScreen.MAP_LEFT - ClusterScreen.OVERSCAN);
        assertTrue(r.top <= ClusterScreen.MAP_TOP - ClusterScreen.OVERSCAN);
        assertTrue(r.left + r.width >= ClusterScreen.MAP_LEFT + ClusterScreen.MAP_WIDTH + ClusterScreen.OVERSCAN);
        assertTrue(r.top + r.height >= ClusterScreen.MAP_TOP + ClusterScreen.MAP_HEIGHT + ClusterScreen.OVERSCAN);
        assertTrue(r.left >= 0 && r.top >= 0);
        assertTrue(r.left + r.width <= ClusterScreen.WIDTH && r.top + r.height <= ClusterScreen.HEIGHT);
    }

    @Test
    public void listenersHearOnlyChanges() {
        List<Boolean> heard = new ArrayList<>();
        ClusterScreen.Listener listener = heard::add;
        ClusterScreen.addListener(listener);
        ClusterScreen.addListener(listener);
        try {
            ClusterScreen.setSideViewShowing(true);
            ClusterScreen.setSideViewShowing(true);
            ClusterScreen.setSideViewShowing(false);
            assertEquals("变了才说，同一个只登记一次", Arrays.asList(true, false), heard);
            assertFalse(ClusterScreen.sideViewShowing());
        } finally {
            ClusterScreen.removeListener(listener);
        }
        ClusterScreen.setSideViewShowing(true);
        assertEquals("移走了就不再听", 2, heard.size());
    }
}
