/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;

import com.kooo.evcam.R;

import java.io.FileNotFoundException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

public final class FailureReason {

    private static final int MAX_DEPTH = 8;

    private FailureReason() {
    }

    public static String of(Context context, Throwable error) {
        int res = resOf(error);
        return res == 0 ? null : context.getString(res);
    }

    static int resOf(Throwable error) {
        Throwable t = error;
        for (int depth = 0; t != null && depth < MAX_DEPTH; depth++, t = t.getCause()) {
            String message = t.getMessage();
            if (t instanceof SocketTimeoutException) {
                return R.string.reason_timeout;
            }
            if (t instanceof UnknownHostException || t instanceof ConnectException
                    || t instanceof NoRouteToHostException
                    || (message != null && message.contains("ENETUNREACH"))) {
                return R.string.reason_no_network;
            }
            if (message != null && message.contains("ENOSPC")) {
                return R.string.reason_no_space;
            }
            if (t instanceof FileNotFoundException && (message == null || message.contains("ENOENT"))) {
                return R.string.reason_file_not_found;
            }
        }
        return 0;
    }
}
