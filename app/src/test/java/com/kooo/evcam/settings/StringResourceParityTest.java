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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class StringResourceParityTest {

    private static final Pattern STRING = Pattern.compile(
            "<string\\s+name=\"([^\"]+)\"[^>]*>(.*?)</string>", Pattern.DOTALL);
    private static final Pattern PLACEHOLDER = Pattern.compile("%\\d\\$[sd]");
    private static final Pattern PLURALS = Pattern.compile(
            "<plurals\\s+name=\"([^\"]+)\"[^>]*>(.*?)</plurals>", Pattern.DOTALL);
    private static final Pattern ITEM = Pattern.compile(
            "<item\\s+quantity=\"([a-z]+)\"\\s*>(.*?)</item>", Pattern.DOTALL);
    private static final Pattern PLURAL_PLACEHOLDER = Pattern.compile("%(\\d\\$)?[sd]");

    private static final String[] TRANSLATIONS = {"values-en", "values-ms", "values-ar"};

    private static final Map<String, String[]> QUANTITIES = new LinkedHashMap<>();

    static {
        QUANTITIES.put("values-ar", new String[]{"zero", "one", "two", "few", "many", "other"});
    }

    private static final String[] ZH_EN_ONLY = {"strings_about.xml"};

    @Test
    public void everyChineseStringHasATranslationWithMatchingPlaceholders() throws IOException {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);

        Map<String, String> zh = parse(new File(module, "src/main/res/values/strings.xml"));
        assumeTrue("读不到中文 strings.xml，跳过", !zh.isEmpty());

        for (String dir : TRANSLATIONS) {
            Map<String, String> other = parse(
                    new File(module, "src/main/res/" + dir + "/strings.xml"));
            assertTrue("读不到 " + dir + "/strings.xml", !other.isEmpty());

            TreeSet<String> missing = new TreeSet<>(zh.keySet());
            missing.removeAll(other.keySet());
            assertTrue("这些条目没有 " + dir + " 翻译，那个界面上会露出中文: " + missing,
                    missing.isEmpty());

            TreeSet<String> stray = new TreeSet<>(other.keySet());
            stray.removeAll(zh.keySet());
            assertTrue("这些 " + dir + " 条目在中文里没有对应，多半是改名后忘了删: " + stray,
                    stray.isEmpty());

            List<String> mismatched = new ArrayList<>();
            for (Map.Entry<String, String> entry : zh.entrySet()) {
                if (!placeholders(entry.getValue())
                        .equals(placeholders(other.get(entry.getKey())))) {
                    mismatched.add(entry.getKey());
                }
            }
            assertTrue("这些条目和 " + dir + " 的占位符不一致，运行期格式化会抛异常: "
                    + mismatched, mismatched.isEmpty());
        }
    }

    @Test
    public void everyChinesePluralHasATranslationWithMatchingPlaceholders() throws IOException {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);

        Map<String, Map<String, String>> zh = parsePlurals(
                new File(module, "src/main/res/values/strings.xml"));
        for (Map.Entry<String, Map<String, String>> entry : zh.entrySet()) {
            assertTrue("中文复数 " + entry.getKey() + " 缺 other 条目",
                    entry.getValue().containsKey("other"));
        }

        for (String dir : TRANSLATIONS) {
            Map<String, Map<String, String>> other = parsePlurals(
                    new File(module, "src/main/res/" + dir + "/strings.xml"));

            TreeSet<String> missing = new TreeSet<>(zh.keySet());
            missing.removeAll(other.keySet());
            assertTrue("这些复数条目没有 " + dir + " 翻译: " + missing, missing.isEmpty());

            TreeSet<String> stray = new TreeSet<>(other.keySet());
            stray.removeAll(zh.keySet());
            assertTrue("这些 " + dir + " 复数条目在中文里没有对应: " + stray, stray.isEmpty());

            List<String> mismatched = new ArrayList<>();
            for (Map.Entry<String, Map<String, String>> entry : zh.entrySet()) {
                TreeSet<String> expected = pluralPlaceholders(entry.getValue().get("other"));
                Map<String, String> items = other.get(entry.getKey());
                for (String quantity : QUANTITIES.getOrDefault(dir, new String[0])) {
                    if (!items.containsKey(quantity)) {
                        mismatched.add(entry.getKey() + "/" + quantity + "（缺）");
                    }
                }
                if (!items.containsKey("other")
                        || !pluralPlaceholders(items.get("other")).equals(expected)) {
                    mismatched.add(entry.getKey() + "/other");
                }
                for (Map.Entry<String, String> item : items.entrySet()) {
                    if (!expected.containsAll(pluralPlaceholders(item.getValue()))) {
                        mismatched.add(entry.getKey() + "/" + item.getKey());
                    }
                }
            }
            assertTrue("这些复数条目在 " + dir + " 里缺了说法，或者占位符不一致（运行期格式化会出错）: "
                    + mismatched, mismatched.isEmpty());
        }
    }

    @Test
    public void zhEnOnlyFilesMatchAndStayOutOfTheTranslations() throws IOException {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);

        for (String name : ZH_EN_ONLY) {
            Map<String, String> en = parse(new File(module, "src/main/res/values/" + name));
            Map<String, String> zh = parse(new File(module, "src/main/res/values-zh/" + name));
            assertTrue("读不到 values/" + name, !en.isEmpty());
            assertTrue("读不到 values-zh/" + name, !zh.isEmpty());
            assertTrue(name + " 的中英两份条目对不上: 英文 " + new TreeSet<>(en.keySet())
                    + " / 中文 " + new TreeSet<>(zh.keySet()), en.keySet().equals(zh.keySet()));
            for (Map.Entry<String, String> entry : zh.entrySet()) {
                assertTrue(name + " 里 " + entry.getKey() + " 的中英占位符不一致",
                        placeholders(entry.getValue()).equals(placeholders(en.get(entry.getKey()))));
            }
            for (String dir : stringDirs(false)) {
                TreeSet<String> twice = new TreeSet<>(en.keySet());
                twice.retainAll(parse(new File(module, "src/main/res/" + dir + "/strings.xml")).keySet());
                assertTrue(dir + "/strings.xml 里又出现了只做中英两份的条目: " + twice, twice.isEmpty());
            }
        }
    }

    private static List<String> stringDirs(boolean withZhOnly) {
        List<String> dirs = new ArrayList<>();
        dirs.add("values");
        dirs.addAll(java.util.Arrays.asList(TRANSLATIONS));
        if (withZhOnly) {
            dirs.add("values-zh");
        }
        return dirs;
    }

    @Test
    public void everyLanguageWritesDigits0to9() throws IOException {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);
        List<String> offenders = new ArrayList<>();
        for (String dir : stringDirs(true)) {
            File[] files = new File(module, "src/main/res/" + dir).listFiles(
                    (d, n) -> n.startsWith("strings") && n.endsWith(".xml"));
            if (files == null) {
                continue;
            }
            for (File file : files) {
                String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                for (Map.Entry<String, String> entry : parse(file).entrySet()) {
                    if (otherDigits(entry.getValue())) {
                        offenders.add(dir + ":" + entry.getKey());
                    }
                }
                for (Map.Entry<String, Map<String, String>> plural : parsePlurals(file).entrySet()) {
                    for (Map.Entry<String, String> item : plural.getValue().entrySet()) {
                        if (otherDigits(item.getValue())) {
                            offenders.add(dir + ":" + plural.getKey() + "/" + item.getKey());
                        }
                    }
                }
                assertTrue(file + " 是空的", !text.isEmpty());
            }
        }
        assertTrue("这些字符串里有 0–9 以外的数字: " + offenders, offenders.isEmpty());
    }

    private static boolean otherDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isDigit(c) && (c < '0' || c > '9')) {
                return true;
            }
        }
        return false;
    }

    private static TreeSet<String> placeholders(String text) {
        TreeSet<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text == null ? "" : text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    private static TreeSet<String> pluralPlaceholders(String text) {
        TreeSet<String> found = new TreeSet<>();
        Matcher matcher = PLURAL_PLACEHOLDER.matcher(text == null ? "" : text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    private static Map<String, Map<String, String>> parsePlurals(File file) throws IOException {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        if (!file.isFile()) {
            return out;
        }
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        Matcher plurals = PLURALS.matcher(text);
        while (plurals.find()) {
            Map<String, String> items = new LinkedHashMap<>();
            Matcher item = ITEM.matcher(plurals.group(2));
            while (item.find()) {
                items.put(item.group(1), item.group(2));
            }
            out.put(plurals.group(1), items);
        }
        return out;
    }

    private static Map<String, String> parse(File file) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        if (!file.isFile()) {
            return out;
        }
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        Matcher matcher = STRING.matcher(text);
        while (matcher.find()) {
            out.put(matcher.group(1), matcher.group(2));
        }
        return out;
    }

    private static File findModuleRoot() {
        File dir = new File(System.getProperty("user.dir", "."));
        for (int i = 0; i < 4 && dir != null; i++) {
            if (new File(dir, "src/main/res/values/strings.xml").isFile()) {
                return dir;
            }
            File app = new File(dir, "app");
            if (new File(app, "src/main/res/values/strings.xml").isFile()) {
                return app;
            }
            dir = dir.getParentFile();
        }
        return null;
    }

    @Test
    public void apostrophesAreEscaped() throws IOException {
        File module = findModuleRoot();
        assumeTrue("定位不到模块根目录，跳过", module != null);

        List<String> offenders = new ArrayList<>();
        List<File> files = new ArrayList<>();
        for (String dir : stringDirs(true)) {
            File[] inDir = new File(module, "src/main/res/" + dir).listFiles(
                    (d, n) -> n.startsWith("strings") && n.endsWith(".xml"));
            if (inDir != null) {
                files.addAll(java.util.Arrays.asList(inDir));
            }
        }
        for (File file : files) {
            String dir = file.getParentFile().getName() + "/" + file.getName();
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            Matcher matcher = STRING.matcher(text);
            while (matcher.find()) {
                if (hasBareApostrophe(matcher.group(2))) {
                    offenders.add(dir + ":" + matcher.group(1));
                }
            }
            Matcher plurals = PLURALS.matcher(text);
            while (plurals.find()) {
                Matcher item = ITEM.matcher(plurals.group(2));
                while (item.find()) {
                    if (hasBareApostrophe(item.group(2))) {
                        offenders.add(dir + ":" + plurals.group(1) + "/" + item.group(1));
                    }
                }
            }
        }
        assertTrue("这些字符串里的撇号没有转义，aapt 会直接编不过（写成 \\' 即可）: "
                + offenders, offenders.isEmpty());
    }

    private static boolean hasBareApostrophe(String body) {
        for (int i = 0; i < body.length(); i++) {
            if (body.charAt(i) == '\'' && (i == 0 || body.charAt(i - 1) != '\\')) {
                return true;
            }
        }
        return false;
    }

}
