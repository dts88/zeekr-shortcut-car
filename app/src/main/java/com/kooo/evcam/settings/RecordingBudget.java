/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.Size;

import androidx.annotation.Nullable;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.camera.EncodeSize;
import com.kooo.evcam.camera.StorageBudget;
import com.kooo.evcam.camera.TargetBitrate;
import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileResolution;
import com.kooo.evcam.profile.ProfileSizes;
import com.kooo.evcam.profile.QualityPreset;
import com.kooo.evcam.profile.StreamSpec;
import com.kooo.evcam.zeekr.StreamLayoutTable;

import java.util.ArrayList;
import java.util.List;

final class RecordingBudget {

    private static final String TAG = "RecordingBudget";

    private final Context context;
    @Nullable
    private final CameraManager cameraManager;
    private final Profile profile;

    RecordingBudget(Context context, @Nullable CameraManager cameraManager, Profile profile) {
        this.context = context;
        this.cameraManager = cameraManager;
        this.profile = profile;
    }

    RecordingBudget(Context context, Profile profile) {
        this(context, (CameraManager) context.getSystemService(Context.CAMERA_SERVICE), profile);
    }

    boolean tuned() {
        for (CameraProfile camera : profile.cameras) {
            if (camera.enabled && !profile.quality.matches(camera.record)) {
                return true;
            }
        }
        return false;
    }

    EncodeSize landingFor(CameraProfile camera, int[] source) {
        boolean grid = splitsFor(camera.role) && camera.record != null && camera.record.grid;
        return EncodeSize.forSource(cameraIdFor(camera.role), source[0], source[1], grid);
    }

    int[] enabledRates(@Nullable QualityPreset preset) {
        List<Integer> rates = new ArrayList<>();
        for (CameraProfile camera : profile.cameras) {
            if (!camera.enabled) {
                continue;
            }
            String fps = preset == null ? camera.record.fps : preset.fps;
            String bitrate = preset == null ? camera.record.bitrate : preset.bitrate;
            rates.add(estimatedBitrate(camera, fps, bitrate) + soundBitrate(camera));
        }
        int[] bits = new int[rates.size()];
        for (int i = 0; i < bits.length; i++) {
            bits[i] = rates.get(i);
        }
        return bits;
    }

    int soundBitrate(CameraProfile camera) {
        if (!CameraProfile.ROLE_COMPOSITE.equals(camera.role)) {
            return 0;
        }
        AppConfig config = new AppConfig(context);
        return com.kooo.evcam.camera.FootageAudio.sourceFor(context, config) != null
                && config.shouldUseCodecRecording() ? com.kooo.evcam.camera.FootageAudio.BIT_RATE : 0;
    }

    long bytesPerHourFor(@Nullable QualityPreset preset) {
        return StorageBudget.bytesPerHour(enabledRates(preset));
    }

    int estimatedBitrate(CameraProfile camera, String fps, String bitrate) {
        int[] source = resolvedSource(camera.role, camera.record);
        if (source == null) {
            return 0;
        }
        EncodeSize size = landingFor(camera, source);
        int max = com.kooo.evcam.camera.CameraCapabilities.declaredMaxFps();
        int nominal = com.kooo.evcam.profile.RecordSpecs.nominal(fps,
                max > 0 ? max : AppConfig.RECORDER_MAX_FPS);
        boolean h264 = com.kooo.evcam.profile.RecordSpecs.forceH264(camera.record.codec)
                || new AppConfig(context).isForceH264Encoding();
        return TargetBitrate.compute(
                com.kooo.evcam.profile.RecordSpecs.qualityLevel(bitrate),
                size.width, size.height, nominal, !h264);
    }

    long freeBytes() {
        java.io.File sdCard =
                com.kooo.evcam.StorageHelper.getExternalSdCardRoot(context);
        return sdCard == null ? 0 : com.kooo.evcam.StorageHelper.getAvailableSpace(sdCard);
    }

    int[] resolvedSource(String role, StreamSpec spec) {
        int[] parsed = ProfileResolution.parse(spec.resolution);
        if (parsed != null) {
            return parsed;
        }
        int[] max = ProfileSizes.declaredMax(context, role);
        if (StreamSpec.RESOLUTION_MAX.equals(spec.resolution)) {
            return max;
        }
        if (CameraProfile.ROLE_COMPOSITE.equals(role)) {
            return max;
        }
        CameraProfile camera = profile.camera(role);
        if (camera == null) {
            return previewDefaultSize(role);
        }
        if (spec == camera.photo) {
            return max;
        }
        if (spec != camera.preview && camera.preview != null) {
            return resolvedSource(role, camera.preview);
        }
        return previewDefaultSize(role);
    }

    int[] previewDefaultSize(String role) {
        int[] best = null;
        int bestDiff = Integer.MAX_VALUE;
        for (int[] size : declaredPreviewSizes(role)) {
            if (size[0] == 1280 && size[1] == 800) {
                return size;
            }
            int diff = Math.abs(1280 - size[0]) + Math.abs(800 - size[1]);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = size;
            }
        }
        return best;
    }

    List<int[]> declaredPreviewSizes(String role) {
        List<int[]> out = new ArrayList<>();
        String cameraId = cameraIdFor(role);
        if (cameraId == null || cameraManager == null) {
            return out;
        }
        try {
            StreamConfigurationMap map = cameraManager.getCameraCharacteristics(cameraId)
                    .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                return out;
            }
            Size[] sizes = map.getOutputSizes(ImageFormat.PRIVATE);
            if (sizes == null || sizes.length == 0) {
                sizes = map.getOutputSizes(android.graphics.SurfaceTexture.class);
            }
            if (sizes == null) {
                return out;
            }
            for (Size size : sizes) {
                out.add(new int[]{size.getWidth(), size.getHeight()});
            }
        } catch (Exception e) {
            AppLog.w(TAG, "读不到 " + role + " 的预览尺寸列表: " + e);
        }
        return out;
    }

    boolean splitsFor(String role) {
        return CameraProfile.ROLE_COMPOSITE.equals(role);
    }

    String cameraIdFor(String role) {
        String composite = StreamLayoutTable.compositeCameraId();
        try {
            if (cameraManager == null) {
                return null;
            }
            String[] ids = cameraManager.getCameraIdList();
            if (CameraProfile.ROLE_COMPOSITE.equals(role)) {
                return composite != null ? composite : (ids.length > 0 ? ids[0] : null);
            }
            List<String> others = new ArrayList<>();
            for (String id : ids) {
                if (!id.equals(composite)) {
                    others.add(id);
                }
            }
            int index = CameraProfile.ROLE_CABIN_1.equals(role) ? 0 : 1;
            return index < others.size() ? others.get(index) : null;
        } catch (Exception e) {
            AppLog.w(TAG, "读不到相机列表: " + e);
            return null;
        }
    }
}
