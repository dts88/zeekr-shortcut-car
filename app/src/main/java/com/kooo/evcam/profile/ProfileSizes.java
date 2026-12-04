/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.graphics.ImageFormat;
import android.util.Size;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.zeekr.StreamLayoutTable;

public final class ProfileSizes {

    private static final String TAG = "ProfileSizes";

    private ProfileSizes() {
    }

    public static Size record(Context context, String role, Size previewSize) {
        return forStream(context, role, spec -> spec.record, previewSize);
    }

    public static Size photo(Context context, String role, Size previewSize) {
        return forStream(context, role, spec -> spec.photo, previewSize);
    }

    private static Size autoSize(Context context, String role, Size previewSize) {
        if (!CameraProfile.ROLE_COMPOSITE.equals(role)) {
            return null;
        }
        int[] best = declaredMax(context, role);
        return best == null ? null : new Size(best[0], best[1]);
    }

    private interface Pick {
        StreamSpec from(CameraProfile camera);
    }

    private static Size forStream(Context context, String role, Pick pick, Size previewSize) {
        if (context == null || role == null) {
            return null;
        }
        try {
            CameraProfile camera = RecordSpecs.effectiveProfile(context).camera(role);
            if (camera == null) {
                return null;
            }
            StreamSpec spec = pick.from(camera);
            if (spec == null) {
                return null;
            }
            if (StreamSpec.RESOLUTION_AUTO.equals(spec.resolution)) {
                return autoSize(context, role, previewSize);
            }
            int[] probed = previewSize == null
                    ? null : new int[]{previewSize.getWidth(), previewSize.getHeight()};
            int[] max = declaredMax(context, role);
            ProfileResolution.Size size =
                    ProfileResolution.resolve(spec.resolution, probed, max);
            return size.specified() ? new Size(size.width, size.height) : null;
        } catch (Exception e) {
            AppLog.w(TAG, "取 " + role + " 的流尺寸失败: " + e);
            return null;
        }
    }

    public static int[] declaredMax(Context context, String role) {
        String cameraId = cameraIdFor(context, role);
        if (cameraId == null) {
            return null;
        }
        try {
            CameraCharacteristics characteristics =
                    com.kooo.evcam.camera.CameraCapabilities.characteristics(cameraId);
            if (characteristics == null) {
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    AppLog.w(TAG, role + " 的相机参数还没缓存，不在主线程上问相机服务");
                    return null;
                }
                CameraManager manager =
                        (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                characteristics = manager.getCameraCharacteristics(cameraId);
                com.kooo.evcam.camera.CameraCapabilities.record(cameraId, characteristics);
            }
            StreamConfigurationMap map =
                    characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                return null;
            }
            Size[] sizes = map.getOutputSizes(ImageFormat.JPEG);
            if (sizes == null || sizes.length == 0) {
                return null;
            }
            boolean splits = CameraProfile.ROLE_COMPOSITE.equals(role);
            Size best = sizes[0];
            long bestScore = -1;
            for (Size size : sizes) {
                long score = score(size, splits);
                if (score > bestScore) {
                    bestScore = score;
                    best = size;
                }
            }
            return new int[]{best.getWidth(), best.getHeight()};
        } catch (Exception e) {
            AppLog.w(TAG, "读不到 " + role + " 的最大尺寸: " + e);
            return null;
        }
    }

    private static long score(Size size, boolean splits) {
        if (!splits) {
            return (long) size.getWidth() * size.getHeight();
        }
        int laneHeight = size.getHeight() / 4;
        return Math.min(size.getWidth(), laneHeight);
    }

    public static String roleForCameraKey(String cameraKey) {
        if ("front".equals(cameraKey)) {
            return CameraProfile.ROLE_COMPOSITE;
        }
        if ("back".equals(cameraKey)) {
            return CameraProfile.ROLE_CABIN_1;
        }
        if ("left".equals(cameraKey)) {
            return CameraProfile.ROLE_CABIN_2;
        }
        return null;
    }

    public static String cameraKeyForRole(String role) {
        if (CameraProfile.ROLE_COMPOSITE.equals(role)) {
            return "front";
        }
        if (CameraProfile.ROLE_CABIN_1.equals(role)) {
            return "back";
        }
        if (CameraProfile.ROLE_CABIN_2.equals(role)) {
            return "left";
        }
        return null;
    }

    private static String cameraIdFor(Context context, String role) {
        String composite = StreamLayoutTable.compositeCameraId();
        try {
            CameraManager manager =
                    (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            String[] ids = manager.getCameraIdList();
            if (CameraProfile.ROLE_COMPOSITE.equals(role)) {
                return composite != null ? composite : (ids.length > 0 ? ids[0] : null);
            }
            java.util.List<String> others = new java.util.ArrayList<>();
            for (String id : ids) {
                if (!id.equals(composite)) {
                    others.add(id);
                }
            }
            int index = CameraProfile.ROLE_CABIN_1.equals(role) ? 0 : 1;
            return index < others.size() ? others.get(index) : null;
        } catch (Exception e) {
            return null;
        }
    }
}
