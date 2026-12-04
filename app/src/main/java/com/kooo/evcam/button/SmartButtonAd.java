/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class SmartButtonAd {

    public static final int SINGLE = 1;
    public static final int DOUBLE = 2;
    public static final int LONG = 3;
    public static final int RELEASE = 4;
    public static final int CLOCKWISE = 5;
    public static final int ANTICLOCKWISE = 6;

    static final int COUNTER_IGNORED = 0xFE;
    static final long SAME_PRESS_MS = 1_500L;
    static final long SAME_LONG_MS = 5_000L;

    private static final String[] VERSION_PREFIXES = {"zk_knob_v_", "zk_v_"};
    private static final String[] SERIAL_PREFIXES = {"CSB10Z1A", "CCK10Z1A"};
    private static final String PSN_PREFIX = "psn=";

    private SmartButtonAd() {
    }

    public static final class Advert {
        public final int counter;
        public final int gesture;
        public final int steps;
        public final int battery;
        public final String version;

        Advert(int counter, int gesture, int steps, int battery, String version) {
            this.counter = counter;
            this.gesture = gesture;
            this.steps = steps;
            this.battery = battery;
            this.version = version;
        }
    }

    public static Advert parse(byte[] raw, Accessory kind) {
        if (raw == null || raw.length < 12 || kind == null) {
            return null;
        }
        int type = raw[4] & 0xFF;
        if ((type != 0x02 && type != 0x03) || (raw[5] & 0xFF) != 0xFF) {
            return null;
        }
        int battery = raw[8] & 0xFF;
        String version = String.format(Locale.US, "%d.%d.%d", raw[9] & 0xFF, raw[10] & 0xFF, raw[11] & 0xFF);
        int gesture = kind == Accessory.KNOB ? gestureOfCode(raw[7] & 0xFF) : gestureOfAdvert(raw[7] & 0xFF);
        int steps = turnTS(gesture, raw.length > 12 ? raw[12] & 0xFF : 0);
        return new Advert(raw[6] & 0xFF, gesture, steps,
                battery > 0 && battery <= 100 && battery % 25 == 0 ? battery : -1, version);
    }

    static int gestureOfAdvert(int value) {
        switch (value) {
            case 0x00:
                return SINGLE;
            case 0x02:
                return DOUBLE;
            case 0x01:
                return LONG;
            default:
                return 0;
        }
    }

    static int gestureOfCode(int code) {
        return code >= '1' && code <= '6' ? code - '0' : 0;
    }

    static int turnTS(int gesture, int count) {
        return Accessory.isTurn(gesture) && count > 0 ? count : 1;
    }

    static boolean isNew(int counter, int last) {
        return counter != COUNTER_IGNORED && counter != last;
    }

    static boolean samePress(int lastGesture, boolean lastViaNotification, long lastAt,
                             int gesture, boolean viaNotification, long now) {
        return lastGesture == gesture && lastViaNotification != viaNotification
                && now - lastAt < (gesture == LONG ? SAME_LONG_MS : SAME_PRESS_MS);
    }

    public static final class Reply {
        public final String version;
        public final String serial;
        public final int gesture;
        public final int steps;

        Reply(String version, String serial, int gesture, int steps) {
            this.version = version;
            this.serial = serial;
            this.gesture = gesture;
            this.steps = steps;
        }
    }

    static Reply parseNotification(byte[] value) {
        if (value == null || value.length == 0) {
            return new Reply(null, null, 0, 1);
        }
        String text = new String(value, StandardCharsets.US_ASCII).trim();
        for (String prefix : VERSION_PREFIXES) {
            if (text.startsWith(prefix)) {
                return new Reply(text.substring(prefix.length()).replace('_', '.'), null, 0, 1);
            }
        }
        if (text.startsWith(PSN_PREFIX)) {
            return new Reply(null, text.substring(PSN_PREFIX.length()), 0, 1);
        }
        for (String prefix : SERIAL_PREFIXES) {
            if (text.startsWith(prefix)) {
                return new Reply(null, text, 0, 1);
            }
        }
        int gesture = gestureOfCode(value[0] & 0xFF);
        return new Reply(null, null, gesture, turnTS(gesture, value.length > 1 ? value[1] : 0));
    }

    static byte[] askVersion() {
        return query(0x01);
    }

    static byte[] askSerial() {
        return query(0x03);
    }

    static byte[] lightTS(boolean steady) {
        return frame(0x01, steady ? 0x03 : 0x00);
    }

    static byte[] awakeTS(boolean on) {
        return frame(0x07, on ? 0x00 : 0x0F);
    }

    static byte[] tintTS(int rgb) {
        return sum(new byte[] {(byte) 0xA5, (byte) 0xA5, 0x05, 0x09, 0x00,
                (byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb, 0});
    }

    static byte[] follow(boolean on) {
        return frame(0x06, on ? 0x01 : 0x00);
    }

    private static byte[] query(int what) {
        return frame(0x03, what);
    }

    private static byte[] frame(int type, int what) {
        return sum(new byte[] {(byte) 0xA5, (byte) 0xA5, (byte) type, 0x06, (byte) what, 0});
    }

    private static byte[] sum(byte[] out) {
        int sum = 0;
        for (int i = 0; i < out.length - 1; i++) {
            sum += out[i] & 0xFF;
        }
        out[out.length - 1] = (byte) sum;
        return out;
    }

    static String hex(byte[] value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : value) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(String.format(Locale.US, "%02X", b & 0xFF));
        }
        return sb.toString();
    }

    public static String shortId(String address) {
        if (address == null) {
            return "";
        }
        return address.length() > 5 ? address.substring(address.length() - 5) : address;
    }
}
