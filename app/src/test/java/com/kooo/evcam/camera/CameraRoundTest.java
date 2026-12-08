/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.camera.CameraRound.Action;
import com.kooo.evcam.camera.CameraRound.Call;
import com.kooo.evcam.camera.CameraRound.Phase;

import org.junit.Test;

public class CameraRoundTest {

    private static final long T0 = 1_000L;
    private final Object owner = new Object();

    private CameraRound issue() {
        return new CameraRound(1, "1", owner, CameraSlots.KEY_CABIN_REAR, T0);
    }

    private static final class Opened {
        final Call call;
        final Object device;

        Opened(Call call, Object device) {
            this.call = call;
            this.device = device;
        }
    }

    private static Opened openToAdopt(CameraRound round, long at) {
        Call call = round.beginCall(at);
        assertNotNull(call);
        round.returned(call, at);
        Object device = new Object();
        assertEquals(Action.ADOPT, round.opened(call, device, at + 100));
        assertFalse(round.takeEnd());
        assertEquals(Phase.OPEN, round.phase());
        assertEquals("稳稳开着：没有开或关没返回", 0, round.outstandingSince());
        return new Opened(call, device);
    }

    @Test
    public void aCancelBeforeOpenCameraEndsAsSoonAsTheCloseIsDone() {
        CameraRound round = issue();
        assertEquals(Phase.OPENING, round.phase());
        assertEquals("下达的那一刻起有开没返回", T0, round.outstandingSince());
        assertTrue(round.closeRequested(T0 + 10));
        assertEquals(Phase.CLOSING, round.phase());
        assertNull("开的那一下：不进 openCamera", round.beginCall(T0 + 20));
        assertFalse("关相机那一下还排着", round.takeEnd());
        round.closeDone(T0 + 30);
        assertTrue(round.takeEnd());
        assertFalse("只结束一次", round.takeEnd());
        assertTrue(round.ended());
        assertEquals("一直有开或关没返回：钟从下达那一刻起，没从头算", T0, round.outstandingSince());
    }

    @Test
    public void aCancelWhileTheOpenIsStillListingEndsWhenTheOpenGivesUp() {
        CameraRound round = issue();
        assertTrue(round.closeRequested(T0 + 10));
        round.closeDone(T0 + 20);
        assertFalse("还有一次开没进 openCamera", round.takeEnd());
        round.noCall(T0 + 300);
        assertTrue(round.takeEnd());
    }

    @Test
    public void anOpenCameraThatThrowsEndsTheRoundAtOnce() {
        CameraRound round = issue();
        Call call = round.beginCall(T0);
        assertTrue(round.status().inOpenCamera);
        round.threw(call, T0 + 5);
        assertTrue(round.takeEnd());
        assertEquals("抛了那一次的回调：不归账", Action.STRAY, round.failed(call, new Object(), false, T0 + 10));
    }

    @Test
    public void anOpenCameraThatThrowsAfterACancelEndsWithTheClose() {
        CameraRound round = issue();
        Call call = round.beginCall(T0);
        assertTrue(round.closeRequested(T0 + 10));
        round.threw(call, T0 + 20);
        assertFalse("关相机那一下还排着", round.takeEnd());
        round.closeDone(T0 + 30);
        assertTrue(round.takeEnd());
    }

    @Test
    public void anOpenThatFailsBeforeOpenCameraEndsAtOnce() {
        CameraRound round = issue();
        round.noCall(T0 + 5);
        assertTrue(round.takeEnd());
    }

    @Test
    public void aCancelAfterOpenCameraReturnedEndsOnlyAfterTheLateDeviceIsClosed() {
        CameraRound round = issue();
        Call call = round.beginCall(T0);
        round.returned(call, T0 + 50);
        assertTrue(round.status().openPending);
        assertTrue(round.closeRequested(T0 + 100));
        round.closeDone(T0 + 120);
        assertFalse("那一次 openCamera 还在等回调", round.takeEnd());
        assertEquals(Phase.CLOSING, round.phase());
        assertTrue(round.status().closing());

        Object late = new Object();
        assertEquals(Action.CLOSE_LATE, round.opened(call, late, T0 + 400));
        assertFalse("晚到的那一台还没关", round.takeEnd());
        round.closed(late, T0 + 500);
        assertTrue(round.takeEnd());
        assertEquals(T0, round.outstandingSince());
    }

