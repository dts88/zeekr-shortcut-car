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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class HardcodedTextTest {

    private static final Map<String, String> JAVA_ALLOWED = new LinkedHashMap<>();
    private static final Map<String, String> XML_ALLOWED = new LinkedHashMap<>();

    static {
        String report = "诊断报告 / 当前配置全文 / 调试统计，给维护者看";
        for (String f : new String[]{
                "zeekr/DiagnosticsCollector.java", "zeekr/RecentRecordings.java",
                "blackbox/BlackBox.java", "zeekr/ZeekrCameraLocator.java", "zeekr/ZeekrMultiPlan.java",
                "zeekr/ZeekrCompositeProfile.java", "zeekr/CompositeStreamGeometry.java",
                "share/ShareDiagnostics.java",
                "camera/PreviewFrameRates.java", "camera/FrameRateMeter.java",
                "profile/Profile.java", "profile/CameraProfile.java", "profile/StreamSpec.java",
                "profile/LaneLayout.java", "profile/ProfileResolution.java"}) {
            JAVA_ALLOWED.put(f, report);
        }
        JAVA_ALLOWED.put("camera/EglSurfaceEncoder.java", "GLSL 着色器源码里的注释");
        JAVA_ALLOWED.put("automation/Automations.java", "黑匣子的行：经 World.note 写进黑匣子（测试里换成假的）");
        JAVA_ALLOWED.put("settings/SettingSpec.java", "设置定义写错时抛给开发者的异常");
        JAVA_ALLOWED.put("settings/SegmentedPreference.java", "设置定义写错时抛给开发者的异常");
        JAVA_ALLOWED.put("settings/SettingsRegistry.java", "日志用的设置名；界面上的名字走 strings");
        JAVA_ALLOWED.put("zeekr/LaneCycle.java", "日志里的方位名");
        JAVA_ALLOWED.put("repair/Mp4Repair.java",
                "修不了时抛出的原因，只写进日志（修复报告里只说「无法修复」）");
        JAVA_ALLOWED.put("repair/ArchiveFlow.java",
                "复制失败时抛出的原因，只写进日志（归档报告里只列文件名）");
        JAVA_ALLOWED.put("zeekr/RawFrameDump.java",
                "工程模式导出的那份说明文件的正文，写进 txt，不上界面");
        JAVA_ALLOWED.put("profile/ProfileMigration.java",
                "预设配置里存的名字；编辑器按配置 id 显示本地化名字，不读它");
        JAVA_ALLOWED.put("camera/SingleCamera.java",
                "拍照失败原因只写进日志（onFailed 唯一的实现改抓预览并记日志）");
        JAVA_ALLOWED.put("camera/MultiCameraManager.java",
                "相机错误码的日志说明和调试统计；状态回调用的是英文标记");
        JAVA_ALLOWED.put("share/FileShareServer.java",
                "手机浏览器里那一页：不知道手机是什么语言，中英并列");
    }

    private static final Pattern COMPARISON =
            Pattern.compile("\\.(contains|equals|startsWith|endsWith|matches)\\(\"");
    private static final Pattern XML_TEXT = Pattern.compile(
            "android:(?:text|title|summary|hint|contentDescription|dialogTitle|dialogMessage)=\"([^\"@]*)\"");

    @Test
    public void noNewHardcodedChineseInJava() throws IOException {
        File root = javaRoot();
        assumeTrue("定位不到源码目录，跳过", root != null);
        List<String> offenders = new ArrayList<>();
        for (Path path : files(root, ".java")) {
            String rel = relative(root, path);
            if (JAVA_ALLOWED.containsKey(rel)) {
                continue;
            }
            int count = countJava(read(path));
            if (count > 0) {
                offenders.add(rel + "（" + count + " 处）");
            }
        }
        assertTrue("这些文件里写死了中文，界面文字请放进 strings.xml（中英各一份）: " + offenders,
                offenders.isEmpty());
    }

    @Test
    public void noNewHardcodedChineseInLayouts() throws IOException {
        File root = resRoot();
        assumeTrue("定位不到资源目录，跳过", root != null);
        List<String> offenders = new ArrayList<>();
        for (Path path : files(root, ".xml")) {
            String rel = relative(root, path);
            if (!(rel.startsWith("layout") || rel.startsWith("menu") || rel.startsWith("xml/"))
                    || XML_ALLOWED.containsKey(rel)) {
                continue;
            }
            int count = countXml(read(path));
            if (count > 0) {
                offenders.add(rel + "（" + count + " 处）");
            }
        }
        assertTrue("这些布局里写死了中文，请改用 @string: " + offenders, offenders.isEmpty());
    }

    @Test
    public void allowlistOnlyShrinks() throws IOException {
        File java = javaRoot();
        File res = resRoot();
        assumeTrue("定位不到源码目录，跳过", java != null && res != null);
        List<String> stale = new ArrayList<>();
        for (String rel : JAVA_ALLOWED.keySet()) {
            File file = new File(java, rel);
            if (!file.exists() || countJava(read(file.toPath())) == 0) {
                stale.add(rel);
            }
        }
        for (String rel : XML_ALLOWED.keySet()) {
            File file = new File(res, rel);
            if (!file.exists() || countXml(read(file.toPath())) == 0) {
                stale.add(rel);
            }
        }
        assertTrue("这些文件已经没有写死的中文（或已删除），请从白名单里拿掉: " + stale,
                stale.isEmpty());
    }

    static int countJava(String source) {
        int count = 0;
        boolean inBlock = false;
        boolean inLog = false;
        for (String raw : source.split("\n")) {
            String line = raw.trim();
            if (inBlock) {
                if (line.contains("*/")) {
                    inBlock = false;
                }
                continue;
            }
            if (line.startsWith("/*")) {
                inBlock = !line.contains("*/");
                continue;
            }
            if (line.startsWith("//") || line.startsWith("*")) {
                continue;
            }
            if (line.contains("AppLog.") || line.startsWith("Log.") || line.contains(" Log.")
                    || line.contains("BlackBox.note") || line.contains("BlackBox.noteImportant")
                    || line.contains("BlackBox.attach") || line.contains("BlackBox.count")) {
                inLog = !line.endsWith(";");
                continue;
            }
            if (inLog) {
                inLog = !line.endsWith(";");
                continue;
            }
            if (COMPARISON.matcher(line).find()) {
                continue;
            }
            String[] parts = line.split("\"", -1);
            for (int i = 1; i < parts.length; i += 2) {
                if (hasChinese(parts[i])) {
                    count++;
                }
            }
        }
        return count;
    }

    static int countXml(String source) {
        int count = 0;
        Matcher matcher = XML_TEXT.matcher(source);
        while (matcher.find()) {
            if (hasChinese(matcher.group(1))) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasChinese(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '一' && c <= '鿿') {
                return true;
            }
        }
        return false;
    }

    private static File moduleRoot() {
        for (String candidate : new String[]{".", "app"}) {
            File module = new File(candidate);
            if (new File(module, "src/main/res/values/strings.xml").exists()) {
                return module;
            }
        }
        return null;
    }

    private static File javaRoot() {
        File module = moduleRoot();
        return module == null ? null : new File(module, "src/main/java/com/kooo/evcam");
    }

    private static File resRoot() {
        File module = moduleRoot();
        return module == null ? null : new File(module, "src/main/res");
    }

    private static List<Path> files(File root, String suffix) throws IOException {
        try (Stream<Path> stream = Files.walk(root.toPath())) {
            return stream.filter(p -> p.toString().endsWith(suffix)).collect(Collectors.toList());
        }
    }

    private static String relative(File root, Path path) {
        return root.toPath().relativize(path).toString().replace(File.separatorChar, '/');
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
