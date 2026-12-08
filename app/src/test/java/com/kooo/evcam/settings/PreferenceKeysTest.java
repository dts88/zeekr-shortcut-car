/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PreferenceKeysTest {

    private static final Pattern XML_KEY = Pattern.compile("android:key=\"([^\"]+)\"");

    private static final Pattern CODE_KEY = Pattern.compile(
            "(?:findPreference|onClick|bindSwitch|bindEnum|bindSlider|bindOverlaySwitch"
                    + "|bindGigabyteLimit)\\(\\s*\"([^\"]+)\"");

    @Test
    public void everyKeyUsedInCodeExistsInTheXml() throws IOException {
        File moduleRoot = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", moduleRoot != null);

        Set<String> declared = extract(
                new File(moduleRoot, "src/main/res/xml/preferences.xml"), XML_KEY);
        Set<String> used = new LinkedHashSet<>();
        used.addAll(extract(new File(moduleRoot,
                "src/main/java/com/kooo/evcam/settings/SettingsPreferenceFragment.java"), CODE_KEY));
        used.addAll(extract(new File(moduleRoot,
                "src/main/java/com/kooo/evcam/settings/SettingsHeadersFragment.java"), CODE_KEY));

        assumeTrue("源文件读不到，跳过", !declared.isEmpty() && !used.isEmpty());

        Set<String> missing = new TreeSet<>(used);
        missing.removeAll(declared);
        assertTrue("这些 key 在 preferences.xml 里不存在，对应的界面会点了没反应: " + missing,
                missing.isEmpty());
    }

    private static Set<String> extract(File file, Pattern pattern) throws IOException {
        Set<String> found = new LinkedHashSet<>();
        if (!file.isFile()) {
            return found;
        }
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    private static File findModuleRoot() {
        File dir = new File(System.getProperty("user.dir", "."));
        for (int i = 0; i < 4 && dir != null; i++) {
            if (new File(dir, "src/main/res/xml/preferences.xml").isFile()) {
                return dir;
            }
            File app = new File(dir, "app");
            if (new File(app, "src/main/res/xml/preferences.xml").isFile()) {
                return app;
            }
            dir = dir.getParentFile();
        }
        return null;
    }
}
