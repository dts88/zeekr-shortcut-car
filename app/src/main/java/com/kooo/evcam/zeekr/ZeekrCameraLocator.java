/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.Size;

import com.kooo.evcam.AppLog;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class ZeekrCameraLocator {

    private static final String TAG = "ZeekrCameraLocator";

    private ZeekrCameraLocator() {
    }

    public static final class Result {
        public final String cameraId;
        public final Size size;
        public final List<Size> candidates;
        public final String diagnostics;

        Result(String cameraId, Size size, List<Size> candidates, String diagnostics) {
            this.cameraId = cameraId;
            this.size = size;
            this.candidates = candidates;
            this.diagnostics = diagnostics;
        }

        public boolean found() {
            return cameraId != null && size != null;
        }
    }

    public static Result locate(CameraManager cameraManager) {
        if (cameraManager == null) {
            return new Result(null, null, new ArrayList<Size>(), "CameraManager 为空");
        }

        StringBuilder log = new StringBuilder();
        String fallbackId = null;
        Size fallbackSize = null;
        List<Size> fallbackCandidates = new ArrayList<>();

        try {
            String[] ids = cameraManager.getCameraIdList();
            log.append("共发现 ").append(ids.length).append(" 个相机\n");

            for (String id : ids) {
                Size[] declared = declaredSizes(cameraManager, id);
                if (declared == null || declared.length == 0) {
                    log.append("  相机 ").append(id).append("：未声明输出尺寸\n");
                    continue;
                }

                List<Size> candidates = ZeekrCompositeProfile.listCompositeCandidates(declared);
                if (candidates.isEmpty()) {
                    log.append("  相机 ").append(id).append("：无合成流尺寸（共 ")
                            .append(declared.length).append(" 个尺寸）\n");
                    continue;
                }

                Size chosen = ZeekrCompositeProfile.selectCompositeSize(declared);
                log.append("  相机 ").append(id).append("：候选 ").append(candidates)
                        .append(" -> 选用 ").append(chosen).append('\n');

                if (ZeekrCompositeProfile.isKnownSize(chosen)) {
                    log.append("命中已知实测尺寸，使用相机 ").append(id);
                    StreamLayoutTable.setCompositeCameraId(id);
                    return new Result(id, chosen, candidates, log.toString());
                }
                if (fallbackId == null) {
                    fallbackId = id;
                    fallbackSize = chosen;
                    fallbackCandidates = candidates;
                }
            }
        } catch (CameraAccessException | RuntimeException e) {
            AppLog.e(TAG, "枚举相机失败", e);
            log.append("枚举相机失败: ").append(e.getMessage());
            return new Result(null, null, new ArrayList<Size>(), log.toString());
        }

        if (fallbackId != null) {
            log.append("未命中已知尺寸，改用推断结果：相机 ").append(fallbackId);
            StreamLayoutTable.setCompositeCameraId(fallbackId);
            return new Result(fallbackId, fallbackSize, fallbackCandidates, log.toString());
        }

        log.append("本机未提供四联合成流，无法使用极氪合成模式");
        AppLog.w(TAG, log.toString());
        return new Result(null, null, new ArrayList<Size>(), log.toString());
    }

    private static Size[] declaredSizes(CameraManager cameraManager, String cameraId) {
        try {
            CameraCharacteristics characteristics =
                    cameraManager.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map =
                    characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                return null;
            }
            Set<Size> merged = new LinkedHashSet<>();
            addAll(merged, map.getOutputSizes(ImageFormat.PRIVATE));
            addAll(merged, map.getOutputSizes(SurfaceTexture.class));
            return merged.toArray(new Size[0]);
        } catch (CameraAccessException | RuntimeException e) {
            AppLog.w(TAG, "读取相机 " + cameraId + " 能力失败: " + e.getMessage());
            return null;
        }
    }

    private static void addAll(Set<Size> target, Size[] sizes) {
        if (sizes == null) {
            return;
        }
        for (Size size : sizes) {
            if (size != null) {
                target.add(size);
            }
        }
    }
}
