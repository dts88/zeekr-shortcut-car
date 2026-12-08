/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class LogcatNoise {

    static final Set<String> TAGS = new HashSet<>(Arrays.asList(
            "falco_32",
            "CCodecConfig", "CCodec", "CCodecBufferChannel", "Codec2Client",
            "ReflectedParamUpdater", "ColorUtils", "MediaCodecList"));

    static final String[] TAG_PREFIXES = {"AdaptL_"};

    public static final int MAX_LINE_CHARS = 400;

    private LogcatNoise() {
    }

    public static boolean isNoise(String line) {
        String tag = tagOf(line);
        if (tag == null) {
            return false;
        }
        if (TAGS.contains(tag)) {
            return true;
        }
        for (String prefix : TAG_PREFIXES) {
            if (tag.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public static String clip(String line) {
        if (line == null || line.length() <= MAX_LINE_CHARS) {
            return line;
        }
        return line.substring(0, MAX_LINE_CHARS) + " ... (" + line.length() + " chars)";
    }

    static String tagOf(String line) {
        if (line == null) {
            return null;
        }
        int slash = line.indexOf('/');
        if (slash < 0) {
            return null;
        }
        int paren = line.indexOf('(', slash);
        int colon = line.indexOf(':', slash);
        int end = paren >= 0 && (colon < 0 || paren < colon) ? paren : colon;
        if (end < 0) {
            return null;
        }
        return line.substring(slash + 1, end).trim();
    }
}
