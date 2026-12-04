/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ColorResourceParityTest {

    private static final Pattern COLOR_NAME = Pattern.compile("<color\\s+name=\"([^\"]+)\"");

    @Test
    public void dayAndNightDefineTheSameColors() throws IOException {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);

        Set<String> day = names(new File(module, "src/main/res/values/colors.xml"));
        Set<String> night = names(new File(module, "src/main/res/values-night/colors.xml"));
        assumeTrue("颜色文件读不到，跳过", !day.isEmpty() && !night.isEmpty());

        Set<String> onlyDay = new TreeSet<>(day);
        onlyDay.removeAll(night);
        Set<String> onlyNight = new TreeSet<>(night);
        onlyNight.removeAll(day);
        assertTrue("只在日间定义的颜色（夜间会借用日间的值）: " + onlyDay, onlyDay.isEmpty());
        assertTrue("只在夜间定义的颜色: " + onlyNight, onlyNight.isEmpty());
    }

    @Test
    public void thereIsOnlyOneTheme() {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);
        assertFalse("values-night/themes.xml 又出现了 —— 主题只该有一份，昼夜靠颜色区分",
                new File(module, "src/main/res/values-night/themes.xml").exists());
    }

    private static Set<String> names(File file) throws IOException {
        Set<String> out = new TreeSet<>();
        if (!file.exists()) {
            return out;
        }
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        Matcher matcher = COLOR_NAME.matcher(text);
        while (matcher.find()) {
            out.add(matcher.group(1));
        }
        return out;
    }

    private static File findModuleRoot() {
        for (String candidate : new String[]{".", "app"}) {
            File module = new File(candidate);
            if (new File(module, "src/main/res/values/colors.xml").exists()) {
                return module;
            }
        }
        return null;
    }
}
