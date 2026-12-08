/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.ntfy;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.regex.Pattern;

public final class NtfyRequest {

    public static final String DEFAULT_SERVER = "https://ntfy.sh";

    public static final String TAGS = "car,warning";

    public static final int PRIORITY = 4;

    private static final String ALPHABET =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private static final int MAX_TOPIC_LENGTH = 64;

    private static final String PREFIX = "zeekrsc_";

    private static final int SUFFIX_LENGTH = 40;

    private static final int SEED_RANDOM_BYTES = 16;

    private static final int MIN_GENERATED_LENGTH = 32;

    private static final Pattern HOST = Pattern.compile(
            "[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)*(?::[0-9]{1,5})?");

    private static final SecureRandom RANDOM = new SecureRandom();

    private NtfyRequest() {
    }

    public static String generateTopic(long nowMillis, long installMillis, int round, String buildSalt) {
        StringBuilder seed = new StringBuilder(64);
        seed.append(nowMillis).append('|').append(installMillis).append('|').append(round)
                .append('|').append(buildSalt == null ? "" : buildSalt).append('|');
        byte[] random = new byte[SEED_RANDOM_BYTES];
        RANDOM.nextBytes(random);
        seed.append(hex(random));
        return PREFIX + tail(sha256(seed.toString()));
    }

    private static String tail(byte[] digest) {
        StringBuilder out = new StringBuilder(SUFFIX_LENGTH);
        long acc = 0;
        int bits = 0;
        int at = 0;
        byte[] block = digest;
        while (out.length() < SUFFIX_LENGTH) {
            while (bits < 6) {
                if (at >= block.length) {
                    block = sha256(block);
                    at = 0;
                }
                acc = (acc << 8) | (block[at++] & 0xFFL);
                bits += 8;
            }
            int six = (int) ((acc >>> (bits - 6)) & 0x3FL);
            bits -= 6;
            if (six < ALPHABET.length()) {
                out.append(ALPHABET.charAt(six));
            }
        }
        return out.toString();
    }

    private static byte[] sha256(String text) {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            out.append(Character.forDigit((b >> 4) & 0xF, 16));
            out.append(Character.forDigit(b & 0xF, 16));
        }
        return out.toString();
    }

    public static boolean looksLikeTopic(String topic) {
        if (topic == null) {
            return false;
        }
        String value = topic.trim();
        if (value.length() < MIN_GENERATED_LENGTH || value.length() > MAX_TOPIC_LENGTH) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (ALPHABET.indexOf(value.charAt(i)) < 0 && value.charAt(i) != '_' && value.charAt(i) != '-') {
                return false;
            }
        }
        return true;
    }

    public static String normalizeServer(String server) {
        if (server == null) {
            return "";
        }
        String value = server.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("https://")) {
            value = value.substring("https://".length());
        } else if (lower.contains("://")) {
            return "";
        }
        if (value.isEmpty() || !HOST.matcher(value).matches()) {
            return "";
        }
        int colon = value.indexOf(':');
        if (colon >= 0) {
            int port = Integer.parseInt(value.substring(colon + 1));
            if (port < 1 || port > 65535) {
                return "";
            }
        }
        return "https://" + value.toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean wrongScheme(String server) {
        if (server == null) {
            return false;
        }
        String lower = server.trim().toLowerCase(java.util.Locale.ROOT);
        return lower.contains("://") && !lower.startsWith("https://");
    }

    public static String server(String stored) {
        if (stored == null || stored.trim().isEmpty()) {
            return DEFAULT_SERVER;
        }
        return normalizeServer(stored);
    }

    public static String host(String stored) {
        String base = server(stored);
        return base.isEmpty() ? "" : base.substring("https://".length());
    }

    public static String deepLink(String server, String topic, String display) {
        String host = host(server);
        if (host.isEmpty() || !looksLikeTopic(topic)) {
            return "";
        }
        StringBuilder out = new StringBuilder("ntfy://").append(host).append('/').append(topic.trim());
        if (display != null && !display.trim().isEmpty()) {
            out.append("?display=").append(encode(display.trim()));
        }
        return out.toString();
    }

    public static String textUrl(String server, String topic, String title) {
        String base = topicUrl(server, topic);
        if (base.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(base).append('?');
        appendCommon(out, title);
        return out.toString();
    }

    public static String photoUrl(String server, String topic, String title, String caption,
                                  String filename) {
        String base = topicUrl(server, topic);
        if (base.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(base).append('?');
        out.append("message=").append(encode(caption == null ? "" : caption)).append('&');
        if (filename != null && !filename.isEmpty()) {
            out.append("filename=").append(encode(filename)).append('&');
        }
        appendCommon(out, title);
        return out.toString();
    }

    private static String topicUrl(String server, String topic) {
        String base = server(server);
        if (base.isEmpty() || !looksLikeTopic(topic)) {
            return "";
        }
        return base + "/" + topic.trim();
    }

    private static void appendCommon(StringBuilder out, String title) {
        if (title != null && !title.isEmpty()) {
            out.append("title=").append(encode(title)).append('&');
        }
        out.append("priority=").append(PRIORITY).append("&tags=").append(encode(TAGS));
    }

    static String encode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            return value;
        }
    }
}
