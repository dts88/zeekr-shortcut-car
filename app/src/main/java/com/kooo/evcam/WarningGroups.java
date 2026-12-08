/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class WarningGroups {

    static final long GAP_MS = 60_000L;
    private static final int MAX_KINDS = 500;
    private static final int MAX_VALUES = 512;
    private static final int LINE_MAX = 240;
    private static final Pattern MULTI_DIGIT = Pattern.compile("\\d{2,}");
    private static final Pattern NUMBER_WITH_UNIT = Pattern.compile("(\\d{2,})([A-Za-z%]*)");

    private final Map<String, Kind> kinds = new HashMap<>();

    static String key(String tag, String firstLine) {
        String shape = MULTI_DIGIT.matcher(firstLine).replaceAll("#");
        return tag + "|" + (shape.length() > 120 ? shape.substring(0, 120) : shape);
    }

    synchronized String offer(String tag, String firstLine, long now) {
        String line = firstLine.length() > LINE_MAX ? firstLine.substring(0, LINE_MAX) : firstLine;
        String key = key(tag, line);
        Kind kind = kinds.get(key);
        if (kind != null && now - kind.savedAt < GAP_MS) {
            kind.skip(line);
            return null;
        }
        String note = kind == null ? "" : kind.note();
        if (kind == null && kinds.size() >= MAX_KINDS) {
            kinds.clear();
        }
        kinds.put(key, new Kind(now));
        return note;
    }

    private static final class Kind {
        final long savedAt;
        int skipped;
        long[] values = new long[8];
        int count;
        String unit = "";

        Kind(long savedAt) {
            this.savedAt = savedAt;
        }

        void skip(String firstLine) {
            skipped++;
            Matcher m = NUMBER_WITH_UNIT.matcher(firstLine);
            String digits = null;
            String suffix = null;
            while (m.find()) {
                digits = m.group(1);
                suffix = m.group(2);
            }
            if (digits == null || count >= MAX_VALUES || digits.length() > 18) {
                return;
            }
            if (count == values.length) {
                values = Arrays.copyOf(values, values.length * 2);
            }
            values[count++] = Long.parseLong(digits);
            unit = suffix;
        }

        String note() {
            if (skipped == 0) {
                return "";
            }
            StringBuilder s = new StringBuilder("    (").append(skipped)
                    .append(skipped == 1 ? " similar message in the minute before this one was not saved"
                            : " similar messages in the minute before this one were not saved");
            if (count > 0) {
                long[] sorted = Arrays.copyOf(values, count);
                Arrays.sort(sorted);
                s.append("; median ").append(sorted[(count - 1) / 2]).append(unit)
                        .append(", max ").append(sorted[count - 1]).append(unit);
            }
            return s.append(")\n").toString();
        }
    }
}
