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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class DialogStyleTest {

    private static final String THEME = "R.style.Theme_Cam_MaterialAlertDialog";

    private static final Pattern FRAMEWORK =
            Pattern.compile("new\\s+(?:android\\.app\\.)?AlertDialog\\.Builder\\s*\\(");
    private static final Pattern MATERIAL =
            Pattern.compile("new\\s+(?:com\\.google\\.android\\.material\\.dialog\\.)?"
                    + "MaterialAlertDialogBuilder\\s*\\(");

    private static final int ARGS_WINDOW = 160;

    @Test
    public void noFrameworkDialogs() throws IOException {
        File root = javaRoot();
        assumeTrue("定位不到源码目录，跳过", root != null);
        List<String> offenders = new ArrayList<>();
        for (Path path : sources(root)) {
            String source = strip(read(path));
            if (FRAMEWORK.matcher(source).find()) {
                offenders.add(relative(root, path));
            }
        }
        assertTrue("这些文件用了框架对话框（android.app.AlertDialog），"
                        + "它的按钮栏在实车上不显示。请改用 MaterialAlertDialogBuilder: " + offenders,
                offenders.isEmpty());
    }

    @Test
    public void everyDialogCarriesOurTheme() throws IOException {
        File root = javaRoot();
        assumeTrue("定位不到源码目录，跳过", root != null);
        List<String> offenders = new ArrayList<>();
        for (Path path : sources(root)) {
            String source = strip(read(path));
            Matcher matcher = MATERIAL.matcher(source);
            while (matcher.find()) {
                int end = Math.min(source.length(), matcher.end() + ARGS_WINDOW);
                if (!source.substring(matcher.end(), end).contains(THEME)) {
                    offenders.add(relative(root, path));
                    break;
                }
            }
        }
        assertTrue("这些对话框没带 " + THEME + "，颜色会回到默认: " + offenders, offenders.isEmpty());
    }

    private static String strip(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
    }

    private static File javaRoot() {
        for (String candidate : new String[]{".", "app"}) {
            File module = new File(candidate);
            File java = new File(module, "src/main/java/com/kooo/evcam");
            if (java.isDirectory()) {
                return java;
            }
        }
        return null;
    }

    private static List<Path> sources(File root) throws IOException {
        try (Stream<Path> stream = Files.walk(root.toPath())) {
            return stream.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
        }
    }

    private static String relative(File root, Path path) {
        return root.toPath().relativize(path).toString().replace(File.separatorChar, '/');
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
