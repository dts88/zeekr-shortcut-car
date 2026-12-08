/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraDevice;

import java.util.Objects;

public final class CameraTaken {

    static final long ASK_EVERY_MS = 30_000L;

    static final long QUIET_MS = 3_000L;

    private CameraTaken() {
    }

    public enum Verdict {
        TAKEN,
        BLOCKED,
        UNUSABLE,
        ORDINARY
    }

    public static final class Reason {

        public enum Source {
            DISCONNECTED,
            DEVICE_ERROR,
            ACCESS,
            NOT_LISTED,
            OTHER
        }

        public static final int DISCONNECTED_CODE = -4;

        public final Source source;
        public final int code;
        public final String detail;

        private Reason(Source source, int code, String detail) {
            this.source = source;
            this.code = code;
            this.detail = detail;
        }

        public static Reason ofDisconnect() {
            return new Reason(Source.DISCONNECTED, DISCONNECTED_CODE, null);
        }

        public static Reason ofDeviceError(int error) {
            return new Reason(Source.DEVICE_ERROR, error, null);
        }

        public static Reason ofAccess(int reason) {
            return new Reason(Source.ACCESS, reason, null);
        }

        public static Reason ofNotListed() {
            return new Reason(Source.NOT_LISTED, 0, null);
        }

        public static Reason ofException(String exceptionName) {
            return new Reason(Source.OTHER, 0, exceptionName);
        }

        public static Reason ofLoss(int code) {
            return code == DISCONNECTED_CODE ? ofDisconnect() : ofDeviceError(code);
        }

        public boolean inUseKind() {
            switch (source) {
                case DISCONNECTED:
                    return true;
                case DEVICE_ERROR:
                    return code == CameraDevice.StateCallback.ERROR_CAMERA_IN_USE
                            || code == CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE;
                case ACCESS:
                    return code == CameraAccessException.CAMERA_IN_USE
                            || code == CameraAccessException.MAX_CAMERAS_IN_USE
                            || code == CameraAccessException.CAMERA_DISCONNECTED;
                default:
                    return false;
            }
        }

        public boolean unusable() {
            return source == Source.DEVICE_ERROR && code == CameraDevice.StateCallback.ERROR_CAMERA_DISABLED
                    || source == Source.ACCESS && code == CameraAccessException.CAMERA_DISABLED;
        }

        public String codeName() {
            switch (source) {
                case DISCONNECTED:
                    return "DISCONNECTED";
                case NOT_LISTED:
                    return "NOT_LISTED";
                case OTHER:
                    return detail != null ? detail : "EXCEPTION";
                case DEVICE_ERROR:
                    switch (code) {
                        case CameraDevice.StateCallback.ERROR_CAMERA_IN_USE:
                            return "CAMERA_IN_USE";
                        case CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE:
                            return "MAX_CAMERAS_IN_USE";
                        case CameraDevice.StateCallback.ERROR_CAMERA_DISABLED:
                            return "CAMERA_DISABLED";
                        case CameraDevice.StateCallback.ERROR_CAMERA_DEVICE:
                            return "CAMERA_DEVICE";
                        case CameraDevice.StateCallback.ERROR_CAMERA_SERVICE:
                            return "CAMERA_SERVICE";
                        default:
                            return String.valueOf(code);
                    }
                case ACCESS:
                    switch (code) {
                        case CameraAccessException.CAMERA_DISABLED:
                            return "CAMERA_DISABLED";
                        case CameraAccessException.CAMERA_DISCONNECTED:
                            return "CAMERA_DISCONNECTED";
                        case CameraAccessException.CAMERA_ERROR:
                            return "CAMERA_ERROR";
                        case CameraAccessException.CAMERA_IN_USE:
                            return "CAMERA_IN_USE";
                        case CameraAccessException.MAX_CAMERAS_IN_USE:
                            return "MAX_CAMERAS_IN_USE";
                        default:
                            return String.valueOf(code);
                    }
                default:
                    return String.valueOf(code);
            }
        }

        @Override
        public String toString() {
            switch (source) {
                case DISCONNECTED:
                    return "onDisconnected";
                case DEVICE_ERROR:
                    return "onError " + code + " " + codeName();
                case ACCESS:
                    return "CameraAccessException " + code + " " + codeName();
                case NOT_LISTED:
                    return "not in getCameraIdList";
                default:
                    return codeName();
            }
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Reason)) {
                return false;
            }
            Reason other = (Reason) o;
            return source == other.source && code == other.code && Objects.equals(detail, other.detail);
        }

        @Override
        public int hashCode() {
            return Objects.hash(source, code, detail);
        }
    }

    static Verdict judge(Reason reason, boolean heardAnything, boolean serviceSaysFree, boolean absent,
                         boolean anotherTaken) {
        if (absent || reason != null && reason.source == Reason.Source.NOT_LISTED) {
            return Verdict.TAKEN;
        }
        if (reason != null && reason.unusable()) {
            return Verdict.UNUSABLE;
        }
        if (!heardAnything) {
            return Verdict.ORDINARY;
        }
        if (!serviceSaysFree) {
            return Verdict.TAKEN;
        }
        if (reason != null && reason.inUseKind() && anotherTaken) {
            return Verdict.BLOCKED;
        }
        return Verdict.ORDINARY;
    }

    static boolean releases(Verdict mark, boolean serviceSaysFree, boolean absent, boolean anyTaken) {
        if (mark == Verdict.TAKEN) {
            return serviceSaysFree && !absent;
        }
        if (mark == Verdict.BLOCKED) {
            return !anyTaken;
        }
        return false;
    }
}
