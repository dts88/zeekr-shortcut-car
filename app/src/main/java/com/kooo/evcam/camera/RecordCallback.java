/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.io.File;
import java.util.List;

public interface RecordCallback {
    void onRecordStart(String cameraId);

    void onRecordStop(String cameraId);

    void onRecordError(String cameraId, String error);

    void onSegmentSwitch(String cameraId, int newSegmentIndex, String completedFilePath);

    void onCorruptedFilesDeleted(String cameraId, List<String> deletedFiles);

    default void onWriteStalled(String cameraId, long stalledMs, boolean everWrote) {
    }

    default void onWriteBacklog(String cameraId) {
    }

    void onRecordingRelocated(String cameraId, File dir, String why, long rescuedMs);

    void onFirstDataWritten(String cameraId);
}
