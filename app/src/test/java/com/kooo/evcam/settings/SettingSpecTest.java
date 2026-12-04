/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static com.kooo.evcam.settings.SettingSpec.entry;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class SettingSpecTest {

    private static final SettingSpec SAMPLE = SettingSpec.of(
            "sample", "示例", "b",
            entry("a", "甲"),
            entry("b", "乙"),
            entry("c", "丙"));

    @Test
    public void unknownValueGivesMinusOneNotZero() {
        assertEquals(-1, SAMPLE.indexOf("不存在的值"));
        assertEquals(-1, SAMPLE.indexOf(null));
        assertEquals(0, SAMPLE.indexOf("a"));
    }

    @Test
    public void sanitizeFallsBackToDefault() {
        assertEquals("a", SAMPLE.sanitize("a"));
        assertEquals("b", SAMPLE.sanitize("不存在的值"));
        assertEquals("b", SAMPLE.sanitize(null));
        assertEquals("b", SAMPLE.sanitize(""));
    }

    @Test
    public void validityIsExact() {
        assertTrue(SAMPLE.isValid("c"));
        assertFalse(SAMPLE.isValid("C"));
        assertFalse(SAMPLE.isValid(" c"));
        assertFalse(SAMPLE.isValid(null));
    }

    private static final SettingSpec GATED = SettingSpec.of(
            "gated", "示例", "a",
            entry("a", "甲"),
            entry("b", "乙").forDevelopers(),
            entry("c", "丙"));

    @Test
    public void developerOnlyEntriesAreOfferedToDevelopersOnly() {
        assertArrayEquals(new String[]{"a", "b", "c"}, GATED.offeredTo(true).values());
        assertArrayEquals(new String[]{"a", "c"}, GATED.offeredTo(false).values());
        assertArrayEquals(new String[]{"甲", "丙"}, GATED.offeredTo(false).displayNames());
        assertEquals("b", GATED.offeredTo(true).sanitize("b"));
        assertEquals("a", GATED.offeredTo(false).sanitize("b"));
        assertEquals("c", GATED.offeredTo(false).sanitize("c"));
        assertTrue(GATED.isValid("b"));
        assertSame(SAMPLE, SAMPLE.offeredTo(false));
    }

    @Test(expected = IllegalArgumentException.class)
    public void defaultCannotBeDeveloperOnly() {
        SettingSpec.of("bad", "坏", "b", entry("a", "甲"), entry("b", "乙").forDevelopers());
    }

    @Test
    public void driveSoundStylesForEveryoneAreAmericanAndOldJet() {
        assertArrayEquals(new String[]{com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_AMERICAN,
                        com.kooo.evcam.AppConfig.DRIVE_SOUND_STYLE_JET_OLD},
                SettingsRegistry.DRIVE_SOUND_STYLE.offeredTo(false).values());
        assertEquals(6, SettingsRegistry.DRIVE_SOUND_STYLE.offeredTo(true).size());
    }

    @Test
    public void valuesAndDisplayNamesLineUp() {
        assertArrayEquals(new String[]{"a", "b", "c"}, SAMPLE.values());
        assertArrayEquals(new String[]{"甲", "乙", "丙"}, SAMPLE.displayNames());
        assertEquals(SAMPLE.values().length, SAMPLE.displayNames().length);
        for (int i = 0; i < SAMPLE.size(); i++) {
            assertEquals(SAMPLE.displayNames()[i],
                    SAMPLE.displayNameOf(SAMPLE.values()[i]));
        }
    }

    @Test
    public void valueAtClampsToDefault() {
        assertEquals("a", SAMPLE.valueAt(0));
        assertEquals("b", SAMPLE.valueAt(-1));
        assertEquals("b", SAMPLE.valueAt(99));
    }

    @Test
    public void roundTripsThroughIndex() {
        for (String value : SAMPLE.values()) {
            assertEquals(value, SAMPLE.valueAt(SAMPLE.indexOf(value)));
        }
    }

    @Test
    public void rejectsDefaultOutsideTheValueList() {
        try {
            SettingSpec.of("bad", "坏的", "z", entry("a", "甲"));
            fail("默认值不在取值列表里，应该直接抛异常");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("默认值"));
        }
    }

    @Test
    public void rejectsDuplicateValues() {
        try {
            SettingSpec.of("dup", "重复", "a", entry("a", "甲"), entry("a", "又是甲"));
            fail("取值重复应该直接抛异常");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("重复"));
        }
    }

    @Test
    public void rejectsEmptyValueList() {
        try {
            SettingSpec.of("empty", "空的", "a");
            fail("没有取值应该直接抛异常");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test
    public void everyRegisteredSpecIsSelfConsistent() {
        for (SettingSpec spec : SettingsRegistry.ALL) {
            assertTrue(spec.key + ": 默认值必须合法", spec.isValid(spec.defaultValue));
            assertTrue(spec.key + ": 至少要有一个取值", spec.size() > 0);
            assertEquals(spec.key + ": 取值与显示名数量必须相同",
                    spec.values().length, spec.displayNames().length);
            assertNotNull(spec.key + ": 需要一个名字用于日志", spec.label);
        }
    }

    @Test
    public void registeredKeysAreUnique() {
        Set<String> seen = new HashSet<>();
        for (SettingSpec spec : SettingsRegistry.ALL) {
            assertTrue("键名重复: " + spec.key, seen.add(spec.key));
        }
    }

    @Test
    public void storageKeysAreStable() {
        assertEquals("recording_mode", SettingsRegistry.RECORDING_MODE.key);
        assertEquals("car_model", SettingsRegistry.CAR_MODEL.key);
        assertEquals("language", SettingsRegistry.LANGUAGE.key);
        assertEquals("action_rail_side", SettingsRegistry.ACTION_RAIL_SIDE.key);
        assertEquals("side_view_mode", SettingsRegistry.SIDE_VIEW_MODE.key);
    }

    @Test
    public void defaultsAreWhatWeIntend() {
        assertEquals("auto", SettingsRegistry.RECORDING_MODE.defaultValue);
        assertEquals("zeekr_7x", SettingsRegistry.CAR_MODEL.defaultValue);
        assertEquals("auto", SettingsRegistry.LANGUAGE.defaultValue);
        assertEquals("right", SettingsRegistry.ACTION_RAIL_SIDE.defaultValue);
        assertEquals("standard", SettingsRegistry.SIDE_VIEW_MODE.defaultValue);
    }

    @Test
    public void freshInstallSelectsExactlyTheDefault() {
        for (SettingSpec spec : SettingsRegistry.ALL) {
            String asRead = spec.sanitize(null);
            assertEquals(spec.key, spec.defaultValue, asRead);

            int index = spec.indexOf(asRead);
            assertTrue(spec.key + ": 默认值必须能在选项里定位到", index >= 0);
            assertEquals(spec.key + ": 界面选中项与配置值必须一致",
                    asRead, spec.valueAt(index));
        }
    }

    @Test
    public void screenOffFpsIsFollowOrAFrameRate() {
        SettingSpec spec = SettingsRegistry.SCREEN_OFF_FPS;
        assertEquals(com.kooo.evcam.AppConfig.SCREEN_OFF_FPS_FOLLOW, spec.defaultValue);
        assertArrayEquals(new String[]{com.kooo.evcam.AppConfig.SCREEN_OFF_FPS_FOLLOW, "10", "3"}, spec.values());
        for (String value : spec.values()) {
            if (!com.kooo.evcam.AppConfig.SCREEN_OFF_FPS_FOLLOW.equals(value)) {
                assertTrue(value, Integer.parseInt(value) > 0);
            }
        }
    }
}
