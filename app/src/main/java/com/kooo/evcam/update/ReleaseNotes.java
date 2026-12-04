/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReleaseNotes {

    private static final String[] BOILERPLATE_HEADINGS = {
            "verified on the vehicle", "getting started", "safety", "credits",
    };

    private static final Pattern SIDELOAD_SENTENCE = Pattern.compile(
            "[ \\t]*Download the `?\\.apk`? below and sideload it through App Lab\\.[ \\t]*");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)]\\([^)]*\\)");
    private static final Pattern BOLD = Pattern.compile("\\*\\*([^*]+)\\*\\*");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");

    public static final int MAX_VERSIONS = 5;

    public static final int MAX_CHARS = 3000;

    private ReleaseNotes() {
    }

    public static final class Entry {
        public final String tagName;
        public final String body;

        public Entry(String tagName, String body) {
            this.tagName = tagName;
            this.body = body;
        }
    }

    public static String summarise(String markdown) {
        if (markdown == null || markdown.trim().isEmpty()) {
            return "";
        }
        String[] lines = markdown.replace("\r\n", "\n").split("\n", -1);
        StringBuilder out = new StringBuilder();
        boolean titleSkipped = false;

        for (String raw : lines) {
            String line = raw;
            String trimmed = line.trim();

            if (trimmed.startsWith("#")) {
                String heading = trimmed.replaceFirst("^#+\\s*", "");
                if (!titleSkipped) {
                    titleSkipped = true;
                    continue;
                }
                if (isBoilerplate(heading)) {
                    break;
                }
                appendParagraphBreak(out);
                out.append(inline(heading)).append('\n');
                continue;
            }

            if (trimmed.isEmpty()) {
                appendParagraphBreak(out);
                continue;
            }

            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
                    out.append('\n');
                }
                out.append("• ").append(inline(trimmed.substring(2).trim()));
                continue;
            }

            if (line.startsWith("  ") && out.length() > 0
                    && out.charAt(out.length() - 1) != '\n') {
                out.append(' ').append(inline(trimmed));
                continue;
            }

            if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
                out.append(' ');
            }
            out.append(inline(trimmed));
        }

        String text = SIDELOAD_SENTENCE.matcher(out.toString()).replaceAll(" ");
        text = text.replaceAll("[ \\t]+\\n", "\n")
                .replaceAll(" {2,}", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        return text;
    }

    public static String combine(List<Entry> newerThanCurrent) {
        if (newerThanCurrent == null || newerThanCurrent.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (Entry entry : newerThanCurrent) {
            if (shown >= MAX_VERSIONS) {
                break;
            }
            String summary = summarise(entry.body);
            if (summary.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append("\n\n");
            }
            if (newerThanCurrent.size() > 1) {
                out.append("[").append(entry.tagName).append("]\n");
            }
            out.append(summary);
            shown++;
        }
        String text = out.toString();
        if (text.length() > MAX_CHARS) {
            int cut = text.lastIndexOf('\n', MAX_CHARS);
            text = text.substring(0, cut > MAX_CHARS / 2 ? cut : MAX_CHARS).trim() + "\n…";
        }
        return text;
    }

    private static boolean isBoilerplate(String heading) {
        String lower = heading.toLowerCase(Locale.US);
        for (String boilerplate : BOILERPLATE_HEADINGS) {
            if (lower.startsWith(boilerplate)) {
                return true;
            }
        }
        return false;
    }

    private static String inline(String text) {
        String result = replaceGroup(LINK, text);
        result = replaceGroup(BOLD, result);
        result = replaceGroup(CODE, result);
        return result;
    }

    private static String replaceGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(1)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static void appendParagraphBreak(StringBuilder out) {
        if (out.length() == 0) {
            return;
        }
        if (out.charAt(out.length() - 1) != '\n') {
            out.append('\n');
        }
        if (out.length() < 2 || out.charAt(out.length() - 2) != '\n') {
            out.append('\n');
        }
    }
}
