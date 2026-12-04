/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.capture;

import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.zeekr.RawFrameDump;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class ScreenCapture {

    private static final String TAG = "ScreenCapture";

    private ScreenCapture() {
    }

    public static void take(Context context) {
        Context app = context.getApplicationContext();
        if (folder(app) == null) {
            Toast.makeText(app, R.string.msg_screenshot_no_drive, Toast.LENGTH_SHORT).show();
            return;
        }
        ScreenCaptureService session = ScreenCaptureService.current();
        if (session != null) {
            session.capture(0);
            return;
        }
        BlackBox.note("截屏：没有授权，弹系统的同意框");
        Intent intent = new Intent(app, ScreenCaptureConsentActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            app.startActivity(intent);
        } catch (RuntimeException e) {
            AppLog.w(TAG, "consent activity failed: " + e);
            failed(app);
        }
    }

    static File folder(Context app) {
        File photos = StorageHelper.getPhotoDir(app);
        return photos == null ? null : new File(photos, RawFrameDump.DIR_NAME);
    }

    static String fileName(Date when) {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(when) + "_screenshot.png";
    }

    static void failed(Context app) {
        Toast.makeText(app, app.getString(R.string.msg_car_action_unavailable,
                app.getString(R.string.floating_action_take_screenshot)), Toast.LENGTH_SHORT).show();
    }
}
