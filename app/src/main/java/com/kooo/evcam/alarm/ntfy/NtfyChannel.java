/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.ntfy;

import com.kooo.evcam.alarm.AlertChannel;

public final class NtfyChannel implements AlertChannel {

    private final String server;
    private final String topic;
    private final String riskAck;

    public NtfyChannel(String server, String topic, String riskAck) {
        this.server = server == null ? "" : server.trim();
        this.topic = topic == null ? "" : topic.trim();
        this.riskAck = riskAck == null ? "" : riskAck.trim();
    }

    @Override
    public String name() {
        return "ntfy";
    }

    @Override
    public boolean ready() {
        return blockedReason() == Kind.OK;
    }

    @Override
    public Kind blockedReason() {
        if (!NtfyRequest.looksLikeTopic(topic) || NtfyRequest.server(server).isEmpty()) {
            return Kind.NOT_CONFIGURED;
        }
        if (!NtfyRisk.accepted(topic, riskAck)) {
            return Kind.NOT_ACKNOWLEDGED;
        }
        return Kind.OK;
    }

    @Override
    public Result sendPhoto(String title, String caption, byte[] jpeg) {
        Kind blocked = blockedReason();
        if (blocked != Kind.OK) {
            return Result.fail(blocked, 0, blocked.name());
        }
        return NtfySender.sendPhoto(server, topic, title, caption, jpeg);
    }

    @Override
    public Result sendText(String title, String text) {
        Kind blocked = blockedReason();
        if (blocked != Kind.OK) {
            return Result.fail(blocked, 0, blocked.name());
        }
        return NtfySender.sendText(server, topic, title, text);
    }
}
