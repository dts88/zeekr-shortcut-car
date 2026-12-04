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

import org.junit.Test;

public class StallWatchTest {

    @Test
    public void whereStuckShowsTheTopFramesAndEveryOneOfOurs() {
        StackTraceElement[] stack = {
                frame("android.os.BinderProxy", "transactNative"),
                frame("android.os.BinderProxy", "transact"),
                frame("android.hardware.camera2.ICameraDeviceUser$Stub$Proxy", "waitUntilIdle"),
                frame("android.hardware.camera2.impl.CameraDeviceImpl", "configureStreamsChecked"),
                frame("com.kooo.evcam.camera.SingleCamera", "configureSession"),
                frame("com.kooo.evcam.camera.SingleCamera", "createCameraPreviewSession"),
                frame("android.os.Handler", "handleCallback"),
                frame("com.kooo.evcam.camera.SingleCamera", "lambda$reconfigure$5"),
                frame("android.os.Looper", "loop")};
        assertEquals("BinderProxy.transactNative <- BinderProxy.transact <- ICameraDeviceUser$Stub$Proxy.waitUntilIdle"
                        + " ... SingleCamera.configureSession <- SingleCamera.createCameraPreviewSession"
                        + " ... SingleCamera.lambda$reconfigure$5",
                StallWatch.whereStuck(stack));
    }

    @Test
    public void ourCodeRightAtTheTopIsNotRepeated() {
        StackTraceElement[] stack = {
                frame("android.os.BinderProxy", "transact"),
                frame("com.kooo.evcam.camera.SingleCamera", "closeDeviceTimed"),
                frame("com.kooo.evcam.camera.SingleCamera", "closeJob"),
                frame("com.kooo.evcam.camera.SingleCamera", "run")};
        assertEquals("BinderProxy.transact <- SingleCamera.closeDeviceTimed <- SingleCamera.closeJob"
                + " <- SingleCamera.run", StallWatch.whereStuck(stack));
        assertEquals("?", StallWatch.whereStuck(new StackTraceElement[0]));
    }

    @Test
    public void everyRecentReportIsKeptAndTrimmedInTheMiddle() {
        String saved = report("STALL recorder 2: a", 3) + report("RECOVER recorder 2 after 1ms", 1)
                + report("STALL mirror: b", 2);
        assertEquals("放得下就原样", saved, StallWatch.fitReports(saved, 5, 100_000));

        StringBuilder seven = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            seven.append(report("STALL r" + i + ": x", 1));
        }
        String kept = StallWatch.fitReports(seven.toString(), StallWatch.KEEP_REPORTS, 100_000);
        assertTrue(kept, kept.startsWith("(2 older reports not shown; the newest 5 follow)\n===== STALL r2: x"));
        assertFalse(kept.contains("STALL r1:"));
        assertTrue(kept.endsWith(report("STALL r6: x", 1)));

        String small = report("STALL small: y", 1);
        String fitted = StallWatch.fitReports(report("STALL big: x", 200) + small, 5, 600);
        assertTrue("大的那一份开头（标题、计数）还在", fitted.startsWith("===== STALL big: x | t =====\nline 0\n"));
        assertTrue(fitted, fitted.contains("line 21\n(... 1442 characters cut from the middle of this report ...)\nline 191\n"));
        assertTrue("小的那一份整份带上", fitted.endsWith(small));
    }

    private static String report(String head, int lines) {
        StringBuilder sb = new StringBuilder("===== ").append(head).append(" | t =====\n");
        for (int i = 0; i < lines; i++) {
            sb.append("line ").append(i).append('\n');
        }
        return sb.append("===== end =====\n\n").toString();
    }

    private static StackTraceElement frame(String cls, String method) {
        return new StackTraceElement(cls, method, null, -1);
    }
}
