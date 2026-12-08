/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.blackbox;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import com.kooo.evcam.AppLog;

public final class VolumeEvents {

    private static final String TAG = "VolumeEvents";

    private static boolean registered;

    private VolumeEvents() {
    }

    public static synchronized void register(Context context) {
        if (registered || context == null) {
            return;
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_MEDIA_MOUNTED);
        filter.addAction(Intent.ACTION_MEDIA_CHECKING);
        filter.addAction(Intent.ACTION_MEDIA_EJECT);
        filter.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        filter.addAction(Intent.ACTION_MEDIA_BAD_REMOVAL);
        filter.addAction(Intent.ACTION_MEDIA_REMOVED);
        filter.addAction(Intent.ACTION_MEDIA_UNMOUNTABLE);
        filter.addAction(Intent.ACTION_MEDIA_NOFS);
        filter.addDataScheme("file");
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String path = intent.getData() != null ? intent.getData().getPath() : "?";
                BlackBox.noteImportant("U 盘事件：" + BlackBox.shortAction(intent.getAction()) + " " + path);
                com.kooo.evcam.storage.StorageState.refresh(ctx, "media-event");
            }
        };
        try {
            Context app = context.getApplicationContext();
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            registered = true;
        } catch (RuntimeException e) {
            AppLog.w(TAG, "register failed: " + e);
        }
    }
}
