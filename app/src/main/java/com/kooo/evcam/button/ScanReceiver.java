/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ScanReceiver extends BroadcastReceiver {

    static final String ACTION = "com.kooo.evcam.button.SCAN_RESULT";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) {
            return;
        }
        SmartButtons.install(context);
        SmartButtons buttons = SmartButtons.get();
        if (buttons != null) {
            buttons.onScanIntent(intent);
        }
    }
}
