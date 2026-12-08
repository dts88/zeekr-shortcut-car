/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 wysie - https://github.com/wysie
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class GithubReleases {

    public static final class Failure extends IOException {
        public final int messageRes;
        public final Object[] args;

        Failure(String english, int messageRes, Object... args) {
            super(english);
            this.messageRes = messageRes;
            this.args = args;
        }

        Failure because(Throwable cause) {
            initCause(cause);
            return this;
        }
    }

    private static final String TAG = "GithubReleases";

    private static final String OWNER = "dts88";
    private static final String REPO = "zeekr-shortcut-car";
    private static final String LIST_URL =
            "https://api.github.com/repos/" + OWNER + "/" + REPO + "/releases?per_page=20";

    private static final String USER_AGENT = "ZeekrShortcut-UpdateCheck";

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 20000;

    private static final int MAX_JSON_BYTES = 2 * 1024 * 1024;

    private static final long MAX_APK_BYTES = 200L * 1024 * 1024;

    private static final int MAX_REDIRECTS = 5;

    private GithubReleases() {
    }

    public static final class Release {
        public final String tagName;
        public final String apkName;
        public final String apkUrl;
        public final long apkBytes;
        public final String apkDigest;
        public final String pageUrl;
        public final String body;
        public final String notes;

        Release(String tagName, String apkName, String apkUrl, long apkBytes, String apkDigest, String pageUrl,
                String body, String notes) {
            this.tagName = tagName;
            this.apkName = apkName;
            this.apkUrl = apkUrl;
            this.apkBytes = apkBytes;
            this.apkDigest = apkDigest;
            this.pageUrl = pageUrl;
            this.body = body;
            this.notes = notes;
        }

        Release withNotes(String notes) {
            return new Release(tagName, apkName, apkUrl, apkBytes, apkDigest, pageUrl, body, notes);
        }
    }

    public interface ProgressListener {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    public static Release fetchLatest(boolean includeBeta, boolean includeAlpha, String currentVersion)
            throws IOException {
        String body = getText(LIST_URL);
        Release best = null;
        List<Release> newer = new ArrayList<>();
        try {
            JSONArray releases = new JSONArray(body);
            for (int i = 0; i < releases.length(); i++) {
                JSONObject release = releases.optJSONObject(i);
                if (release == null || release.optBoolean("draft", false)) {
                    continue;
                }
                Release candidate = toRelease(release);
                if (candidate == null) {
                    continue;
                }
                boolean eligible = !includeBeta ? VersionName.isRelease(candidate.tagName)
                        : includeAlpha ? VersionName.isAlphaBetaOrRelease(candidate.tagName)
                        : VersionName.isBetaOrRelease(candidate.tagName);
                if (!eligible) {
                    continue;
                }
                if (best == null || VersionName.compare(candidate.tagName, best.tagName) > 0) {
                    best = candidate;
                }
                if (currentVersion == null
                        || VersionName.isNewer(candidate.tagName, currentVersion)) {
                    newer.add(candidate);
                }
            }
        } catch (org.json.JSONException e) {
            throw new Failure("Unreadable GitHub response: " + e.getMessage(),
                    R.string.upd_err_bad_response).because(e);
        }
        if (best == null) {
            return null;
        }
        Collections.sort(newer, (a, b) -> VersionName.compare(b.tagName, a.tagName));
        List<ReleaseNotes.Entry> entries = new ArrayList<>();
        for (Release release : newer) {
            entries.add(new ReleaseNotes.Entry(release.tagName, release.body));
        }
        return best.withNotes(ReleaseNotes.combine(entries));
    }

    private static Release toRelease(JSONObject release) {
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) {
            return null;
        }
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) {
                continue;
            }
            String name = asset.optString("name", "");
            String url = asset.optString("browser_download_url", "");
            if (name.toLowerCase(java.util.Locale.US).endsWith(".apk") && !url.isEmpty()) {
                return new Release(
                        release.optString("tag_name", ""),
                        name,
                        url,
                        asset.optLong("size", 0),
                        asset.optString("digest", ""),
                        release.optString("html_url", ""),
                        release.optString("body", ""),
                        "");
            }
        }
        return null;
    }

    public static void download(Release release, File target, ProgressListener listener)
            throws IOException {
        String expected;
        try {
            expected = DownloadIntegrity.expected(release.apkDigest);
        } catch (IOException e) {
            throw new Failure(e.getMessage(), R.string.upd_err_integrity).because(e);
        }
        MessageDigest hash = DownloadIntegrity.sha256();
        HttpURLConnection connection = open(release.apkUrl);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new Failure("Download failed: HTTP " + code, R.string.upd_err_http, code);
            }
            long total = connection.getContentLengthLong();
            if (total > MAX_APK_BYTES) {
                throw new Failure("File too large (" + total + " bytes), aborted",
                        R.string.upd_err_too_large, total / (1024 * 1024));
            }

            File parent = target.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new Failure("Cannot create download folder: " + parent, R.string.upd_err_no_dir);
            }

            byte[] buffer = new byte[64 * 1024];
            long done = 0;
            try (InputStream in = new BufferedInputStream(connection.getInputStream());
                 OutputStream out = new FileOutputStream(target)) {
                int n;
                while ((n = in.read(buffer)) != -1) {
                    out.write(buffer, 0, n);
                    hash.update(buffer, 0, n);
                    done += n;
                    if (done > MAX_APK_BYTES) {
                        throw new Failure("Download exceeded the size limit, aborted",
                                R.string.upd_err_over_limit);
                    }
                    if (listener != null) {
                        listener.onProgress(done, total);
                    }
                }
            }
            if (total > 0 && done != total) {
                throw new Failure("Only received " + done + "/" + total + " bytes",
                        R.string.upd_err_truncated, done, total);
            }
            try {
                DownloadIntegrity.verify(expected, hash.digest(), release.apkBytes, done);
            } catch (IOException e) {
                throw new Failure(e.getMessage(), R.string.upd_err_integrity).because(e);
            }
            AppLog.d(TAG, "已下载 " + release.apkName + "（" + done + " 字节）");
        } catch (IOException e) {
            if (target.exists() && !target.delete()) {
                AppLog.w(TAG, "残留的下载文件删不掉: " + target);
            }
            throw e;
        } finally {
            connection.disconnect();
        }
    }

    private static String getText(String url) throws IOException {
        HttpURLConnection connection = open(url);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new Failure("GitHub returned HTTP " + code, R.string.upd_err_http, code);
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[16 * 1024];
            try (InputStream in = new BufferedInputStream(connection.getInputStream())) {
                int n;
                while ((n = in.read(chunk)) != -1) {
                    buffer.write(chunk, 0, n);
                    if (buffer.size() > MAX_JSON_BYTES) {
                        throw new Failure("Response exceeded the size limit, aborted",
                                R.string.upd_err_over_limit);
                    }
                }
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        URL next = DownloadIntegrity.https(url);
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            HttpURLConnection connection = (HttpURLConnection) next.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setInstanceFollowRedirects(false);
            try {
                if (!isRedirect(connection.getResponseCode())) {
                    return connection;
                }
                String location = connection.getHeaderField("Location");
                if (location == null) {
                    throw new IOException("Redirect without Location");
                }
                next = DownloadIntegrity.https(new URL(next, location).toString());
            } catch (IOException e) {
                connection.disconnect();
                throw e;
            }
            connection.disconnect();
        }
        throw new IOException("Too many update redirects");
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }
}
