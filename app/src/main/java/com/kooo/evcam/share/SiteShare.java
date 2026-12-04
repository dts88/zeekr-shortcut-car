/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.share;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class SiteShare {

    public static final String URL = "https://zeekr.autos/api/share";
    static final String USER_AGENT = "ZeekrShortcut";

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final int MAX_ANSWER_BYTES = 4 * 1024;
    private static final String PREFS = "share_site";
    private static final String KEY_CODES = "codes";

    public enum Outcome {
        SHARED,
        TOO_OFTEN,
        REFUSED,
        FAILED
    }

    public static final class Result {
        public final Outcome outcome;
        public final int count;

        public Result(Outcome outcome, int count) {
            this.outcome = outcome;
            this.count = count;
        }
    }

    private SiteShare() {
    }

    public static Result post(String code) {
        byte[] body = body(code).getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(URL).openConnection();
            connection.setRequestMethod("POST");
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return read(status, stream == null ? "" : text(stream));
        } catch (IOException | RuntimeException e) {
            return new Result(Outcome.FAILED, 0);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    static String body(String code) {
        if (code == null || !code.matches("[0-9A-Z]{1,64}")) {
            throw new IllegalArgumentException("not a share code");
        }
        return "{\"code\":\"" + code + "\"}";
    }

    static Result read(int status, String answer) {
        if (status == 429) {
            return new Result(Outcome.TOO_OFTEN, 0);
        }
        if (status == 400) {
            return new Result(Outcome.REFUSED, 0);
        }
        if (status != 200) {
            return new Result(Outcome.FAILED, 0);
        }
        try {
            JsonElement parsed = JsonParser.parseString(answer);
            if (parsed.isJsonObject()) {
                JsonObject o = parsed.getAsJsonObject();
                JsonElement count = o.get("count");
                if (count != null && count.isJsonPrimitive() && count.getAsJsonPrimitive().isNumber()) {
                    return new Result(Outcome.SHARED, Math.max(1, count.getAsInt()));
                }
            }
        } catch (RuntimeException e) {
        }
        return new Result(Outcome.FAILED, 0);
    }

    public static boolean sharedBefore(Context context, String code) {
        return prefs(context).getStringSet(KEY_CODES, Collections.emptySet()).contains(code);
    }

    public static void remember(Context context, String code) {
        SharedPreferences prefs = prefs(context);
        Set<String> codes = new HashSet<>(prefs.getStringSet(KEY_CODES, Collections.emptySet()));
        codes.add(code);
        prefs.edit().putStringSet(KEY_CODES, codes).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String text(InputStream stream) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        try (InputStream in = new BufferedInputStream(stream)) {
            int n;
            while ((n = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, n);
                if (buffer.size() > MAX_ANSWER_BYTES) {
                    throw new IOException("answer too large");
                }
            }
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
