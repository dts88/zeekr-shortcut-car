/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class SharedSegmentName {

    public static final long SHARE_MS = 10_000L;

    public static final String PATTERN = "yyyyMMdd_HHmmss";

    public static SimpleDateFormat fileTime() {
        return new SimpleDateFormat(PATTERN, Locale.US);
    }

    public static String asciiDigits(String name) {
        if (name == null) {
            return null;
        }
        StringBuilder out = null;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c < '0' || c > '9') && Character.isDigit(c)) {
                if (out == null) {
                    out = new StringBuilder(name);
                }
                out.setCharAt(i, (char) ('0' + Character.digit(c, 10)));
            }
        }
        return out == null ? name : out.toString();
    }

    public static Date parseTime(String stamp) throws ParseException {
        return fileTime().parse(asciiDigits(stamp));
    }

    public static final class Name {
        public final String text;
        public final boolean fresh;
        public final int count;

        Name(String text, boolean fresh, int count) {
            this.text = text;
            this.fresh = fresh;
            this.count = count;
        }
    }

    private String text;
    private long mintedAtMs;
    private int count;

    public synchronized Name next(long nowMs, long wallMs) {
        if (text != null && nowMs - mintedAtMs < SHARE_MS) {
            return new Name(text, false, count);
        }
        text = fileTime().format(new Date(wallMs));
        mintedAtMs = nowMs;
        count++;
        return new Name(text, true, count);
    }

    public synchronized int count() {
        return count;
    }

    public synchronized void reset() {
        text = null;
        mintedAtMs = 0L;
        count = 0;
    }
}
