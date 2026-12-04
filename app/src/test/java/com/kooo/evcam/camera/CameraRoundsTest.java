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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.camera.CameraRound.Action;
import com.kooo.evcam.camera.CameraRound.Call;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

public class CameraRoundsTest {

    private static final String CAM = "1";
    private final Object oldPipeline = new Object();
    private final Object newPipeline = new Object();
    private final CameraRounds rounds = new CameraRounds();

    @Test
    public void anIssueIsRefusedWhileAnotherRoundOfTheCameraIsLive() {
        CameraRound first = rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 0);
        assertNotNull(first);
        assertSame(first, rounds.live(CAM));
        assertNull("别的相机对象", rounds.issue(CAM, newPipeline, CameraSlots.KEY_CABIN_REAR, 10));
        assertNull("同一份，上一次开的那一轮还没结束", rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 20));
        assertNotNull("别的相机照常", rounds.issue("2", newPipeline, CameraSlots.KEY_SURROUND, 30));
        assertEquals(Arrays.asList(CAM, "2"), rounds.liveIds());
    }

    @Test
    public void theEndOfARoundFreesTheCamera() {
        CameraRound first = rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 0);
        first.noCall(5);
        assertTrue(first.takeEnd());
        assertTrue(rounds.isLive(first));
        assertTrue(rounds.end(first, 7));
        assertFalse(rounds.isLive(first));
        assertNull(rounds.live(CAM));

        CameraRound second = rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 10);
        assertNotNull(second);
        assertTrue(second.number > first.number);
        assertFalse("上一轮重复的那一声：不动这一轮", rounds.end(first, 7));
        assertSame(second, rounds.live(CAM));
    }

    @Test
    public void twoPipelinesSharingACameraNeverHoldItAtOnce() {
        CameraRound old = rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 0);
        Call call = old.beginCall(0);
        old.returned(call, 0);
        Object device = new Object();
        assertEquals(Action.ADOPT, old.opened(call, device, 100));
        assertTrue(old.closeRequested(1_000));
        assertEquals(Collections.singletonList(CAM), rounds.closingIds());
        for (long t = 1_000; t <= 10 * 60_000; t += 60_000) {
            assertFalse(old.takeEnd());
            assertNull(rounds.issue(CAM, newPipeline, CameraSlots.KEY_CABIN_REAR, t));
        }
        old.closed(device, 10 * 60_000 + 1);
        old.closeDone(10 * 60_000 + 1);
        assertTrue(old.takeEnd());
        assertTrue(rounds.end(old, 10 * 60_000 + 1));
        assertTrue(rounds.closingIds().isEmpty());
        CameraRound fresh = rounds.issue(CAM, newPipeline, CameraSlots.KEY_CABIN_REAR, 10 * 60_000 + 2);
        assertNotNull(fresh);
        assertSame(newPipeline, fresh.owner);
    }

    @Test
    public void theLedgerRemembersWhenWeLastClosedEachCamera() {
        assertEquals("进程里还没关过", 0, rounds.closedAt(CAM));
        CameraRound old = rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 0);
        Call call = old.beginCall(0);
        old.returned(call, 0);
        Object device = new Object();
        assertEquals(Action.ADOPT, old.opened(call, device, 100));
        assertTrue(old.closeRequested(1_000));
        old.closed(device, 1_200);
        old.closeDone(1_200);
        assertTrue(old.takeEnd());
        assertTrue(rounds.end(old, 1_250));
        assertEquals(1_250, rounds.closedAt(CAM));

        CameraRound failed = rounds.issue(CAM, newPipeline, CameraSlots.KEY_CABIN_REAR, 2_000);
        failed.noCall(2_010);
        assertTrue(failed.takeEnd());
        assertTrue(rounds.end(failed, 2_020));
        assertEquals("开不起来的那一轮不记", 1_250, rounds.closedAt(CAM));
        assertFalse("重复的那一声不动它", rounds.end(old, 3_000));
        assertEquals(1_250, rounds.closedAt(CAM));
    }

    @Test
    public void onlyClosingRoundsAreWaitedForOnExit() {
        CameraRound opening = rounds.issue("0", oldPipeline, CameraSlots.KEY_CABIN_FRONT, 0);
        CameraRound open = rounds.issue("2", oldPipeline, CameraSlots.KEY_SURROUND, 0);
        Call call = open.beginCall(0);
        open.returned(call, 0);
        assertEquals(Action.ADOPT, open.opened(call, new Object(), 10));
        assertTrue(rounds.closingIds().isEmpty());
        assertEquals(Arrays.asList("0", "2"), rounds.liveIds());
        assertTrue(opening.closeRequested(20));
        assertEquals(Collections.singletonList("0"), rounds.closingIds());
    }

    @Test(timeout = 20_000)
    public void theDeadlockOf117IsGoneBothThreadsFinishAndNobodyWaits() throws Exception {
        CameraRound a = rounds.issue(CAM, oldPipeline, CameraSlots.KEY_CABIN_REAR, 0);
        Call pending = a.beginCall(0);
        a.returned(pending, 0);
        assertTrue("Q：关相机那一下排在 A 上", a.closeRequested(10));
        assertNull("新管线开同一台：不下达（不会有 M）", rounds.issue(CAM, newPipeline, CameraSlots.KEY_CABIN_REAR, 20));

        CameraRound b = rounds.issue("2", newPipeline, CameraSlots.KEY_SURROUND, 30);
        Call open = b.beginCall(30);
        b.returned(open, 30);
        Object surround = new Object();
        assertEquals(Action.ADOPT, b.opened(open, surround, 40));

        AtomicBoolean aEnded = new AtomicBoolean();
        AtomicBoolean bEnded = new AtomicBoolean();
        Thread threadA = new Thread(() -> {
            Object late = new Object();
            if (a.opened(pending, late, 50) == Action.CLOSE_LATE) {
                a.closed(late, 60);
            }
            a.closeDone(70);
            aEnded.set(a.takeEnd());
        });
        Thread threadB = new Thread(() -> {
            if (b.failed(open, surround, false, 80) == Action.LOST) {
                b.closed(surround, 90);
            }
            bEnded.set(b.takeEnd());
        });
        threadB.start();
        threadA.start();
        threadA.join();
        threadB.join();
        assertTrue("A 跑完、这一轮结束了", aEnded.get());
        assertTrue("B 跑完、那一轮结束了", bEnded.get());

        assertTrue(rounds.end(a, 95));
        assertTrue(rounds.end(b, 95));
        assertNotNull("这一轮结束了，新管线才下达", rounds.issue(CAM, newPipeline, CameraSlots.KEY_CABIN_REAR, 100));
    }
}
