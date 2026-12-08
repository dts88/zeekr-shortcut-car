/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraDevice;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class CameraTakenTest {

    private static final int DISCONNECTED = -4;
    private static final int IN_USE = CameraDevice.StateCallback.ERROR_CAMERA_IN_USE;
    private static final int MAX_IN_USE = CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE;
    private static final int DEVICE = CameraDevice.StateCallback.ERROR_CAMERA_DEVICE;

    private static final CameraTaken.Verdict TAKEN = CameraTaken.Verdict.TAKEN;
    private static final CameraTaken.Verdict BLOCKED = CameraTaken.Verdict.BLOCKED;
    private static final CameraTaken.Verdict UNUSABLE = CameraTaken.Verdict.UNUSABLE;
    private static final CameraTaken.Verdict ORDINARY = CameraTaken.Verdict.ORDINARY;

    private static final CameraTaken.Reason LOST_DISCONNECTED = CameraTaken.Reason.ofLoss(DISCONNECTED);

    private static List<CameraTaken.Reason> everyReason() {
        return Arrays.asList(
                CameraTaken.Reason.ofDisconnect(),
                CameraTaken.Reason.ofDeviceError(IN_USE),
                CameraTaken.Reason.ofDeviceError(MAX_IN_USE),
                CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_DISABLED),
                CameraTaken.Reason.ofDeviceError(DEVICE),
                CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_SERVICE),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISABLED),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISCONNECTED),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_ERROR),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_IN_USE),
                CameraTaken.Reason.ofAccess(CameraAccessException.MAX_CAMERAS_IN_USE),
                CameraTaken.Reason.ofNotListed(),
                CameraTaken.Reason.ofException("SecurityException"),
                null);
    }

    @Test
    public void anAbsentCameraIsTakenWhateverElse() {
        for (CameraTaken.Reason reason : everyReason()) {
            for (int bits = 0; bits < 8; bits++) {
                boolean heard = (bits & 1) != 0;
                boolean free = (bits & 2) != 0;
                boolean anotherTaken = (bits & 4) != 0;
                assertEquals(reason + " bits=" + bits, TAKEN,
                        CameraTaken.judge(reason, heard, free, true, anotherTaken));
            }
        }
    }

    @Test
    public void notInTheCameraListIsTaken() {
        CameraTaken.Reason notListed = CameraTaken.Reason.ofNotListed();
        assertEquals(TAKEN, CameraTaken.judge(notListed, false, false, false, false));
        assertEquals(TAKEN, CameraTaken.judge(notListed, true, true, false, false));
        assertEquals(TAKEN, CameraTaken.judge(notListed, true, true, false, true));
    }

    @Test
    public void cameraDisabledIsUnusable() {
        CameraTaken.Reason[] disabled = {
                CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_DISABLED),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISABLED)};
        for (CameraTaken.Reason reason : disabled) {
            assertTrue(reason.unusable());
            assertFalse(reason.inUseKind());
            assertEquals(UNUSABLE, CameraTaken.judge(reason, false, false, false, false));
            assertEquals("相机服务说被占用也一样", UNUSABLE, CameraTaken.judge(reason, true, false, false, true));
            assertEquals(UNUSABLE, CameraTaken.judge(reason, true, true, false, true));
            assertEquals("不在排在前面", TAKEN, CameraTaken.judge(reason, true, true, true, false));
        }
    }

    @Test
    public void aSilentServiceMeansOrdinary() {
        for (CameraTaken.Reason reason : everyReason()) {
            if (reason != null && (reason.unusable() || reason.source == CameraTaken.Reason.Source.NOT_LISTED)) {
                continue;
            }
            assertEquals(String.valueOf(reason), ORDINARY, CameraTaken.judge(reason, false, false, false, true));
            assertEquals(String.valueOf(reason), ORDINARY, CameraTaken.judge(reason, false, true, false, true));
        }
    }

    @Test
    public void aLastWordOtherThanFreeIsTaken() {
        for (CameraTaken.Reason reason : everyReason()) {
            if (reason != null && reason.unusable()) {
                continue;
            }
            assertEquals(String.valueOf(reason), TAKEN, CameraTaken.judge(reason, true, false, false, false));
            assertEquals(String.valueOf(reason), TAKEN, CameraTaken.judge(reason, true, false, false, true));
        }
    }

    @Test
    public void blockedNeedsFreeAnInUseKindAndAnotherTaken() {
        CameraTaken.Reason[] inUse = {
                CameraTaken.Reason.ofDisconnect(),
                CameraTaken.Reason.ofDeviceError(IN_USE),
                CameraTaken.Reason.ofDeviceError(MAX_IN_USE),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_IN_USE),
                CameraTaken.Reason.ofAccess(CameraAccessException.MAX_CAMERAS_IN_USE),
                CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISCONNECTED)};
        for (CameraTaken.Reason reason : inUse) {
            assertTrue(String.valueOf(reason), reason.inUseKind());
            assertEquals(String.valueOf(reason), BLOCKED, CameraTaken.judge(reason, true, true, false, true));
            assertEquals("没有别的路被拿着：普通故障", ORDINARY, CameraTaken.judge(reason, true, true, false, false));
        }
    }

    @Test
    public void theInUseKindIsExactlyTheConfirmedList() {
        int inUse = 0;
        for (CameraTaken.Reason reason : everyReason()) {
            if (reason != null && reason.inUseKind()) {
                inUse++;
            }
        }
        assertEquals("被断开 + onError 1、2 + CAMERA_IN_USE、MAX_CAMERAS_IN_USE、CAMERA_DISCONNECTED", 6, inUse);
        assertFalse(CameraTaken.Reason.ofDeviceError(DEVICE).inUseKind());
        assertFalse(CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_SERVICE).inUseKind());
        assertFalse(CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_ERROR).inUseKind());
        assertFalse(CameraTaken.Reason.ofException("IllegalArgumentException").inUseKind());
        assertFalse(CameraTaken.Reason.ofNotListed().inUseKind());
    }

    @Test
    public void errorFourIsNeverBlocked() {
        assertEquals(ORDINARY,
                CameraTaken.judge(CameraTaken.Reason.ofLoss(DEVICE), true, true, false, true));
        assertEquals(ORDINARY,
                CameraTaken.judge(CameraTaken.Reason.ofDeviceError(DEVICE), true, true, false, true));
    }

    @Test
    public void theSourceTellsOverlappingCodesApart() {
        assertEquals(1, IN_USE);
        assertEquals(1, CameraAccessException.CAMERA_DISABLED);
        assertEquals(BLOCKED, CameraTaken.judge(CameraTaken.Reason.ofDeviceError(1), true, true, false, true));
        assertEquals(UNUSABLE, CameraTaken.judge(CameraTaken.Reason.ofAccess(1), true, true, false, true));

        assertEquals(3, CameraDevice.StateCallback.ERROR_CAMERA_DISABLED);
        assertEquals(3, CameraAccessException.CAMERA_ERROR);
        assertEquals(UNUSABLE, CameraTaken.judge(CameraTaken.Reason.ofDeviceError(3), true, true, false, true));
        assertEquals(ORDINARY, CameraTaken.judge(CameraTaken.Reason.ofAccess(3), true, true, false, true));

        assertEquals("onError 2 和 CameraAccessException 2 恰好都属于被占用一类",
                CameraTaken.Reason.ofDeviceError(2).inUseKind(), CameraTaken.Reason.ofAccess(2).inUseKind());
        assertFalse(CameraTaken.Reason.ofDeviceError(1).equals(CameraTaken.Reason.ofAccess(1)));
    }

    @Test
    public void lossCodesBecomeReasons() {
        assertEquals(CameraTaken.Reason.Source.DISCONNECTED, LOST_DISCONNECTED.source);
        assertEquals(CameraTaken.Reason.ofDisconnect(), LOST_DISCONNECTED);
        assertEquals(CameraTaken.Reason.ofDeviceError(MAX_IN_USE), CameraTaken.Reason.ofLoss(MAX_IN_USE));
        assertEquals(CameraTaken.Reason.Source.DEVICE_ERROR, CameraTaken.Reason.ofLoss(DEVICE).source);
        assertEquals(DEVICE, CameraTaken.Reason.ofLoss(DEVICE).code);
        assertEquals("MAX_CAMERAS_IN_USE", CameraTaken.Reason.ofLoss(MAX_IN_USE).codeName());
        assertEquals("CAMERA_DEVICE", CameraTaken.Reason.ofLoss(DEVICE).codeName());
        assertEquals("MAX_CAMERAS_IN_USE",
                CameraTaken.Reason.ofAccess(CameraAccessException.MAX_CAMERAS_IN_USE).codeName());
        assertEquals("SecurityException", CameraTaken.Reason.ofException("SecurityException").codeName());
        assertEquals("认不出的码就是数字", "9", CameraTaken.Reason.ofDeviceError(9).codeName());
    }

    @Test
    public void openFailsBecauseCameraOneIsNotListed() {
        assertEquals(TAKEN, CameraTaken.judge(CameraTaken.Reason.ofNotListed(), true, false, false, false));
    }

    @Test
    public void openingTwoWhileOneIsTakenIsBlocked() {
        assertEquals(BLOCKED, CameraTaken.judge(
                CameraTaken.Reason.ofAccess(CameraAccessException.MAX_CAMERAS_IN_USE), true, true, false, true));
        assertEquals(BLOCKED, CameraTaken.judge(
                CameraTaken.Reason.ofDeviceError(MAX_IN_USE), true, true, false, true));
    }

    @Test
    public void openFailsWithErrorFourIsOrdinary() {
        assertEquals(ORDINARY, CameraTaken.judge(CameraTaken.Reason.ofDeviceError(DEVICE), true, true, false, false));
    }

    @Test
    public void openFailsWhileTheCameraIsDisabledIsUnusable() {
        assertEquals(UNUSABLE, CameraTaken.judge(CameraTaken.Reason.ofDeviceError(
                CameraDevice.StateCallback.ERROR_CAMERA_DISABLED), true, true, false, false));
        assertEquals(UNUSABLE, CameraTaken.judge(CameraTaken.Reason.ofAccess(
                CameraAccessException.CAMERA_DISABLED), true, true, false, false));
    }

    @Test
    public void openFailsWithAnotherExceptionIsOrdinary() {
        assertEquals(ORDINARY, CameraTaken.judge(
                CameraTaken.Reason.ofException("SecurityException"), true, true, false, true));
        assertEquals(ORDINARY, CameraTaken.judge(null, true, true, false, true));
    }

    @Test
    public void fieldA_theHeadUnitTakesTheRearCabin() {
        assertEquals(TAKEN, CameraTaken.judge(LOST_DISCONNECTED, true, false, false, false));
    }

    @Test
    public void fieldB_aFreeJustBeforeTheCloseReturnsIsOrdinary() {
        assertEquals(ORDINARY, CameraTaken.judge(LOST_DISCONNECTED, true, true, false, false));
    }

    @Test
    public void fieldC_aSpuriousFreeThenErrorFourIsOrdinary() {
        assertEquals(ORDINARY, CameraTaken.judge(CameraTaken.Reason.ofLoss(DEVICE), true, true, false, true));
    }

    @Test
    public void fieldE_theConflictJudgesTakenFirst() {
        CameraTaken.Verdict one = CameraTaken.judge(LOST_DISCONNECTED, true, false, false, false);
        assertEquals(TAKEN, one);
        CameraTaken.Verdict two = CameraTaken.judge(LOST_DISCONNECTED, true, true, false, one == TAKEN);
        assertEquals(BLOCKED, two);
        assertEquals("次序反了会判错", ORDINARY, CameraTaken.judge(LOST_DISCONNECTED, true, true, false, false));
    }

    @Test
    public void takenIsReleasedOnlyWhenTheServiceSaysFree() {
        assertFalse(CameraTaken.releases(TAKEN, false, false, true));
        assertFalse(CameraTaken.releases(TAKEN, false, true, false));
        assertFalse("不在就没有「空闲」可言", CameraTaken.releases(TAKEN, true, true, false));
        assertTrue(CameraTaken.releases(TAKEN, true, false, false));
        assertTrue("别的路还被拿着不影响它自己", CameraTaken.releases(TAKEN, true, false, true));
    }

    @Test
    public void blockedIsReleasedWhenNothingIsTaken() {
        assertFalse(CameraTaken.releases(BLOCKED, true, false, true));
        assertTrue(CameraTaken.releases(BLOCKED, true, false, false));
        assertTrue(CameraTaken.releases(BLOCKED, false, false, false));
    }

    @Test
    public void onlyTakenAndBlockedAreReleased() {
        assertFalse(CameraTaken.releases(ORDINARY, true, false, false));
        assertFalse(CameraTaken.releases(UNUSABLE, true, false, false));
        assertFalse(CameraTaken.releases(null, true, false, false));
    }

    @Test
    public void theConflictUnwindsWhenOneIsFreed() {
        boolean oneTaken = true;
        assertFalse(CameraTaken.releases(TAKEN, false, false, oneTaken));
        assertFalse(CameraTaken.releases(BLOCKED, true, false, oneTaken));
        assertTrue("相机服务报 1 空闲", CameraTaken.releases(TAKEN, true, false, oneTaken));
        oneTaken = false;
        assertTrue(CameraTaken.releases(BLOCKED, true, false, oneTaken));
    }

    @Test
    public void askAndQuietKeepTheConfirmedNumbers() {
        assertEquals(30_000L, CameraTaken.ASK_EVERY_MS);
        assertEquals(3_000L, CameraTaken.QUIET_MS);
    }
}
