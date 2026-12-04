/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.alarm.ntfy.NtfyChannel;
import com.kooo.evcam.alarm.ntfy.NtfyRequest;
import com.kooo.evcam.alarm.ntfy.NtfyRisk;

public final class AlertStore {

    public static final String FILE = "sentry_alerts";

    public static final String SERVICE_NTFY = "ntfy";
    public static final String SERVICE_TELEGRAM = "telegram";

    private static final String KEY_ON = "on";
    private static final String KEY_SERVICE = "service";
    private static final String KEY_PICTURE = "picture";
    private static final String KEY_NTFY_TOPIC = "ntfy_topic";
    private static final String KEY_NTFY_SERVER = "ntfy_server";
    private static final String KEY_NTFY_RISK = "ntfy_risk";
    private static final String KEY_TOPIC_ROUND = "topic_round";
    private static final String KEY_LAST_AT = "last_at";
    private static final String KEY_LAST_OK = "last_ok";
    private static final String KEY_LAST_KIND = "last_kind";
    private static final String KEY_LAST_CODE = "last_code";

    private final SharedPreferences prefs;

    public AlertStore(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static AlertStore of(Context context) {
        return new AlertStore(context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    public boolean isOn() {
        return prefs.getBoolean(KEY_ON, false);
    }

    public String service() {
        return SERVICE_NTFY;
    }

    public void turnOnNtfy() {
        prefs.edit().putBoolean(KEY_ON, true).putString(KEY_SERVICE, SERVICE_NTFY).apply();
    }

    public void turnOff() {
        prefs.edit().putBoolean(KEY_ON, false).apply();
    }

    public boolean picture() {
        return prefs.getBoolean(KEY_PICTURE, true);
    }

    public void setPicture(boolean on) {
        prefs.edit().putBoolean(KEY_PICTURE, on).apply();
    }

    public boolean ready() {
        return isOn() && channel().ready();
    }

    public String topic() {
        return prefs.getString(KEY_NTFY_TOPIC, "");
    }

    public String server() {
        return prefs.getString(KEY_NTFY_SERVER, "");
    }

    public boolean setServer(String normalized) {
        String value = NtfyRequest.normalizeServer(normalized);
        if (value.isEmpty()) {
            return false;
        }
        String stored = NtfyRequest.DEFAULT_SERVER.equals(value) ? "" : value;
        if (stored.equals(server())) {
            return false;
        }
        prefs.edit().putString(KEY_NTFY_SERVER, stored).apply();
        return true;
    }

    public boolean ntfyAccepted() {
        return NtfyRequest.looksLikeTopic(topic()) && NtfyRisk.accepted(topic(), prefs.getString(KEY_NTFY_RISK, ""));
    }

    public String newTopic(long now, long installedAt, String buildSalt) {
        int round = prefs.getInt(KEY_TOPIC_ROUND, 0) + 1;
        String topic = NtfyRequest.generateTopic(now, installedAt, round, buildSalt);
        prefs.edit().putInt(KEY_TOPIC_ROUND, round).putString(KEY_NTFY_TOPIC, topic)
                .putString(KEY_NTFY_RISK, NtfyRisk.ackFor(topic)).apply();
        return topic;
    }

    public String topicTail() {
        String topic = topic();
        return topic.length() < 4 ? "" : topic.substring(topic.length() - 4);
    }

    public AlertChannel channel() {
        return new NtfyChannel(server(), topic(), prefs.getString(KEY_NTFY_RISK, ""));
    }

    public void noteResult(long atMs, AlertChannel.Result result) {
        prefs.edit().putLong(KEY_LAST_AT, atMs).putBoolean(KEY_LAST_OK, result.ok)
                .putString(KEY_LAST_KIND, result.kind.name()).putInt(KEY_LAST_CODE, result.httpCode).apply();
    }

    public long lastAt() {
        return prefs.getLong(KEY_LAST_AT, 0L);
    }

    public boolean lastOk() {
        return prefs.getBoolean(KEY_LAST_OK, true);
    }

    public AlertChannel.Kind lastKind() {
        try {
            return AlertChannel.Kind.valueOf(prefs.getString(KEY_LAST_KIND, AlertChannel.Kind.OK.name()));
        } catch (IllegalArgumentException e) {
            return AlertChannel.Kind.NETWORK;
        }
    }

    public int lastCode() {
        return prefs.getInt(KEY_LAST_CODE, 0);
    }
}
