/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TypeScaleTest {

    private static final Pattern APPEARANCE =
            Pattern.compile("android:textAppearance=\"@style/(TextAppearance\\.Cam[.\\w]*)\"");
    private static final Pattern DECLARED =
            Pattern.compile("<style name=\"(TextAppearance\\.Cam[.\\w]*)\"");

    @Test
    public void coreLayoutsTakeSizesFromTheScale() throws IOException {
        File res = CoreLayouts.resRoot();
        assumeTrue("定位不到资源目录，跳过", res != null);
        List<String> offenders = new ArrayList<>();
        for (Path path : CoreLayouts.all(res)) {
            if (!CoreLayouts.isCore(path)) {
                continue;
            }
            String source = CoreLayouts.read(path);
            if (source.contains("android:textSize=")) {
                offenders.add(CoreLayouts.name(res, path));
            }
        }
        assertTrue("这些布局写死了字号，请改用 android:textAppearance=\"@style/TextAppearance.Cam.*\""
                + "（体系见 values/type.xml）: " + offenders, offenders.isEmpty());
    }

    @Test
    public void everyAppearanceExists() throws IOException {
        File res = CoreLayouts.resRoot();
        assumeTrue("定位不到资源目录，跳过", res != null);
        Set<String> declared = new HashSet<>();
        Matcher styles = DECLARED.matcher(CoreLayouts.read(new File(res, "values/type.xml").toPath()));
        while (styles.find()) {
            declared.add(styles.group(1));
        }
        assertTrue("values/type.xml 里一个样式都没有？", declared.size() > 1);

        List<String> offenders = new ArrayList<>();
        for (Path path : CoreLayouts.all(res)) {
            Matcher used = APPEARANCE.matcher(CoreLayouts.read(path));
            while (used.find()) {
                if (!declared.contains(used.group(1))) {
                    offenders.add(CoreLayouts.name(res, path) + " -> " + used.group(1));
                }
            }
        }
        assertTrue("这些布局引用了不存在的字号样式: " + offenders, offenders.isEmpty());
    }

    @Test
    public void everySizeHasItsOwnLineHeight() throws IOException {
        File res = CoreLayouts.resRoot();
        assumeTrue("定位不到资源目录，跳过", res != null);
        List<String> offenders = new ArrayList<>();
        String type = CoreLayouts.read(new File(res, "values/type.xml").toPath());
        for (String style : new String[]{"TextAppearance.Cam.Micro", "TextAppearance.Cam.Caption",
                "TextAppearance.Cam.Body", "TextAppearance.Cam.Row", "TextAppearance.Cam.Title"}) {
            if (!hasLineHeight(type, style)) {
                offenders.add(style);
            }
        }
        String themes = CoreLayouts.read(new File(res, "values/themes.xml").toPath());
        for (String style : new String[]{"MaterialAlertDialog.Cam.Title", "MaterialAlertDialog.Cam.Body"}) {
            if (!hasLineHeight(themes, style)) {
                offenders.add(style);
            }
        }
        assertTrue("这些样式没写行高（android:lineHeight 和 lineHeight 都要）: " + offenders, offenders.isEmpty());
    }

    private static boolean hasLineHeight(String xml, String style) {
        int start = xml.indexOf("<style name=\"" + style + "\"");
        int end = start < 0 ? -1 : xml.indexOf("</style>", start);
        if (end < 0) {
            return false;
        }
        String body = xml.substring(start, end);
        return body.contains("name=\"android:lineHeight\"") && body.contains("name=\"lineHeight\"");
    }

    @Test
    public void layoutsDoNotSetLineSpacing() throws IOException {
        File res = CoreLayouts.resRoot();
        assumeTrue("定位不到资源目录，跳过", res != null);
        List<String> offenders = new ArrayList<>();
        for (Path path : CoreLayouts.all(res)) {
            if (CoreLayouts.read(path).contains("android:lineSpacing")) {
                offenders.add(CoreLayouts.name(res, path));
            }
        }
        assertTrue("这些布局写了行距，它不生效，行高在 values/type.xml: " + offenders, offenders.isEmpty());
    }

}
