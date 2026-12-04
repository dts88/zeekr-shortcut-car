/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.AppConfig;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class SmartButtonNameTest {

    private static final String FIRST = "00:11:22:33:44:55";
    private static final String SECOND = "66:77:88:99:AA:BB";
    private static final String KEY = "smart_button_name." + FIRST;

    private AppConfig config;
    private SharedPreferences prefs;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        config = new AppConfig(context);
        prefs = context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        config.addAccessory(Accessory.BUTTON, FIRST);
        config.addAccessory(Accessory.BUTTON, SECOND);
    }

    @Test
    public void noNameUntilTheUserGivesOne() {
        assertEquals("", config.getAccessoryName(Accessory.BUTTON, FIRST));
        assertFalse(prefs.contains(KEY));
    }

    @Test
    public void aNameIsStoredPerButton() {
        config.setAccessoryName(Accessory.BUTTON, FIRST, "方向盘左");
        assertEquals("方向盘左", config.getAccessoryName(Accessory.BUTTON, FIRST));
        assertEquals("另一台不受影响", "", config.getAccessoryName(Accessory.BUTTON, SECOND));
        assertEquals("方向盘左", prefs.getString(KEY, null));
    }

    @Test
    public void anEmptyNameGoesBackToTheDefault() {
        config.setAccessoryName(Accessory.BUTTON, FIRST, "方向盘左");
        config.setAccessoryName(Accessory.BUTTON, FIRST, "   ");
        assertEquals("", config.getAccessoryName(Accessory.BUTTON, FIRST));
        assertFalse(prefs.contains(KEY));
        config.setAccessoryName(Accessory.BUTTON, FIRST, "x");
        config.setAccessoryName(Accessory.BUTTON, FIRST, null);
        assertFalse(prefs.contains(KEY));
        config.setAccessoryName(Accessory.BUTTON, FIRST, "​‮\u0000");
        assertFalse(prefs.contains(KEY));
    }

    @Test
    public void whatIsStoredIsAlreadyClean() {
        config.setAccessoryName(Accessory.BUTTON, FIRST, "  第一行\n第二行‮\u0000 " + "很长".repeat(40));
        String stored = prefs.getString(KEY, null);
        assertEquals(stored, DeviceLabel.clean(stored));
        assertTrue(stored.codePointCount(0, stored.length()) <= DeviceLabel.MAX);
        assertTrue(stored.startsWith("第一行 第二行 很长"));
        assertFalse(stored.contains("\n"));
    }

    @Test
    public void whatIsReadIsCleanEvenIfTheStoredValueIsNot() {
        String hostile = "ok\n\n‮gnp.exe\u0000" + "A".repeat(5000);
        prefs.edit().putString(KEY, hostile).commit();
        String read = config.getAccessoryName(Accessory.BUTTON, FIRST);
        assertTrue(read.codePointCount(0, read.length()) <= DeviceLabel.MAX);
        assertEquals("ok gnp.exeAAAAAAAAAA", read);
        assertEquals(read, DeviceLabel.clean(read));
    }

    @Test
    public void aValueOfTheWrongTypeCountsAsNoName() {
        prefs.edit().putInt(KEY, 42).commit();
        assertEquals("", config.getAccessoryName(Accessory.BUTTON, FIRST));
        prefs.edit().putBoolean(KEY, true).commit();
        assertEquals("", config.getAccessoryName(Accessory.BUTTON, FIRST));
        prefs.edit().putStringSet(KEY, new java.util.HashSet<>(java.util.Arrays.asList("a", "b"))).commit();
        assertEquals("", config.getAccessoryName(Accessory.BUTTON, FIRST));
        config.setAccessoryName(Accessory.BUTTON, FIRST, "后排");
        assertEquals("后排", config.getAccessoryName(Accessory.BUTTON, FIRST));
    }

    @Test
    public void aNameSurvivesTheSettingsBackupAsPlainText() throws Exception {
        config.setAccessoryName(Accessory.BUTTON, FIRST, "\",\"admin\":true,\"x\":\"\\");
        String name = config.getAccessoryName(Accessory.BUTTON, FIRST);
        assertFalse(name.isEmpty());
        org.json.JSONObject out = new org.json.JSONObject();
        out.put("name", name);
        org.json.JSONObject back = new org.json.JSONObject(out.toString());
        assertEquals(name, back.getString("name"));
        assertEquals("没多出别的键", 1, back.length());
        org.json.JSONObject snapshot = new org.json.JSONObject(
                com.kooo.evcam.settings.SettingsBackup.snapshot(RuntimeEnvironment.getApplication()).toString());
        assertTrue("导出的设置里有这个名字", holds(snapshot, name));
    }

    private static boolean holds(Object node, String wanted) throws org.json.JSONException {
        if (node instanceof org.json.JSONObject) {
            org.json.JSONObject object = (org.json.JSONObject) node;
            for (java.util.Iterator<String> keys = object.keys(); keys.hasNext(); ) {
                if (holds(object.get(keys.next()), wanted)) {
                    return true;
                }
            }
            return false;
        }
        if (node instanceof org.json.JSONArray) {
            org.json.JSONArray array = (org.json.JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                if (holds(array.get(i), wanted)) {
                    return true;
                }
            }
            return false;
        }
        return wanted.equals(node);
    }

    @Test
    public void forgettingAButtonForgetsItsName() {
        config.setAccessoryName(Accessory.BUTTON, FIRST, "方向盘左");
        config.setAccessoryName(Accessory.BUTTON, SECOND, "后排");
        config.removeAccessory(Accessory.BUTTON, FIRST);
        assertFalse(prefs.contains(KEY));
        assertEquals("", config.getAccessoryName(Accessory.BUTTON, FIRST));
        assertEquals("后排", config.getAccessoryName(Accessory.BUTTON, SECOND));
    }
}
