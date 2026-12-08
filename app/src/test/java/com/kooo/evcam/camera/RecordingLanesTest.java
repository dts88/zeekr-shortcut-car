/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.kooo.evcam.camera.ChannelRules.Condition;
import com.kooo.evcam.camera.RecordingLanes.Facts;
import com.kooo.evcam.camera.RecordingLanes.Hint;
import com.kooo.evcam.camera.RecordingLanes.Recorder;
import com.kooo.evcam.camera.RecordingLanes.State;
import com.kooo.evcam.camera.RecordingLanes.Summary;
import com.kooo.evcam.camera.RecordingLanes.View;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RecordingLanesTest {

    private static final String SURROUND = CameraSlots.KEY_SURROUND;
    private static final String CABIN_REAR = CameraSlots.KEY_CABIN_REAR;
    private static final String CABIN_FRONT = CameraSlots.KEY_CABIN_FRONT;
    private static final List<String> PLAN = Arrays.asList(SURROUND, CABIN_REAR, CABIN_FRONT);
    private static final long T0 = 1_000_000L;

    private static Facts lane(String key, State state, Condition condition, Recorder recorder) {
        return new Facts(key, state, condition, false, false, false, recorder);
    }

    private static Facts cannotOpen(String key) {
        return new Facts(key, State.WAITING, Condition.BRINGING_UP, true, false, false, Recorder.READY);
    }

    private static Facts dark(String key, Condition condition) {
        return new Facts(key, State.WAITING, condition, false, false, true, Recorder.READY);
    }

    private static Facts held(String key, Condition condition) {
        return new Facts(key, State.WAITING, condition, true, true, false, Recorder.READY);
    }

    private static Facts waiting(String key, Condition condition) {
        return lane(key, State.WAITING, condition, Recorder.READY);
    }

    private static Facts live(String key) {
        return lane(key, State.LIVE, Condition.STREAMING, Recorder.BUSY);
    }

    private static RecordingLanes begun() {
        RecordingLanes lanes = new RecordingLanes();
        lanes.begin(PLAN, T0);
        return lanes;
    }

    @Test
    public void aWaitingLaneJoinsOnceItsCameraStreamsWithItsRecordOutput() {
        assertTrue(RecordingLanes.joins(State.WAITING, Recorder.READY, true, true));
    }

    @Test
    public void anyMissingConditionKeepsTheLaneWaiting() {
        assertFalse("相机没在出画面", RecordingLanes.joins(State.WAITING, Recorder.READY, false, true));
        assertFalse("出画面了，但会话里没有它的录像输出（预览的帧）：开的录一帧都收不到",
                RecordingLanes.joins(State.WAITING, Recorder.READY, true, false));
        assertFalse("录制器在建", RecordingLanes.joins(State.WAITING, Recorder.BUILDING, true, true));
        assertFalse("还没有录制器（画面尺寸没算出来）", RecordingLanes.joins(State.WAITING, Recorder.NONE, true, true));
        assertFalse("录制器在忙（在停、在停放、在重新备好）", RecordingLanes.joins(State.WAITING, Recorder.BUSY, true, true));
        assertFalse("录制器建不起来", RecordingLanes.joins(State.WAITING, Recorder.FAILED, true, true));
    }

    @Test
    public void aLaneAlreadyJoiningOrRecordingDoesNotJoinAgain() {
        assertFalse(RecordingLanes.joins(State.STARTING, Recorder.READY, true, true));
        assertFalse(RecordingLanes.joins(State.LIVE, Recorder.READY, true, true));
        assertFalse("不在这一次录像的计划里的从来不加入", RecordingLanes.joins(null, Recorder.READY, true, true));
    }

    @Test
    public void aStallWithAHealthyCameraIsTheDisksBusiness() {
        assertFalse(RecordingLanes.stallIsCamera(true, true, true));
    }

    @Test
    public void aStallWithAnyCameraTroubleIsTheCamerasBusiness() {
        assertTrue("相机没在出画面", RecordingLanes.stallIsCamera(false, true, true));
        assertTrue("会话里已经没有它的录像输出", RecordingLanes.stallIsCamera(true, false, true));
        assertTrue("最近没出过画面", RecordingLanes.stallIsCamera(true, true, false));
        assertTrue(RecordingLanes.stallIsCamera(false, false, false));
    }

    @Test
    public void aNewIntentStartsEveryPlannedLaneWaiting() {
        RecordingLanes lanes = begun();
        assertEquals(PLAN, lanes.keys());
        for (String key : PLAN) {
            assertEquals(State.WAITING, lanes.state(key));
            assertEquals(T0, lanes.sinceMs(key));
        }
        assertNull(lanes.state("right"));
        assertEquals(0, lanes.token("right"));
        assertEquals("不在计划里的什么都不做", 0, lanes.starting("right", T0));
        assertNull(lanes.state("right"));
    }

    @Test
    public void joiningAndLeavingBumpTheTokenAndStaleTasksAreVoid() {
        RecordingLanes lanes = begun();
        int joined = lanes.starting(CABIN_REAR, T0 + 1);
        assertEquals(State.STARTING, lanes.state(CABIN_REAR));
        assertTrue(lanes.current(CABIN_REAR, joined));
        lanes.live(CABIN_REAR, T0 + 2);
        assertEquals(State.LIVE, lanes.state(CABIN_REAR));
        assertEquals(T0 + 2, lanes.sinceMs(CABIN_REAR));
        assertTrue("写进第一笔不换计数", lanes.current(CABIN_REAR, joined));

        int left = lanes.waiting(CABIN_REAR, T0 + 3);
        assertEquals(State.WAITING, lanes.state(CABIN_REAR));
        assertFalse("退出之后，加入那一次的写不进、第一笔数据都不算", lanes.current(CABIN_REAR, joined));
        int again = lanes.starting(CABIN_REAR, T0 + 4);
        assertNotEquals(left, again);
        assertTrue(lanes.current(CABIN_REAR, again));
        assertFalse(lanes.current(CABIN_REAR, joined));
        assertEquals("别的路的计数不受影响", 0, lanes.token(SURROUND));
        assertTrue(lanes.current(SURROUND, 0));
    }

    @Test
    public void clearingVoidsEveryTask() {
        RecordingLanes lanes = begun();
        int token = lanes.starting(SURROUND, T0);
        lanes.clear();
        assertTrue(lanes.keys().isEmpty());
        assertNull(lanes.state(SURROUND));
        assertFalse(lanes.current(SURROUND, token));
    }

    @Test
    public void startingWithLanesComingUpIsPreparing() {
        RecordingLanes lanes = begun();
        Summary summary = lanes.summarize(Arrays.asList(
                lane(SURROUND, State.WAITING, Condition.BRINGING_UP, Recorder.BUILDING),
                lane(CABIN_REAR, State.WAITING, Condition.BRINGING_UP, Recorder.NONE),
                waiting(CABIN_FRONT, Condition.BRINGING_UP)));
        assertEquals(View.PREPARING, summary.view);
        assertEquals(PLAN, summary.planned);
        assertTrue(summary.liveKeys.isEmpty());
        assertFalse(summary.settled);
    }

    @Test
    public void aStreamingLaneWaitingForItsRecorderOrAJoiningLaneIsComingUp() {
        assertTrue(RecordingLanes.bringingUp(lane(SURROUND, State.WAITING, Condition.STREAMING, Recorder.BUILDING)));
        assertTrue(RecordingLanes.bringingUp(waiting(SURROUND, Condition.STREAMING)));
        assertTrue(RecordingLanes.bringingUp(lane(SURROUND, State.STARTING, Condition.STREAMING, Recorder.BUSY)));
        assertFalse("被拿着的一时半会儿回不来", RecordingLanes.bringingUp(waiting(SURROUND, Condition.TAKEN)));
        assertFalse("在救", RecordingLanes.bringingUp(waiting(SURROUND, Condition.RESCUING)));
        assertFalse("停手", RecordingLanes.bringingUp(waiting(SURROUND, Condition.GAVE_UP)));
        assertFalse("录制器建不起来",
                RecordingLanes.bringingUp(lane(SURROUND, State.WAITING, Condition.STREAMING, Recorder.FAILED)));
        assertFalse("关着、现在用不了相机：主界面回到前台之前不会开", RecordingLanes.bringingUp(cannotOpen(SURROUND)));
    }

    @Test
    public void lanesThatCannotOpenAreWaitingNotPreparing() {
        RecordingLanes lanes = begun();
        Summary first = lanes.summarize(Arrays.asList(
                cannotOpen(SURROUND), cannotOpen(CABIN_REAR), cannotOpen(CABIN_FRONT)));
        assertEquals(View.WAITING, first.view);
        assertTrue(first.settled);
        assertEquals("会自己起来的不算停手", Hint.Kind.NONE, first.hint.kind);
        assertEquals(View.WAITING, lanes.summarize(Arrays.asList(
                waiting(SURROUND, Condition.BRINGING_UP), cannotOpen(CABIN_REAR), cannotOpen(CABIN_FRONT))).view);
    }

    @Test
    public void lanesReleasedByTheDarkAreNotComingUp() {
        assertFalse(RecordingLanes.bringingUp(dark(CABIN_REAR, Condition.BRINGING_UP)));
        assertFalse("被车机拿着也一样", RecordingLanes.bringingUp(dark(CABIN_REAR, Condition.TAKEN)));
        assertTrue("在加入的照算（它马上会退出）", RecordingLanes.bringingUp(new Facts(CABIN_REAR, State.STARTING,
                Condition.BRINGING_UP, false, false, true, Recorder.BUSY)));

        RecordingLanes lanes = begun();
        Summary first = lanes.summarize(Arrays.asList(waiting(SURROUND, Condition.BRINGING_UP),
                dark(CABIN_REAR, Condition.BRINGING_UP), dark(CABIN_FRONT, Condition.BRINGING_UP)));
        assertEquals("环视在起来：准备中", View.PREPARING, first.view);
        assertFalse(first.settled);
        Summary settled = lanes.summarize(Arrays.asList(live(SURROUND),
                dark(CABIN_REAR, Condition.BRINGING_UP), dark(CABIN_FRONT, Condition.BRINGING_UP)));
        assertEquals(View.RECORDING, settled.view);
        assertTrue("环视录起来就落定", settled.settled);
        assertEquals(Collections.singletonList(SURROUND), settled.liveKeys);
    }

    @Test
    public void aSurroundReleasedByTheDarkWithTheCabinsIsWaitingAndSettled() {
        RecordingLanes lanes = begun();
        Summary summary = lanes.summarize(Arrays.asList(dark(SURROUND, Condition.BRINGING_UP),
                dark(CABIN_REAR, Condition.TAKEN), dark(CABIN_FRONT, Condition.BRINGING_UP)));
        assertEquals(View.WAITING, summary.view);
        assertTrue("三路都熄屏放开：落定", summary.settled);
        assertTrue(summary.liveKeys.isEmpty());
        assertEquals(RecordingLanes.Hint.Kind.NONE, summary.hint.kind);
    }

    @Test
    public void aLitLaneNobodyHasClaimedYetIsStillComingUp() {
        RecordingLanes lanes = begun();
        assertFalse(lanes.summarize(Arrays.asList(live(SURROUND), waiting(CABIN_REAR, Condition.BRINGING_UP),
                waiting(CABIN_FRONT, Condition.BRINGING_UP))).settled);
    }

    @Test
    public void oneLiveLaneIsRecording() {
        RecordingLanes lanes = begun();
        Summary summary = lanes.summarize(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN), waiting(CABIN_FRONT, Condition.BRINGING_UP)));
        assertEquals(View.RECORDING, summary.view);
        assertEquals(Collections.singletonList(SURROUND), summary.liveKeys);
    }

    @Test
    public void startingWithNothingComingUpIsWaitingAndNeverPreparingAgain() {
        RecordingLanes lanes = begun();
        Summary first = lanes.summarize(Arrays.asList(
                waiting(SURROUND, Condition.TAKEN), waiting(CABIN_REAR, Condition.RESCUING),
                lane(CABIN_FRONT, State.WAITING, Condition.STREAMING, Recorder.FAILED)));
        assertEquals(View.WAITING, first.view);
        Summary later = lanes.summarize(Arrays.asList(
                waiting(SURROUND, Condition.BRINGING_UP), waiting(CABIN_REAR, Condition.RESCUING),
                lane(CABIN_FRONT, State.WAITING, Condition.STREAMING, Recorder.FAILED)));
        assertEquals("环视放开了、在起来：不回到准备中", View.WAITING, later.view);
    }

    @Test
    public void afterRecordingNoLiveLaneIsWaitingEvenWhileOneComesBack() {
        RecordingLanes lanes = begun();
        assertEquals(View.PREPARING, lanes.summarize(Collections.singletonList(
                waiting(SURROUND, Condition.BRINGING_UP))).view);
        assertEquals(View.RECORDING, lanes.summarize(Collections.singletonList(live(SURROUND))).view);
        assertEquals(View.WAITING, lanes.summarize(Collections.singletonList(
                waiting(SURROUND, Condition.TAKEN))).view);
        assertEquals(View.WAITING, lanes.summarize(Collections.singletonList(
                waiting(SURROUND, Condition.STREAMING))).view);
        assertEquals(View.RECORDING, lanes.summarize(Collections.singletonList(live(SURROUND))).view);
    }

    @Test
    public void aNewIntentCanBePreparingAgain() {
        RecordingLanes lanes = begun();
        lanes.summarize(Collections.singletonList(live(SURROUND)));
        lanes.clear();
        lanes.begin(PLAN, T0 + 1_000);
        assertEquals(View.PREPARING, lanes.summarize(Collections.singletonList(
                waiting(SURROUND, Condition.BRINGING_UP))).view);
    }

    @Test
    public void theStartSettlesOnceNoLaneIsStillComingUp() {
        RecordingLanes lanes = begun();
        assertFalse(lanes.summarize(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN), waiting(CABIN_FRONT, Condition.BRINGING_UP)))
                .settled);
        Summary settled = lanes.summarize(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN), live(CABIN_FRONT)));
        assertTrue(settled.settled);
        assertEquals(Arrays.asList(SURROUND, CABIN_FRONT), settled.liveKeys);
    }

    @Test
    public void theStartSettlesOnlyOnce() {
        RecordingLanes lanes = begun();
        assertTrue(lanes.summarize(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN), live(CABIN_FRONT))).settled);
        assertTrue(lanes.summarize(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.STREAMING), live(CABIN_FRONT))).settled);
    }

    @Test
    public void startingWithNothingComingUpSettlesAtOnce() {
        RecordingLanes lanes = begun();
        Summary summary = lanes.summarize(Arrays.asList(
                waiting(SURROUND, Condition.TAKEN), waiting(CABIN_REAR, Condition.TAKEN),
                waiting(CABIN_FRONT, Condition.GAVE_UP)));
        assertTrue(summary.settled);
        assertTrue(summary.liveKeys.isEmpty());
    }

    @Test
    public void nothingToSayWhileEveryLaneRecordsOrComesUp() {
        assertEquals(Hint.Kind.NONE, RecordingLanes.hint(Arrays.asList(live(SURROUND), live(CABIN_REAR))).kind);
        assertEquals("在救、在起来的不说", Hint.Kind.NONE, RecordingLanes.hint(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.RESCUING),
                waiting(CABIN_FRONT, Condition.BRINGING_UP))).kind);
        assertEquals(Hint.Kind.NONE, RecordingLanes.hint(Collections.<Facts>emptyList()).kind);
    }

    @Test
    public void oneTakenLaneIsNamed() {
        Hint hint = RecordingLanes.hint(Arrays.asList(live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN)));
        assertEquals(Hint.Kind.LANE_TAKEN, hint.kind);
        assertEquals(CABIN_REAR, hint.key);
    }

    @Test
    public void aLaneReleasedByTheDarkIsNotSaidToBeTaken() {
        assertEquals(Hint.Kind.NONE, RecordingLanes.hint(Arrays.asList(
                live(SURROUND), dark(CABIN_REAR, Condition.TAKEN), dark(CABIN_FRONT, Condition.BRINGING_UP))).kind);
        Hint hint = RecordingLanes.hint(Arrays.asList(
                live(SURROUND), dark(CABIN_REAR, Condition.TAKEN), waiting(CABIN_FRONT, Condition.TAKEN)));
        assertEquals("只说亮着时被拿着的那一路", Hint.Kind.LANE_TAKEN, hint.kind);
        assertEquals(CABIN_FRONT, hint.key);
    }

    @Test
    public void twoTakenLanesAreSaidTogether() {
        Hint hint = RecordingLanes.hint(Arrays.asList(
                waiting(SURROUND, Condition.TAKEN), waiting(CABIN_REAR, Condition.TAKEN), live(CABIN_FRONT)));
        assertEquals(Hint.Kind.LANES_TAKEN, hint.kind);
        assertNull(hint.key);
    }

    @Test
    public void aLaneThatGaveUpOrHasNoRecorderIsSaidToBeUnavailable() {
        Hint gaveUp = RecordingLanes.hint(Arrays.asList(
                live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN), waiting(CABIN_FRONT, Condition.GAVE_UP)));
        assertEquals(Hint.Kind.LANE_UNAVAILABLE, gaveUp.kind);
        assertEquals(CABIN_FRONT, gaveUp.key);
        Hint noRecorder = RecordingLanes.hint(Arrays.asList(
                live(SURROUND), lane(CABIN_REAR, State.WAITING, Condition.STREAMING, Recorder.FAILED)));
        assertEquals(Hint.Kind.LANE_UNAVAILABLE, noRecorder.kind);
        assertEquals(CABIN_REAR, noRecorder.key);
    }

    @Test
    public void aLaneHeldPastSixtySecondsIsSaidToBeUnavailable() {
        Hint hint = RecordingLanes.hint(Arrays.asList(live(SURROUND), held(CABIN_REAR, Condition.BRINGING_UP)));
        assertEquals(Hint.Kind.LANE_UNAVAILABLE, hint.kind);
        assertEquals(CABIN_REAR, hint.key);
        Hint taken = RecordingLanes.hint(Arrays.asList(live(SURROUND), held(CABIN_REAR, Condition.TAKEN),
                waiting(CABIN_FRONT, Condition.TAKEN)));
        assertEquals("占着没返回的那一路先说", Hint.Kind.LANE_UNAVAILABLE, taken.kind);
        assertEquals(CABIN_REAR, taken.key);
        assertFalse("不算在起来", RecordingLanes.bringingUp(held(CABIN_REAR, Condition.BRINGING_UP)));
        Hint streaming = RecordingLanes.hint(Arrays.asList(live(SURROUND),
                new Facts(CABIN_REAR, State.LIVE, Condition.STREAMING, false, true, false, Recorder.BUSY)));
        assertEquals("在录的那一路不说", Hint.Kind.NONE, streaming.kind);
        Hint notYet = RecordingLanes.hint(Arrays.asList(live(SURROUND), waiting(CABIN_REAR, Condition.BRINGING_UP)));
        assertEquals("60 秒以内（调度还没报）：照旧在起来，不说", Hint.Kind.NONE, notYet.kind);

        RecordingLanes lanes = begun();
        Summary summary = lanes.summarize(Arrays.asList(held(SURROUND, Condition.BRINGING_UP),
                held(CABIN_REAR, Condition.RESCUING)));
        assertEquals("一路都没在录：等待摄像头", View.WAITING, summary.view);
        assertTrue(summary.settled);
        assertEquals("不算各路都停手", Hint.Kind.NONE, summary.hint.kind);
    }

    @Test
    public void everyLaneGivingUpWithNothingLiveIsAllGaveUp() {
        List<Facts> all = Arrays.asList(waiting(SURROUND, Condition.GAVE_UP),
                lane(CABIN_REAR, State.WAITING, Condition.STREAMING, Recorder.FAILED),
                waiting(CABIN_FRONT, Condition.GAVE_UP));
        assertTrue(RecordingLanes.allGaveUp(all));
        assertEquals(Hint.Kind.ALL_GAVE_UP, RecordingLanes.hint(all).kind);
        assertNull(RecordingLanes.hint(all).key);

        List<Facts> oneStillTrying = new ArrayList<>(all);
        oneStillTrying.set(2, waiting(CABIN_FRONT, Condition.RESCUING));
        assertFalse(RecordingLanes.allGaveUp(oneStillTrying));
        assertEquals("一路都没在录、也不是都停手：不说（界面照等待摄像头说）", Hint.Kind.NONE,
                RecordingLanes.hint(oneStillTrying).kind);
        oneStillTrying.set(2, waiting(CABIN_FRONT, Condition.TAKEN));
        assertFalse(RecordingLanes.allGaveUp(oneStillTrying));
        assertFalse("没有路不算", RecordingLanes.allGaveUp(Collections.<Facts>emptyList()));
    }

    @Test
    public void allGaveUpIsStillWaitingNotStopped() {
        RecordingLanes lanes = begun();
        Summary summary = lanes.summarize(Arrays.asList(waiting(SURROUND, Condition.GAVE_UP),
                waiting(CABIN_REAR, Condition.GAVE_UP), waiting(CABIN_FRONT, Condition.GAVE_UP)));
        assertEquals(View.WAITING, summary.view);
        assertEquals(Hint.Kind.ALL_GAVE_UP, summary.hint.kind);
    }

    @Test
    public void summariesCompareByWhatTheySay() {
        List<Facts> facts = Arrays.asList(live(SURROUND), waiting(CABIN_REAR, Condition.TAKEN),
                waiting(CABIN_FRONT, Condition.BRINGING_UP));
        assertTrue(begun().summarize(facts).sameAs(begun().summarize(facts)));
        RecordingLanes lanes = begun();
        Summary taken = lanes.summarize(facts);
        Summary rescuing = lanes.summarize(Arrays.asList(live(SURROUND), waiting(CABIN_REAR, Condition.RESCUING),
                waiting(CABIN_FRONT, Condition.BRINGING_UP)));
        assertFalse("状态条那一句变了", taken.sameAs(rescuing));
        assertFalse(Summary.NONE.sameAs(taken));
        assertTrue(Summary.NONE.sameAs(Summary.NONE));
        assertFalse(Summary.NONE.sameAs(null));
        assertTrue("没在录：计划是空的", Summary.NONE.planned.isEmpty());
    }

    @Test
    public void aNamedRecorderIsPreparedWhileTheCameraStreamsOrComesUp() {
        assertTrue(RecordingLanes.keepsNamedRecorder(Condition.STREAMING, false, false));
        assertTrue(RecordingLanes.keepsNamedRecorder(Condition.BRINGING_UP, false, false));
    }

    @Test
    public void aNamedRecorderIsNotKeptForACameraThatWillNotStreamSoon() {
        assertFalse("被拿着", RecordingLanes.keepsNamedRecorder(Condition.TAKEN, false, false));
        assertFalse("在救", RecordingLanes.keepsNamedRecorder(Condition.RESCUING, false, false));
        assertFalse("停手", RecordingLanes.keepsNamedRecorder(Condition.GAVE_UP, false, false));
        assertFalse("关着、现在用不了相机", RecordingLanes.keepsNamedRecorder(Condition.BRINGING_UP, true, false));
        assertFalse("熄屏放开了", RecordingLanes.keepsNamedRecorder(Condition.BRINGING_UP, false, true));
        assertFalse("熄屏那一下还在出画面也一样：调度这一轮就关它", RecordingLanes.keepsNamedRecorder(
                Condition.STREAMING, false, true));
    }

    @Test
    public void aJoinedLaneFollowsTheNextSharedName() {
        assertTrue(RecordingLanes.alignsNow(true, true, false));
    }

    @Test
    public void onlyAnOffCycleRecordingLaneSwitches() {
        assertFalse("名字本来就是共用的：不切", RecordingLanes.alignsNow(false, true, false));
        assertFalse("正在切段、快速恢复：这一次不切，等下一次换名字", RecordingLanes.alignsNow(true, false, false));
        assertFalse("叫停了", RecordingLanes.alignsNow(true, true, true));
    }
}
