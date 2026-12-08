/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

import java.io.IOException;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class DownloadIntegrity {

    private static final String SHA256_PREFIX = "sha256:";

    private DownloadIntegrity() {
    }

    public static URL https(String value) throws IOException {
        URL url = new URL(value);
        if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null) {
            throw new IOException("Update URLs must use HTTPS without credentials");
        }
        return url;
    }

    static String expected(String digest) throws IOException {
        if (digest == null || !digest.matches(SHA256_PREFIX + "[0-9a-fA-F]{64}")) {
            throw new IOException("Missing or invalid GitHub SHA-256 digest");
        }
        return digest.substring(SHA256_PREFIX.length());
    }

    public static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static void verify(String expected, byte[] actual, long expectedSize, long actualSize) throws IOException {
        if (expectedSize <= 0 || actualSize != expectedSize) {
            throw new IOException("Downloaded file size does not match the listed size");
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : actual) {
            hex.append(Character.forDigit((b >>> 4) & 15, 16));
            hex.append(Character.forDigit(b & 15, 16));
        }
        if (!hex.toString().equalsIgnoreCase(expected)) {
            throw new IOException("Downloaded file SHA-256 does not match the listed digest");
        }
    }
}
