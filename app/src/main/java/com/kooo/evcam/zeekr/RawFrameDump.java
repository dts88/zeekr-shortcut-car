/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.graphics.Bitmap;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.profile.RecordSpecs;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

public final class RawFrameDump {

    private static final String TAG = "RawFrameDump";

    public static final String DIR_NAME = "raw";

    private RawFrameDump() {
    }

    public static void save(Context context, Bitmap frame, File photoDir, String timestamp,
                            String cameraId, String position) {
        if (context == null || frame == null || frame.isRecycled() || photoDir == null) {
            return;
        }
        File dir = new File(photoDir, DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            AppLog.w(TAG, "建不了原图目录: " + dir.getAbsolutePath());
            return;
        }

        String name = timestamp + "_"
                + com.kooo.evcam.camera.CameraSlots.suffixFor(position) + "_raw";
        File image = new File(dir, name + ".jpg");
        try (FileOutputStream output = new FileOutputStream(image)) {
            frame.compress(Bitmap.CompressFormat.JPEG, 95, output);
            output.flush();
            AppLog.i(TAG, "原始整帧已存: " + image.getAbsolutePath()
                    + " " + frame.getWidth() + "x" + frame.getHeight());
        } catch (Exception e) {
            AppLog.e(TAG, "原始整帧存不下来: " + e);
            return;
        }

        File notes = new File(dir, name + ".txt");
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(notes),
                StandardCharsets.UTF_8)) {
            writer.write(describe(context, frame, timestamp, cameraId, position));
        } catch (Exception e) {
            AppLog.w(TAG, "说明写不下来（图已经存好了）: " + e);
        }
    }

    private static String describe(Context context, Bitmap frame, String timestamp,
                                   String cameraId, String position) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 原始整帧\n");
        sb.append("时间: ").append(timestamp).append('\n');
        sb.append("相机 id: ").append(cameraId).append('\n');
        sb.append("这一路: ").append(position).append('\n');
        sb.append("尺寸: ").append(frame.getWidth()).append('x').append(frame.getHeight())
                .append('\n');
        sb.append("设备: ").append(android.os.Build.MODEL)
                .append(" / Android ").append(android.os.Build.VERSION.RELEASE).append('\n');

        sb.append("\n## 合成流判定\n");
        try {
            boolean looksComposite = CompositeStreamGeometry.looksLikeComposite(
                    cameraId, frame.getWidth(), frame.getHeight());
            sb.append("认作合成流: ").append(looksComposite).append('\n');
            CompositeStreamGeometry.Plan plan = CompositeStreamGeometry.analyse(
                    cameraId, frame.getWidth(), frame.getHeight());
            sb.append("方案: ").append(plan).append('\n');
            for (int i = 0; i < plan.laneCount(); i++) {
                sb.append("  lane ").append(i).append(": ").append(plan.lane(i)).append('\n');
            }
        } catch (Exception e) {
            sb.append("读不出来: ").append(e).append('\n');
        }

        sb.append("\n## 当时的录制配置\n");
        try {
            sb.append(RecordSpecs.forCameraKey(context, position)).append('\n');
        } catch (Exception e) {
            sb.append("读不出来: ").append(e).append('\n');
        }

        sb.append("\n## 当时的鱼眼校正设置\n");
        try {
            AppConfig config = new AppConfig(context);
            sb.append("后视镜校正: ").append(config.isRearViewFisheyeCorrection())
                    .append("，视野 ").append(config.getRearViewFov()).append("°\n");
            sb.append("图片回看校正: ").append(config.isFisheyeCorrection())
                    .append("，视野 ").append(FisheyeProjection.PHOTO_FOV_DEGREES).append("°\n");
        } catch (Exception e) {
            sb.append("读不出来: ").append(e).append('\n');
        }
        return sb.toString();
    }
}