    @Test
    public void aCancelledOpenAnsweredByAnErrorEndsAfterItsDeviceIsClosed() {
        CameraRound round = issue();
        Call call = round.beginCall(T0);
        round.returned(call, T0 + 50);
        assertTrue(round.closeRequested(T0 + 100));
        round.closeDone(T0 + 120);
        Object device = new Object();
        assertEquals(Action.CLOSE_LATE, round.failed(call, device, false, T0 + 300));
        assertFalse(round.takeEnd());
        round.closed(device, T0 + 310);
        assertTrue(round.takeEnd());
    }

    @Test
    public void aCancelledOpenAnsweredByADisconnectEndsAfterTheCloseAndTheDevice() {
        CameraRound round = issue();
        Call call = round.beginCall(T0);
        round.returned(call, T0 + 50);
        assertTrue(round.closeRequested(T0 + 100));
        Object device = new Object();
        assertEquals(Action.CLOSE_LATE, round.failed(call, device, false, T0 + 200));
        round.closed(device, T0 + 210);
        assertFalse("关相机那一下还没做完", round.takeEnd());
        round.closeDone(T0 + 220);
        assertTrue(round.takeEnd());
    }

    @Test
    public void anOpenAnsweredByAnErrorEndsAfterItsDeviceIsClosed() {
        CameraRound round = issue();
        Call call = round.beginCall(T0);
        round.returned(call, T0 + 50);
        Object device = new Object();
        assertEquals(Action.OPEN_FAILED, round.failed(call, device, false, T0 + 80));
        assertEquals("关那一个设备对象", Phase.CLOSING, round.phase());
        assertFalse(round.takeEnd());
        round.closed(device, T0 + 90);
        assertTrue(round.takeEnd());
    }

    @Test
    public void aLossThenItsCloseEndsTheRound() {
        CameraRound round = issue();
        Opened open = openToAdopt(round, T0);
        Call call = open.call;
        Object device = open.device;
        assertEquals(Action.LOST, round.failed(call, device, false, T0 + 5_000));
        assertEquals(Phase.LOSING, round.phase());
        assertEquals("丢的那一刻起有关没返回", T0 + 5_000, round.outstandingSince());
        assertEquals("同一台又报一声：关已经在做", Action.IGNORE, round.failed(call, device, false, T0 + 5_001));
        assertFalse(round.takeEnd());
        round.closed(device, T0 + 11_000);
        assertTrue(round.takeEnd());
        assertEquals(Action.STRAY, round.failed(call, device, false, T0 + 11_001));
    }

    @Test
    public void anErrorAfterTheCloseWasOrderedIsLeftToTheClose() {
        CameraRound round = issue();
        Opened open = openToAdopt(round, T0);
        Call call = open.call;
        Object device = open.device;
        assertTrue(round.closeRequested(T0 + 1_000));
        assertEquals(Action.IGNORE, round.failed(call, device, false, T0 + 1_001));
        round.closed(device, T0 + 1_200);
        round.closeDone(T0 + 1_200);
        assertTrue(round.takeEnd());
    }

    @Test
    public void aStuckCloseNeverEndsTheRound() {
        CameraRound round = issue();
        openToAdopt(round, T0);
        assertTrue(round.closeRequested(T0 + 2_000));
        for (long t = T0 + 2_000; t <= T0 + 10 * 60_000; t += 30_000) {
            assertFalse(round.takeEnd());
        }
        assertEquals(Phase.CLOSING, round.phase());
        assertEquals(T0 + 2_000, round.outstandingSince());
        assertFalse(round.ended());
    }

