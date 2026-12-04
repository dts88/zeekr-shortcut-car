/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraDevice;

import com.kooo.evcam.camera.CameraNeeds.Holder;
import com.kooo.evcam.camera.ChannelRules.Kind;
import com.kooo.evcam.camera.ChannelRules.Out;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class ChannelSchedulerTest {

    private static final long T0 = 1_000_000L;
    private static final long ELAPSED_AHEAD = 7_000_000L;
    private static final String SUR = CameraSlots.KEY_SURROUND;
    private static final String REAR = CameraSlots.KEY_CABIN_REAR;
    private static final String FRONT = CameraSlots.KEY_CABIN_FRONT;
    private static final int DEVICE_ERROR = CameraDevice.StateCallback.ERROR_CAMERA_DEVICE;
    private static final int DISCONNECTED = CameraTaken.Reason.DISCONNECTED_CODE;

    private long now = T0;
    private final FakePoster poster = new FakePoster();
    private final FakeHost host = new FakeHost();
    private final List<String> journal = new ArrayList<>();
    private final List<String> told = new ArrayList<>();
    private final List<ChannelScheduler.StepRecord> records = new ArrayList<>();
    private final List<String> wantersChanged = new ArrayList<>();
    private final List<ChannelScheduler.Coupling> couplings = new ArrayList<>();
    private final List<String> verdicts = new ArrayList<>();
    private Runnable afterStepEnded;
    private final CameraRounds rounds = new CameraRounds();
    private final Map<String, FakePort> service = new HashMap<>();
    private final FakePort surround = new FakePort("2");
    private final FakePort rear = new FakePort("1");
    private final FakePort front = new FakePort("0");
    private final FakePipe pipe = new FakePipe();
    private ChannelScheduler s;
    private ChannelScheduler.Pipeline p;

    private final Out pvS = new Out(Kind.PREVIEW, "preview-2");
    private final Out pvR = new Out(Kind.PREVIEW, "preview-1");
    private final Out pvF = new Out(Kind.PREVIEW, "preview-0");
    private final Out recS = new Out(Kind.RECORD, "recorder-2");
    private final Out recR = new Out(Kind.RECORD, "recorder-1");
    private final Out recF = new Out(Kind.RECORD, "recorder-0");

    @Before
    public void setUp() {
        host.screenOn = true;
        host.foregroundService = true;
        host.mainForeground = true;
        host.heard = true;
        s = scheduler();
        p = register(s, pipe, true);
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(FRONT, front);
        lanes.put(REAR, rear);
        lanes.put(SUR, surround);
        p.setLanes(lanes);
    }

    @Test
    public void wakesCoalesceIntoOneRound() {
        settle();
        int posts = poster.posts;
        int rounds = pipe.rounds;
        s.wake();
        s.wake();
        s.onNeedsChanged();
        s.wake();
        assertEquals("并成一次 post", posts + 1, poster.posts);
        settle();
        assertEquals("跑了一轮", rounds + 1, pipe.rounds);
        s.wake();
        assertEquals("跑完之后再叫，再排一次", posts + 2, poster.posts);
    }

    @Test
    public void ticksEveryTwoSeconds() {
        settle();
        int rounds = pipe.rounds;
        at(ChannelRules.TICK_MS * 5);
        assertTrue("至少醒了 5 次：" + (pipe.rounds - rounds), pipe.rounds - rounds >= 5);
    }

    @Test
    public void afterTheHeadUnitWakesNothingOpensUntilItHasSettled() {
        settle();
        assertTrue("第一轮没有上一轮可比，不算醒来", lines("woke").isEmpty());
        sleep(2 * 3_600_000L);
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertEquals(Arrays.asList("woke 7200000"), lines("woke"));
        assertTrue("刚睡醒：不开", surround.actions.isEmpty());
        assertEquals(Arrays.asList("waiting WOKE " + SUR), lines("waiting WOKE"));
        assertEquals(CameraHistory.Reset.WOKE, host.cameraHistory.camera("2").reset);
        at(ChannelRules.WAKE_SETTLE_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(ChannelRules.WAKE_SETTLE_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
        assertEquals("只写一次", 1, lines("woke").size());
    }

    @Test
    public void aTinyClockDifferenceIsNotAWake() {
        settle();
        sleep(ChannelScheduler.SLEPT_MIN_MS - 1);
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(lines("woke").isEmpty());
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void wakeSettleAndQuietWaitForWhicheverEndsLater() {
        settle();
        sleep(60_000);
        s.wake();
        settle();
        assertEquals(1, lines("woke").size());
        long heardAt = ChannelRules.WAKE_SETTLE_MS - 1_000;
        at(heardAt);
        say(surround, true, false);
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(surround.actions.isEmpty());
        at(heardAt + ChannelRules.QUIET_MS - 1);
        assertTrue("睡醒的那一段到了，安静还差一点", surround.actions.isEmpty());
        at(heardAt + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void anEarlyQuietDoesNotShortenTheWaitAfterAWake() {
        settle();
        sleep(60_000);
        s.wake();
        settle();
        at(1_000);
        say(surround, true, false);
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        at(1_000 + ChannelRules.QUIET_MS);
        assertTrue("安静到了，睡醒的那一段还没满", surround.actions.isEmpty());
        at(ChannelRules.WAKE_SETTLE_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(ChannelRules.WAKE_SETTLE_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void theWaitAfterAWakeIsNotShorterThanWhenTheCamerasWereHeard() {
        long slowestRecordedMs = 3_380L;
        assertTrue(ChannelRules.WAKE_REINIT_MS > slowestRecordedMs);
        assertEquals(ChannelRules.WAKE_REINIT_MS + ChannelRules.QUIET_MS, ChannelRules.WAKE_SETTLE_MS);
    }

    @Test
    public void camerasAreInUseWhileSomeoneIsInTheCarOrACameraIsWantedOrOpen() {
        assertTrue("人在车上", ChannelScheduler.inUse(false, false, true));
        assertTrue("停车着有人要相机（哨兵模式开着接着录）", ChannelScheduler.inUse(true, true, true));
        assertTrue("停车着还有相机没关完", ChannelScheduler.inUse(true, false, false));
        assertFalse("停车着、谁都不要、都关完了", ChannelScheduler.inUse(true, false, true));
    }

    @Test
    public void theCameraServiceNotificationIsDroppedWhileParkedAndIdle() {
        settle();
        assertTrue("人在车上：挂着", host.listening);
        assertTrue("本来就挂着，不写", lines("listening").isEmpty());
        host.parked = true;
        s.wake();
        settle();
        assertFalse(host.listening);
        assertEquals(Arrays.asList("listening false parked"), lines("listening"));
        at(ChannelRules.TICK_MS * 3);
        assertEquals("摘掉以后每一轮不再写", 1, lines("listening").size());
        claim(Holder.RECORDING);
        settle();
        assertTrue("停车着有人要相机：挂上", host.listening);
        assertEquals(Arrays.asList("listening false parked", "listening true parked"), lines("listening"));
    }

    @Test
    public void aFreshlyAttachedNotificationIsHeardBeforeAnythingOpens() {
        settle();
        host.parked = true;
        s.wake();
        settle();
        assertFalse(host.listening);
        host.parked = false;
        host.onListen = () -> host.busyNotOurs("2");
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(host.listening);
        assertEquals(Arrays.asList("listening false parked", "listening true"), lines("listening"));
        assertTrue("回放收全以后才判：被别人拿着的一次也不试开", surround.actions.isEmpty());
        at(ChannelRules.TICK_MS * 2);
        assertTrue(surround.actions.isEmpty());
    }

    @Test
    public void aRoundQueuedAheadOfTheReplayDoesNotDecideEither() {
        settle();
        host.parked = true;
        s.wake();
        settle();
        assertFalse(host.listening);
        host.parked = false;
        host.wakeAheadOfReplay = true;
        host.onListen = () -> host.busyNotOurs("2");
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(host.listening);
        assertFalse(host.settling);
        assertTrue("排在回放前面的那一轮没有去开被别人拿着的环视", surround.actions.isEmpty());
    }

    @Test
    public void aRoundWaitingForTheReplayStillSeesTheScreenLit() {
        surroundOnly();
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentry = 0;
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        at(1_000 + ChannelRules.HOLD_MS + 120);
        closed(surround);
        drop(Holder.RECORDING);
        host.parked = true;
        settle();
        assertTrue(p.releasedByDark(SUR));
        assertFalse("停车着、都关了、没人要：通知摘掉", host.listening);

        at(120_000);
        host.goLit();
        host.parked = false;
        host.replayLost = true;
        claim(Holder.RECORDING);
        settle();
        assertTrue(host.listening);
        assertTrue("回放还没收全：这一轮不判", host.settling);
        assertFalse("事实是此刻的：亮着，环视不算熄屏放开", p.releasedByDark(SUR));
        assertEquals("不判、不动相机", Arrays.asList("close screen-off"), surround.actions);
    }

    @Test
    public void aReplayThatNeverSettlesIsCheckedAgain() {
        settle();
        host.parked = true;
        s.wake();
        settle();
        host.parked = false;
        host.replayLost = true;
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(host.settling);
        assertTrue("还在收：不开", surround.actions.isEmpty());
        host.settling = false;
        at(ChannelScheduler.SETTLING_RECHECK_MS);
        assertEquals("自己再看了一眼：判了，新挂上的先听", Arrays.asList("waiting UNHEARD " + SUR), lines("waiting UNHEARD"));
        at(ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void aWakeDoesNotHoldBackACameraThatStayedOpen() {
        surroundOnly();
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        settle();
        sleep(60_000);
        Out pvS2 = new Out(Kind.PREVIEW, "preview-2b");
        surround.declared.remove(pvS);
        surround.declared.add(pvS2);
        s.wake();
        settle();
        assertEquals(1, lines("woke").size());
        assertEquals("开着的那一路照常改输出", Arrays.asList("apply [PREVIEW]"), surround.actions);
        assertTrue(lines("waiting WOKE").isEmpty());
        CameraHistory.Camera history = host.cameraHistory.camera("2");
        assertTrue("开着的那一台来历不动", history == null || history.reset != CameraHistory.Reset.WOKE);
    }

    @Test
    public void aFreshlyAttachedNotificationIsListenedToBeforeAnythingOpens() {
        settle();
        host.parked = true;
        s.wake();
        settle();
        at(60_000);
        host.parked = false;
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue("刚挂上：先听", surround.actions.isEmpty());
        assertEquals(Arrays.asList("waiting UNHEARD " + SUR), lines("waiting UNHEARD"));
        at(60_000 + ChannelRules.QUIET_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(60_000 + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void aChangeHeardAfterAttachingStartsTheQuietAgain() {
        settle();
        host.parked = true;
        s.wake();
        settle();
        host.parked = false;
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        at(2_000);
        say(surround, true, false);
        s.wake();
        settle();
        at(ChannelRules.QUIET_MS);
        assertTrue("挂上满 3 秒了，可 1 秒前刚听见别人动过", surround.actions.isEmpty());
        at(2_000 + ChannelRules.QUIET_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(2_000 + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void theFirstRegistrationIsListenedToAsWell() {
        host.listening = false;
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(host.listening);
        assertEquals(Arrays.asList("listening true"), lines("listening"));
        assertTrue(surround.actions.isEmpty());
        at(ChannelRules.QUIET_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void afterASleepALateReturnStillListensFirst() {
        settle();
        host.parked = true;
        s.wake();
        settle();
        sleep(60_000);
        s.wake();
        settle();
        assertEquals(1, lines("woke").size());
        at(8_900);
        host.parked = false;
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        settle();
        assertTrue(surround.actions.isEmpty());
        assertEquals(Arrays.asList("waiting UNHEARD " + SUR), lines("waiting UNHEARD"));
        at(8_900 + ChannelRules.QUIET_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(8_900 + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void anOpenIsDoneOnItsFirstFrameAndTheNextLaneOpensOnlyThen() {
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        declare(rear, pvR);
        declare(front, pvF);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
        assertTrue(rear.actions.isEmpty());
        at(300);
        opened(surround);
        settle();
        assertTrue("配好了还没出画面：下一路不开", rear.actions.isEmpty());
        at(800);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        assertTrue(lines("stepEnded OPEN front").size() == 1);
        at(1_000);
        opened(rear);
        frame(rear);
        settle();
        at(1_200);
        opened(front);
        frame(front);
        settle();
        assertEquals(Arrays.asList("openTrail [front, left, back]"), lines("openTrail"));
        assertEquals(ChannelRules.Condition.STREAMING, p.condition(SUR));
        assertTrue(p.usable(SUR));
    }

    @Test
    public void anOpenThatShowsNothingForFifteenSecondsLetsTheNextLaneGo() {
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        declare(rear, pvR);
        settle();
        at(500);
        opened(surround);
        settle();
        at(ChannelRules.STEP_MAX_MS - 1);
        assertTrue(rear.actions.isEmpty());
        at(ChannelRules.STEP_MAX_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        assertEquals(1, lines("stepEnded OPEN front timedOut").size());
    }

    @Test
    public void withOnlyTheCabinsEnabledPreviewAndPhotoLeaveTheSurroundClosed() {
        cabinsOnly();
        claim(Holder.PREVIEW);
        declare(rear, pvR);
        declare(front, pvF);
        settle();
        assertTrue("没启用的环视：预览不开它", surround.actions.isEmpty());
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        at(300);
        opened(rear);
        frame(rear);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), front.actions);
        at(600);
        opened(front);
        frame(front);
        settle();
        claim(Holder.PHOTO);
        at(5_000);
        assertTrue("拍照也不开它", surround.actions.isEmpty());
    }

    @Test
    public void withOnlyTheCabinsEnabledTheMirrorStillGetsTheSurround() {
        cabinsOnly();
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        declare(surround, mirror);
        claim(Holder.MIRROR);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]"), surround.actions);
        assertTrue("座舱没人要", rear.actions.isEmpty() && front.actions.isEmpty());
        at(300);
        opened(surround);
        frame(surround);
        settle();
        drop(Holder.MIRROR);
        at(300 + ChannelRules.HOLD_MS - ChannelRules.TICK_MS);
        assertEquals("保持 30 秒内不动", 1, surround.actions.size());
        at(300 + ChannelRules.HOLD_MS + ChannelRules.TICK_MS);
        assertEquals(2, surround.actions.size());
        assertTrue(surround.actions.get(1), surround.actions.get(1).startsWith("close "));
    }

    @Test
    public void aLossThatNeverClosesBlocksForAtMostSixtySeconds() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        declare(front, pvF);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), front.actions);
        opened(front);
        frame(front);
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        say(rear, false, true);
        settle();
        assertEquals(1, lines("waiting LOSING left").size());
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertTrue(lines("judged").isEmpty());
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals("到点按当时的状态判（最后一句被占用 → 被拿着）", 1, lines("judged left TAKEN LOSS").size());
        assertEquals(ChannelRules.Condition.TAKEN, p.condition(REAR));
        assertEquals(Arrays.asList("held left 1 round=2 left own closing-lost ms=" + ChannelRules.IN_FLIGHT_MAX_MS),
                lines("held "));
        assertTrue(p.heldByClose(REAR));
        assertTrue(p.cannotOpen(REAR));
        at(ChannelRules.IN_FLIGHT_MAX_MS + 5 * ChannelRules.TICK_MS);
        assertEquals("一段只写一次", 1, lines("held ").size());
        assertEquals(0, rear.heldRefusals);
    }

    @Test
    public void aDueJudgementWaitingForAnotherLossDoesNotSpin() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        surround.lose(now);
        p.onLossStarted("2", DEVICE_ERROR);
        rear.lose(now);
        p.onLossStarted("1", DEVICE_ERROR);
        at(100);
        say(surround, true, true);
        surround.closedNow();
        p.onLossClosed("2", 100);
        at(1_000);
        say(rear, true, true);
        rear.closedNow();
        p.onLossClosed("1", 1_000);
        settle();
        int rounds = pipe.rounds;
        at(1_299);
        assertTrue("环视早到点了，只等后座舱到点：" + (pipe.rounds - rounds), pipe.rounds - rounds <= 2);
        assertTrue(lines("judged").isEmpty());
        at(1_300);
        assertEquals(2, lines("judged").size());
    }

    @Test
    public void anOpenThatNeverAnswersIsNeverReopened() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        declare(surround, mirror);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]"), surround.actions);
        surround.progressAgeMs = 20_000;
        at(ChannelRules.STEP_MAX_MS);
        assertEquals(1, lines("stepEnded OPEN front timedOut").size());
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertEquals("这一轮在开：不救", Arrays.asList("open [MIRROR]"), surround.actions);
        assertTrue(lines("held ").isEmpty());
        assertFalse("60 秒以内照旧算在起来", p.cannotOpen(SUR));
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        surround.busySince = 0;
        s.wake();
        settle();
        assertEquals(Arrays.asList("held front 2 round=1 front own opening open-pending ms="
                + ChannelRules.IN_FLIGHT_MAX_MS), lines("held "));
        assertTrue(p.heldByClose(SUR));
        assertTrue(p.cannotOpen(SUR));

        at(10 * 60_000);
        assertEquals("10 分钟也不重开", Arrays.asList("open [MIRROR]"), surround.actions);
        assertEquals("一次也没去合并", 0, surround.refused);
        assertEquals(0, surround.heldRefusals);
        assertTrue(lines("gaveUp").isEmpty());
        assertEquals("不计次数", 1, view(s.snapshot(), SUR).attempts);
        assertEquals(1, lines("held ").size());
        ChannelScheduler.LaneView v = view(s.snapshot(), SUR);
        assertEquals(1, v.round);
        assertTrue(v.roundOwnedByLane);
        assertFalse("这一路手上那一轮：不算被占着", v.held);
        assertTrue(v.heldByClose);
        assertEquals(T0, v.roundStatus.outstandingSince);

        opened(surround);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("heldEnded front 2 round=1 ms=" + (10 * 60_000)), lines("heldEnded"));
        assertEquals(ChannelRules.Condition.STREAMING, p.condition(SUR));
        assertFalse(p.heldByClose(SUR));
    }

    @Test
    public void aStuckApplyIsTakenOverByAReopenAtFifteenSeconds() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        pipe.plan(SUR);
        declare(surround, recS);
        claim(Holder.RECORDING);
        settle();
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]"), surround.actions);
        at(100);
        surround.session = SingleCamera.SessionOutputs.NONE;
        surround.firstFrameAt = 0;
        surround.progressAgeMs = ChannelRules.STEP_MAX_MS;
        at(ChannelRules.STEP_MAX_MS + ChannelRules.TICK_MS);
        assertEquals(1, lines("stepEnded APPLY front timedOut").size());
        assertEquals("重开先下达关", Arrays.asList("apply [MIRROR, RECORD]", "close reopen"), surround.actions);
        long reopenAt = now;
        closed(surround);
        at(reopenAt - T0 + ChannelRules.REOPEN_GAP_MS);
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]", "close reopen", "reopen [MIRROR, RECORD]"),
                surround.actions);
        assertEquals(0, surround.refused);
    }

    @Test
    public void anInUseLossIsRescuingUntilJudged() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        assertEquals(ChannelRules.Condition.STREAMING, p.condition(REAR));
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        assertEquals(ChannelRules.Condition.RESCUING, p.condition(REAR));
        at(5_400);
        rear.closedNow();
        p.onLossClosed("1", 5_400);
        settle();
        assertEquals("关完了，那 300 ms 里还在判：说不出是被拿着", ChannelRules.Condition.RESCUING, p.condition(REAR));
        at(5_700);
        assertEquals(ChannelRules.Condition.TAKEN, p.condition(REAR));
    }

    @Test
    public void aDeviceErrorLossIsRescuing() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        settle();
        surround.lose(now);
        p.onLossStarted("2", DEVICE_ERROR);
        assertEquals(ChannelRules.Condition.RESCUING, p.condition(SUR));
    }

    @Test
    public void aDeviceBackInOurHandsBeforeTheJudgementVoidsIt() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        settle();
        surround.lose(now);
        p.onLossStarted("2", DEVICE_ERROR);
        at(1_000);
        surround.closedNow();
        p.onLossClosed("2", 1_000);
        at(1_100);
        say(surround, false, true);
        surround.deviceOpen = true;
        surround.holds = true;
        configured(surround, pvS);
        frame(surround);
        p.onOpened("2");
        at(2_000);
        assertTrue("待判作废，不判", lines("judged").isEmpty());
        assertEquals(ChannelRules.Condition.STREAMING, p.condition(SUR));
    }

    @Test
    public void theFreeWordJustAfterOurLossCloseIsOursAndTheRescueDoesNotWaitForQuiet() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        rear.lose(now);
        p.onLossStarted("1", DEVICE_ERROR);
        settle();
        at(6_200);
        rear.closedNow();
        p.onLossClosed("1", 6_200);
        settle();
        at(6_205);
        boolean ours = s.ourStepInFlight("1");
        assertTrue("关完 5 ms：为这一关说的「空闲」是我们的", ours);
        say(rear, true, ours);
        s.wake();
        at(6_200 + ChannelRules.JUDGE_DELAY_MS);
        assertEquals(1, lines("judged left ORDINARY LOSS").size());
        assertTrue("不等安静：" + lines("waiting"), lines("waiting QUIET").isEmpty());
        assertEquals("关着的一路的重开：照开那样开", Arrays.asList("open [PREVIEW]"), rear.actions);
    }

    @Test
    public void aRescueReopenWhoseOldDeviceIsStillClosingHoldsEveryoneAfterItsStepTimesOut() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        declare(rear, recR);
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), rear.actions);
        at(100);
        opened(rear);
        settle();
        rear.progressAgeMs = ChannelRules.STEP_MAX_MS - 100;
        at(ChannelRules.STEP_MAX_MS);
        assertEquals("第 2 次：重开，先下达关", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        long reopenAt = now;
        assertEquals("关的那一半在那一轮里（账本：在关）", CameraRound.Phase.CLOSING, rear.live.phase());

        pipe.plan(FRONT);
        declare(front, recF);
        s.onNeedsChanged();
        settle();
        at(reopenAt - T0 + ChannelRules.STEP_MAX_MS);
        assertEquals(1, lines("stepEnded RESCUE left timedOut").size());
        assertEquals(1, lines("waiting BUSY left").size());
        at(reopenAt - T0 + ChannelRules.STEP_MAX_MS + 5_000);
        assertTrue("旧设备还在关：前座舱不开", front.actions.isEmpty());
        assertEquals("开的那一半随这一步结束不再下达", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);

        at(reopenAt - T0 + 20_500);
        closed(rear);
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), front.actions);
        assertEquals(Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        opened(front);
        frame(front);
        settle();
        assertEquals("后座舱照梯子再救：关着的一路照开那样开", Arrays.asList("open [RECORD]", "close reopen", "open [RECORD]"),
                rear.actions);
        assertEquals(Arrays.asList(SingleCamera.OpenKind.PLAIN, SingleCamera.OpenKind.PLAIN), rear.kinds);
        assertEquals("关的那一半关了 20.5 秒：一条重开的关", 1,
                lines("recorded left CLOSE CLOSED ms=" + 20_500 + " kind=REOPEN").size());
    }

    @Test
    public void replay1013_aBlackRearIsReopenedWithItsPreviewAndEveryStepIsRecorded() {
        host.vehicle = new ChannelScheduler.Vehicle(1, 100, 4_600, 100, 125);
        host.mainForeground = false;
        host.startedWhileVisible = true;
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        declare(rear, recR);
        declare(front, recF);
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), rear.actions);
        assertEquals(1, lines("opening left OPEN sentry=1 fg=false sinceClose=-1 held=-1 surround=STREAMING").size());
        at(100);
        opened(rear);
        rear.counts = new SessionCounts.Snapshot(now, now, 0, 0, 0, 0, -1, -1,
                java.util.Collections.<String, Long>emptyMap());
        settle();

        at(6_700);
        host.mainForeground = true;
        claim(Holder.PREVIEW);
        declare(rear, pvR);
        declare(front, pvF);
        settle();
        assertEquals("开那一步在途：不动", Arrays.asList("open [RECORD]"), rear.actions);

        rear.progressAgeMs = ChannelRules.STEP_MAX_MS - 100;
        at(ChannelRules.STEP_MAX_MS);
        assertEquals(1, lines("stepEnded OPEN left timedOut counts=HAL_HOLDING").size());
        assertEquals("排在后面的前座舱先开", Arrays.asList("open [PREVIEW, RECORD]"), front.actions);
        opened(front);
        frame(front);
        settle();
        assertEquals("不改输出，重开：先下达关", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        assertTrue(lines("stepEnded APPLY").isEmpty());
        assertEquals(1, lines("opening left RESCUE").size());

        long reopenAt = now;
        at(reopenAt - T0 + 8_535);
        closed(rear);
        settle();
        assertEquals("关完了，早过了 300 ms：同一步里再下达开，带上预览",
                Arrays.asList("open [RECORD]", "close reopen", "reopen [PREVIEW, RECORD]"), rear.actions);
        at(reopenAt - T0 + 8_700);
        opened(rear);
        frame(rear);
        settle();

        assertEquals(Arrays.asList(
                "recorded left OPEN NO_FRAMES ms=15000 counts=HAL_HOLDING surround=STREAMING",
                "recorded back OPEN FRAMED ms=0 surround=STREAMING",
                "recorded left CLOSE CLOSED ms=8535 kind=REOPEN surround=STREAMING",
                "recorded left REOPEN FRAMED ms=8700 oldClose=8535 surround=STREAMING"), lines("recorded"));
        assertEquals("重开时关旧设备、环视开着：关完那一刻量了环视（2.11.5 第 D2 项）",
                1, lines("coupling END REOPEN [left]").size());
        ChannelScheduler.StepRecord open = records.get(0);
        assertEquals(Integer.valueOf(1), open.context.vehicle.sentry);
        assertFalse("开的那一刻主界面在后台", open.context.mainForeground);
        assertEquals(125, open.context.vehicle.importance);
    }

    private long stuckRearIsReopened() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        declare(rear, recR);
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), rear.actions);
        at(100);
        opened(rear);
        settle();
        rear.progressAgeMs = ChannelRules.STEP_MAX_MS - 100;
        at(ChannelRules.STEP_MAX_MS);
        assertEquals("重开：先下达关", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        return now;
    }

    @Test
    public void aRescueReopenIsACloseThenARescueOpenInTheNextRound() {
        long reopenAt = stuckRearIsReopened();
        int first = rear.roundNumbers.get(0);
        assertEquals("关的那一半是这一路那一轮的关", first, rear.live.number);
        assertTrue(rear.live.cancelled());
        assertEquals(1, told("gone left RESCUED").size());

        at(reopenAt - T0 + 80);
        closed(rear);
        settle();
        assertEquals("关完了，还不到 300 ms：不开", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        at(reopenAt - T0 + ChannelRules.REOPEN_GAP_MS - 1);
        assertEquals(2, rear.actions.size());
        at(reopenAt - T0 + ChannelRules.REOPEN_GAP_MS);
        assertEquals(Arrays.asList("open [RECORD]", "close reopen", "reopen [RECORD]"), rear.actions);
        assertEquals(Arrays.asList(SingleCamera.OpenKind.PLAIN, SingleCamera.OpenKind.RESCUE), rear.kinds);
        assertEquals("开的那一半是新的一轮", first + 1, (int) rear.roundNumbers.get(1));

        at(reopenAt - T0 + 700);
        opened(rear);
        frame(rear);
        settle();
        assertEquals("一步一行", 1, lines("stepEnded RESCUE left").size());
        assertEquals(Arrays.asList(
                "recorded left OPEN NO_FRAMES ms=15000 surround=STREAMING",
                "recorded left CLOSE CLOSED ms=80 kind=REOPEN surround=STREAMING",
                "recorded left REOPEN FRAMED ms=700 oldClose=80 surround=STREAMING"), lines("recorded"));
        assertEquals("录像那一侧只听说一次在救", 1, told("gone left RESCUED").size());
        assertTrue("不是计划里的关", lines("closing ").isEmpty());
        assertTrue(lines("closeRound").isEmpty());
        assertTrue(lines("openSpan").isEmpty());
        assertEquals(0, rear.heldRefusals);
        assertEquals(0, rear.refused);
        assertEquals(ChannelRules.Condition.STREAMING, p.condition(REAR));
    }

    @Test
    public void aServiceWordInTheGapBetweenTheHalvesIsOurs() {
        long reopenAt = stuckRearIsReopened();
        assertTrue("关的那一半：在关", s.ourStepInFlight("1"));
        at(reopenAt - T0 + 80);
        closed(rear);
        now = reopenAt + 900;
        assertTrue("两半之间：我们在途", s.ourStepInFlight("1"));
        settle();
        assertEquals(Arrays.asList("open [RECORD]", "close reopen", "reopen [RECORD]"), rear.actions);
        assertTrue("开的那一半：在开", s.ourStepInFlight("1"));
    }

    @Test
    public void anExitDuringTheCloseHalfDropsTheOpenHalf() {
        long reopenAt = stuckRearIsReopened();
        at(reopenAt - T0 + 500);
        exitApp();
        settle();
        assertTrue("手上那一步在做：先不关别的", surround.actions.isEmpty());
        at(reopenAt - T0 + 1_000);
        closed(rear);
        settle();
        assertEquals("开的那一半不再下达", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        assertEquals(1, lines("stepEnded RESCUE left dropped EXIT after=1000").size());
        assertTrue("没开设备：不记重开那一条", lines("recorded left REOPEN").isEmpty());
        assertEquals(1, lines("recorded left CLOSE CLOSED ms=1000 kind=REOPEN").size());
        assertEquals("接着照次序关：环视单独关", Arrays.asList("close exit"), surround.actions);
    }

    @Test
    public void aRebuildDuringTheCloseHalfDropsTheOpenHalfThenSwapsInOrder() {
        long reopenAt = stuckRearIsReopened();
        p.retire();
        FakePipe second = new FakePipe();
        second.plan(SUR, REAR);
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        declare(s2, new Out(Kind.RECORD, "recorder-2b"));
        declare(r2, new Out(Kind.RECORD, "recorder-1b"));
        rebuilt(second, SUR, s2, REAR, r2);
        settle();
        assertTrue("手上那一步做完再关", surround.actions.isEmpty());

        at(reopenAt - T0 + 500);
        closed(rear);
        settle();
        assertEquals("开的那一半不再下达", Arrays.asList("open [RECORD]", "close reopen"), rear.actions);
        assertEquals(1, lines("stepEnded RESCUE left dropped REBUILD after=500").size());
        assertEquals(1, lines("recorded left CLOSE CLOSED ms=500 kind=REOPEN").size());
        assertEquals("接着照次序关：环视单独关", Arrays.asList("close rebuild"), surround.actions);

        at(reopenAt - T0 + 700);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("swapped 700 successor"), lines("swapped"));
        assertTrue(pipe.gone);
        assertEquals("换上了：环视先开", Arrays.asList("open [RECORD]"), s2.actions);
        opened(s2);
        frame(s2);
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), r2.actions);
    }

    @Test
    public void aStuckCloseHalfDuringARebuildSwapsSixtySecondsAfterTheCloseHalfBegan() {
        long reopenAt = stuckRearIsReopened();
        int round = rear.live.number;
        p.retire();
        FakePipe second = new FakePipe();
        second.plan(SUR, REAR);
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        declare(s2, new Out(Kind.RECORD, "recorder-2b"));
        declare(r2, new Out(Kind.RECORD, "recorder-1b"));
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, s2, REAR, r2);
        settle();

        at(reopenAt - T0 + ChannelRules.STEP_MAX_MS);
        assertEquals(1, lines("stepEnded RESCUE left timedOut").size());
        assertTrue("那一次关在途：别的路等它", surround.actions.isEmpty());
        at(reopenAt - T0 + ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(reopenAt - T0 + ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals("从关的那一半算满 60 秒：环视单独关", Arrays.asList("close rebuild"), surround.actions);
        assertTrue(lines("swapped").isEmpty());

        at(reopenAt - T0 + ChannelRules.IN_FLIGHT_MAX_MS + 100);
        closed(surround);
        settle();
        assertEquals("环视关完当场换上：后座舱从关的那一半算已经满了 60 秒，不再另等",
                Arrays.asList("swapped " + (ChannelRules.IN_FLIGHT_MAX_MS + 100) + " successor orphans left 1 round="
                        + round + " closing"), lines("swapped"));
        assertTrue("状态条那一句", next.heldByClose(REAR));
        assertEquals("环视照常开", Arrays.asList("open [RECORD]"), s2.actions);
        opened(s2);
        frame(s2);
        settle();
        assertTrue("被一轮占着：不开", r2.actions.isEmpty());
        assertEquals(0, r2.heldRefusals);
        assertFalse(pipe.gone);

        at(reopenAt - T0 + 90_000);
        closed(rear);
        settle();
        assertTrue(pipe.gone);
        assertTrue("重开那一次关的那一条随旧的那一份走了", lines("recorded left CLOSE").isEmpty());
        assertTrue(lines("coupling END REOPEN").isEmpty());
        assertEquals("那一轮结束了：新的一份照常开", Arrays.asList("open [RECORD]"), r2.actions);
    }

    @Test
    public void aReopenRacingALossMergesIntoTheLoss() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        declare(rear, recR);
        settle();
        at(100);
        opened(rear);
        settle();
        rear.progressAgeMs = ChannelRules.STEP_MAX_MS - 100;
        afterStepEnded = () -> rear.lose(now);
        at(ChannelRules.STEP_MAX_MS);
        assertEquals(1, lines("stepEnded OPEN left timedOut").size());
        assertEquals("关的那一半没下达", Arrays.asList("open [RECORD]"), rear.actions);
        assertTrue("不说在救", told("gone left RESCUED").isEmpty());
        assertNull("没起这一步", s.snapshot().step);

        p.onLossStarted("1", DISCONNECTED);
        settle();
        assertEquals(1, told("gone left LOST").size());
        at(ChannelRules.STEP_MAX_MS + 2_000);
        rear.closedNow();
        p.onLossClosed("1", 2_000);
        settle();
        assertEquals(1, lines("recorded left CLOSE CLOSED ms=2000 kind=LOSS").size());
        assertTrue("没有重开的关", lines("recorded left CLOSE CLOSED ms=2000 kind=REOPEN").isEmpty());
        assertTrue(lines("stepEnded RESCUE").isEmpty());
    }

    @Test
    public void aLossDuringTheOpenHalfEndsTheStepAsALoss() {
        long reopenAt = stuckRearIsReopened();
        at(reopenAt - T0 + 100);
        closed(rear);
        at(reopenAt - T0 + ChannelRules.REOPEN_GAP_MS);
        assertEquals(3, rear.actions.size());
        at(reopenAt - T0 + 500);
        opened(rear);
        settle();
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        settle();
        assertEquals(1, lines("stepEnded RESCUE left failed LOSS").size());
        assertEquals(1, lines("recorded left REOPEN ERROR").size());
        assertEquals(1, told("gone left LOST").size());
        assertEquals("关的那一半那一条照记，丢了之后那一次关另记", 1, lines("recorded left CLOSE CLOSED ms=100 kind=REOPEN").size());
    }

    @Test
    public void aFailedApplyWritesItsOwnLineAndIsRecorded() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        pipe.plan(SUR);
        declare(surround, recS);
        claim(Holder.RECORDING);
        settle();
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]"), surround.actions);
        at(600);
        surround.lose(now);
        p.onLossStarted("2", DEVICE_ERROR);
        settle();
        assertEquals(1, lines("stepEnded APPLY front failed LOSS after=600 added=[RECORD]").size());
        assertEquals(Arrays.asList("recorded front APPLY ERROR ms=600"), lines("recorded"));
        assertEquals(CameraTaken.Reason.Source.DEVICE_ERROR, records.get(0).reason.source);
    }

    @Test
    public void withTheOneShotRuleOnlyTheFrontCabinIsRetiredAndTheRearComesBackWhenLit() {
        host.frontCabinOneShot = true;
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        assertTrue("黑了不到 30 秒：还没去掉", pipe.frontRetired.isEmpty());
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList(FRONT), pipe.frontRetired);
        at(1_000 + ChannelRules.HOLD_MS + 120);
        closed(surround);
        settle();
        assertEquals("两路座舱照旧熄屏放开", Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        at(1_000 + ChannelRules.HOLD_MS + 220);
        closed(rear);
        closed(front);
        settle();
        opened(surround);
        frame(surround);
        settle();
        at(1_000 + ChannelRules.HOLD_MS + 5_000);
        host.goLit();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS + 20_000);
        assertEquals("亮屏：后座舱开回来接着录", Arrays.asList("close dark-release", "open [RECORD]"), rear.actions);
        assertEquals("前座舱不再开", Arrays.asList("close dark-release"), front.actions);
        assertEquals("只报一次", Arrays.asList(FRONT), pipe.frontRetired);
    }

    @Test
    public void everyCabinCloseRecordsWhatTheSurroundWasDoing() {
        host.mainForeground = false;
        host.startedWhileVisible = false;
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        at(1_000);
        host.sentryArmed();
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        at(1_000 + ChannelRules.HOLD_MS + 200);
        closed(rear);
        settle();
        at(1_000 + ChannelRules.HOLD_MS + 6_200);
        closed(front);
        settle();
        assertEquals(Arrays.asList(
                "recorded left CLOSE CLOSED ms=200 surround=STREAMING",
                "recorded back CLOSE CLOSED ms=6200 surround=STREAMING"), lines("recorded"));
        assertEquals("环视这段时间里量了：会话没动", Boolean.FALSE, records.get(1).surround.sessionChanged);
    }

    @Test
    public void aCabinReleaseBesideANotFirstSurroundWhileTheCameraIsUnusableIsMeasuredThreeTimesAndCounted() {
        host.cameraHistory.reset("2", CameraHistory.Reset.CAME_BACK, 1_000L, 1_000L);
        for (int i = 0; i < 5; i++) {
            host.cameraHistory.opened("2", 2_000L + i);
        }
        host.mainForeground = false;
        host.startedWhileVisible = false;
        host.vehicle = new ChannelScheduler.Vehicle(0, 0x00200104, 30_000, -1, 30_000, 125);
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        at(1_000);
        host.sentryArmed();
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release);
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        surround.lastResultAt = T0 + release + 67;
        at(release + 102);
        closed(front);
        settle();
        at(release + 140);
        closed(rear);
        settle();
        assertEquals("关完那一刻：按关完的先后，环视最后一帧比关完早 73 ms、比开始关晚 67 ms", 1,
                lines("coupling END PLANNED [back, left] DARK_RELEASE front gap=0 same last=-73/67"
                        + " trouble=back:0/0,left:0/0,front:0/0 lineage=5/CAME_BACK").size());
        ChannelScheduler.Coupling end = couplings.get(0);
        assertEquals(Arrays.asList(102L, 140L), end.endedMs);
        assertFalse(end.mainForeground);
        assertEquals(Integer.valueOf(0x00200104), end.vehicle.ignition);

        at(release + 140 + ChannelScheduler.COUPLING_CHECK_MS - 1);
        assertTrue(lines("coupling AFTER_1S").isEmpty());
        at(release + 140 + ChannelRules.TICK_MS + ChannelScheduler.COUPLING_CHECK_MS);
        assertEquals("关完以后环视没出过画面", 1, lines("coupling AFTER_1S PLANNED [back, left] DARK_RELEASE front gap=0 same"
                + " last=-73/67").size());
        assertFalse(couplings.get(1).deliveredAfterEnd());

        at(release + 8_100);
        surround.gapMs = 8_000;
        surround.failures = 1;
        surround.progressAgeMs = CameraLiveness.STUCK_MS;
        s.wake();
        settle();
        assertEquals(1, surround.actions.size());
        assertTrue(surround.actions.get(0), surround.actions.get(0).startsWith("rebuild"));
        at(release + ChannelScheduler.AFTERMATH_MS);
        assertTrue(pipe.roundAt.toString(), pipe.roundAt.contains(release + ChannelScheduler.AFTERMATH_MS));
        assertTrue(lines("coupling AFTER_30S").isEmpty());
        at(release + 140 + ChannelScheduler.AFTERMATH_MS + ChannelRules.TICK_MS);
        assertEquals(1, lines("coupling AFTER_30S PLANNED [back, left] DARK_RELEASE front gap=8000 same ours=RESCUE@8100"
                + " last=-73/67 trouble=back:0/0,left:0/0,front:1/0 lineage=5/CAME_BACK a1=0").size());
        assertTrue("计划里的关不另写关完一轮那一行", lines("closeAftermath").isEmpty());
        assertEquals(1, lines("recorded front COUPLE STALLED ms=8000 lineage=5/CAME_BACK").size());
        ChannelScheduler.StepRecord couple = null;
        for (ChannelScheduler.StepRecord r : records) {
            if (r.move == StepStats.Move.COUPLE) {
                couple = r;
            }
        }
        assertTrue(couple != null);
        assertEquals(SUR, couple.context.key);
        assertFalse("开始关那一刻主界面在后台", couple.context.mainForeground);
        assertEquals(0, couple.coupling.deliveredAfter);
        assertEquals(ChannelRules.Move.RESCUE, couple.coupling.surround.ours);
        assertEquals("座舱关着，一步没动", Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
    }

    @Test
    public void aCanvasStaysCarriedUntilItsCameraHasClosed() {
        host.foregroundService = false;
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        assertTrue(p.sessionCarries(SUR, mirror));
        drop(Holder.MIRROR);
        settle();
        assertEquals(1, surround.actions.size());
        assertTrue(surround.actions.get(0), surround.actions.get(0).startsWith("close "));
        assertTrue("快照清了，相机还在关：还带着", p.sessionCarries(SUR, mirror));
        at(300);
        closed(surround);
        settle();
        assertFalse("关完了：不带着了", p.sessionCarries(SUR, mirror));
    }

    @Test
    public void theRearCabinViewOpensTheCabinForTheMirrorAndHoldsItWhenLeft() {
        surroundOnly();
        Out mirrorS = new Out(Kind.MIRROR, "mirror-2");
        Out mirrorR = new Out(Kind.MIRROR, "mirror-1");
        claim(Holder.MIRROR);
        streaming(surround, mirrorS);
        declare(rear, mirrorR);
        settle();
        assertTrue("切换范围不含后座舱：后视镜只要环视", rear.actions.isEmpty());

        host.mirrorCabin = true;
        s.wake();
        settle();
        assertEquals("换到这一档：后座舱为后视镜开，只带后视镜的画布", Arrays.asList("open [MIRROR]"), rear.actions);
        assertEquals(EnumSet.of(Holder.MIRROR), view(s.snapshot(), REAR).wantedBy);
        at(300);
        opened(rear);
        frame(rear);
        settle();
        assertEquals(ChannelRules.Condition.STREAMING, p.condition(REAR));

        at(1_000);
        host.mirrorCabin = false;
        s.wake();
        settle();
        long expiry = 1_000 + ChannelRules.HOLD_MS;
        at(expiry - 1);
        assertEquals("换出这一档：没人要了，保持 30 秒内不动", Arrays.asList("open [MIRROR]"), rear.actions);
        assertTrue(surround.actions.isEmpty());
        at(expiry);
        assertEquals("保持到点：先关环视", Arrays.asList("close surround-first"), surround.actions);
        at(expiry + 150);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]", "close hold-over"), rear.actions);
        at(expiry + 250);
        closed(rear);
        settle();
        assertEquals("环视开回来给后视镜", Arrays.asList("close surround-first", "open [MIRROR]"), surround.actions);
    }

    @Test
    public void theRearCabinViewWantsNothingWhileTheMirrorIsNotClaimed() {
        surroundOnly();
        host.mirrorCabin = true;
        declare(rear, new Out(Kind.MIRROR, "mirror-1"));
        settle();
        at(5_000);
        assertTrue(rear.actions.isEmpty());
        assertTrue(surround.actions.isEmpty());
        assertTrue(view(s.snapshot(), REAR).wantedBy.isEmpty());
    }

    @Test
    public void replay1014_aDarkReleaseClosesTheSurroundFirstAndItRejoinsTheRecording() {
        host.mainForeground = false;
        host.startedWhileVisible = true;
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        told.clear();
        int needsLines = lines("needs").size();
        Set<Holder> holders = EnumSet.copyOf(host.holders);

        at(1_000);
        host.sentryArmed();
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release - 1);
        assertTrue(surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        at(release);
        assertEquals("黑满 30 秒：只关环视", Arrays.asList("close surround-first"), surround.actions);
        assertEquals("环视留着那一行", Arrays.asList("surroundInDark KEPT DARK_ONSET sentry=2 records"),
                lines("surroundInDark"));
        assertTrue("座舱等环视关完", rear.actions.isEmpty() && front.actions.isEmpty());
        assertEquals(Arrays.asList("closing [front] SURROUND_FIRST"), lines("closing"));
        assertEquals(Arrays.asList("gone front CLOSED SURROUND_FIRST"), told("gone"));

        at(release + 150);
        closed(surround);
        settle();
        assertTrue("录像还要它：录制器停放，不派", surround.drops.isEmpty());
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertEquals(1, lines("closing [left, back] DARK_RELEASE").size());
        assertEquals(Arrays.asList("gone front CLOSED SURROUND_FIRST", "gone left CLOSED DARK_RELEASE",
                "gone back CLOSED DARK_RELEASE"), told("gone"));

        at(release + 250);
        closed(front);
        settle();
        at(release + 290);
        closed(rear);
        settle();
        assertEquals("座舱关完：开那一步照常开回环视，带着同一个录像输出",
                Arrays.asList("close surround-first", "open [RECORD]"), surround.actions);
        assertEquals("一轮关一行：环视 → 座舱", Arrays.asList("closeRound front | back, left"), lines("closeRound"));
        assertTrue("环视不在座舱旁边：不写关座舱时环视那几行", lines("coupling").isEmpty());
        assertTrue(surround.drops.isEmpty() && rear.drops.isEmpty() && front.drops.isEmpty());

        at(release + 400);
        opened(surround);
        at(release + 520);
        frame(surround);
        settle();
        assertEquals("出了画面：录像那一侧再听说一次，同一个录制器再加入", Arrays.asList("streaming front"), told("streaming"));
        assertEquals(Arrays.asList("surroundFirst FRAMED gap=520 surround=150 cabins=[back, left]/DARK_RELEASE/140 open=230"),
                lines("surroundFirst"));
        assertEquals(Arrays.asList(
                "recorded front CLOSE CLOSED ms=150",
                "recorded left CLOSE CLOSED ms=140 surround=CLOSED",
                "recorded back CLOSE CLOSED ms=100 surround=CLOSED",
                "recorded front OPEN FRAMED ms=230 sf=290/140"), lines("recorded"));

        at(release + 60_000);
        assertEquals("之后一步不动", Arrays.asList("close surround-first", "open [RECORD]"), surround.actions);
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertTrue("救援一次都没有", lines("stepEnded RESCUE").isEmpty());
        assertEquals(0, view(s.snapshot(), SUR).attempts);
        assertEquals("登记表一次都没变", holders, host.holders);
        assertEquals(needsLines, lines("needs").size());
        assertTrue(lines("closeAftermath").isEmpty() && lines("coupling").isEmpty());
    }

    @Test
    public void replay1015_aHoldExpiryBesideTheMirrorClosesTheSurroundFirstAndTheMirrorComesBack() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror, recS);
        streaming(rear, pvR, recR);
        streaming(front, pvF, recF);
        settle();
        told.clear();

        at(1_000);
        host.mainForeground = false;
        host.startedWhileVisible = true;
        drop(Holder.PREVIEW);
        settle();
        assertEquals(1, lines("holding [left, back]").size());
        long expiry = 1_000 + ChannelRules.HOLD_MS;
        at(expiry - 1);
        assertTrue(surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        at(expiry);
        assertEquals("保持到点：只关环视", Arrays.asList("close surround-first"), surround.actions);
        assertTrue(rear.actions.isEmpty() && front.actions.isEmpty());
        at(expiry + 150);
        closed(surround);
        settle();
        assertEquals("停了录：录像不再留着它，随相机关了", Arrays.asList("RECORD CLOSED"), surround.drops);
        assertEquals(Arrays.asList("close hold-over"), rear.actions);
        assertEquals(Arrays.asList("close hold-over"), front.actions);
        at(expiry + 250);
        closed(rear);
        closed(front);
        settle();
        assertEquals("环视开回来给后视镜", Arrays.asList("close surround-first", "open [MIRROR]"), surround.actions);
        at(expiry + 450);
        opened(surround);
        frame(surround);
        settle();
        assertEquals(1, lines("surroundFirst FRAMED gap=450 surround=150 cabins=[left, back]/HOLD_OVER/100").size());
        assertEquals(Arrays.asList("gone front CLOSED SURROUND_FIRST", "gone left CLOSED HOLD_OVER",
                "gone back CLOSED HOLD_OVER"), told("gone"));
        assertEquals(Arrays.asList("streaming front"), told("streaming"));
        assertTrue(lines("coupling").isEmpty());
        assertTrue(lines("stepEnded RESCUE").isEmpty());
        assertEquals("登记表没变：后视镜一直登记着", EnumSet.of(Holder.MIRROR), host.holders);
        assertEquals(0, view(s.snapshot(), SUR).attempts);
    }

    @Test
    public void aSurroundFirstCloseThatIsNotOpenedAgainSaysWhy() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        drop(Holder.PREVIEW);
        settle();
        at(10_000);
        drop(Holder.MIRROR);
        settle();
        at(ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("close surround-first"), surround.actions);
        at(ChannelRules.HOLD_MS + 100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close hold-over"), rear.actions);
        at(ChannelRules.HOLD_MS + 200);
        closed(rear);
        closed(front);
        settle();
        assertEquals("保持要开着：不再开回来", Arrays.asList("close surround-first"), surround.actions);
        assertEquals(Arrays.asList("surroundFirst UNWANTED gap=-1 surround=100 cabins=[left, back]/HOLD_OVER/100 open=-1"),
                lines("surroundFirst"));

        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        surround.actions.clear();
        rear.actions.clear();
        front.actions.clear();
        long t = ChannelRules.HOLD_MS + 1_000;
        at(t);
        drop(Holder.PREVIEW);
        settle();
        at(t + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("close surround-first"), surround.actions);
        exitApp();
        settle();
        assertTrue("手上那一步做完再关", rear.actions.isEmpty() && front.actions.isEmpty());
        at(t + ChannelRules.HOLD_MS + 100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close exit"), rear.actions);
        assertEquals(Arrays.asList("close exit"), front.actions);
        at(t + ChannelRules.HOLD_MS + 200);
        closed(rear);
        closed(front);
        settle();
        assertEquals(1, lines("surroundFirst WINDING gap=-1 surround=100 cabins=[left, back]/EXIT/100 open=-1").size());
        assertEquals(2, lines("surroundFirst").size());
        assertTrue(pipe.gone);
    }

    @Test
    public void aCabinTakenBesideTheSurroundCountsItsCloseAndMeasuresTheSurround() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        settle();
        surround.lastResultAt = T0 + 5_000;
        at(5_409);
        rear.closedNow();
        p.onLossClosed("1", 5_409);
        settle();
        assertEquals(Arrays.asList("recorded left CLOSE CLOSED ms=5409 kind=LOSS surround=STREAMING"), lines("recorded"));
        assertEquals(CameraTaken.Reason.Source.DISCONNECTED, records.get(0).reason.source);
        assertEquals(1, lines("coupling END LOSS [left] DISCONNECTED front gap=0 same last=-409/5000").size());
        assertTrue(surround.actions.isEmpty() && front.actions.isEmpty());
    }

    @Test
    public void theSurroundsOwnLossCloseIsCountedButNotCoupled() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        streaming(rear, recR);
        settle();
        surround.lose(now);
        p.onLossStarted("2", DEVICE_ERROR);
        settle();
        at(5_798);
        surround.closedNow();
        p.onLossClosed("2", 5_798);
        settle();
        assertEquals(Arrays.asList("recorded front CLOSE CLOSED ms=5798 kind=LOSS"), lines("recorded"));
        assertTrue(lines("coupling").isEmpty());
    }

    @Test
    public void aRescueKeepsMeasuringTheOtherLanesUntilTheNextStepStarts() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        streaming(rear, recR);
        settle();
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        s.wake();
        settle();
        assertEquals(1, rear.actions.size());
        assertTrue(rear.actions.get(0), rear.actions.get(0).startsWith("rebuild"));
        at(300);
        configured(rear, recR);
        frame(rear);
        settle();
        assertEquals(1, lines("stepEnded RESCUE left").size());
        assertTrue(lines("rescueAftermath").isEmpty());

        at(5_000);
        surround.gapMs = 2_000;
        pipe.plan(FRONT);
        declare(front, recF);
        s.onNeedsChanged();
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), front.actions);
        assertEquals(Arrays.asList("rescueAftermath left step=300 measured=5000 next=OPEN back front gap=2000 same"),
                lines("rescueAftermath"));
    }

    @Test
    public void anOpenRecordsWhichDeviceSinceTheHeadUnitReinitialisedTheSurround() {
        host.cameraHistory.reset("2", CameraHistory.Reset.TAKEN, 1_000L, 1_000L);
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        declare(rear, pvR);
        declare(front, pvF);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
        at(100);
        host.cameraHistory.opened("2", 2_000L);
        opened(surround);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        at(200);
        opened(rear);
        frame(rear);
        settle();
        assertEquals(Arrays.asList(
                "recorded front OPEN FRAMED ms=100 lineage=1/TAKEN",
                "recorded left OPEN FRAMED ms=100 surround=STREAMING lineage=1/TAKEN"), lines("recorded"));
    }

    @Test
    public void aRecordOutputRemovedByAnApplyIsDroppedOnceTheNewSessionIsUp() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS, recS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        assertTrue("不要了的活输出留着，不为它改", surround.actions.isEmpty());

        Out pvS2 = new Out(Kind.PREVIEW, "preview-2b");
        surround.declared.remove(pvS);
        surround.declared.add(pvS2);
        s.wake();
        settle();
        assertEquals(Arrays.asList("apply [PREVIEW]"), surround.actions);
        assertTrue("新会话还没配好：先不告诉", surround.drops.isEmpty());
        at(100);
        surround.busySince = now;
        surround.session = SingleCamera.SessionOutputs.NONE;
        s.wake();
        settle();
        assertTrue(surround.drops.isEmpty());
        at(400);
        configured(surround, pvS2);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("RECORD REMOVED"), surround.drops);
    }

    @Test
    public void aRecordOutputCarriedIntoACloseIsDroppedAsClosed() {
        host.foregroundService = false;
        streaming(surround, recS);
        settle();
        assertEquals("没人要、没有前台服务：不保持，环视单独关", Arrays.asList("close unwanted"), surround.actions);
        assertTrue(surround.drops.isEmpty());
        at(200);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("RECORD CLOSED"), surround.drops);
    }

    @Test
    public void aHandedOverCanvasIsReleasedOnlyOnceALaterApplyLeftItOut() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        List<String> released = new ArrayList<>();
        drop(Holder.PREVIEW);
        surround.declared.remove(pvS);
        p.handOver(SUR, pvS, () -> released.add("pvS"));
        settle();
        assertTrue("还挂在会话里：不放", released.isEmpty());
        assertTrue("留着的活输出不为它改会话", surround.actions.isEmpty());

        at(1_000);
        pipe.plan(SUR);
        declare(surround, recS);
        claim(Holder.RECORDING);
        settle();
        assertEquals(Arrays.asList("apply [RECORD]"), surround.actions);
        assertTrue("新会话还没配好：不放", released.isEmpty());
        at(1_100);
        surround.session = SingleCamera.SessionOutputs.NONE;
        s.wake();
        settle();
        assertTrue(released.isEmpty());
        at(1_400);
        configured(surround, recS);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("pvS"), released);
        at(5_000);
        assertEquals("只放一次", Arrays.asList("pvS"), released);
    }

    @Test
    public void aHandedOverCanvasCarriedIntoACloseIsReleasedWhenClosed() {
        host.foregroundService = false;
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        List<String> released = new ArrayList<>();
        drop(Holder.PREVIEW);
        surround.declared.remove(pvS);
        p.handOver(SUR, pvS, () -> released.add("pvS"));
        settle();
        assertEquals("没人要、没有前台服务：不保持，关", Arrays.asList("close unwanted"), surround.actions);
        assertTrue("还在关：不放", released.isEmpty());
        at(200);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("pvS"), released);
    }

    @Test
    public void aHandedOverCanvasNoSessionCarriesIsReleasedAtOnce() {
        settle();
        List<String> released = new ArrayList<>();
        p.handOver(SUR, pvS, () -> released.add("pvS"));
        p.handOver("nowhere", new Out(Kind.PREVIEW, "preview-x"), () -> released.add("x"));
        settle();
        assertEquals(Arrays.asList("pvS", "x"), released);
    }

    @Test
    public void aReclaimedCanvasIsNeverReleasedAndChangesNothing() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        List<String> released = new ArrayList<>();
        drop(Holder.PREVIEW);
        surround.declared.remove(pvS);
        p.handOver(SUR, pvS, () -> released.add("pvS"));
        assertTrue(p.reclaim(SUR, pvS));
        assertFalse("拿回过了", p.reclaim(SUR, pvS));
        surround.declared.add(pvS);
        claim(Holder.PREVIEW);
        settle();
        assertTrue("通道零变动", surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());

        host.foregroundService = false;
        drop(Holder.PREVIEW);
        settle();
        at(200);
        closed(surround);
        settle();
        assertTrue(surround.actions.contains("close unwanted"));
        assertTrue("接回的不归调度放", released.isEmpty());
    }

    @Test
    public void exitReleasesAHandedOverCanvasOnceItsLaneIsClosed() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        List<String> released = new ArrayList<>();
        drop(Holder.PREVIEW);
        surround.declared.remove(pvS);
        p.handOver(SUR, pvS, () -> released.add("pvS"));
        exitApp();
        settle();
        assertEquals(Arrays.asList("close exit"), surround.actions);
        assertTrue(released.isEmpty());
        at(300);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("pvS"), released);
        assertEquals(Arrays.asList("close exit"), rear.actions);
        at(400);
        closed(rear);
        closed(front);
        settle();
        assertTrue(pipe.gone);
        assertEquals("只放一次", Arrays.asList("pvS"), released);
    }

    @Test
    public void aClosedMirrorsCanvasLeavesTheRecordingSurroundAloneUntilALaterApply() {
        Out mirror = new Out(Kind.MIRROR, "mirror-a");
        pipe.plan(SUR);
        claim(Holder.RECORDING);
        claim(Holder.MIRROR);
        streaming(surround, mirror, recS);
        settle();
        assertTrue(surround.actions.isEmpty());
        List<String> released = new ArrayList<>();
        drop(Holder.MIRROR);
        surround.declared.remove(mirror);
        p.handOver(SUR, mirror, () -> released.add("mirror-a"));
        settle();
        at(10_000);
        assertTrue("环视一步不动：" + surround.actions, surround.actions.isEmpty());
        assertTrue("还挂在会话里：不放", released.isEmpty());
        assertTrue("录像输出没被摘", surround.drops.isEmpty());

        Out next = new Out(Kind.MIRROR, "mirror-b");
        declare(surround, next);
        claim(Holder.MIRROR);
        settle();
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]"), surround.actions);
        assertTrue("新会话还没配好：不放", released.isEmpty());
        at(10_300);
        configured(surround, next, recS);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("mirror-a"), released);
        at(15_000);
        assertEquals("只放一次", Arrays.asList("mirror-a"), released);
        assertTrue("座舱不受影响", rear.actions.isEmpty() && front.actions.isEmpty());
    }

    @Test
    public void anOutputTheCameraDroppedIsReportedAtOnce() {
        settle();
        p.onOutputDropped("2", recS, SingleCamera.Drop.CONFIG_FAILED);
        p.onOutputDropped("2", new Out(Kind.SIDE, "side-2"), SingleCamera.Drop.CONFIG_FAILED);
        p.onOutputDropped("2", new Out(Kind.HUD, "hud-2"), SingleCamera.Drop.CONFIG_FAILED);
        p.onOutputDropped("2", new Out(Kind.MIRROR, "mirror-2"), SingleCamera.Drop.CONFIG_FAILED);
        p.onOutputDropped("2", pvS, SingleCamera.Drop.RELEASED);
        assertEquals(Arrays.asList("RECORD CONFIG_FAILED", "SIDE CONFIG_FAILED", "HUD CONFIG_FAILED",
                "MIRROR CONFIG_FAILED"), surround.drops);
    }

    @Test
    public void eachSessionThatStreamsIsToldToRecordingOnce() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        declare(surround, recS);
        settle();
        assertEquals("关着的带着录像输出开", Arrays.asList("open [RECORD]"), surround.actions);
        at(300);
        opened(surround);
        settle();
        assertTrue("配好了还没出第一帧：不说", told("streaming").isEmpty());
        at(500);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("streaming front"), told("streaming"));
        at(ChannelRules.TICK_MS * 3);
        assertEquals("同一份会话只说一次", 1, told("streaming").size());

        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        declare(surround, mirror);
        claim(Holder.MIRROR);
        settle();
        assertEquals(2, surround.actions.size());
        assertTrue(surround.actions.get(1), surround.actions.get(1).startsWith("apply"));
        at(ChannelRules.TICK_MS * 3 + 300);
        configured(surround, mirror, recS);
        frame(surround);
        settle();
        assertEquals("新的一份会话出了画面：再说一次", 2, told("streaming").size());
    }

    @Test
    public void aLossIsToldAsGoneBeforeTheBlockingCloseEnds() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        streaming(rear, recR);
        settle();
        assertEquals(Arrays.asList("streaming front", "streaming left"), told("streaming"));
        told.clear();
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        settle();
        assertEquals(Arrays.asList("gone left LOST DISCONNECTED"), told("gone"));
        assertEquals(Arrays.asList("condition left RESCUING"), told("condition left"));
        at(5_400);
        rear.closedNow();
        p.onLossClosed("1", 5_400);
        settle();
        at(5_700);
        assertEquals(ChannelRules.Condition.TAKEN, p.condition(REAR));
        assertEquals(Arrays.asList("condition left RESCUING", "condition left TAKEN"), told("condition left"));
        assertEquals("关完不再说一次走了", 1, told("gone").size());
        assertTrue("别的路不受影响", told("gone front").isEmpty() && told("condition front").isEmpty());
    }

    @Test
    public void aCloseIsToldAsGone() {
        host.foregroundService = false;
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        settle();
        told.clear();
        drop(Holder.RECORDING);
        settle();
        assertEquals(Arrays.asList("close unwanted"), surround.actions);
        assertEquals("带着关的原因", Arrays.asList("gone front CLOSED UNWANTED"), told("gone"));
    }

    @Test
    public void aParkedRecorderOnALostLaneIsDroppedWhenTheCloseEnds() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        streaming(rear, recR);
        settle();
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        settle();
        at(5_000);
        rear.closedNow();
        p.onLossClosed("1", 5_000);
        settle();
        assertTrue("在录：同一个录制器等相机回来直接加入", rear.drops.isEmpty());

        drop(Holder.RECORDING);
        settle();
        assertEquals("关着的那一路：停录那一轮就派", Arrays.asList("RECORD CLOSED"), rear.drops);
        assertEquals(ChannelRules.OutState.KEPT, surround.states.get(recS).state);
        at(6_000);
        surround.lose(now);
        p.onLossStarted("2", DISCONNECTED);
        settle();
        assertTrue("关完之前不派", surround.drops.isEmpty());
        at(8_000);
        surround.closedNow();
        p.onLossClosed("2", 2_000);
        settle();
        assertEquals(Arrays.asList("RECORD CLOSED"), surround.drops);
    }

    @Test
    public void aRescueOfAStuckLaneIsToldAsGoneAndItsNextSessionAsStreaming() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        settle();
        told.clear();
        surround.progressAgeMs = CameraLiveness.STUCK_MS;
        s.wake();
        settle();
        assertEquals(1, surround.actions.size());
        assertTrue(surround.actions.get(0), surround.actions.get(0).startsWith("rebuild"));
        assertEquals(Arrays.asList("gone front RESCUED"), told("gone"));
        at(300);
        configured(surround, recS);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("streaming front"), told("streaming"));
        assertTrue("救的那一步照旧带着录像输出", surround.drops.isEmpty());
    }

    @Test
    public void theDarkReleasesBothCabinsKeepsTheirRecordersAndBringsTheSurroundBack() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        assertFalse("亮着：没放开", p.releasedByDark(REAR));
        told.clear();

        at(1_000);
        host.sentryArmed();
        host.screenOn = false;
        s.wake();
        settle();
        assertEquals("先单独关环视", Arrays.asList("close surround-first"), surround.actions);
        assertTrue("座舱等环视关完", rear.actions.isEmpty() && front.actions.isEmpty());
        assertTrue(p.releasedByDark(REAR) && p.releasedByDark(FRONT));
        assertFalse(p.releasedByDark(SUR));
        at(1_100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertEquals(1, lines("closing [left, back] DARK_RELEASE").size());
        assertEquals(Arrays.asList("gone front CLOSED SURROUND_FIRST", "gone left CLOSED DARK_RELEASE",
                "gone back CLOSED DARK_RELEASE"), told("gone"));

        at(1_200);
        closed(rear);
        closed(front);
        settle();
        assertTrue("录像留着它们：录制器停放，不派",
                rear.drops.isEmpty() && front.drops.isEmpty() && surround.drops.isEmpty());
        assertEquals(Arrays.asList("closeRound front | left, back"), lines("closeRound"));
        assertEquals("座舱关完环视开回来接着录", Arrays.asList("close surround-first", "open [RECORD]"), surround.actions);
        at(1_400);
        opened(surround);
        frame(surround);
        settle();
        assertEquals(1, lines("surroundFirst FRAMED gap=400").size());
        at(600_000);
        assertTrue("熄屏这段时间里什么都不动", surround.actions.size() == 2
                && rear.actions.size() == 1 && front.actions.size() == 1);
        assertTrue(rear.drops.isEmpty() && front.drops.isEmpty() && surround.drops.isEmpty());
        assertTrue("环视不在座舱旁边：不写关座舱时环视那几行",
                lines("coupling").isEmpty() && lines("closeAftermath").isEmpty());

        host.screenOn = true;
        s.wake();
        settle();
        assertEquals("亮屏：后座舱先回来，带着停放的录制器", Arrays.asList("close dark-release", "open [RECORD]"),
                rear.actions);
        assertEquals("一路一路来", Arrays.asList("close dark-release"), front.actions);
        assertFalse(p.releasedByDark(REAR));
        at(600_300);
        opened(rear);
        frame(rear);
        settle();
        assertEquals(Arrays.asList("close dark-release", "open [RECORD]"), front.actions);
        assertEquals("环视不再动", Arrays.asList("close surround-first", "open [RECORD]"), surround.actions);
    }

    @Test
    public void stoppingTheRecordingWhileTheCabinsAreDarkDropsTheirParkedRecorders() {
        host.mainForeground = false;
        host.startedWhileVisible = false;
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        host.sentryArmed();
        host.screenOn = false;
        s.wake();
        settle();
        assertEquals("用不了相机：座舱在环视旁边关", Arrays.asList("close dark-release"), rear.actions);
        assertTrue(surround.actions.isEmpty());
        at(100);
        closed(rear);
        closed(front);
        settle();
        assertTrue(rear.drops.isEmpty() && front.drops.isEmpty());
        assertEquals(Arrays.asList("closeRound null | left, back | others front gap=0 same"), lines("closeRound"));
        assertEquals(1, lines("coupling END PLANNED [left, back] DARK_RELEASE front gap=0 same").size());

        at(10_000);
        drop(Holder.RECORDING);
        settle();
        assertEquals(Arrays.asList("RECORD CLOSED"), rear.drops);
        assertEquals(Arrays.asList("RECORD CLOSED"), front.drops);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        assertTrue("环视关完之前不派", surround.drops.isEmpty());
        at(10_100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("RECORD CLOSED"), surround.drops);
        at(20_000);
        assertEquals("只说一次", Arrays.asList("RECORD CLOSED"), rear.drops);
        assertEquals(Arrays.asList("RECORD CLOSED"), surround.drops);
        assertTrue(lines("closeAftermath").isEmpty());
        at(30_000);
        assertTrue("醒的那一轮照旧是座舱那一轮开始关 + 30 秒", pipe.roundAt.contains(30_000L));
        assertTrue("关完（100）还不到 30 秒", lines("coupling AFTER_30S").isEmpty());
        at(100 + ChannelScheduler.AFTERMATH_MS + ChannelRules.TICK_MS);
        assertTrue(lines("closeAftermath").isEmpty());
        assertEquals("量到我们关环视那一刻（座舱那一轮开始关起 10 秒），会话照关之前的算", 1,
                lines("coupling AFTER_30S PLANNED [left, back] DARK_RELEASE front gap=0 same ours=CLOSE@10000").size());
        assertTrue(lines("coupling AFTER_30S").get(0).endsWith(" | others front gap=0 same ours=CLOSE@10000"));
    }

    @Test
    public void aWatchAfterATakeStopsMeasuringAtOurOwnStepOnTheLane() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        List<String> reports = new ArrayList<>();
        Consumer<List<ChannelScheduler.Other>> report = others -> reports.add(othersText(others));
        assertTrue(p.watchAfter("take 1", SUR, now, report));
        assertFalse("同一件只等一次", p.watchAfter("take 1", SUR, now, report));
        assertFalse("这一份管线里没有的一路", p.watchAfter("take 9", "nowhere", now, report));

        at(5_000);
        pipe.plan(SUR);
        declare(surround, recS);
        claim(Holder.RECORDING);
        settle();
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]"), surround.actions);
        at(5_300);
        configured(surround, mirror, recS);
        frame(surround);
        settle();

        at(ChannelScheduler.AFTERMATH_MS - 1);
        assertTrue(reports.isEmpty());
        at(ChannelScheduler.AFTERMATH_MS);
        assertEquals(Arrays.asList("front gap=0 same ours=APPLY@5000"), reports);
        assertTrue("量完了，同一路再被拿走又能排上", p.watchAfter("take 1", SUR, now, report));
    }

    @Test
    public void recordingHearsWhenTheDarkReleasesALaneAndWhenItGivesItBack() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        declare(rear, recR);
        host.absent("1");
        settle();
        assertEquals(ChannelRules.Condition.TAKEN, p.condition(REAR));
        told.clear();

        host.screenOn = false;
        s.wake();
        settle();
        assertEquals(Arrays.asList("condition left TAKEN"), told("condition left"));
        assertTrue(p.releasedByDark(REAR));
        at(5_000);
        assertEquals("没变不再说", 1, told("condition left").size());

        host.screenOn = true;
        s.wake();
        settle();
        assertEquals(Arrays.asList("condition left TAKEN", "condition left TAKEN"), told("condition left"));
        assertFalse(p.releasedByDark(REAR));
    }

    @Test
    public void aDarkPhotoOpensNoCamera() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        host.screenOn = false;
        s.wake();
        settle();
        assertEquals("预览熄屏不算：环视单独先关", Arrays.asList("close screen-off"), surround.actions);
        at(100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        at(200);
        closed(rear);
        closed(front);
        settle();
        assertTrue(p.excludedFromPhoto(REAR) && p.excludedFromPhoto(FRONT));
        assertTrue("关着的环视：不为拍照开", p.excludedFromPhoto(SUR));
        assertTrue(p.parkedDark());

        claim(Holder.PHOTO);
        settle();
        at(5_000);
        assertEquals("拍照不开相机", Arrays.asList("close screen-off"), surround.actions);
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertTrue(p.excludedFromPhoto(SUR));
    }

    @Test
    public void aDarkShorterThanThirtySecondsTouchesNoCamera() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        told.clear();
        int journalLines = journal.size();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        assertFalse("黑了还不到 30 秒：不算放开", p.releasedByDark(REAR));
        at(5_700);
        host.goLit();
        s.wake();
        settle();

        at(100_000);
        host.goDark();
        s.wake();
        settle();
        at(100_000 + ChannelRules.HOLD_MS - 1_000);
        assertFalse(p.releasedByDark(REAR) || p.releasedByDark(FRONT));
        host.goLit();
        s.wake();
        settle();
        at(300_000);

        assertTrue("一步不动：" + surround.actions + rear.actions + front.actions,
                surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        assertTrue("录像那一侧什么都没听说：" + told, told.isEmpty());
        assertTrue("录制器不停放、不派「随相机关了」", rear.drops.isEmpty() && front.drops.isEmpty());
        assertTrue(lines("closing").isEmpty() && lines("holding").isEmpty());
        assertEquals("黑匣子里通道这一侧一行都没有", journalLines, journal.size());
    }

    @Test
    public void theCabinsLeaveTheMomentTheScreenHasBeenDarkForThirtySeconds() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        told.clear();

        at(1_000);
        host.sentryArmed();
        host.goDark();
        host.darkAt = T0 + 500;
        s.wake();
        settle();
        at(500 + ChannelRules.HOLD_MS - 1);
        assertTrue("差 1 毫秒：不动", surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        assertFalse(p.releasedByDark(REAR));
        at(500 + ChannelRules.HOLD_MS);
        assertEquals("那一刻：先单独关环视", Arrays.asList("close surround-first"), surround.actions);
        assertTrue(rear.actions.isEmpty() && front.actions.isEmpty());
        assertTrue(p.releasedByDark(REAR) && p.releasedByDark(FRONT));
        assertFalse(p.releasedByDark(SUR));
        at(500 + ChannelRules.HOLD_MS + 120);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertEquals(1, lines("closing [left, back] DARK_RELEASE").size());
        assertEquals(Arrays.asList("gone front CLOSED SURROUND_FIRST", "gone left CLOSED DARK_RELEASE",
                "gone back CLOSED DARK_RELEASE"), told("gone"));
        at(500 + ChannelRules.HOLD_MS + 220);
        closed(rear);
        closed(front);
        settle();
        assertEquals("环视开回来照录", Arrays.asList("close surround-first", "open [RECORD]"), surround.actions);
    }

    @Test
    public void aDarkReleaseSealsTheRecordingLanesBeforeItClosesThem() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        pipe.writing.addAll(Arrays.asList(SUR, REAR, FRONT));
        host.sentry = 0;
        settle();
        told.clear();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release);
        assertTrue("先收尾：相机不动", surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        assertEquals(Arrays.asList("sealing [front] SCREEN_OFF"), lines("sealing"));
        assertEquals(Arrays.asList("sealing front SCREEN_OFF"), told("sealing"));
        assertFalse("收尾时不算能用：录像不在它上面再加入", p.usable(SUR));
        assertTrue("录像那一侧听到它的样子变了", told("condition front").size() >= 1);

        at(release + 400);
        pipe.writing.remove(SUR);
        s.wake();
        settle();
        assertEquals("封好了：照原样单独关", Arrays.asList("close screen-off"), surround.actions);
        assertEquals(Arrays.asList("gone front CLOSED SCREEN_OFF"), told("gone"));

        at(release + 520);
        closed(surround);
        settle();
        assertTrue("座舱先收尾", rear.actions.isEmpty() && front.actions.isEmpty());
        assertEquals(Arrays.asList("sealing [front] SCREEN_OFF", "sealing [left, back] DARK_RELEASE"),
                lines("sealing"));

        at(release + 900);
        pipe.writing.remove(REAR);
        pipe.writing.remove(FRONT);
        s.wake();
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertEquals(Arrays.asList("sealed front 400", "sealed left 380", "sealed back 380"), lines("sealed"));
        assertEquals(Arrays.asList("gone front CLOSED SCREEN_OFF", "gone left CLOSED DARK_RELEASE",
                "gone back CLOSED DARK_RELEASE"), told("gone"));

        at(release + 1_000);
        closed(rear);
        closed(front);
        settle();
        at(release + 3_000);
        List<String> rounds = lines("closeRound");
        assertEquals("收尾也在这一轮关里：照旧一行「环视 → 座舱」", 1, rounds.size());
        assertTrue(rounds.get(0), rounds.get(0).startsWith("closeRound front | "));
    }

    @Test
    public void aSealThatNeverFinishesStopsHoldingTheCloseAfterFiveSeconds() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        pipe.writing.add(SUR);
        host.sentry = 0;
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release + ChannelRules.SEAL_MAX_MS - 1);
        assertTrue(surround.actions.isEmpty());
        at(release + ChannelRules.SEAL_MAX_MS);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        assertEquals(Arrays.asList("sealed front " + ChannelRules.SEAL_MAX_MS + " timedOut"), lines("sealed"));
    }

    @Test
    public void lightingTheScreenDuringASealCallsTheCloseOff() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        pipe.writing.add(SUR);
        host.sentry = 0;
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release);
        assertFalse(p.usable(SUR));
        told.clear();

        at(release + 300);
        pipe.writing.remove(SUR);
        host.goLit();
        s.wake();
        settle();
        at(release + 5_000);
        assertTrue("不关了：相机不动", surround.actions.isEmpty());
        assertEquals(Arrays.asList("sealCalledOff front 300"), lines("sealCalledOff"));
        assertTrue("又能用了：录像接着加入", p.usable(SUR));
        assertTrue("录像那一侧听到它的样子变了", told("condition front").size() >= 1);
    }

    @Test
    public void theCabinsLeaveTheMomentTheScreenHasBeenDarkForThirtySecondsNotKeptReleasesAllThreeWithNoReopen() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        host.sentry = 0;
        settle();
        told.clear();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS - 1);
        assertTrue(surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        assertFalse(p.releasedByDark(SUR));
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals("那一刻：环视先单独关，原因是熄屏", Arrays.asList("close screen-off"), surround.actions);
        assertTrue(rear.actions.isEmpty() && front.actions.isEmpty());
        assertTrue(p.releasedByDark(SUR) && p.releasedByDark(REAR) && p.releasedByDark(FRONT));
        assertEquals(Arrays.asList("surroundInDark RELEASED DARK_ONSET sentry=0 records"), lines("surroundInDark"));
        at(1_000 + ChannelRules.HOLD_MS + 120);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertEquals(Arrays.asList("gone front CLOSED SCREEN_OFF", "gone left CLOSED DARK_RELEASE",
                "gone back CLOSED DARK_RELEASE"), told("gone"));
        at(1_000 + ChannelRules.HOLD_MS + 220);
        closed(rear);
        closed(front);
        settle();
        at(600_000);
        assertEquals("不开回来", Arrays.asList("close screen-off"), surround.actions);
        assertEquals(1, rear.actions.size());
        assertEquals(1, front.actions.size());
        assertTrue("录制器都停放着：不派", surround.drops.isEmpty() && rear.drops.isEmpty() && front.drops.isEmpty());
    }

    @Test
    public void theHeadUnitSleepingDoesNotWaitThirtySeconds() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(6_000);
        assertTrue(surround.actions.isEmpty() && rear.actions.isEmpty());
        host.androidOff = true;
        host.sleeps = true;
        s.onNeedsChanged();
        settle();
        assertEquals("当场按次序关：环视单独先关", Arrays.asList("close head-unit-sleeps"), surround.actions);
        assertTrue(rear.actions.isEmpty());
        at(6_100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close head-unit-sleeps"), rear.actions);
        assertEquals(Arrays.asList("close head-unit-sleeps"), front.actions);
    }

    @Test
    public void androidGoingOffWhileDarkReleasesEverythingEvenWithSentryArmed() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        host.sentryArmed();
        settle();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(6_000);
        host.androidOff = true;
        s.wake();
        settle();
        assertEquals("当场：环视先单独关", Arrays.asList("close screen-off"), surround.actions);
        assertTrue(rear.actions.isEmpty() && front.actions.isEmpty());
        assertEquals(Arrays.asList("surroundInDark RELEASED ANDROID_OFF sentry=2 records"), lines("surroundInDark"));
        at(6_100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        at(6_200);
        closed(rear);
        closed(front);
        settle();
        at(60_000);
        assertEquals("不开回来", Arrays.asList("close screen-off"), surround.actions);

        host.androidOff = false;
        s.wake();
        at(120_000);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        assertTrue(p.releasedByDark(SUR));
    }

    @Test
    public void aRecordingStoppedAtTenSecondsLeavesTheCamerasUntilThirtySeconds() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        host.keep = false;
        settle();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(11_000);
        drop(Holder.RECORDING);
        settle();
        assertEquals("没人要了：保持（到屏幕黑满 30 秒）", 1, lines("holding").size());
        at(1_000 + ChannelRules.HOLD_MS - 1);
        assertTrue(surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        assertTrue("座舱等环视先关完", rear.actions.isEmpty());
        assertEquals(Arrays.asList("surroundInDark RELEASED DARK_ONSET sentry=null keepOff"), lines("surroundInDark"));
        at(1_000 + ChannelRules.HOLD_MS + 100);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
    }

    @Test
    public void aStartInTheFirstThirtySecondsOfDarkLeavesTheClosedCabinsClosed() {
        settle();
        at(1_000);
        host.sentryArmed();
        host.goDark();
        s.wake();
        settle();
        assertTrue("关着的座舱黑着不开：算熄屏放开", p.releasedByDark(REAR) && p.releasedByDark(FRONT));
        assertFalse(p.releasedByDark(SUR));

        at(7_000);
        pipe.plan(SUR, REAR, FRONT);
        declare(surround, recS);
        declare(rear, recR);
        declare(front, recF);
        claim(Holder.RECORDING);
        settle();
        assertEquals("只开环视", Arrays.asList("open [RECORD]"), surround.actions);
        at(7_300);
        opened(surround);
        frame(surround);
        settle();
        at(1_000 + ChannelRules.HOLD_MS + 5_000);
        assertTrue("座舱一直没开：" + rear.actions + front.actions, rear.actions.isEmpty() && front.actions.isEmpty());
        assertTrue(lines("closing").isEmpty());
        assertTrue(p.releasedByDark(REAR) && p.releasedByDark(FRONT));

        host.goLit();
        s.wake();
        settle();
        assertEquals("亮了：后座舱先开", Arrays.asList("open [RECORD]"), rear.actions);
        assertTrue("一路一路来", front.actions.isEmpty());
        assertFalse(p.releasedByDark(REAR) || p.releasedByDark(FRONT));
    }

    @Test
    public void replay1014_sentryArmedAtWakeOpensTheSurroundWhenRecordingArrives() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        host.sentry = 0;
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        at(release + 100);
        closed(surround);
        settle();
        at(release + 200);
        closed(rear);
        closed(front);
        settle();

        at(60_000);
        host.androidOff = true;
        host.sleeps = true;
        s.onNeedsChanged();
        settle();
        drop(Holder.RECORDING);
        settle();

        at(3_600_000);
        host.sentryArmed();
        host.androidOff = false;
        host.sleeps = false;
        s.onNeedsChanged();
        settle();
        assertEquals("录像还没回来：不开", Arrays.asList("close screen-off"), surround.actions);
        at(3_604_500);
        claim(Holder.RECORDING);
        settle();
        assertEquals("录像一登记：环视开起来录", Arrays.asList("close screen-off", "open [RECORD]"), surround.actions);
        assertEquals(Arrays.asList("close dark-release"), rear.actions);
        assertEquals(Arrays.asList("close dark-release"), front.actions);
        assertEquals(Arrays.asList("surroundInDark RELEASED DARK_ONSET sentry=0 records",
                "surroundInDark KEPT SENTRY_ON sentry=2"), lines("surroundInDark"));
        assertEquals("发给录像协调器：留着，原因是哨兵变成开（醒来读到的也算）", ChannelRules.SurroundInDark.KEPT,
                s.verdict());
        assertEquals(ChannelRules.Event.Cause.SENTRY_ON, s.verdictCause());
    }

    @Test
    public void aStartWhileTheScreenIsUnknownWaitsThenOpensOnceKnown() {
        host.known = false;
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        declare(rear, pvR);
        declare(front, pvF);
        settle();
        at(1_000);
        assertTrue(surround.actions.isEmpty() && rear.actions.isEmpty() && front.actions.isEmpty());
        assertEquals(Arrays.asList("waiting SCREEN_UNKNOWN " + SUR), lines("waiting SCREEN_UNKNOWN"));
        assertTrue("不写成用不了相机", lines("deferred").isEmpty());
        assertFalse(s.snapshot().screenKnown);
        host.known = true;
        s.wake();
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
    }

    @Test
    public void surroundInDarkJournalLines() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        long release = 1_000 + ChannelRules.HOLD_MS;
        at(release);
        assertTrue("留着：一步不动", surround.actions.isEmpty());
        host.sentry = 0;
        s.wake();
        settle();
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        at(release + 100);
        closed(surround);
        settle();
        at(120_000);
        host.sentry = null;
        s.wake();
        settle();
        host.sentry = 1;
        s.wake();
        settle();
        assertEquals(Arrays.asList("close screen-off", "open [RECORD]"), surround.actions);
        at(120_300);
        opened(surround);
        frame(surround);
        settle();
        at(200_000);
        host.androidOff = true;
        s.wake();
        settle();
        assertEquals(Arrays.asList("close screen-off", "open [RECORD]", "close screen-off"), surround.actions);
        at(300_000);
        assertEquals(Arrays.asList(
                "surroundInDark KEPT DARK_ONSET sentry=2 records",
                "surroundInDark RELEASED SENTRY_OFF sentry=0 records",
                "surroundInDark KEPT SENTRY_ON sentry=1 records",
                "surroundInDark RELEASED ANDROID_OFF sentry=1 records"), lines("surroundInDark"));
    }

    @Test
    public void theSurroundInDarkLineTellsAPlanWithoutTheSurroundFromNotRecording() {
        claim(Holder.RECORDING);
        pipe.plan(REAR, FRONT);
        streaming(rear, recR);
        streaming(front, recF);
        host.sentryArmed();
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("surroundInDark KEPT DARK_ONSET sentry=2 notInPlan"), lines("surroundInDark"));
    }

    @Test
    public void theSurroundInDarkSurvivesAPipelineRebuildButNotAProcessStart() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(ChannelRules.SurroundInDark.KEPT, s.snapshot().surroundInDark);
        assertTrue(s.snapshot().surroundKept);

        p.retire();
        ChannelScheduler.Pipeline next = rebuilt(new FakePipe(), SUR, new FakePort("2"), REAR, new FakePort("1"));
        assertFalse("排着、第一轮之前：环视照旧留着", next.releasedByDark(SUR));
        assertTrue("座舱照旧放开", next.releasedByDark(REAR));
        at(1_000 + ChannelRules.HOLD_MS + 5_000);
        assertEquals(ChannelRules.SurroundInDark.KEPT, s.snapshot().surroundInDark);

        ChannelScheduler fresh = scheduler();
        ChannelScheduler.Pipeline again = register(fresh, new FakePipe(), false);
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(SUR, new FakePort("2"));
        again.setLanes(lanes);
        assertTrue("进程刚起来、黑着：放开", again.releasedByDark(SUR));
    }

    @Test
    public void roundsBeforeTheLanesArriveKeepTheSurroundInDark() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        long kept = 1_000 + ChannelRules.HOLD_MS;
        at(kept);
        assertTrue(s.snapshot().surroundKept);

        p.retire();
        FakePipe second = new FakePipe();
        second.plan(SUR);
        ChannelScheduler.Pipeline next = rebuilt(second);
        s.wake();
        at(kept + 1_000);
        assertEquals("交各路之前的那几轮", ChannelRules.SurroundInDark.KEPT, s.snapshot().surroundInDark);
        assertEquals(Arrays.asList("close rebuild"), surround.actions);

        FakePort newSurround = new FakePort("2");
        declare(newSurround, recS);
        newSurround.pipe = next;
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(SUR, newSurround);
        next.setLanes(lanes);
        assertFalse("交了各路：调度记着的那一份还是留着", next.releasedByDark(SUR));
        at(kept + 1_100);
        closed(surround);
        at(kept + 5_000);
        assertEquals(ChannelRules.SurroundInDark.KEPT, s.snapshot().surroundInDark);
        assertEquals("新的那一份开起来录", Arrays.asList("open [RECORD]"), newSurround.actions);
    }

    @Test
    public void theHeadUnitSleepReleaseSurvivesARebuildAtTheWake() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertTrue(s.snapshot().surroundKept);

        at(60_000);
        host.sentry = null;
        s.wake();
        settle();
        assertTrue(s.snapshot().surroundKept);
        host.androidOff = true;
        host.sleeps = true;
        s.onNeedsChanged();
        settle();
        assertEquals(Arrays.asList("close head-unit-sleeps"), surround.actions);
        at(60_100);
        closed(surround);
        settle();
        assertEquals(ChannelRules.SurroundInDark.RELEASED, s.snapshot().surroundInDark);

        at(3_600_000);
        host.androidOff = false;
        host.sleeps = false;
        host.sentryArmed();
        p.retire();
        FakePipe second = new FakePipe();
        second.plan(SUR);
        FakePort newSurround = new FakePort("2");
        declare(newSurround, recS);
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, newSurround);
        assertTrue("醒来不算变成开：环视还是放开", next.releasedByDark(SUR));
        s.wake();
        at(3_660_000);
        assertEquals(ChannelRules.SurroundInDark.RELEASED, s.snapshot().surroundInDark);
        assertTrue("不开：" + newSurround.actions, newSurround.actions.isEmpty());
        assertTrue("旧的那一份关完了，换上了新的一份", pipe.gone);
    }

    private void listenToVerdict() {
        s.setVerdictListener(() -> {
            String line = s.verdict() + " " + s.verdictCause();
            verdicts.add(line);
            told.add("verdict " + line);
        });
    }

    @Test
    public void theVerdictIsPublishedOncePerChangeWithItsCause() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        assertEquals("亮着", ChannelRules.SurroundInDark.LIT, s.verdict());
        listenToVerdict();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS - 1);
        assertTrue("头 30 秒：照亮着算，不发", verdicts.isEmpty());
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("KEPT DARK_ONSET"), verdicts);
        at(1_000 + ChannelRules.HOLD_MS + 20_000);
        assertEquals("空转的那几轮不发", 1, verdicts.size());

        host.sentry = 0;
        s.wake();
        settle();
        at(60_000);
        host.sentry = 1;
        s.wake();
        settle();
        at(90_000);
        host.androidOff = true;
        s.wake();
        settle();
        at(120_000);
        host.goLit();
        s.wake();
        settle();
        at(150_000);
        assertEquals(Arrays.asList("KEPT DARK_ONSET", "RELEASED SENTRY_OFF", "KEPT SENTRY_ON", "RELEASED ANDROID_OFF",
                "LIT null"), verdicts);
    }

    @Test
    public void settingAndDrivingChangesWhileDarkArePublishedWithoutASentryCause() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        listenToVerdict();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        host.keep = false;
        s.wake();
        settle();
        at(40_000);
        host.keep = true;
        s.wake();
        settle();
        at(50_000);
        host.driving = true;
        s.wake();
        settle();
        at(60_000);
        host.sentry = 0;
        host.driving = false;
        s.wake();
        settle();
        at(70_000);
        assertEquals(Arrays.asList("KEPT DARK_ONSET", "RELEASED null", "KEPT null", "LIT null", "RELEASED DARK_ONSET"),
                verdicts);
    }

    @Test
    public void theVerdictIsPublishedBeforeTheLanesAreToldInTheOnsetRound() {
        host.frontCabinOneShot = true;
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        host.sentry = 0;
        settle();
        List<Integer> retiredWhenPublished = new ArrayList<>();
        s.setVerdictListener(() -> {
            told.add("verdict " + s.verdict() + " " + s.verdictCause());
            retiredWhenPublished.add(pipe.frontRetired.size());
        });
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        told.clear();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("close screen-off"), surround.actions);
        assertEquals("verdict RELEASED DARK_ONSET", told.get(0));
        assertFalse("同一轮里告诉了录像那一侧：" + told, told("condition").isEmpty());
        assertEquals("前座舱同一轮去掉，在发决定之后", Arrays.asList(FRONT), pipe.frontRetired);
        assertEquals(Arrays.asList(0), retiredWhenPublished);
    }

    @Test
    public void anExitingSchedulerPublishesNothing() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        settle();
        listenToVerdict();
        s.exit();
        host.screenOn = false;
        host.darkAt = 0;
        s.wake();
        settle();
        at(5_000);
        assertTrue(verdicts.isEmpty());
        assertEquals(ChannelRules.SurroundInDark.LIT, s.verdict());
    }

    @Test
    public void aRebuildPublishesNothingNew() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        listenToVerdict();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("KEPT DARK_ONSET"), verdicts);

        p.retire();
        ChannelScheduler.Pipeline next = rebuilt(new FakePipe());
        s.wake();
        at(1_000 + ChannelRules.HOLD_MS + 1_000);
        FakePort newSurround = new FakePort("2");
        newSurround.pipe = next;
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(SUR, newSurround);
        next.setLanes(lanes);
        at(1_000 + ChannelRules.HOLD_MS + 10_000);
        closed(surround);
        at(1_000 + ChannelRules.HOLD_MS + 20_000);
        assertTrue("换上了新的一份", pipe.gone);
        assertEquals(Arrays.asList("KEPT DARK_ONSET"), verdicts);
        assertEquals(ChannelRules.SurroundInDark.KEPT, s.verdict());
    }

    @Test
    public void anUnknownScreenPublishesOnlyTheHeadUnitSleeping() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.sentryArmed();
        settle();
        listenToVerdict();
        host.known = false;
        host.screenOn = false;
        host.darkAt = 0;
        s.wake();
        settle();
        at(5_000);
        assertTrue("不知道：不发", verdicts.isEmpty());
        host.androidOff = true;
        s.wake();
        settle();
        assertEquals(Arrays.asList("RELEASED ANDROID_OFF"), verdicts);
    }

    @Test
    public void keepRecordingOffStopsTheRecordingWhenTheChannelCountsTheScreenDark() {
        listenToVerdict();
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.keep = false;
        host.sentry = 0;
        settle();
        verdicts.clear();

        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS - 1);
        assertEquals("头 30 秒照亮着算", ChannelRules.RecordInDark.LIT, s.recordVerdict());
        assertTrue(verdicts.isEmpty());
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(ChannelRules.RecordInDark.SETTING_OFF, s.recordVerdict());
        assertEquals("发了一次", 1, verdicts.size());
    }

    @Test
    public void drivingInTheDarkKeepsTheSurroundRecordingOnlyWithKeepRecording() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        host.driving = true;
        settle();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(ChannelRules.SurroundInDark.LIT, s.verdict());
        assertEquals(ChannelRules.RecordInDark.KEEP, s.recordVerdict());
        host.keep = false;
        s.wake();
        settle();
        assertEquals(ChannelRules.RecordInDark.SETTING_OFF, s.recordVerdict());
        host.keep = true;
        s.wake();
        settle();
        assertEquals(ChannelRules.RecordInDark.KEEP, s.recordVerdict());
    }

    @Test
    public void aFreshSchedulerStartsReleasedWithoutACause() {
        settle();
        assertEquals(ChannelRules.SurroundInDark.LIT, s.verdict());
        listenToVerdict();
        ChannelScheduler fresh = scheduler();
        assertEquals(ChannelRules.SurroundInDark.RELEASED, fresh.verdict());
        assertNull(fresh.verdictCause());
        fresh.wake();
        settle();
        assertEquals("还没有管线：空的那一份不判、不发", ChannelRules.SurroundInDark.RELEASED, fresh.verdict());
        register(fresh, new FakePipe(), false);
        settle();
        assertEquals("第一份管线那一轮：亮着，发了一次 LIT", ChannelRules.SurroundInDark.LIT, fresh.verdict());
        assertTrue("挂在另一个调度上的监听者听不到", verdicts.isEmpty());
    }

    @Test
    public void aProcessStartingInTheDarkPublishesNothingAndReadsReleased() {
        listenToVerdict();
        host.screenOn = false;
        host.darkAt = 0;
        host.sentryArmed();
        s.wake();
        settle();
        at(10_000);
        assertTrue(verdicts.isEmpty());
        assertEquals(ChannelRules.SurroundInDark.RELEASED, s.verdict());
        assertNull(s.verdictCause());
    }

    @Test
    public void beforeAnyPipelineTheDarkIsNotJudged() {
        FakePoster quiet = new FakePoster();
        ChannelScheduler fresh = new ChannelScheduler(() -> now, quiet, host, rounds);
        List<String> heard = new ArrayList<>();
        fresh.setVerdictListener(() -> heard.add(fresh.verdict() + " " + fresh.verdictCause()));
        host.screenOn = false;
        host.darkAt = 0;
        host.sentry = 0;
        fresh.wake();
        quiet.runUntil(now);
        assertTrue("空的那一份不按时醒", quiet.tasks.isEmpty());
        quiet.runUntil(T0 + 5_000);
        host.sentryArmed();
        fresh.wake();
        quiet.runUntil(now);
        assertTrue(heard.isEmpty());
        assertEquals(ChannelRules.SurroundInDark.RELEASED, fresh.verdict());
        assertNull(fresh.verdictCause());
        assertTrue(quiet.tasks.isEmpty());

        host.holders.add(Holder.RECORDING);
        fresh.onNeedsChanged();
        FakePipe first = new FakePipe();
        first.plan(SUR);
        FakePort s2 = new FakePort("2");
        declare(s2, recS);
        ChannelScheduler.Pipeline handle = register(fresh, first, false);
        s2.pipe = handle;
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(SUR, s2);
        handle.setLanes(lanes);
        quiet.runUntil(T0 + 60_000);
        assertTrue("第一份管线照进程刚起来的样子起：不开环视", s2.actions.isEmpty());
        assertTrue("不发决定", heard.isEmpty());
        assertEquals(ChannelRules.SurroundInDark.RELEASED, fresh.snapshot().surroundInDark);
        assertTrue(handle.releasedByDark(SUR));
    }

    @Test
    public void asksEveryThirtySecondsWithoutOpeningAndSamplesTheBlackBox() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        host.absent("1");
        settle();
        assertEquals(1, lines("recognized left absent").size());
        assertEquals("刚判成被拿着、有人要：马上问", 1, host.asks.size());
        host.answer();
        at(ChannelRules.ASK_EVERY_MS - 1);
        assertEquals(1, host.asks.size());
        at(ChannelRules.ASK_EVERY_MS);
        assertEquals(2, host.asks.size());
        for (int i = 2; i < 12; i++) {
            host.answer();
            at(i * ChannelRules.ASK_EVERY_MS);
        }
        host.answer();
        List<String> asked = lines("asked left");
        assertEquals(12, asked.size());
        assertEquals("asked left 1 important", asked.get(0));
        assertEquals("asked left 2 quiet", asked.get(1));
        assertEquals("asked left 11 important", asked.get(10));
        assertTrue("被拿着的时候一次都不开", rear.actions.isEmpty());

        drop(Holder.PREVIEW);
        settle();
        int asks = host.asks.size();
        at(12 * ChannelRules.ASK_EVERY_MS + 60_000);
        assertEquals("没人要它了：不问", asks, host.asks.size());
    }

    @Test
    public void anAccessPriorityChangeAsksAtOnceButNeverOpens() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        host.busyNotOurs("1");
        settle();
        assertEquals(1, host.asks.size());
        host.answer();
        at(5_000);
        s.askNow();
        settle();
        assertEquals(2, host.asks.size());
        assertTrue(rear.actions.isEmpty());
    }

    @Test
    public void exitRaisesClosingAnywhereAtOnceAndLowersItOnlyWhenTheLastLaneClosed() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        declare(rear, pvR);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        assertFalse(s.closing());

        exitApp();
        assertTrue("exit() 之后当场为真", s.closing());
        settle();
        assertEquals(1, lines("exit left OPEN").size());
        assertTrue("手上那一步做完之前不关", surround.actions.isEmpty());
        at(400);
        opened(rear);
        frame(rear);
        settle();
        assertEquals(Arrays.asList("close exit"), surround.actions);
        assertTrue(s.closing());
        at(500);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]", "close exit"), rear.actions);
        assertEquals(Arrays.asList("close exit"), front.actions);
        at(600);
        closed(rear);
        settle();
        assertTrue("还有一路没关完", s.closing());
        at(700);
        closed(front);
        settle();
        assertFalse("最后一路关完才变假", s.closing());
        assertTrue(pipe.gone);
        assertEquals(1, lines("closeRound front | left, back").size());
    }

    @Test
    public void theHeadUnitSleepingWaitsOneSecondForTheStepInHandThenClosesInOrder() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(front, recF);
        declare(rear, recR);
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), rear.actions);

        at(100);
        host.sleeps = true;
        s.onNeedsChanged();
        assertTrue("发布的那一刻就为真", s.closing());
        settle();
        assertEquals(1, lines("sleep left OPEN").size());
        at(100 + ChannelRules.SLEEP_GRACE_MS - 1);
        assertTrue("1 秒宽限里不动", surround.actions.isEmpty());
        assertTrue(s.closing());
        at(100 + ChannelRules.SLEEP_GRACE_MS);
        assertEquals("等满 1 秒：环视单独先关", Arrays.asList("close head-unit-sleeps"), surround.actions);
        assertTrue(front.actions.isEmpty());
        at(1_300);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close head-unit-sleeps"), front.actions);
        assertEquals("开到一半的那一路也一起关", Arrays.asList("open [RECORD]", "close head-unit-sleeps"),
                rear.actions);
        at(1_400);
        closed(rear);
        closed(front);
        settle();
        assertFalse(s.closing());
        assertFalse("车机要睡不停调度（亮屏还要用）", pipe.gone);

        host.sleeps = false;
        s.onNeedsChanged();
        at(5_000);
        assertFalse(s.closing());
        assertEquals(Arrays.asList("close head-unit-sleeps", "open [RECORD]"), surround.actions);
    }

    @Test
    public void screenOnClearsTheSleepWhileNothingCloses() {
        settle();
        host.sleeps = true;
        s.onNeedsChanged();
        assertTrue(s.closing());
        host.sleeps = false;
        s.onNeedsChanged();
        settle();
        assertFalse(s.closing());
    }

    @Test
    public void aCloseWaiterRunsOnceWhenTheLastLaneClosedAndAtOnceWhenNothingCloses() {
        List<String> calls = new ArrayList<>();
        s.whenClosed(() -> calls.add("idle"));
        assertEquals("没有在关的：当场叫", Arrays.asList("idle"), calls);

        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        host.sleeps = true;
        s.onNeedsChanged();
        Runnable cancelled = () -> calls.add("cancelled");
        s.whenClosed(() -> calls.add("closed"));
        s.whenClosed(cancelled);
        s.cancelWhenClosed(cancelled);
        settle();
        assertEquals("环视单独先关", Arrays.asList("close head-unit-sleeps"), surround.actions);
        assertEquals("还在关：不叫", Arrays.asList("idle"), calls);
        at(200);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close head-unit-sleeps"), rear.actions);
        assertEquals("座舱还没关完", Arrays.asList("idle"), calls);
        at(300);
        closed(rear);
        closed(front);
        settle();
        assertFalse(s.closing());
        assertEquals("最后一路关完的那一轮叫", Arrays.asList("idle", "closed"), calls);
        at(10_000);
        assertEquals("只叫一次", Arrays.asList("idle", "closed"), calls);
    }

    @Test
    public void aStuckCloseOnExitKeepsClosingAnywhereOnlyUntilTheCap() {
        claim(Holder.MIRROR);
        streaming(surround, pvS);
        settle();
        exitApp();
        settle();
        assertEquals(Arrays.asList("close exit"), surround.actions);
        assertTrue(s.closing());

        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals("满 60 秒：换下去，那一路当孤儿", 1, lines("swapped").size());
        assertTrue(lines("swapped").get(0).contains("none orphans front 2"));
        assertFalse("还有一轮没结束：没放完", pipe.gone);
        assertTrue(s.closing());
        at(ChannelRules.EXIT_WAIT_MAX_MS - 1);
        assertTrue(s.closing());
        at(ChannelRules.EXIT_WAIT_MAX_MS);
        assertFalse("关卡死的那一下最多算这么久", s.closing());

        at(ChannelRules.EXIT_WAIT_MAX_MS + 10_000);
        closed(surround);
        settle();
        assertTrue(pipe.gone);
        assertEquals(Arrays.asList("stray 2 closed"), lines("stray"));
    }

    @Test
    public void wordsJustAfterOurOwnCloseStillCountAsOurs() {
        host.foregroundService = false;
        streaming(surround, pvS);
        settle();
        assertEquals(Arrays.asList("close unwanted"), surround.actions);
        assertTrue("在关：我们的", s.ourStepInFlight("2"));
        at(200);
        closed(surround);
        assertTrue("刚关完：还算我们的", s.ourStepInFlight("2"));
        at(200 + ChannelScheduler.OWN_WORD_GRACE_MS - 1);
        assertTrue(s.ourStepInFlight("2"));
        at(200 + ChannelScheduler.OWN_WORD_GRACE_MS);
        assertFalse(s.ourStepInFlight("2"));
    }

    @Test
    public void aRebuiltPipelineDoesNotOpenALaneOthersHoldBehindAnOldOursWord() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        host.words.put("2", new CameraAvailabilityWatch.Word(false, false, true, elapsed(now - 600_000)));
        claim(Holder.MIRROR);
        declare(surround, mirror);
        settle();
        assertEquals(Arrays.asList("recognized front busy"), lines("recognized"));
        assertTrue("一次也不试开", surround.actions.isEmpty());
        assertEquals("有人要：马上问", 1, host.asks.size());
        host.answer();
        at(ChannelRules.ASK_EVERY_MS);
        assertEquals(2, host.asks.size());
        assertTrue(surround.actions.isEmpty());

        at(40_000);
        say(surround, true, false);
        s.wake();
        settle();
        assertEquals(1, lines("released front TAKEN").size());
        at(40_000 + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [MIRROR]"), surround.actions);
    }

    @Test
    public void anOursWordWhileTheOldPipelineIsStillClosingIsNotTakenForOthers() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        p.retire();
        FakePort fresh = new FakePort("2");
        declare(fresh, mirror);
        rebuilt(new FakePipe(), SUR, fresh);
        settle();
        assertEquals(Arrays.asList("close rebuild"), surround.actions);
        assertTrue("旧的那一份还在关：那一句还算我们的", lines("recognized").isEmpty());
        assertTrue(fresh.actions.isEmpty());

        at(1_000);
        closed(surround);
        at(1_000 + ChannelRules.TICK_MS * 2);
        assertEquals(Arrays.asList("open [MIRROR]"), fresh.actions);
        assertTrue(lines("recognized").isEmpty());
    }

    @Test
    public void aNormalExitThenAnImmediateReopenOpensOnlyAfterTheOldRoundEnds() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        exitApp();
        settle();
        assertEquals(Arrays.asList("close exit"), surround.actions);

        s.resumeAfterExit();
        FakePort fresh = new FakePort("2");
        declare(fresh, mirror);
        FakePipe second = new FakePipe();
        rebuilt(second, SUR, fresh);
        settle();
        assertTrue("旧的那一轮还没结束：不开", fresh.actions.isEmpty());
        assertSame(surround, rounds.live("2").owner);

        at(1_000);
        closed(surround);
        assertNull("旧的那一轮结束了", rounds.live("2"));
        at(1_000 + ChannelRules.TICK_MS * 2);
        assertEquals(Arrays.asList("open [MIRROR]"), fresh.actions);
        assertSame(fresh, rounds.live("2").owner);
        assertEquals(0, fresh.heldRefusals);
        assertTrue(lines("held ").isEmpty());
        assertEquals(1, lines("exit ").size());
        assertEquals(1, lines("resumed").size());
        assertEquals("退出不算了，旧的那一份还在换下去：补上它那一行", Arrays.asList("retiring " + SUR + " CLOSE"),
                lines("retiring"));
        assertTrue("先写主界面又回来了", journal.indexOf("resumed") < journal.indexOf("retiring " + SUR + " CLOSE"));
        assertEquals(1, lines("swapped").size());
        assertTrue(pipe.gone);
        assertFalse(second.gone);
        assertFalse(s.closing());
    }

    @Test
    public void aRebuiltPipelineNeverOpensACameraTheOldPipelinesRoundStillHolds() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        claim(Holder.PREVIEW);
        streaming(surround, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        p.retire();
        FakePipe second = new FakePipe();
        FakePort newSurround = new FakePort("2");
        FakePort newRear = new FakePort("1");
        FakePort newFront = new FakePort("0");
        declare(newSurround, mirror);
        declare(newRear, new Out(Kind.PREVIEW, "preview-1b"));
        declare(newFront, new Out(Kind.PREVIEW, "preview-0b"));
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, newSurround, REAR, newRear, FRONT, newFront);
        settle();
        assertEquals("旧的那一份环视单独先关（一直不返回）", Arrays.asList("close rebuild"), surround.actions);
        assertEquals(1, lines("retiring").size());
        at(ChannelRules.CLOSE_SURROUND_MAX_MS);
        assertEquals("环视 10 秒到点：座舱照样关", Arrays.asList("close rebuild"), rear.actions);
        at(ChannelRules.CLOSE_SURROUND_MAX_MS + 200);
        closed(rear);
        closed(front);
        assertFalse("60 秒以内录像那一侧照旧算它在起来", next.cannotOpen(SUR));

        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertTrue("头 60 秒：新的一份排着，什么都不开",
                newSurround.actions.isEmpty() && newRear.actions.isEmpty() && newFront.actions.isEmpty());
        assertTrue(lines("swapped").isEmpty());
        second.told.clear();
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(Arrays.asList("swapped " + ChannelRules.IN_FLIGHT_MAX_MS + " successor orphans front 2 round=1 closing"),
                lines("swapped"));
        assertEquals("满 60 秒：换上新的一份，别的路照常，环视跳过", Arrays.asList("open [PREVIEW]"), newRear.actions);
        assertTrue(newSurround.actions.isEmpty());
        assertEquals(Arrays.asList("held front 2 round=1 front other closing ms=" + ChannelRules.IN_FLIGHT_MAX_MS),
                lines("held "));
        assertTrue("录像那一侧听说了", second.told.contains("condition " + SUR + " BRINGING_UP"));
        assertTrue(next.heldByClose(SUR));
        assertTrue(next.cannotOpen(SUR));
        opened(newRear);
        frame(newRear);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), newFront.actions);
        opened(newFront);
        frame(newFront);
        settle();

        at(10 * 60_000);
        assertTrue("10 分钟也不开", newSurround.actions.isEmpty());
        assertEquals("只写一次", 1, lines("held ").size());
        assertTrue("旧的那一句还算我们的：不认成别人拿着", lines("recognized").isEmpty());
        ChannelScheduler.LaneView v = view(s.snapshot(), SUR);
        assertTrue(v.held);
        assertTrue(v.heldByClose);
        assertFalse("旧的那一份管线的那一轮", v.roundOwnedByLane);
        assertEquals(T0, v.roundStatus.outstandingSince);
        assertEquals(1, s.snapshot().orphans.size());
        assertFalse(pipe.gone);
        assertEquals(0, newSurround.heldRefusals);

        closed(surround);
        settle();
        assertEquals(Arrays.asList("heldEnded front 2 round=1 ms=" + (10 * 60_000)), lines("heldEnded"));
        assertFalse(next.heldByClose(SUR));
        assertTrue("孤儿那一轮结束了：旧的那一份放完", pipe.gone);
        assertTrue(s.snapshot().orphans.isEmpty());
        at(10 * 60_000 + ChannelRules.TICK_MS * 2);
        assertEquals("返回了：照常开", Arrays.asList("open [MIRROR]"), newSurround.actions);
        assertTrue(lines("recognized").isEmpty());
    }

    @Test
    public void theHeldClockRunsFromTheRoundsOutstandingStartAndNeverRestarts() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        declare(surround, mirror);
        claim(Holder.MIRROR);
        settle();
        assertEquals("开环视：openCamera 返回了，回调一直不来", Arrays.asList("open [MIRROR]"), surround.actions);

        at(30_000);
        host.foregroundService = false;
        drop(Holder.MIRROR);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]", "close unwanted"), surround.actions);
        assertEquals(CameraRound.Phase.CLOSING, surround.live.phase());
        claim(Holder.MIRROR);
        settle();
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertTrue(lines("held ").isEmpty());
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(Arrays.asList("held front 2 round=1 front own closing open-pending ms="
                + ChannelRules.IN_FLIGHT_MAX_MS), lines("held "));
        assertEquals("被自己那一轮占着：不再开", Arrays.asList("open [MIRROR]", "close unwanted"), surround.actions);
    }

    @Test
    public void theSwapWaitsSixtySecondsFromWhenTheOldCloseBegan() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        declare(surround, mirror);
        claim(Holder.MIRROR);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]"), surround.actions);

        at(30_000);
        p.retire();
        FakePort fresh = new FakePort("2");
        declare(fresh, mirror);
        rebuilt(new FakePipe(), SUR, fresh);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]", "close rebuild"), surround.actions);
        at(30_000 + ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertTrue("从开始关起还不到 60 秒：不换", lines("swapped").isEmpty());
        at(30_000 + ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("swapped").size());
        assertEquals(Arrays.asList("held front 2 round=1 front other closing open-pending ms="
                + (30_000 + ChannelRules.IN_FLIGHT_MAX_MS)), lines("held "));
        assertTrue(fresh.actions.isEmpty());
    }

    @Test
    public void aLaneReleasedWhileItsCloseIsOutstandingIsSaidNotToOpen() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        streaming(rear, pvR);
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        say(rear, false, true);
        settle();
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("judged left TAKEN LOSS").size());
        assertEquals(1, lines("held left 1 ").size());

        at(2 * 60_000);
        say(rear, true, false);
        s.wake();
        settle();
        assertEquals(Arrays.asList("released left TAKEN stillHeld"), lines("released"));
        at(2 * 60_000 + ChannelRules.QUIET_MS + ChannelRules.TICK_MS);
        assertTrue("返回之前不开", rear.actions.isEmpty());

        at(3 * 60_000);
        rear.closedNow();
        p.onLossClosed("1", 3 * 60_000);
        settle();
        assertEquals(Arrays.asList("heldEnded left 1 round=3 ms=" + (3 * 60_000)), lines("heldEnded"));
        assertEquals("返回了：照常开", Arrays.asList("open [PREVIEW]"), rear.actions);
    }

    @Test
    public void theHeldEndedLineSaysTheLaneIsStillTaken() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        streaming(rear, pvR);
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        say(rear, false, true);
        settle();
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("held left 1 ").size());

        at(2 * 60_000);
        rear.closedNow();
        p.onLossClosed("1", 2 * 60_000);
        settle();
        assertEquals(Arrays.asList("heldEnded left 1 round=3 ms=" + (2 * 60_000) + " TAKEN"), lines("heldEnded"));
        at(2 * 60_000 + ChannelRules.QUIET_MS + ChannelRules.TICK_MS);
        assertTrue("还被拿着：不开", rear.actions.isEmpty());

        at(3 * 60_000);
        say(rear, true, false);
        s.wake();
        settle();
        assertEquals(Arrays.asList("released left TAKEN"), lines("released"));
        at(3 * 60_000 + ChannelRules.QUIET_MS);
        assertEquals("放开了：安静了单独开", Arrays.asList("open [PREVIEW]"), rear.actions);
    }

    @Test
    public void theHeldEndedLineSaysNobodyWantsTheLaneAnyMore() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        streaming(rear, pvR);
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        say(rear, true, true);
        settle();
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("held left 1 ").size());
        drop(Holder.PREVIEW);
        settle();
        assertFalse("没人要了：不算在等它", p.heldByClose(REAR));

        at(2 * 60_000);
        rear.closedNow();
        p.onLossClosed("1", 2 * 60_000);
        settle();
        assertEquals(Arrays.asList("heldEnded left 1 round=3 ms=" + (2 * 60_000) + " unwanted"), lines("heldEnded"));
        at(2 * 60_000 + ChannelRules.QUIET_MS + ChannelRules.TICK_MS);
        assertTrue("没人要：不开", rear.actions.isEmpty());
    }

    @Test
    public void aRebuildClosesTheOldPipelineInOrderThenOpensTheNewOneInOrder() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        p.retire();
        assertTrue("放掉那一下当场为真", s.closing());
        FakePipe second = new FakePipe();
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        FakePort f2 = new FakePort("0");
        declare(s2, new Out(Kind.PREVIEW, "preview-2b"));
        declare(r2, new Out(Kind.PREVIEW, "preview-1b"));
        declare(f2, new Out(Kind.PREVIEW, "preview-0b"));
        ChannelScheduler.Pipeline next = rebuilt(second, FRONT, f2, REAR, r2, SUR, s2);
        settle();
        assertEquals("环视单独先关", Arrays.asList("close rebuild"), surround.actions);
        assertTrue(rear.actions.isEmpty() && front.actions.isEmpty());
        assertEquals(Arrays.asList("retiring null null"), lines("retiring"));
        assertEquals("排着的那一份照它建好的世界答：在起来", ChannelRules.Condition.BRINGING_UP, next.condition(SUR));

        at(200);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("close rebuild"), rear.actions);
        assertEquals(Arrays.asList("close rebuild"), front.actions);
        assertTrue("还排着：一步都不动", s2.actions.isEmpty() && r2.actions.isEmpty() && f2.actions.isEmpty());
        assertTrue(s.closing());

        at(300);
        closed(rear);
        closed(front);
        settle();
        assertEquals(Arrays.asList("swapped 300 successor"), lines("swapped"));
        assertEquals(1, lines("closeRound front | left, back").size());
        assertTrue(pipe.gone);
        assertFalse(s.closing());
        assertEquals("换上了：环视先开", Arrays.asList("open [PREVIEW]"), s2.actions);
        assertTrue(r2.actions.isEmpty());
        at(600);
        opened(s2);
        frame(s2);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), r2.actions);
        at(800);
        opened(r2);
        frame(r2);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), f2.actions);
        assertTrue("相机服务为旧的那几关说的话是我们的：不等安静", lines("waiting QUIET").isEmpty());
    }

    @Test
    public void aStuckCabinCloseDuringARebuildSwapsSixtySecondsAfterThatCloseBegan() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        declare(rear, pvR);
        settle();
        assertEquals("手上那一步：开后座舱（一直不出画面）", Arrays.asList("open [PREVIEW]"), rear.actions);
        p.retire();
        FakePipe second = new FakePipe();
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        FakePort f2 = new FakePort("0");
        declare(s2, new Out(Kind.PREVIEW, "preview-2b"));
        declare(r2, new Out(Kind.PREVIEW, "preview-1b"));
        declare(f2, new Out(Kind.PREVIEW, "preview-0b"));
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, s2, REAR, r2, FRONT, f2);
        settle();
        assertTrue("手上那一步做完再关", surround.actions.isEmpty());

        at(ChannelRules.STEP_MAX_MS);
        assertEquals("那一步 15 秒到点：环视单独关", Arrays.asList("close rebuild"), surround.actions);
        long cabinsAt = ChannelRules.STEP_MAX_MS + ChannelRules.CLOSE_SURROUND_MAX_MS - 100;
        at(cabinsAt);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]", "close rebuild"), rear.actions);
        assertEquals(Arrays.asList("close rebuild"), front.actions);
        at(cabinsAt + 100);
        closed(rear);

        at(cabinsAt + ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertTrue("从前座舱开始关算还不到 60 秒：不换", lines("swapped").isEmpty());
        assertTrue(s2.actions.isEmpty() && r2.actions.isEmpty() && f2.actions.isEmpty());
        at(cabinsAt + ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals("放掉以后约 85 秒", 84_900, cabinsAt + ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("swapped").size());
        assertTrue(lines("swapped").get(0), lines("swapped").get(0).contains("successor orphans back 0 round=2 closing"));
        assertEquals(Arrays.asList("held back 0 round=2 back other closing ms=" + ChannelRules.IN_FLIGHT_MAX_MS),
                lines("held "));
        assertTrue("状态条那一句", next.heldByClose(FRONT));
        assertEquals("环视照常开", Arrays.asList("open [PREVIEW]"), s2.actions);
        opened(s2);
        frame(s2);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), r2.actions);
        opened(r2);
        frame(r2);
        settle();
        assertTrue("被一轮占着：不开", f2.actions.isEmpty());
        assertEquals(1, s.snapshot().orphans.size());
        assertFalse(pipe.gone);
    }

    @Test
    public void exitAndReopenThreeTimesKeepsOnlyTheNewestPendingPipeline() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        exitApp();
        settle();
        assertEquals(Arrays.asList("close exit"), surround.actions);
        List<FakePipe> hosts = new ArrayList<>();
        List<FakePort> ports = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            at(100 * (i + 1));
            s.resumeAfterExit();
            FakePipe host = new FakePipe();
            FakePort port = new FakePort("2");
            declare(port, mirror);
            ChannelScheduler.Pipeline handle = rebuilt(host, SUR, port);
            settle();
            hosts.add(host);
            ports.add(port);
            if (i < 2) {
                s.exit();
                handle.retire();
                settle();
                assertTrue(host.gone);
            }
        }
        assertTrue("旧的那一份还在关：排着的一份都不开", ports.get(2).actions.isEmpty());
        assertEquals(ChannelRules.Condition.BRINGING_UP, s.snapshot().lanes.get(0).condition);
        assertTrue(s.snapshot().waiting != null);

        at(1_000);
        closed(surround);
        at(1_000 + ChannelRules.TICK_MS * 2);
        assertEquals(Arrays.asList("open [MIRROR]"), ports.get(2).actions);
        assertTrue(ports.get(0).actions.isEmpty() && ports.get(1).actions.isEmpty());
        assertTrue(pipe.gone);
        assertFalse(hosts.get(2).gone);
        assertEquals(1, lines("swapped").size());
        assertEquals(3, lines("resumed").size());
        assertFalse(s.closing());
    }

    @Test
    public void aPipelineSwappedInDuringExitWritesNoSecondExitLine() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        exitApp();
        settle();
        FakePort background = new FakePort("2");
        declare(background, mirror);
        rebuilt(new FakePipe(), SUR, background);
        settle();
        at(200);
        closed(surround);
        at(200 + ChannelRules.TICK_MS * 2);
        assertEquals(1, lines("swapped").size());
        assertTrue(pipe.gone);
        assertEquals(Arrays.asList("exit null null"), lines("exit"));
        assertTrue(lines("retiring").isEmpty());
        assertTrue("退出时什么都不开", background.actions.isEmpty());
    }

    @Test
    public void aReopenWithNoPipelineAttachedStillWritesResumed() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        exitApp();
        settle();
        at(200);
        closed(surround);
        settle();
        assertTrue("换上了空的那一份", pipe.gone);
        assertTrue(lines("resumed").isEmpty());
        s.resumeAfterExit();
        settle();
        assertEquals(1, lines("resumed").size());
        host.sleeps = true;
        s.onNeedsChanged();
        settle();
        assertEquals(Arrays.asList("sleep null null"), lines("sleep"));
    }

    @Test
    public void aNewerPipelineRetiresTheAttachedOneThatWasNeverReleased() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        FakePipe second = new FakePipe();
        FakePort s2 = new FakePort("2");
        declare(s2, mirror);
        rebuilt(second, SUR, s2);
        settle();
        assertEquals(1, lines("superseded").size());
        assertEquals(Arrays.asList("close rebuild"), surround.actions);
        assertEquals(1, lines("retiring").size());
        assertTrue("旧的那一份还在关：新的一份排着", s2.actions.isEmpty());
        at(200);
        closed(surround);
        at(200 + ChannelRules.TICK_MS * 2);
        assertEquals(1, lines("swapped").size());
        assertTrue(pipe.gone);
        assertEquals(Arrays.asList("open [MIRROR]"), s2.actions);
        assertFalse(second.gone);
        assertEquals(1, lines("superseded").size());
    }

    @Test
    public void aRebuildDuringARebuildReplacesThePendingPipeline() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        p.retire();
        FakePipe first = new FakePipe();
        rebuilt(first);
        FakePipe second = new FakePipe();
        FakePort port = new FakePort("2");
        declare(port, mirror);
        rebuilt(second, SUR, port);
        assertTrue("被替掉的那一份当场放完", first.gone);
        settle();
        at(200);
        closed(surround);
        at(200 + ChannelRules.TICK_MS);
        assertEquals(Arrays.asList("open [MIRROR]"), port.actions);
        assertFalse(second.gone);
    }

    @Test
    public void anEmptyPipelineComesAndGoesWithoutWaiting() {
        settle();
        p.retire();
        settle();
        assertTrue(pipe.gone);
        FakePipe emptyHost = new FakePipe();
        ChannelScheduler.Pipeline empty = rebuilt(emptyHost);
        empty.setLanes(new LinkedHashMap<>());
        claim(Holder.PREVIEW);
        settle();
        assertEquals(ChannelRules.Condition.BRINGING_UP, empty.condition(SUR));
        assertFalse(empty.cannotOpen(SUR));
        assertFalse(empty.releasedByDark(SUR));
        empty.retire();
        settle();
        assertTrue(emptyHost.gone);
        FakePort s2 = new FakePort("2");
        declare(s2, new Out(Kind.PREVIEW, "preview-2b"));
        rebuilt(new FakePipe(), SUR, s2);
        at(ChannelRules.TICK_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), s2.actions);
    }

    @Test
    public void aPipelineBuiltDuringExitOpensNothingUntilTheMainScreenIsBack() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        exitApp();
        settle();
        at(200);
        closed(surround);
        settle();
        assertTrue(pipe.gone);
        assertFalse("关完了：退出的看门线程照样往下走", s.closing());

        FakePort background = new FakePort("2");
        declare(background, mirror);
        ChannelScheduler.Pipeline late = rebuilt(new FakePipe(), SUR, background);
        at(60_000);
        assertTrue("退出时什么都不开", background.actions.isEmpty());
        assertFalse(s.closing());
        assertEquals(ChannelRules.Condition.BRINGING_UP, late.condition(SUR));

        s.resumeAfterExit();
        at(60_000 + ChannelRules.TICK_MS);
        assertEquals(Arrays.asList("open [MIRROR]"), background.actions);
        assertEquals(1, lines("resumed").size());
    }

    @Test
    public void aWordAfterTheSwapForTheOldCloseIsStillOursWhenTheRoundEndedFirst() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        host.foregroundService = false;
        drop(Holder.PREVIEW);
        p.retire();
        FakePort r2 = new FakePort("1");
        rebuilt(new FakePipe(), REAR, r2);
        settle();
        at(100);
        closed(surround);
        settle();
        at(200);
        closed(front);
        rear.closedNow();
        p.onClosed("1");
        settle();
        assertEquals(1, lines("swapped").size());
        assertTrue("刚关完（换下去的那一份关的）：相机服务那一声还算我们的", s.ourStepInFlight("1"));
        assertTrue("「被占用（我们开着）」那一句不认成别人拿着", lines("recognized").isEmpty());
        at(200 + ChannelRules.OWN_WORD_GRACE_MS - 1);
        assertTrue(s.ourStepInFlight("1"));
        say(r2, true, true);
        s.wake();
        settle();
        at(200 + ChannelRules.OWN_WORD_GRACE_MS);
        assertFalse(s.ourStepInFlight("1"));
        assertTrue(lines("recognized").isEmpty());
        assertEquals(0, host.asks.size());
    }

    @Test
    public void aWordAfterTheSwapForAnOrphansCloseIsOursBeforeAndJustAfterItReturns() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        host.foregroundService = false;
        drop(Holder.PREVIEW);
        p.retire();
        FakePort r2 = new FakePort("1");
        rebuilt(new FakePipe(), REAR, r2);
        settle();
        at(100);
        closed(surround);
        settle();
        at(200);
        closed(front);
        settle();
        at(100 + ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("swapped").size());
        assertTrue("孤儿那一轮还在关：我们的", s.ourStepInFlight("1"));
        say(r2, true, true);
        s.wake();
        settle();
        assertTrue(lines("recognized").isEmpty());

        at(120_000);
        rear.closedNow();
        p.onClosed("1");
        settle();
        assertTrue("刚返回：还算我们的", s.ourStepInFlight("1"));
        assertTrue(pipe.gone);
        assertEquals(Arrays.asList("stray 1 closed"), lines("stray"));
        at(120_000 + ChannelRules.OWN_WORD_GRACE_MS);
        assertFalse(s.ourStepInFlight("1"));
    }

    @Test
    public void theDarkLatchAndVerdictSurviveASwapWhileTheRestStartsOver() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR);
        streaming(surround, recS);
        rear.declared.add(recR);
        host.absent("1");
        host.sentryArmed();
        settle();
        assertEquals(CameraTaken.Verdict.TAKEN, view(s.snapshot(), REAR).mark);
        long askedAt = s.snapshot().askedAt;
        assertTrue(askedAt != 0);
        listenToVerdict();
        at(1_000);
        host.goDark();
        s.wake();
        settle();
        at(1_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("KEPT DARK_ONSET"), verdicts);

        p.retire();
        FakePipe second = new FakePipe();
        second.plan(SUR, REAR);
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        declare(s2, recS);
        declare(r2, recR);
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, s2, REAR, r2);
        settle();
        at(1_000 + ChannelRules.HOLD_MS + 200);
        closed(surround);
        settle();
        assertTrue(pipe.gone);
        assertEquals(ChannelRules.SurroundInDark.KEPT, s.snapshot().surroundInDark);
        assertEquals("不再发", Arrays.asList("KEPT DARK_ONSET"), verdicts);
        assertEquals(ChannelRules.SurroundInDark.KEPT, s.verdict());
        assertFalse(next.releasedByDark(SUR));
        assertEquals("换上的那一份接着录环视", Arrays.asList("open [RECORD]"), s2.actions);
        assertTrue("座舱照旧熄屏放开", next.releasedByDark(REAR));
        ChannelScheduler.LaneView taken = view(s.snapshot(), REAR);
        assertEquals("被拿着：新的一份排着时自己认出来的", CameraTaken.Verdict.TAKEN, taken.mark);
        assertEquals("从它认出来那一刻算，不接着旧的那一份", T0 + 1_000 + ChannelRules.HOLD_MS, taken.markSince);
        assertEquals(2, lines("recognized").size());
        assertEquals("上次问相机服务清零（黑着时座舱没人要，不问）", 0, s.snapshot().askedAt);
    }

    @Test
    public void aPendingPipelineAnswersTakenForALaneAnotherAppHolds() {
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(SUR, surround);
        p.setLanes(lanes);
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        settle();
        p.retire();
        host.busyNotOurs("1");
        FakePipe second = new FakePipe();
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        declare(s2, pvS);
        declare(r2, pvR);
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, s2, REAR, r2);
        settle();
        assertTrue("旧的那一份还在关：排着", s.snapshot().waiting != null);
        assertEquals(ChannelRules.Condition.TAKEN, next.condition(REAR));
        assertTrue("拍照不等它", next.excludedFromPhoto(REAR));
        assertFalse("录像不为它备录制器", RecordingLanes.keepsNamedRecorder(next.condition(REAR), next.cannotOpen(REAR),
                next.releasedByDark(REAR)));
        assertTrue("录像那一侧听说了", second.told.contains("condition " + REAR + " TAKEN"));
        assertEquals(Arrays.asList("recognized " + REAR + " busy"), lines("recognized"));
        assertEquals(ChannelRules.Condition.BRINGING_UP, next.condition(SUR));
        assertEquals("排着的不问相机服务", 0, host.asks.size());

        at(200);
        closed(surround);
        at(200 + ChannelRules.TICK_MS);
        assertEquals("换上了", Arrays.asList("open [PREVIEW]"), s2.actions);
        assertTrue(r2.actions.isEmpty());
        assertEquals(ChannelRules.Condition.TAKEN, next.condition(REAR));
        assertEquals("换上以后接着问", 1, host.asks.size());
        assertEquals(1, lines("recognized").size());
    }

    @Test
    public void aCameraTheRetiringPipelinesOrAnOrphansRoundHoldsIsNeverRecognized() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        p.retire();
        FakePipe second = new FakePipe();
        FakePort s2 = new FakePort("2");
        FakePort r2 = new FakePort("1");
        FakePort f2 = new FakePort("0");
        declare(s2, pvS);
        declare(r2, pvR);
        declare(f2, pvF);
        ChannelScheduler.Pipeline next = rebuilt(second, SUR, s2, REAR, r2, FRONT, f2);
        settle();
        at(100);
        closed(surround);
        settle();
        at(200);
        closed(front);
        settle();
        at(30_000);
        assertEquals("排着：换下去的那一份那一轮占着，不算被拿着", ChannelRules.Condition.BRINGING_UP, next.condition(REAR));
        assertTrue(lines("recognized").isEmpty());

        at(100 + ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(1, lines("swapped").size());
        at(10 * 60_000);
        assertEquals("孤儿那一轮占着：也不认", ChannelRules.Condition.BRINGING_UP, next.condition(REAR));
        assertTrue(next.heldByClose(REAR));
        assertTrue(lines("recognized").isEmpty());
        assertTrue(r2.actions.isEmpty());
        assertEquals(1, s.snapshot().orphans.size());
    }

    @Test
    public void nothingOpensUntilTheCameraIsUsable() {
        host.mainForeground = false;
        host.startedWhileVisible = false;
        claim(Holder.PHOTO);
        settle();
        at(10_000);
        assertTrue(surround.actions.isEmpty());
        assertEquals(1, lines("deferred front SERVICE_FROM_BACKGROUND").size());
        host.mainForeground = true;
        s.wake();
        settle();
        assertEquals("拍照：没开的路带出帧口开", Arrays.asList("open [SINK]"), surround.actions);
    }

    @Test
    public void aWantedLaneCannotOpenWhileTheCameraIsUnusableAndRecordingHearsWhenThatChanges() {
        host.mainForeground = false;
        host.startedWhileVisible = false;
        pipe.plan(SUR);
        claim(Holder.RECORDING);
        declare(surround, recS);
        settle();
        assertTrue(p.cannotOpen(SUR));
        assertFalse("没人要的那几路不算", p.cannotOpen(REAR));
        assertEquals(ChannelRules.Condition.BRINGING_UP, p.condition(SUR));
        told.clear();
        host.mainForeground = true;
        s.wake();
        settle();
        assertEquals(Arrays.asList("open [RECORD]"), surround.actions);
        assertFalse(p.cannotOpen(SUR));
        assertEquals(Arrays.asList("condition " + SUR + " BRINGING_UP"), told("condition"));
    }

    @Test
    public void anOpenFailingAsUnusableWaitsForTheMainScreen() {
        host.mainForeground = false;
        host.startedWhileVisible = true;
        claim(Holder.PHOTO);
        settle();
        assertEquals(Arrays.asList("open [SINK]"), surround.actions);
        at(100);
        openFailed(surround, CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_DISABLED));
        at(100 + ChannelRules.JUDGE_DELAY_MS);
        assertEquals(1, lines("judged front UNUSABLE OPEN").size());
        at(60_000);
        assertEquals("不重开、不计次数", 1, surround.actions.size());
        host.mainForeground = true;
        s.wake();
        settle();
        assertEquals(2, surround.actions.size());
    }

    @Test
    public void anOpenFailingAsUnusableWithTheMainScreenInFrontGoesOnTheLadder() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        declare(surround, mirror);
        settle();
        assertEquals(Arrays.asList("open [MIRROR]"), surround.actions);
        at(100);
        openFailed(surround, CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISABLED));
        at(100 + ChannelRules.JUDGE_DELAY_MS);
        assertEquals(1, lines("judged front UNUSABLE OPEN LADDER").size());
        assertTrue("不等主界面", lines("deferred").isEmpty());
        at(CameraLiveness.RETRY_GAP_MS - 1);
        assertEquals(1, surround.actions.size());
        at(CameraLiveness.RETRY_GAP_MS + ChannelRules.TICK_MS);
        assertEquals("关着的一路的重开：照开那样开", Arrays.asList("open [MIRROR]", "open [MIRROR]"), surround.actions);
    }

    @Test
    public void aLossJudgedUnusableAfterTheMainScreenCameBackOpensAgainAtOnce() {
        host.mainForeground = false;
        host.startedWhileVisible = true;
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        settle();
        surround.lose(now);
        p.onLossStarted("2", CameraDevice.StateCallback.ERROR_CAMERA_DISABLED);
        settle();
        at(2_000);
        host.mainForeground = true;
        s.wake();
        settle();
        at(5_000);
        say(surround, true, true);
        surround.closedNow();
        p.onLossClosed("2", 5_000);
        at(5_000 + ChannelRules.JUDGE_DELAY_MS);
        assertEquals(1, lines("judged front UNUSABLE LOSS close=5000 MAIN_CAME_BACK").size());
        assertEquals(Arrays.asList("open [MIRROR]"), surround.actions);
        assertTrue(lines("deferred").isEmpty());
    }

    @Test
    public void replayA_rearCabinTakenWhileRecording() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        say(front, true, false);
        say(surround, true, false);
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        for (long t = 0; t < 5_409; t += 500) {
            at(t);
        }
        assertTrue("0 和 2 一步都不动", surround.actions.isEmpty() && front.actions.isEmpty());
        at(5_409);
        rear.closedNow();
        p.onLossClosed("1", 5_409);
        settle();
        assertTrue(lines("judged").isEmpty());
        at(5_709);
        assertEquals(Arrays.asList("judged left TAKEN LOSS close=5409"), lines("judged"));
        assertEquals("按丢的那一刻记争用（相机服务的钟）", Arrays.asList("1@" + (T0 + ELAPSED_AHEAD)), host.took);
        assertEquals(1, host.asks.size());

        long freeAt = 561_982;
        at(freeAt);
        say(rear, true, false);
        s.wake();
        settle();
        assertEquals(1, lines("released left TAKEN").size());
        assertTrue("被拿着的时候一次也不试开", rear.actions.isEmpty());
        at(freeAt + ChannelRules.QUIET_MS - 1);
        assertTrue(rear.actions.isEmpty());
        at(freeAt + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [RECORD]"), rear.actions);
        assertTrue(surround.actions.isEmpty() && front.actions.isEmpty());
    }

    @Test
    public void replayB_freeSaidJustBeforeTheCloseReturnsIsOrdinary() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        settle();
        at(9_622);
        say(rear, true, true);
        at(9_627);
        rear.closedNow();
        p.onLossClosed("1", 9_627);
        at(9_927);
        assertEquals(Arrays.asList("judged left ORDINARY LOSS close=9627"), lines("judged"));
        assertTrue(host.took.isEmpty());
        assertEquals("关着的一路的重开：照开那样开", Arrays.asList("open [PREVIEW]"), rear.actions);
    }

    @Test
    public void replayC_error4AfterASpuriousFreeIsOrdinary() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        settle();
        say(front, true, false);
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        say(surround, true, false);
        at(7_975);
        rear.closedNow();
        p.onLossClosed("1", 7_975);
        at(8_275);
        assertEquals(ChannelRules.Condition.TAKEN, p.condition(REAR));

        at(14_114);
        surround.lose(now);
        p.onLossStarted("2", DEVICE_ERROR);
        at(15_270);
        surround.closedNow();
        p.onLossClosed("2", 1_156);
        at(15_570);
        assertEquals(1, lines("judged front ORDINARY LOSS").size());
        assertEquals("关着的一路的重开：照开那样开", Arrays.asList("open [RECORD]"), surround.actions);
        assertTrue(rear.actions.isEmpty());
    }

    @Test
    public void replayD_aReleaseTogetherWithASpuriousFreeOpensTheRearAloneAfterQuiet() {
        claim(Holder.RECORDING);
        pipe.plan(SUR, REAR, FRONT);
        streaming(surround, recS);
        streaming(front, recF);
        rear.declared.add(recR);
        host.busyNotOurs("1");
        settle();
        assertEquals(1, lines("recognized left busy").size());
        at(180_000);
        say(rear, true, false);
        say(surround, true, false);
        s.wake();
        settle();
        assertEquals(1, lines("released left TAKEN").size());
        at(180_000 + ChannelRules.QUIET_MS - 1);
        assertTrue(rear.actions.isEmpty());
        at(180_000 + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [RECORD]"), rear.actions);
        opened(rear);
        frame(rear);
        at(190_000);
        assertEquals("只开了 1", Arrays.asList("open [RECORD]"), rear.actions);
        assertTrue(surround.actions.isEmpty() && front.actions.isEmpty());
        assertTrue("主动认出的不记争用", host.took.isEmpty());
    }

    @Test
    public void replayE_aHandoverConflictBlocksTheSurroundUntilBothAreFree() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        rear.lose(now);
        p.onLossStarted("1", DISCONNECTED);
        surround.lose(now);
        p.onLossStarted("2", DISCONNECTED);
        at(50);
        say(surround, true, true);
        at(1_000);
        surround.closedNow();
        p.onLossClosed("2", 1_000);
        at(1_300);
        assertTrue("还有丢失没关完：等它一起判", lines("judged").isEmpty());
        int rounds = pipe.rounds;
        at(5_399);
        assertTrue("等后座舱关完的这几秒不空转（环视早到点了，按 2 秒一轮等）：" + (pipe.rounds - rounds),
                pipe.rounds - rounds <= 5);
        at(5_400);
        rear.closedNow();
        p.onLossClosed("1", 5_400);
        at(5_700);
        assertEquals(Arrays.asList("judged left TAKEN LOSS close=5400", "judged front BLOCKED LOSS close=1000"),
                lines("judged"));
        assertEquals("BLOCKED 不记争用", Arrays.asList("1@" + (T0 + ELAPSED_AHEAD)), host.took);
        host.answer();
        assertEquals("被挡着的那一路问出来是空的：不是放开，等挡着它的那一路",
                Arrays.asList("asked front 1 important blocked"), lines("asked front"));
        assertEquals(Arrays.asList("asked left 1 important"), lines("asked left"));
        at(60_000);
        assertTrue("被拿着的时候一次也不试开", surround.actions.isEmpty() && rear.actions.isEmpty());

        say(rear, true, false);
        s.wake();
        settle();
        assertEquals(2, lines("released").size());
        at(60_000 + ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
        assertTrue("环视出画面之前后座舱不开", rear.actions.isEmpty());
        at(60_000 + ChannelRules.QUIET_MS + 400);
        opened(surround);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        assertTrue(front.actions.isEmpty());
    }

    @Test
    public void photoLeavesOutTheLaneTheSchedulerMarksTaken() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        assertFalse(p.excludedFromPhoto(REAR));
        host.absent("1");
        settle();
        assertEquals(ChannelRules.Condition.TAKEN, p.condition(REAR));
        assertTrue(p.excludedFromPhoto(REAR));
        assertFalse(p.excludedFromPhoto(SUR));
    }

    @Test
    public void waitsAndNeedsAreWrittenOnlyWhenTheyChange() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        declare(rear, pvR);
        say(front, true, false);
        settle();
        at(500);
        at(1_000);
        at(2_000);
        assertEquals(1, lines("waiting QUIET left").size());
        at(ChannelRules.QUIET_MS);
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        assertEquals(Arrays.asList("needs [PREVIEW] []"), lines("needs"));
        claim(Holder.PREVIEW);
        settle();
        assertEquals("登记表没变：不再写", 1, lines("needs").size());
    }

    @Test
    public void aRecordWaitThatEndedOtherwiseLeavesNoLine() {
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        settle();
        assertEquals(1, lines("waiting RECORD_OUTPUT front").size());
        at(500);
        drop(Holder.RECORDING);
        settle();
        at(60_000);
        declare(surround, pvS);
        claim(Holder.PREVIEW);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), surround.actions);
        assertTrue(lines("recordWaitEnded").isEmpty());
    }

    @Test
    public void theDeferredLineIsNotRewrittenAfterAnotherLanesStep() {
        host.mainForeground = false;
        host.startedWhileVisible = false;
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        pipe.plan(SUR, REAR);
        claim(Holder.MIRROR);
        claim(Holder.RECORDING);
        streaming(surround, mirror);
        declare(rear, recR);
        settle();
        assertEquals(Arrays.asList("deferred left SERVICE_FROM_BACKGROUND"), lines("deferred"));
        declare(surround, recS);
        s.wake();
        settle();
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]"), surround.actions);
        at(300);
        configured(surround, mirror, recS);
        frame(surround);
        settle();
        at(5_000);
        assertEquals("同一句不再写", 1, lines("deferred").size());
    }

    @Test
    public void aLaneThatFailsToOpenStaysInTheOpenTrail() {
        claim(Holder.PREVIEW);
        declare(surround, pvS);
        declare(rear, pvR);
        declare(front, pvF);
        settle();
        at(300);
        opened(surround);
        frame(surround);
        settle();
        assertEquals(Arrays.asList("open [PREVIEW]"), rear.actions);
        at(500);
        openFailed(rear, CameraTaken.Reason.ofNotListed());
        at(500 + ChannelRules.JUDGE_DELAY_MS);
        assertEquals(1, lines("judged left TAKEN OPEN").size());
        assertTrue("判完接着开：还在这一轮里", lines("openTrail").isEmpty());
        assertEquals(Arrays.asList("open [PREVIEW]"), front.actions);
        at(1_000);
        opened(front);
        frame(front);
        settle();
        assertEquals(Arrays.asList("openTrail [front, left, back]"), lines("openTrail"));
    }

    @Test
    public void aCloseCarriesTheKeptOutputsAndSumsUpTheOpen() {
        Out mirror = new Out(Kind.MIRROR, "mirror-2");
        claim(Holder.RECORDING);
        pipe.plan(SUR);
        streaming(surround, recS);
        settle();
        declare(surround, mirror);
        claim(Holder.MIRROR);
        settle();
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]"), surround.actions);
        at(300);
        configured(surround, mirror, recS);
        frame(surround);
        settle();
        assertEquals(ChannelRules.OutState.WANTED, surround.states.get(recS).state);

        at(1_000);
        drop(Holder.RECORDING);
        settle();
        assertEquals("停录不动通道：留着", ChannelRules.OutState.KEPT, surround.states.get(recS).state);
        assertEquals(T0 + 1_000, surround.states.get(recS).since);
        at(2_000);
        drop(Holder.MIRROR);
        settle();
        assertEquals(1, surround.actions.size());

        at(2_000 + ChannelRules.HOLD_MS);
        assertEquals(Arrays.asList("apply [MIRROR, RECORD]", "close hold-over"), surround.actions);
        closed(surround);
        settle();
        assertEquals(Arrays.asList("closeRound front |  | carried front MIRROR 30000, front RECORD 31000"),
                lines("closeRound"));
        assertEquals(Arrays.asList("openSpan front open=32000 added=1 dead=0 rescued=0 removedOnly=0"),
                lines("openSpan"));
        assertTrue("关了：分类清空", surround.states.isEmpty());
    }

    @Test
    public void anOutputDroppedInTheRoundThatClosesIsNotCountedAsKept() {
        host.foregroundService = false;
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        settle();
        at(5_000);
        drop(Holder.PREVIEW);
        settle();
        assertEquals(Arrays.asList("close unwanted"), surround.actions);
        at(5_100);
        closed(surround);
        settle();
        at(5_200);
        closed(rear);
        closed(front);
        settle();
        assertEquals(Arrays.asList("closeRound front | left, back"), lines("closeRound"));
        assertEquals(Arrays.asList("openSpan front open=5000 added=0 dead=0 rescued=0 removedOnly=0",
                "openSpan left open=5100 added=0 dead=0 rescued=0 removedOnly=0",
                "openSpan back open=5100 added=0 dead=0 rescued=0 removedOnly=0"), lines("openSpan"));
    }

    @Test
    public void theSnapshotShowsOutputsMarksAnswersAndTheStepInHand() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS, recS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        host.absent("1");
        settle();
        ChannelScheduler.Snapshot snap = s.snapshot();
        ChannelScheduler.LaneView sur = view(snap, SUR);
        assertEquals(2, sur.outputs.size());
        assertEquals(ChannelRules.OutState.WANTED, sur.outputs.get(0).state);
        assertEquals(ChannelRules.OutState.KEPT, sur.outputs.get(1).state);
        assertEquals(T0, sur.outputs.get(1).since);
        ChannelScheduler.LaneView left = view(snap, REAR);
        assertEquals(CameraTaken.Verdict.TAKEN, left.mark);
        assertTrue(left.absent);
        assertTrue(left.shouldOpen);
        assertEquals(T0, snap.askedAt);
        assertEquals("问了，还没答回来", 0, snap.answeredAt);
        assertTrue(snap.usable);
        assertTrue("手上没有一步", snap.step == null);

        at(500);
        host.answer();
        snap = s.snapshot();
        assertEquals(T0 + 500, snap.answeredAt);
        assertTrue("收到了回放：问成了", snap.answered);
        assertEquals(1, view(snap, REAR).lastAnswer.n);
        assertTrue(view(snap, REAR).lastAnswer.absent);

        at(1_000);
        surround.dead.add(pvS);
        surround.declared.remove(pvS);
        s.wake();
        settle();
        snap = s.snapshot();
        assertEquals(ChannelRules.OutState.DEAD, view(snap, SUR).outputs.get(0).state);
        assertEquals(T0 + 1_000, view(snap, SUR).outputs.get(0).since);
        assertEquals(ChannelRules.Move.APPLY, snap.step.move);
        assertEquals(Arrays.asList(SUR), snap.step.keys);
    }

    private ChannelScheduler scheduler() {
        return new ChannelScheduler(() -> now, poster, host, rounds);
    }

    private ChannelScheduler.Pipeline register(ChannelScheduler to, FakePipe host, boolean tell) {
        FakeRecording recording = new FakeRecording(tell ? told : host.told);
        ChannelScheduler.Pipeline handle = to.register(host, recording);
        recording.of = handle;
        return handle;
    }

    private ChannelScheduler.Pipeline rebuilt(FakePipe host, Object... ports) {
        ChannelScheduler.Pipeline handle = register(s, host, false);
        if (ports.length > 0) {
            Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
            for (int i = 0; i < ports.length; i += 2) {
                FakePort port = (FakePort) ports[i + 1];
                port.pipe = handle;
                lanes.put((String) ports[i], port);
            }
            handle.setLanes(lanes);
        }
        return handle;
    }

    private void exitApp() {
        s.exit();
        p.retire();
    }

    private ChannelScheduler.Pipeline of(FakePort port) {
        return port.pipe != null ? port.pipe : p;
    }

    private static ChannelScheduler.LaneView view(ChannelScheduler.Snapshot snap, String key) {
        for (ChannelScheduler.LaneView lane : snap.lanes) {
            if (lane.key.equals(key)) {
                return lane;
            }
        }
        fail("快照里没有 " + key);
        return null;
    }

    private void at(long ms) {
        poster.runUntil(T0 + ms);
    }

    private void settle() {
        poster.runUntil(now);
    }

    private void claim(Holder holder) {
        host.holders.add(holder);
        s.onNeedsChanged();
    }

    private void surroundOnly() {
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(REAR, rear);
        lanes.put(SUR, surround);
        p.setLanes(lanes, new LinkedHashSet<>(Arrays.asList(SUR)));
    }

    private void cabinsOnly() {
        Map<String, ChannelScheduler.CameraPort> lanes = new LinkedHashMap<>();
        lanes.put(FRONT, front);
        lanes.put(REAR, rear);
        lanes.put(SUR, surround);
        p.setLanes(lanes, new LinkedHashSet<>(Arrays.asList(REAR, FRONT)));
    }

    private void drop(Holder holder) {
        host.holders.remove(holder);
        s.onNeedsChanged();
    }

    private void declare(FakePort port, Out... outs) {
        port.declared.addAll(Arrays.asList(outs));
    }

    private void streaming(FakePort port, Out... outs) {
        port.openedRound();
        port.deviceOpen = true;
        port.holds = true;
        port.session = new SingleCamera.SessionOutputs(1, new LinkedHashSet<>(Arrays.asList(outs)), now - 60_000);
        for (Out out : outs) {
            if (out.kind != Kind.SINK) {
                port.declared.add(out);
            }
        }
        port.firstFrameAt = now - 59_000;
        port.progressAgeMs = 0;
        host.words.put(port.id, new CameraAvailabilityWatch.Word(false, false, true, elapsed(now - 60_000)));
    }

    private void opened(FakePort port) {
        port.openedRound();
        port.deviceOpen = true;
        port.opening = false;
        port.holds = true;
        configured(port, port.lastOutputs.toArray(new Out[0]));
        of(port).onOpened(port.id);
    }

    private void configured(FakePort port, Out... outs) {
        port.generation++;
        port.session = new SingleCamera.SessionOutputs(port.generation, new LinkedHashSet<>(Arrays.asList(outs)), now);
        port.firstFrameAt = 0;
        port.busySince = 0;
        port.progressAgeMs = 0;
        of(port).onCameraEvent();
    }

    private void frame(FakePort port) {
        if (port.firstFrameAt == 0) {
            port.firstFrameAt = now;
        }
        port.progressAgeMs = 0;
        of(port).onCameraEvent();
    }

    private void openFailed(FakePort port, CameraTaken.Reason reason) {
        port.failOpen();
        of(port).onOpenFailed(port.id, reason);
    }

    private void closed(FakePort port) {
        port.closedNow();
        host.words.put(port.id, new CameraAvailabilityWatch.Word(true, false, true, elapsed(now)));
        of(port).onClosed(port.id);
    }

    private void say(FakePort port, boolean free, boolean ours) {
        host.words.put(port.id, new CameraAvailabilityWatch.Word(free, false, ours, elapsed(now)));
        if (!ours) {
            host.lastOthersChangeAt = elapsed(now);
        }
    }

    private long elapsed(long t) {
        return t + ELAPSED_AHEAD + sleptMs;
    }

    private long sleptMs;

    private void sleep(long ms) {
        sleptMs += ms;
    }

    private static String othersText(List<ChannelScheduler.Other> others) {
        List<String> parts = new ArrayList<>();
        for (ChannelScheduler.Other other : others) {
            parts.add(other.key + " gap=" + other.gapMs + (other.sessionChanged ? " changed" : " same")
                    + (other.ours == null ? "" : " ours=" + other.ours + "@" + other.oursAtMs));
        }
        return String.join(", ", parts);
    }

    private List<String> told(String prefix) {
        List<String> out = new ArrayList<>();
        for (String line : told) {
            if (line.startsWith(prefix)) {
                out.add(line);
            }
        }
        return out;
    }

    private List<String> lines(String prefix) {
        List<String> out = new ArrayList<>();
        for (String line : journal) {
            if (line.startsWith(prefix)) {
                out.add(line);
            }
        }
        return out;
    }

    private static String kinds(Set<Out> outs) {
        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        for (Out out : outs) {
            kinds.add(out.kind);
        }
        return kinds.toString();
    }

    private final class FakePoster implements ChannelScheduler.Poster {
        private final List<Object[]> tasks = new ArrayList<>();
        private long seq;
        int posts;

        @Override
        public void post(Runnable task) {
            posts++;
            tasks.add(new Object[]{now, seq++, task});
        }

        @Override
        public void postDelayed(Runnable task, long delayMs) {
            tasks.add(new Object[]{now + delayMs, seq++, task});
        }

        @Override
        public void cancel(Runnable task) {
            tasks.removeIf(t -> t[2] == task);
        }

        void runUntil(long target) {
            for (int guard = 0; guard < 100_000; guard++) {
                Object[] next = null;
                for (Object[] t : tasks) {
                    long due = (Long) t[0];
                    if (due <= target && (next == null || due < (Long) next[0]
                            || due == (Long) next[0] && (Long) t[1] < (Long) next[1])) {
                        next = t;
                    }
                }
                if (next == null) {
                    now = Math.max(now, target);
                    return;
                }
                tasks.remove(next);
                now = Math.max(now, (Long) next[0]);
                ((Runnable) next[2]).run();
            }
            fail("队列停不下来");
        }
    }

    private final class FakePort implements ChannelScheduler.CameraPort {
        final String id;
        final String key;
        final List<String> actions = new ArrayList<>();
        final List<String> drops = new ArrayList<>();
        final Set<Out> declared = new LinkedHashSet<>();
        final Set<Out> dead = new LinkedHashSet<>();
        Set<Out> lastOutputs = new LinkedHashSet<>();
        Set<Out> closingWith = new LinkedHashSet<>();
        boolean deviceOpen;
        boolean holds;
        long busySince;
        SingleCamera.SessionOutputs session = SingleCamera.SessionOutputs.NONE;
        long firstFrameAt;
        long progressAgeMs;
        int generation;
        boolean opening;
        int refused;
        int heldRefusals;
        final List<SingleCamera.OpenKind> kinds = new ArrayList<>();
        final List<Integer> roundNumbers = new ArrayList<>();
        CameraRound live;
        boolean attached;
        CameraRound.Call call;
        boolean pending;
        Object device;
        long closeStartedAt;
        SingleCamera.LastClose lastClose;
        SessionCounts.Snapshot counts = SessionCounts.NONE;
        long lastResultAt;
        long failures;
        long lost;
        long gapMs;
        Map<Out, ChannelScheduler.OutputState> states = new HashMap<>();
        ChannelScheduler.Pipeline pipe;

        FakePort(String id) {
            this.id = id;
            this.key = "2".equals(id) ? SUR : "1".equals(id) ? REAR : "0".equals(id) ? FRONT : SUR;
        }

        private boolean issue() {
            CameraRound r = rounds.issue(id, this, key, now);
            if (r == null) {
                heldRefusals++;
                return false;
            }
            live = r;
            attached = true;
            call = r.beginCall(now);
            r.returned(call, now);
            pending = true;
            return true;
        }

        void openedRound() {
            if (!attached && !issue()) {
                return;
            }
            if (device != null) {
                return;
            }
            if (!pending) {
                call = live.beginCall(now);
                live.returned(call, now);
            }
            pending = false;
            device = new Object();
            FakePort other = service.put(id, this);
            if (other != null && other != this && other.device != null) {
                fail("相机服务里相机 " + id + " 有两个句柄：" + other.key + " 那一份还拿着，" + key + " 又开好了一台");
            }
            assertEquals(CameraRound.Action.ADOPT, live.opened(call, device, now));
        }

        void failOpen() {
            busySince = 0;
            holds = false;
            opening = false;
            if (live != null && pending) {
                Object failed = new Object();
                live.failed(call, failed, false, now);
                live.closed(failed, now);
                pending = false;
            }
            endRound();
        }

        private void endRound() {
            CameraRound r = live;
            if (r == null) {
                return;
            }
            if (pending) {
                Object late = new Object();
                r.opened(call, late, now);
                r.closed(late, now);
                pending = false;
            }
            if (device != null) {
                r.closed(device, now);
            }
            device = null;
            if (r.cancelled()) {
                r.closeDone(now);
            }
            assertTrue("这一轮该结束了", r.takeEnd());
            assertTrue(rounds.end(r, now));
            live = null;
            attached = false;
        }

        void lose(long at) {
            if (attached && device != null) {
                assertEquals(CameraRound.Action.LOST, live.failed(call, device, false, at));
            }
            closeStartedAt = at;
            deviceOpen = false;
            opening = false;
            closingWith = new LinkedHashSet<>(session.outputs);
            session = SingleCamera.SessionOutputs.NONE;
            firstFrameAt = 0;
            busySince = at;
            holds = true;
        }

        void closedNow() {
            deviceOpen = false;
            opening = false;
            holds = false;
            busySince = 0;
            session = SingleCamera.SessionOutputs.NONE;
            closingWith.clear();
            firstFrameAt = 0;
            progressAgeMs = 0;
            if (closeStartedAt != 0) {
                lastClose = new SingleCamera.LastClose(now, now - closeStartedAt, "test");
            }
            closeStartedAt = 0;
            endRound();
        }

        private boolean start(String what, Set<Out> outputs) {
            actions.add(what + " " + kinds(outputs));
            lastOutputs = new LinkedHashSet<>(outputs);
            busySince = now;
            holds = true;
            return true;
        }

        @Override
        public String cameraId() {
            return id;
        }

        @Override
        public boolean open(Set<Out> outputs, SingleCamera.OpenKind kind) {
            if (deviceOpen || attached) {
                refused++;
                return false;
            }
            if (!issue()) {
                return false;
            }
            opening = true;
            kinds.add(kind);
            roundNumbers.add(live.number);
            return start(kind == SingleCamera.OpenKind.RESCUE ? "reopen" : "open", outputs);
        }

        @Override
        public boolean applyOutputs(Set<Out> outputs) {
            return start("apply", outputs);
        }

        @Override
        public boolean rebuildSession(Set<Out> outputs) {
            return start("rebuild", outputs);
        }

        @Override
        public void close(String why) {
            actions.add("close " + why);
            if (attached) {
                live.closeRequested(now);
                attached = false;
                closeStartedAt = now;
            }
            deviceOpen = false;
            opening = false;
            closingWith = new LinkedHashSet<>(session.outputs);
            session = SingleCamera.SessionOutputs.NONE;
            busySince = now;
            holds = true;
        }

        @Override
        public void resolveSize() {
        }

        @Override
        public boolean sizeResolved() {
            return true;
        }

        @Override
        public boolean deviceOpen() {
            return deviceOpen;
        }

        @Override
        public boolean holdsOrIsOpening() {
            return holds;
        }

        @Override
        public long busySince() {
            return busySince;
        }

        @Override
        public CameraRound round() {
            return attached ? live : null;
        }

        @Override
        public boolean owns(CameraRound round) {
            return round != null && round.owner == this;
        }

        @Override
        public SingleCamera.LastClose lastClose() {
            return lastClose;
        }

        @Override
        public SessionCounts.Snapshot sessionCounts() {
            return counts;
        }

        @Override
        public long lastResultAt() {
            return lastResultAt;
        }

        @Override
        public long captureFailures() {
            return failures;
        }

        @Override
        public long lostBuffers() {
            return lost;
        }

        @Override
        public String describeBusy() {
            return "closing-lost";
        }

        @Override
        public SingleCamera.SessionOutputs sessionOutputs() {
            return session;
        }

        @Override
        public boolean stillCarries(Out out) {
            return session.carries(out) || closingWith.contains(out);
        }

        @Override
        public Set<Out> declaredOutputs() {
            return new LinkedHashSet<>(declared);
        }

        @Override
        public Set<Out> deadInSession() {
            Set<Out> out = new LinkedHashSet<>(dead);
            out.retainAll(session.outputs);
            return out;
        }

        @Override
        public long firstFrameAt() {
            return firstFrameAt;
        }

        @Override
        public long progressAgeMs() {
            return progressAgeMs;
        }

        @Override
        public int sessionGeneration() {
            return generation;
        }

        @Override
        public long longestFrameGapSince(long since) {
            return gapMs;
        }

        @Override
        public String lastErrorName() {
            return null;
        }

        @Override
        public void dropped(Out out, SingleCamera.Drop why) {
            drops.add(out.kind + " " + why);
        }

        @Override
        public void outputStates(Map<Out, ChannelScheduler.OutputState> states) {
            this.states = states;
        }
    }

    private final class FakeHost implements ChannelScheduler.Facts {
        final Set<Holder> holders = EnumSet.noneOf(Holder.class);
        final Map<String, CameraAvailabilityWatch.Word> words = new HashMap<>();
        final List<Consumer<CameraAvailabilityWatch.Asked>> asks = new ArrayList<>();
        final List<String> took = new ArrayList<>();
        boolean sleeps;
        boolean screenOn;
        boolean mirrorCabin;
        long darkAt;
        boolean androidOff;
        boolean foregroundService;
        boolean mainForeground;
        boolean startedWhileVisible;
        boolean heard;
        long lastOthersChangeAt;
        private int answered;
        boolean parked;
        boolean listening = true;
        Runnable onListen;
        boolean settling;
        boolean wakeAheadOfReplay;
        boolean replayLost;

        void absent(String cameraId) {
            words.put(cameraId, new CameraAvailabilityWatch.Word(null, true, false, elapsed(now)));
        }

        void busyNotOurs(String cameraId) {
            words.put(cameraId, new CameraAvailabilityWatch.Word(false, false, false, elapsed(now)));
        }

        void answer() {
            Map<String, Boolean> replay = new HashMap<>();
            for (Map.Entry<String, CameraAvailabilityWatch.Word> entry : words.entrySet()) {
                if (!entry.getValue().absent && entry.getValue().free != null) {
                    replay.put(entry.getKey(), entry.getValue().free);
                }
            }
            while (answered < asks.size()) {
                asks.get(answered++).accept(new CameraAvailabilityWatch.Asked(replay, new ArrayList<>()));
            }
            settle();
        }

        @Override
        public Set<Holder> holders() {
            Set<Holder> copy = EnumSet.noneOf(Holder.class);
            copy.addAll(holders);
            return copy;
        }

        @Override
        public boolean headUnitSleeps() {
            return sleeps;
        }

        @Override
        public boolean mirrorWantsCabinRear() {
            return mirrorCabin;
        }

        @Override
        public boolean screenOn() {
            return screenOn;
        }

        @Override
        public long darkForMs() {
            return screenOn || darkAt == 0 ? -1 : now - darkAt;
        }

        @Override
        public boolean androidOff() {
            return androidOff;
        }

        boolean known = true;
        Integer sentry;
        boolean keep = true;
        boolean driving;

        @Override
        public boolean screenKnown() {
            return known;
        }

        @Override
        public Integer sentry() {
            return sentry;
        }

        @Override
        public boolean keepRecordingWhenDark() {
            return keep;
        }

        @Override
        public boolean driving() {
            return driving;
        }

        void sentryArmed() {
            sentry = 2;
        }

        void goDark() {
            screenOn = false;
            darkAt = now;
        }

        void goLit() {
            screenOn = true;
            darkAt = 0;
            androidOff = false;
        }

        @Override
        public boolean foregroundService() {
            return foregroundService;
        }

        @Override
        public boolean mainForeground() {
            return mainForeground;
        }

        @Override
        public boolean serviceStartedWhileVisible() {
            return startedWhileVisible;
        }

        @Override
        public boolean heardAnything() {
            return heard;
        }

        @Override
        public long elapsedNow() {
            return elapsed(now);
        }

        @Override
        public long lastOthersChangeAt() {
            return lastOthersChangeAt;
        }

        @Override
        public boolean parked() {
            return parked;
        }

        @Override
        public boolean listenToCameraService(boolean on) {
            if (listening == on) {
                return false;
            }
            listening = on;
            settling = false;
            if (on) {
                settling = true;
                if (wakeAheadOfReplay) {
                    s.wake();
                }
                poster.post(() -> {
                    if (!listening || replayLost) {
                        return;
                    }
                    if (onListen != null) {
                        onListen.run();
                    }
                    settling = false;
                    s.wake();
                });
            }
            return true;
        }

        @Override
        public boolean cameraServiceSettling() {
            return settling;
        }

        @Override
        public void headUnitWoke(List<String> cameraIds) {
            for (String id : cameraIds) {
                cameraHistory.reset(id, CameraHistory.Reset.WOKE, 1_700_000_000_000L + now, elapsed(now));
            }
        }

        @Override
        public CameraAvailabilityWatch.Word word(String cameraId) {
            CameraAvailabilityWatch.Word word = words.get(cameraId);
            return word == null ? CameraAvailabilityWatch.Word.NONE : word;
        }

        ChannelScheduler.Vehicle vehicle = ChannelScheduler.Vehicle.UNKNOWN;

        @Override
        public ChannelScheduler.Vehicle vehicle() {
            return vehicle;
        }

        final CameraHistory cameraHistory = new CameraHistory();

        @Override
        public CameraHistory.Camera history(String cameraId) {
            return cameraHistory.camera(cameraId);
        }

        @Override
        public void ask(Consumer<CameraAvailabilityWatch.Asked> answered) {
            asks.add(answered);
        }

        @Override
        public void othersTook(String cameraId, long atElapsed) {
            took.add(cameraId + "@" + atElapsed);
        }

        boolean frontCabinOneShot;

        @Override
        public boolean frontCabinOneShot() {
            return frontCabinOneShot;
        }

        final RecordingJournal processLines = new RecordingJournal();

        @Override
        public ChannelScheduler.ProcessJournal journal() {
            return processLines;
        }
    }

    private final class FakePipe extends RecordingJournal implements ChannelScheduler.PipelineHost {
        final Set<String> plan = new LinkedHashSet<>();
        int rounds;
        final List<Long> roundAt = new ArrayList<>();
        final List<String> frontRetired = new ArrayList<>();
        int retiredCalls;
        boolean gone;
        final List<String> told = new ArrayList<>();
        final Set<String> writing = new LinkedHashSet<>();

        void plan(String... keys) {
            plan.addAll(Arrays.asList(keys));
        }

        @Override
        public Set<String> recordPlan() {
            rounds++;
            roundAt.add(now - T0);
            return host.holders.contains(Holder.RECORDING) ? new LinkedHashSet<>(plan) : new LinkedHashSet<>();
        }

        @Override
        public ChannelRules.RecordPrep recordPrep(String key) {
            return ChannelRules.RecordPrep.NONE;
        }

        @Override
        public boolean writing(String key) {
            return writing.contains(key);
        }

        @Override
        public void frontCabinRetired(String key) {
            frontRetired.add(key);
        }

        @Override
        public void retired() {
            retiredCalls++;
            gone = true;
        }
    }

    private final class FakeRecording implements ChannelScheduler.Recording {
        final List<String> lines;
        ChannelScheduler.Pipeline of;

        FakeRecording(List<String> lines) {
            this.lines = lines;
        }

        @Override
        public void onLaneCameraStreaming(String key) {
            lines.add("streaming " + key);
        }

        @Override
        public void onLaneCameraGone(String key, ChannelScheduler.Gone why, CameraTaken.Reason reason,
                                     ChannelRules.Why closed) {
            lines.add("gone " + key + " " + why + (reason == null ? "" : " " + reason.source)
                    + (closed == null ? "" : " " + closed));
        }

        @Override
        public void onLaneConditionChanged(String key) {
            lines.add("condition " + key + " " + of.condition(key));
        }

        @Override
        public void onLaneWantersChanged(String key) {
            wantersChanged.add(key);
        }

        @Override
        public void onLaneSealing(String key, ChannelRules.Why closed) {
            lines.add("sealing " + key + " " + closed);
        }
    }

    private class RecordingJournal implements ChannelScheduler.Journal, ChannelScheduler.ProcessJournal {
        @Override
        public void needs(Set<Holder> holders, List<String> recordKeys) {
            journal.add("needs " + holders + " " + recordKeys);
        }

        @Override
        public void holding(List<String> keys, Set<Kind> outlets) {
            journal.add("holding " + keys + " " + outlets);
        }

        @Override
        public void holdCancelled(List<String> keys, Set<Holder> by) {
            journal.add("holdCancelled " + keys + " " + by);
        }

        @Override
        public void recognized(String key, String cameraId, boolean absent) {
            journal.add("recognized " + key + " " + (absent ? "absent" : "busy"));
        }

        @Override
        public void judged(ChannelScheduler.Judgement j) {
            journal.add("judged " + j.key + " " + j.verdict + " " + j.origin
                    + (j.closeMs >= 0 ? " close=" + j.closeMs : "")
                    + (j.unusableThen != null ? " " + j.unusableThen : ""));
        }

        @Override
        public void released(String key, String cameraId, CameraTaken.Verdict was, long heldMs, boolean asked,
                             boolean stillHeld) {
            journal.add("released " + key + " " + was + (asked ? " asked" : "") + (stillHeld ? " stillHeld" : ""));
        }

        @Override
        public void stopLifted(String key, ChannelRules.Event.Cause cause, Set<Holder> holders) {
            journal.add("stopLifted " + key + " " + cause);
        }

        @Override
        public void surroundInDark(boolean kept, ChannelRules.Event.Cause why, Integer sentry, boolean keepSetting,
                                   boolean recording, boolean recordsSurround) {
            journal.add("surroundInDark " + (kept ? "KEPT" : "RELEASED") + " " + why + " sentry=" + sentry
                    + (keepSetting ? "" : " keepOff")
                    + (recordsSurround ? " records" : recording ? " notInPlan" : ""));
        }

        @Override
        public void gaveUp(String key) {
            journal.add("gaveUp " + key);
        }

        @Override
        public void stopped(String key, String lastError) {
            journal.add("stopped " + key);
        }

        @Override
        public void waiting(ChannelScheduler.Wait wait) {
            journal.add("waiting " + wait.why + " " + wait.key);
        }

        @Override
        public void held(ChannelScheduler.Held h) {
            journal.add("held " + h.key + " " + h.cameraId + " round=" + h.round + " " + h.ownerKey
                    + (h.ownRound ? " own" : " other") + (h.kinds.isEmpty() ? "" : " " + h.kinds) + " ms=" + h.ms);
        }

        @Override
        public void heldEnded(String key, String cameraId, int round, long ms, CameraTaken.Verdict mark,
                              boolean wanted) {
            journal.add("heldEnded " + key + " " + cameraId + " round=" + round + " ms=" + ms
                    + (wanted ? "" : " unwanted") + (mark == null ? "" : " " + mark));
        }

        @Override
        public void deferred(String key, ChannelScheduler.Unusable why) {
            journal.add("deferred " + key + " " + why);
        }

        @Override
        public void recordWaitEnded(String key, long waitedMs, boolean withRecord) {
            journal.add("recordWaitEnded " + key + " " + withRecord);
        }

        @Override
        public void stepEnded(ChannelScheduler.StepReport r) {
            journal.add("stepEnded " + r.move + " " + r.key + (r.timedOut ? " timedOut" : "")
                    + (r.failure != null ? " failed " + r.failure.origin + " after=" + r.durationMs : "")
                    + (r.dropped != null ? " dropped " + r.dropped + " after=" + r.durationMs : "")
                    + (r.added.isEmpty() ? "" : " added=" + r.added)
                    + (r.counts != null ? " counts=" + r.counts.kind() : ""));
            Runnable then = afterStepEnded;
            afterStepEnded = null;
            if (then != null) {
                then.run();
            }
        }

        @Override
        public void opening(ChannelScheduler.StepContext c) {
            journal.add("opening " + c.key + " " + c.move + " sentry=" + c.vehicle.sentry + " fg=" + c.mainForeground
                    + " sinceClose=" + c.sinceCloseMs + " held=" + c.heldMs + " surround=" + c.surround);
        }

        @Override
        public void recorded(ChannelScheduler.StepRecord r) {
            records.add(r);
            journal.add("recorded " + r.context.key + " " + r.move + " " + r.result + " ms=" + r.ms
                    + (r.closeKind != null ? " kind=" + r.closeKind : "")
                    + (r.counts != null ? " counts=" + r.counts.kind() : "")
                    + (r.oldCloseMs >= 0 ? " oldClose=" + r.oldCloseMs : "")
                    + (r.context.surround != null ? " surround=" + r.context.surround : "")
                    + (r.lineage > 0 ? " lineage=" + r.lineage + "/" + r.lineageReset : "")
                    + (r.surroundFirstStartMs >= 0 ? " sf=" + r.surroundFirstStartMs + "/" + r.surroundFirstCabinMs : ""));
        }

        @Override
        public void surroundFirst(ChannelScheduler.SurroundFirst f) {
            journal.add("surroundFirst " + f.end + " gap=" + f.gapMs + " surround=" + f.surroundMs
                    + (f.surroundTimedOut ? "!" : "") + " cabins=" + f.cabinKeys + "/" + f.cabinWhy + "/" + f.cabinMs
                    + (f.cabinTimedOut ? "!" : "") + " open=" + f.reopenMs
                    + (f.failure != null ? " failed " + f.failure.origin : ""));
        }

        @Override
        public void openTrail(List<String> keys, List<Long> ms) {
            journal.add("openTrail " + keys);
        }

        @Override
        public void closing(List<String> keys, ChannelRules.Why why) {
            journal.add("closing " + keys + " " + why);
        }

        @Override
        public void sealing(List<String> keys, ChannelRules.Why why) {
            journal.add("sealing " + keys + " " + why);
        }

        @Override
        public void sealed(String key, long waitedMs, boolean timedOut) {
            journal.add("sealed " + key + " " + waitedMs + (timedOut ? " timedOut" : ""));
        }

        @Override
        public void sealCalledOff(String key, long ms) {
            journal.add("sealCalledOff " + key + " " + ms);
        }

        @Override
        public void closeTimedOut(List<String> keys, long maxMs, boolean surround) {
            journal.add("closeTimedOut " + keys);
        }

        @Override
        public void closeRound(String surroundKey, long surroundMs, boolean surroundTimedOut,
                               List<String> cabinKeys, List<Long> cabinMs, List<ChannelScheduler.Carried> carried,
                               List<ChannelScheduler.Other> others) {
            List<String> kept = new ArrayList<>();
            for (ChannelScheduler.Carried one : carried) {
                kept.add(one.key + " " + one.kind + " " + one.keptMs);
            }
            journal.add("closeRound " + surroundKey + " | " + String.join(", ", cabinKeys)
                    + (kept.isEmpty() ? "" : " | carried " + String.join(", ", kept))
                    + (others.isEmpty() ? "" : " | others " + othersText(others)));
        }

        @Override
        public void closeAftermath(List<String> closedKeys, ChannelRules.Why why, List<ChannelScheduler.Other> others) {
            journal.add("closeAftermath " + closedKeys + " " + why + " " + othersText(others));
        }

        @Override
        public void coupling(ChannelScheduler.Coupling c) {
            couplings.add(c);
            List<String> trouble = new ArrayList<>();
            for (ChannelScheduler.Trouble t : c.trouble) {
                trouble.add(t.key + ":" + t.failures + "/" + t.lost);
            }
            long end = c.lastResultAfterEndMs();
            journal.add("coupling " + c.phase + " " + c.kind + " " + c.keys + " "
                    + (c.why != null ? c.why : c.reason != null ? c.reason.source : "-") + " "
                    + othersText(java.util.Collections.singletonList(c.surround))
                    + " last=" + (end == Long.MIN_VALUE ? "none" : end + "/" + c.lastResultAfterStartMs())
                    + " trouble=" + String.join(",", trouble)
                    + (c.lineage > 0 ? " lineage=" + c.lineage + "/" + c.lineageReset : "")
                    + (c.phase == ChannelScheduler.Coupling.Phase.AFTER_30S ? " a1=" + c.deliveredAfter : "")
                    + (c.others.isEmpty() ? "" : " | others " + othersText(c.others)));
        }

        @Override
        public void rescueAftermath(String key, long stepMs, long measuredMs, ChannelRules.Move next, String nextKey,
                                    List<ChannelScheduler.Other> others) {
            journal.add("rescueAftermath " + key + " step=" + stepMs + " measured=" + measuredMs + " next=" + next
                    + (nextKey == null ? "" : " " + nextKey) + " " + othersText(others));
        }

        @Override
        public void openSpan(ChannelScheduler.OpenSpan span) {
            journal.add("openSpan " + span.key + " open=" + span.openMs + " added=" + span.added
                    + " dead=" + span.deadRemoved + " rescued=" + span.rescued + " removedOnly=" + span.removedOnly);
        }

        @Override
        public void sleep(String key, ChannelRules.Move move, long ms) {
            journal.add("sleep " + key + " " + move);
        }

        @Override
        public void exit(String key, ChannelRules.Move move, long ms) {
            journal.add("exit " + key + " " + move);
        }

        @Override
        public void resumed() {
            journal.add("resumed");
        }

        @Override
        public void woke(long sleptMs) {
            journal.add("woke " + sleptMs);
        }

        @Override
        public void listening(boolean on, boolean parked) {
            journal.add("listening " + on + (parked ? " parked" : ""));
        }

        @Override
        public void retiring(String key, ChannelRules.Move move, long ms) {
            journal.add("retiring " + key + " " + move);
        }

        @Override
        public void swapped(long retiredMs, boolean successor, List<ChannelScheduler.Orphan> orphans) {
            List<String> stuck = new ArrayList<>();
            for (ChannelScheduler.Orphan o : orphans) {
                stuck.add(o.key + " " + o.cameraId + " round=" + o.round + (o.kinds.isEmpty() ? "" : " " + o.kinds));
            }
            journal.add("swapped " + retiredMs + (successor ? " successor" : " none")
                    + (stuck.isEmpty() ? "" : " orphans " + String.join(", ", stuck)));
        }

        @Override
        public void stray(String cameraId, String report) {
            journal.add("stray " + cameraId + " " + report);
        }

        @Override
        public void superseded() {
            journal.add("superseded");
        }

        @Override
        public void asked(String key, String cameraId, CameraTaken.Verdict mark, int n, long heldMs, Boolean free,
                          boolean absent, boolean important) {
            journal.add("asked " + key + " " + n + (important ? " important" : " quiet")
                    + (mark == CameraTaken.Verdict.BLOCKED ? " blocked" : ""));
        }
    }
}
