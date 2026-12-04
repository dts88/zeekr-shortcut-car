/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.util.Size;

public interface CameraCallback {
    void onCameraOpened(String cameraId);

    void onCameraConfigured(String cameraId);

    void onCameraClosed(String cameraId);

    void onCameraError(String cameraId, int errorCode);

    void onPreviewSizeChosen(String cameraId, Size previewSize);

    default void onFirstFrame(String cameraId) {
    }

    default void onLossStarted(String cameraId, int code) {
    }

    default void onLossClosed(String cameraId, int code, long lostAt, long closeMs) {
    }

    default void onOpenFailed(String cameraId, CameraTaken.Reason reason) {
    }

    default void onOutputDropped(String cameraId, ChannelRules.Out out, SingleCamera.Drop why) {
    }
}