    @Test
    public void aStuckOpenCameraNeverEndsTheRound() {
        CameraRound round = issue();
        assertNotNull(round.beginCall(T0));
        assertFalse(round.takeEnd());
        assertTrue(round.status().inOpenCamera);
        assertEquals(Phase.OPENING, round.phase());
        assertTrue(round.closeRequested(T0 + 60_000));
        round.closeDone(T0 + 60_001);
        assertFalse(round.takeEnd());
        assertEquals("一直有开没返回：从下达那一刻起", T0, round.outstandingSince());
        assertEquals("closing openCamera", round.status().kinds());
    }

    @Test
    public void aClosedRoundEndsAndAnOlderCallbackAfterItIsStray() {
        CameraRound round = issue();
        Opened open = openToAdopt(round, T0);
        assertTrue(round.closeRequested(T0 + 10_000));
        assertEquals(Phase.CLOSING, round.phase());
        assertEquals("关的那一刻起有关没返回", T0 + 10_000, round.outstandingSince());
        assertEquals("关的途中那一台报错：关相机那一下在关它", Action.IGNORE,
                round.failed(open.call, open.device, false, T0 + 10_002));
        round.closed(open.device, T0 + 10_080);
        assertFalse("关相机那一下还没做完", round.takeEnd());
        round.closeDone(T0 + 10_080);
        assertTrue(round.takeEnd());
        assertNull("结束了：不再开", round.beginCall(T0 + 10_300));
        assertEquals(Action.STRAY, round.failed(open.call, open.device, false, T0 + 10_400));
    }

    @Test
    public void anEndedRoundRefusesAClose() {
        CameraRound round = issue();
        round.noCall(T0);
        assertTrue(round.takeEnd());
        assertFalse(round.closeRequested(T0 + 1));
    }

    @Test
    public void aKickedLossIsNotOursInTheServiceUntilItsCloseReturns() {
        CameraRound round = issue();
        assertTrue("在开：我们的", round.holdsInService());
        Opened open = openToAdopt(round, T0);
        assertTrue("开着：我们的", round.holdsInService());
        assertTrue(round.holdsDevice());
        assertEquals(Action.LOST, round.failed(open.call, open.device, true, T0 + 1_000));
        assertFalse("被踢之后那一次关：不是我们的", round.holdsInService());
        assertFalse(round.holdsDevice());
        assertTrue("下达了关也一样", round.closeRequested(T0 + 2_000));
        assertFalse(round.holdsInService());
        round.closed(open.device, T0 + 6_000);
        assertTrue("那一次关返回了：被踢清掉", round.holdsInService());
        round.closeDone(T0 + 6_000);
        assertTrue(round.takeEnd());
    }

    @Test
    public void aDeviceErrorLossStaysOursInTheServiceWhileItCloses() {
        CameraRound round = issue();
        Opened open = openToAdopt(round, T0);
        assertEquals(Action.LOST, round.failed(open.call, open.device, false, T0 + 1_000));
        assertEquals(Phase.LOSING, round.phase());
        assertTrue(round.holdsInService());
        assertFalse(round.holdsDevice());
    }

    @Test
    public void onlyARoundEndedByACloseCountsAsOurClose() {
        CameraRound closedByUs = issue();
        openToAdopt(closedByUs, T0);
        assertFalse(closedByUs.closedOut());
        assertTrue(closedByUs.closeRequested(T0 + 1_000));
        assertTrue(closedByUs.closedOut());

        CameraRound lost = issue();
        Opened open = openToAdopt(lost, T0);
        assertEquals(Action.LOST, lost.failed(open.call, open.device, false, T0 + 1_000));
        lost.closed(open.device, T0 + 2_000);
        assertTrue(lost.takeEnd());
        assertTrue("丢了之后那一次关也是我们的关", lost.closedOut());

        CameraRound failed = issue();
        Call call = failed.beginCall(T0);
        failed.returned(call, T0);
        Object device = new Object();
        assertEquals(Action.OPEN_FAILED, failed.failed(call, device, true, T0 + 50));
        failed.closed(device, T0 + 60);
        assertTrue(failed.takeEnd());
        assertFalse("开不起来：不是我们的关", failed.closedOut());
        assertTrue("开不起来那一下不记被踢", failed.holdsInService());
    }
}
