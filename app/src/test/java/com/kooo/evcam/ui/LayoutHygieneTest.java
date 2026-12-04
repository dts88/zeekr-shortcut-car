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
import java.util.List;

public class LayoutHygieneTest {

    @Test
    public void coreLayoutsUseOurButtons() throws IOException {
        File res = CoreLayouts.resRoot();
        assumeTrue("定位不到资源目录，跳过", res != null);
        List<String> plainButtons = new ArrayList<>();
        List<String> tinted = new ArrayList<>();
        for (Path path : CoreLayouts.all(res)) {
            if (!CoreLayouts.isCore(path)) {
                continue;
            }
            String source = CoreLayouts.read(path);
            if (source.contains("<Button")) {
                plainButtons.add(CoreLayouts.name(res, path));
            }
            if (source.contains("android:backgroundTint")) {
                tinted.add(CoreLayouts.name(res, path));
            }
        }
        assertTrue("这些布局用了原生 <Button>，请改用 MaterialButton + Widget.Cam.*: " + plainButtons,
                plainButtons.isEmpty());
        assertTrue("这些布局用 android:backgroundTint 给按钮上色，请改用 app:backgroundTint 或行样式: "
                + tinted, tinted.isEmpty());
    }
}
