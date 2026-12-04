/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

public final class DeviceLabel {

    public static final int MAX = 20;
    static final int MARKS = 2;
    static final int READ_LIMIT = 512;

    private DeviceLabel() {
    }

    public static String clean(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        int end = Math.min(raw.length(), READ_LIMIT);
        StringBuilder out = new StringBuilder(MAX * 2);
        int kept = 0;
        int marks = 0;
        boolean space = false;
        for (int i = 0; i < end && kept < MAX; ) {
            int cp = raw.codePointAt(i);
            int width = Character.charCount(cp);
            if (i + width > end) {
                break;
            }
            i += width;
            int type = Character.getType(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                space = kept > 0;
                continue;
            }
            switch (type) {
                case Character.CONTROL:
                case Character.FORMAT:
                case Character.SURROGATE:
                case Character.PRIVATE_USE:
                case Character.UNASSIGNED:
                    continue;
                case Character.NON_SPACING_MARK:
                case Character.ENCLOSING_MARK:
                case Character.COMBINING_SPACING_MARK:
                    if (kept == 0 || space || marks >= MARKS) {
                        continue;
                    }
                    marks++;
                    break;
                default:
                    if (space) {
                        if (kept + 1 >= MAX) {
                            return out.toString();
                        }
                        out.append(' ');
                        kept++;
                        space = false;
                    }
                    marks = 0;
                    break;
            }
            out.appendCodePoint(cp);
            kept++;
        }
        return out.toString();
    }
}
