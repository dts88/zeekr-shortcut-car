/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screens;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.View;

import org.robolectric.Shadows;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public final class Shots {

    public static final String DAY = "zh-rCN-w1600dp-h848dp-land-notnight-xhdpi";
    public static final String NIGHT = "zh-rCN-w1600dp-h848dp-land-night-xhdpi";
    public static final String DAY_EN = "en-w1600dp-h848dp-land-notnight-xhdpi";
    public static final String DAY_RTL = "iw-w1600dp-h848dp-land-notnight-xhdpi";
    public static final String DAY_AR = "ar-w1600dp-h848dp-land-notnight-xhdpi";

    private static final File FOLDER = new File("build/outputs/screenshots");

    private Shots() {
    }

    public static void stillFrames(Activity activity) {
        Settings.Global.putFloat(activity.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
    }

    public static void settle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    public static File save(Activity activity, String name) {
        settle();
        View root = activity.getWindow().getDecorView();
        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int width = metrics.widthPixels;
        int height = metrics.heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);
        settle();
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        try {
            return save(bitmap, name);
        } finally {
            bitmap.recycle();
        }
    }

    public static File save(Dialog dialog, String name) {
        settle();
        View root = dialog.getWindow().getDecorView();
        int width = root.getWidth();
        int height = root.getHeight();
        if (width <= 0 || height <= 0) {
            throw new IllegalStateException("对话框还没排好：" + width + " × " + height);
        }
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        try {
            return save(bitmap, name);
        } finally {
            bitmap.recycle();
        }
    }

    public static File save(Bitmap bitmap, String name) {
        File out = new File(FOLDER, name + ".png");
        //noinspection ResultOfMethodCallIgnored
        FOLDER.mkdirs();
        try (FileOutputStream stream = new FileOutputStream(out)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } catch (IOException e) {
            throw new IllegalStateException("无法写入截图 " + out, e);
        }
        return out;
    }
}
