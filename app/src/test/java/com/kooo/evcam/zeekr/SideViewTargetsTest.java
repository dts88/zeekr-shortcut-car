/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.settings.SettingsRegistry;

import org.junit.Test;

/**
 * 显示位置五档（项目所有者 2026-12-01）：中控屏 / HUD / 仪表 / 中控屏和 HUD / 中控屏和仪表，每一档在哪几处显示；
 * HUD 和仪表不会同时有（两处共用一个出口、一块画布）。仪表上限速角标的临时大小四档。
 */
public class SideViewTargetsTest {

    @Test
    public void fiveTargetsInThisOrder() {
        assertArrayEquals(new String[]{AppConfig.SIDE_VIEW_TARGET_CENTER, AppConfig.SIDE_VIEW_TARGET_HUD,
                        AppConfig.SIDE_VIEW_TARGET_CLUSTER, AppConfig.SIDE_VIEW_TARGET_BOTH,
                        AppConfig.SIDE_VIEW_TARGET_CENTER_CLUSTER},
                SettingsRegistry.SIDE_VIEW_TARGET.values());
        assertEquals("默认照旧是中控屏和 HUD", AppConfig.SIDE_VIEW_TARGET_BOTH, SettingsRegistry.SIDE_VIEW_TARGET.defaultValue);
    }

    @Test
    public void whereEachTargetShows() {
        // {中控屏, HUD, 仪表}
        Object[][] cases = {
                {AppConfig.SIDE_VIEW_TARGET_CENTER, true, false, false},
                {AppConfig.SIDE_VIEW_TARGET_HUD, false, true, false},
                {AppConfig.SIDE_VIEW_TARGET_CLUSTER, false, false, true},
                {AppConfig.SIDE_VIEW_TARGET_BOTH, true, true, false},
                {AppConfig.SIDE_VIEW_TARGET_CENTER_CLUSTER, true, false, true},
        };
        for (Object[] c : cases) {
            String target = (String) c[0];
            assertEquals(target, c[1], AppConfig.sideViewOnCenter(target));
            assertEquals(target, c[2], AppConfig.sideViewOnHud(target));
            assertEquals(target, c[3], AppConfig.sideViewOnCluster(target));
            assertFalse("HUD 和仪表不会同时有：" + target,
                    AppConfig.sideViewOnHud(target) && AppConfig.sideViewOnCluster(target));
        }
    }

    @Test
    public void theBadgeSizeIsOneOfFour() {
        assertArrayEquals(new String[]{"80", "100", "120", "140"}, SettingsRegistry.CLUSTER_LIMIT_SIZE.values());
        assertEquals("100", SettingsRegistry.CLUSTER_LIMIT_SIZE.defaultValue);
        assertTrue(SettingsRegistry.CLUSTER_LIMIT_SIZE.isValid("140"));
        assertFalse(SettingsRegistry.CLUSTER_LIMIT_SIZE.isValid("90"));
    }
}
