/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm;

import com.kooo.evcam.alarm.ntfy.NtfyChannel;
import com.kooo.evcam.alarm.ntfy.NtfyRisk;
import com.kooo.evcam.alarm.policy.AlertPolicy;

public interface AlertChannel {

    enum Kind {
        OK,
        NOT_CONFIGURED,
        NOT_ACKNOWLEDGED,
        REJECTED,
        NOT_FOUND,
        TOO_LARGE,
        RATE_LIMITED,
        REFUSED,
        TIMEOUT,
        NETWORK
    }

    final class Result {
        public final boolean ok;
        public final Kind kind;
        public final int httpCode;
        public final String detail;

        private Result(boolean ok, Kind kind, int httpCode, String detail) {
            this.ok = ok;
            this.kind = kind == null ? Kind.NETWORK : kind;
            this.httpCode = httpCode;
            this.detail = detail == null ? "" : detail;
        }

        public static Result ok() {
            return new Result(true, Kind.OK, 200, "");
        }

        public static Result fail(Kind kind, int httpCode, String detail) {
            return new Result(false, kind, httpCode, detail);
        }
    }

    String name();

    boolean ready();

    Kind blockedReason();

    Result sendPhoto(String title, String caption, byte[] jpeg);

    Result sendText(String title, String text);
}
