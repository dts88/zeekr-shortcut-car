/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class HttpCall {

    public static final int CONNECT_TIMEOUT_MS = 15_000;
    public static final int READ_TIMEOUT_MS = 30_000;

    public static final int MAX_BODY_BYTES = 4 * 1024 * 1024;

    private HttpCall() {
    }

    public static Request request(String method, String url) {
        return new Request(method, url);
    }

    public static final class Request {

        private final String method;
        private final String url;
        private final Map<String, String> headers = new LinkedHashMap<>();
        private byte[] body;
        private boolean fixedLength = true;
        private boolean followRedirects = true;
        private boolean useCaches = true;

        private Request(String method, String url) {
            this.method = method;
            this.url = url;
        }

        public Request header(String name, String value) {
            headers.put(name, value);
            return this;
        }

        public Request body(byte[] bytes) {
            this.body = bytes;
            this.fixedLength = true;
            return this;
        }

        public Request bufferedBody(byte[] bytes) {
            this.body = bytes;
            this.fixedLength = false;
            return this;
        }

        public Request noRedirects() {
            this.followRedirects = false;
            return this;
        }

        public Request noCaches() {
            this.useCaches = false;
            return this;
        }

        public Reply send() throws IOException {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setRequestMethod(method);
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setInstanceFollowRedirects(followRedirects);
                connection.setUseCaches(useCaches);
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    connection.setRequestProperty(header.getKey(), header.getValue());
                }
                if (body != null) {
                    connection.setDoOutput(true);
                    if (fixedLength) {
                        connection.setFixedLengthStreamingMode(body.length);
                    }
                    try (OutputStream out = connection.getOutputStream()) {
                        out.write(body);
                    }
                }
                int code = connection.getResponseCode();
                return new Reply(code, bodyOf(code, connection));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
    }

    public static final class Reply {

        public final int code;
        public final String body;

        Reply(int code, String body) {
            this.code = code;
            this.body = body == null ? "" : body;
        }

        public boolean ok() {
            return code == HttpURLConnection.HTTP_OK;
        }
    }

    static String bodyOf(int code, HttpURLConnection connection) throws IOException {
        boolean error = code >= 400;
        try {
            return read(error ? connection.getErrorStream() : connection.getInputStream());
        } catch (IOException first) {
            InputStream other;
            try {
                other = error ? connection.getInputStream() : connection.getErrorStream();
            } catch (IOException ignored) {
                other = null;
            }
            if (other == null) {
                throw first;
            }
            return read(other);
        }
    }

    static String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (InputStream input = stream) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            while ((read = input.read(chunk)) > 0) {
                out.write(chunk, 0, read);
                if (out.size() >= MAX_BODY_BYTES) {
                    break;
                }
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
