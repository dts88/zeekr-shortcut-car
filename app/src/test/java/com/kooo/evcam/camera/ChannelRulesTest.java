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
import static org.junit.Assert.fail;

import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraDevice;

import com.kooo.evcam.camera.CameraNeeds.Holder;
import com.kooo.evcam.camera.ChannelRules.Condition;
import com.kooo.evcam.camera.ChannelRules.Decision;
import com.kooo.evcam.camera.ChannelRules.Device;
import com.kooo.evcam.camera.ChannelRules.Event;
import com.kooo.evcam.camera.ChannelRules.Kind;
import com.kooo.evcam.camera.ChannelRules.Lane;
import com.kooo.evcam.camera.ChannelRules.Move;
import com.kooo.evcam.camera.ChannelRules.Out;
import com.kooo.evcam.camera.ChannelRules.Outcome;
import com.kooo.evcam.camera.ChannelRules.RecordPrep;
import com.kooo.evcam.camera.ChannelRules.Rescue;
import com.kooo.evcam.camera.ChannelRules.Why;
import com.kooo.evcam.camera.ChannelRules.World;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ChannelRulesTest {

    private static final long T0 = 1_000_000L;
    private static final String SUR = CameraSlots.KEY_SURROUND;
    private static final String REAR = CameraSlots.KEY_CABIN_REAR;
    private static final String FRONT = CameraSlots.KEY_CABIN_FRONT;
    private static final int DEVICE_ERROR = CameraDevice.StateCallback.ERROR_CAMERA_DEVICE;

    private final Lane surround = new Lane(SUR, "2");
    private final Lane rear = new Lane(REAR, "1");
    private final Lane front = new Lane(FRONT, "0");
    private final World w = new World(Arrays.asList(front, rear, surround));

    private final Out pvS = new Out(Kind.PREVIEW, "preview-2");
    private final Out pvR = new Out(Kind.PREVIEW, "preview-1");
    private final Out pvF = new Out(Kind.PREVIEW, "preview-0");
    private final Out recS = new Out(Kind.RECORD, "recorder-2");
    private final Out recR = new Out(Kind.RECORD, "recorder-1");
    private final Out recF = new Out(Kind.RECORD, "recorder-0");
    private final Out mirror = new Out(Kind.MIRROR, "mirror");

    private List<Event> events = new ArrayList<>();
    private final List<Decision> done = new ArrayList<>();

    @Before
    public void setUp() {
        w.now = T0;
        w.screenOn = true;
        w.foregroundService = true;
        w.cameraUsable = true;
        w.heardAnything = true;
        w.keepWhenDark = true;
    }

    private void keptInDark() {
        w.sentry = 2;
        w.lastSentry = 2;
        w.surroundInDark = ChannelRules.SurroundInDark.KEPT;
    }

    @Test
    public void previewWantsEveryLaneOnlyWhileTheScreenIsOn() {
        claim(Holder.PREVIEW);
        for (Lane lane : w.lanes) {
            assertEquals(EnumSet.of(Holder.PREVIEW), ChannelRules.wantedBy(w, lane));
        }
        w.screenOn = false;
        for (Lane lane : w.lanes) {
            assertFalse("熄屏时主界面看不见，PREVIEW 不算", ChannelRules.wanted(w, lane));
        }
    }

    @Test
    public void recordingWantsTheLanesInItsPlan() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        w.recordPlan.add(REAR);
        rear.declared.add(recR);
        assertTrue(ChannelRules.wanted(w, surround));
        assertTrue(ChannelRules.wanted(w, rear));
        assertEquals(set(recR), ChannelRules.wantedOutputs(w, rear));
        assertFalse("不在这次录像计划里", ChannelRules.wanted(w, front));
        w.screenOn = false;
        assertFalse("熄屏、环视没留着：放开（项目所有者 2026-10-27）", ChannelRules.wanted(w, surround));
        keptInDark();
        assertTrue("熄屏、环视留着（哨兵布防、熄屏持续录制开）：照录", ChannelRules.wanted(w, surround));
        assertFalse("熄屏座舱放开（项目所有者 2026-10-12 D2）", ChannelRules.wanted(w, rear));
        assertTrue("录像输出也不要", ChannelRules.wantedOutputs(w, rear).isEmpty());
        w.screenOn = true;
        assertTrue("亮屏又要了", ChannelRules.wanted(w, rear));
        assertEquals(set(recR), ChannelRules.wantedOutputs(w, rear));
    }

    @Test
    public void aSurroundThatIsNotEnabledOpensForTheMirrorOnly() {
        Lane sur = new Lane(SUR, "2");
        Lane cab = new Lane(REAR, "1");
        World cabinsOnly = new World(Arrays.asList(cab, sur), new LinkedHashSet<>(Collections.singletonList(REAR)));
        cabinsOnly.screenOn = true;
        cabinsOnly.holders.add(Holder.PREVIEW);
        cabinsOnly.holders.add(Holder.PHOTO);
        sur.declared.add(pvS);
        assertFalse("没启用：主界面预览、拍照都不要", ChannelRules.wanted(cabinsOnly, sur));
        assertTrue(ChannelRules.wantedOutputs(cabinsOnly, sur).isEmpty());
        assertEquals(EnumSet.of(Holder.PREVIEW, Holder.PHOTO), ChannelRules.wantedBy(cabinsOnly, cab));

        cabinsOnly.holders.add(Holder.MIRROR);
        sur.declared.add(mirror);
        assertEquals(EnumSet.of(Holder.MIRROR), ChannelRules.wantedBy(cabinsOnly, sur));
        assertEquals("会话里只带后视镜", set(mirror), ChannelRules.wantedOutputs(cabinsOnly, sur));
    }

    @Test
    public void theSideViewWantsTheSurroundLikeTheMirror() {
        Out side = new Out(Kind.SIDE, "side");
        Lane sur = new Lane(SUR, "2");
        Lane cab = new Lane(REAR, "1");
        World cabinsOnly = new World(Arrays.asList(cab, sur), new LinkedHashSet<>(Collections.singletonList(REAR)));
        cabinsOnly.screenOn = true;
        sur.declared.add(side);
        sur.declared.add(mirror);
        assertTrue("没登记：声明着也不要", ChannelRules.wantedOutputs(cabinsOnly, sur).isEmpty());
        assertFalse(ChannelRules.wanted(cabinsOnly, sur));

        cabinsOnly.holders.add(Holder.SIDE_VIEW);
        assertEquals(EnumSet.of(Holder.SIDE_VIEW), ChannelRules.wantedBy(cabinsOnly, sur));
        assertFalse("座舱不为它开", ChannelRules.wanted(cabinsOnly, cab));
        assertEquals("只要盲区画面那块画布", set(side), ChannelRules.wantedOutputs(cabinsOnly, sur));

        cabinsOnly.holders.add(Holder.MIRROR);
        assertEquals("和超级镜子各要各的", set(mirror, side), ChannelRules.wantedOutputs(cabinsOnly, sur));
    }

    @Test
    public void theHudCanvasFollowsTheSideViewHolder() {
        Out side = new Out(Kind.SIDE, "side");
        Out hud = new Out(Kind.HUD, "hud");
        Lane sur = new Lane(SUR, "2");
        Lane cab = new Lane(REAR, "1");
        World w = new World(Arrays.asList(cab, sur), new LinkedHashSet<>(Collections.singletonList(REAR)));
        w.screenOn = true;
        sur.declared.add(hud);
        cab.declared.add(new Out(Kind.HUD, "hud-on-cabin"));
        assertTrue("没登记：声明着也不要", ChannelRules.wantedOutputs(w, sur).isEmpty());

        w.holders.add(Holder.SIDE_VIEW);
        assertEquals("只要 HUD 那块", set(hud), ChannelRules.wantedOutputs(w, sur));
        assertTrue("座舱不为它开", ChannelRules.wantedOutputs(w, cab).isEmpty());
        assertFalse(ChannelRules.wanted(w, cab));

        sur.declared.add(side);
        assertEquals("中控屏、HUD 两块一起要", set(hud, side), ChannelRules.wantedOutputs(w, sur));

        w.screenOn = false;
        w.keepWhenDark = true;
        w.surroundInDark = ChannelRules.SurroundInDark.KEPT;
        assertTrue("熄屏、没在开车：环视留着也不要盲区画面", ChannelRules.wantedOutputs(w, sur).isEmpty());
        assertFalse(ChannelRules.wanted(w, sur));
        w.driving = true;
        assertEquals("在开车：照旧要", set(hud, side), ChannelRules.wantedOutputs(w, sur));
        w.surroundInDark = ChannelRules.SurroundInDark.RELEASED;
        assertEquals("在开车时环视不按熄屏放开", set(hud, side), ChannelRules.wantedOutputs(w, sur));
    }

    @Test
    public void theMirrorWantsTheRearCabinOnlyInTheRearCabinViews() {
        Out cabinMirror = new Out(Kind.MIRROR, "mirror-cabin");
        Lane sur = new Lane(SUR, "2");
        Lane cab = new Lane(REAR, "1");
        Lane cabFront = new Lane(FRONT, "0");
        World surroundOnly = new World(Arrays.asList(cabFront, cab, sur), new LinkedHashSet<>(Collections.singletonList(SUR)));
        surroundOnly.screenOn = true;
        surroundOnly.holders.add(Holder.PREVIEW);
        surroundOnly.holders.add(Holder.PHOTO);
        surroundOnly.holders.add(Holder.MIRROR);
        cab.declared.add(cabinMirror);
        assertFalse("四向、前后：超级镜子不要后座舱", ChannelRules.wanted(surroundOnly, cab));
        assertTrue(ChannelRules.wantedOutputs(surroundOnly, cab).isEmpty());

        surroundOnly.mirrorCabin = true;
        assertEquals("没启用：只有超级镜子要它", EnumSet.of(Holder.MIRROR), ChannelRules.wantedBy(surroundOnly, cab));
        assertEquals("只带超级镜子那块画布", set(cabinMirror), ChannelRules.wantedOutputs(surroundOnly, cab));
        assertFalse("前座舱不为它开", ChannelRules.wanted(surroundOnly, cabFront));

        surroundOnly.holders.remove(Holder.MIRROR);
        assertFalse("超级镜子没登记：不要", ChannelRules.wanted(surroundOnly, cab));
        assertTrue(ChannelRules.wantedOutputs(surroundOnly, cab).isEmpty());

        surroundOnly.holders.add(Holder.MIRROR);
        surroundOnly.screenOn = false;
        assertTrue("熄屏照旧放开座舱", ChannelRules.releasedByDark(surroundOnly, cab));
        assertFalse(ChannelRules.wanted(surroundOnly, cab));
        assertTrue(ChannelRules.wantedOutputs(surroundOnly, cab).isEmpty());
    }

    @Test
    public void everyLaneIsEnabledWhenNoneAreNamed() {
        assertEquals(new LinkedHashSet<>(Arrays.asList(SUR, REAR, FRONT)), w.enabled);
    }

    @Test
    public void photoWantsEveryLaneAndTheMirrorOnlyTheSurround() {
        claim(Holder.MIRROR);
        assertEquals(EnumSet.of(Holder.MIRROR), ChannelRules.wantedBy(w, surround));
        assertFalse(ChannelRules.wanted(w, rear));
        assertFalse(ChannelRules.wanted(w, front));
        claim(Holder.PHOTO);
        assertEquals(EnumSet.of(Holder.MIRROR, Holder.PHOTO), ChannelRules.wantedBy(w, surround));
        assertEquals(EnumSet.of(Holder.PHOTO), ChannelRules.wantedBy(w, rear));
        assertEquals(EnumSet.of(Holder.PHOTO), ChannelRules.wantedBy(w, front));
        w.screenOn = false;
        keptInDark();
        assertTrue("熄屏、没在开车：拍照、超级镜子都不算（项目所有者 2026-10-27），留着的环视也不要",
                ChannelRules.wantedBy(w, surround).isEmpty());
        assertTrue(ChannelRules.wantedBy(w, rear).isEmpty());
        assertTrue(ChannelRules.wantedBy(w, front).isEmpty());
        w.driving = true;
        assertEquals("在开车：熄屏拍照只要环视（和以前一样）", EnumSet.of(Holder.MIRROR, Holder.PHOTO),
                ChannelRules.wantedBy(w, surround));
        assertTrue(ChannelRules.wantedBy(w, rear).isEmpty());
        assertTrue(ChannelRules.wantedBy(w, front).isEmpty());
    }

    @Test
    public void inChannelDarkOnlyAKeptSurroundIsWantedAndOnlyByRecording() {
        assertFalse("亮着、谁都没登记：不算放开", ChannelRules.releasedByDark(w, rear));
        assertFalse(ChannelRules.releasedByDark(w, surround));
        w.screenOn = false;
        assertTrue("谁都没登记也算", ChannelRules.releasedByDark(w, rear));
        assertTrue(ChannelRules.releasedByDark(w, front));
        assertTrue("环视没留着：也放开", ChannelRules.releasedByDark(w, surround));
        assertTrue("自定义车型的第四路也放开", ChannelRules.releasedByDark(w, new Lane(CameraSlots.KEY_FOURTH, "3")));
        keptInDark();
        assertFalse("环视留着：不放开", ChannelRules.releasedByDark(w, surround));
        w.keepWhenDark = false;
        assertTrue("熄屏持续录制关着：哨兵布防也放开", ChannelRules.releasedByDark(w, surround));
        w.keepWhenDark = true;

        planAll();
        for (Holder holder : Holder.values()) {
            w.holders.clear();
            claim(holder);
            assertFalse(holder + "：熄屏时后座舱谁都不要", ChannelRules.wanted(w, rear));
            assertFalse(holder + "：熄屏时前座舱谁都不要", ChannelRules.wanted(w, front));
            assertEquals(holder + "：留着的环视只算录像", holder == Holder.RECORDING, ChannelRules.wanted(w, surround));
        }
        w.surroundInDark = ChannelRules.SurroundInDark.RELEASED;
        for (Holder holder : Holder.values()) {
            w.holders.clear();
            claim(holder);
            assertFalse(holder + "：没留着的环视谁都不要", ChannelRules.wanted(w, surround));
        }
        w.driving = true;
        for (Holder holder : Holder.values()) {
            w.holders.clear();
            claim(holder);
            assertFalse(holder + "：在开车，座舱照旧放开", ChannelRules.wanted(w, rear));
            assertEquals(holder + "：在开车，环视照它自己的规矩", holder != Holder.PREVIEW, ChannelRules.wanted(w, surround));
        }
        w.driving = false;
        w.screenOn = true;
        for (Holder holder : Holder.values()) {
            w.holders.clear();
            claim(holder);
            assertEquals(holder + "：亮屏照登记表", holder != Holder.MIRROR && holder != Holder.SIDE_VIEW,
                    ChannelRules.wanted(w, rear));
            assertFalse(ChannelRules.releasedByDark(w, rear));
        }
    }

    @Test
    public void theChannelCallsItDarkOnlyAfterThirtySecondsOrWhenTheHeadUnitSleeps() {
        assertFalse("亮着", ChannelRules.darkForChannel(false, -1, false));
        assertFalse("刚黑", ChannelRules.darkForChannel(true, 0, false));
        assertFalse("10-13 20:10:11 车门开关的那 4.7 秒", ChannelRules.darkForChannel(true, 4_700, false));
        assertFalse("29.999 秒", ChannelRules.darkForChannel(true, ChannelRules.HOLD_MS - 1, false));
        assertTrue("黑满 30 秒", ChannelRules.darkForChannel(true, ChannelRules.HOLD_MS, false));
        assertTrue("起点不明：按满 30 秒算", ChannelRules.darkForChannel(true, -1, false));
        assertTrue("车机要睡：不等 30 秒", ChannelRules.darkForChannel(true, 5_000, true));
        assertTrue(ChannelRules.darkForChannel(true, -1, true));

        assertEquals("亮着不等", -1, ChannelRules.untilDarkForChannel(false, -1, false));
        assertEquals(ChannelRules.HOLD_MS, ChannelRules.untilDarkForChannel(true, 0, false));
        assertEquals(ChannelRules.HOLD_MS - 4_700, ChannelRules.untilDarkForChannel(true, 4_700, false));
        assertEquals(1, ChannelRules.untilDarkForChannel(true, ChannelRules.HOLD_MS - 1, false));
        assertEquals("已经算黑了", -1, ChannelRules.untilDarkForChannel(true, ChannelRules.HOLD_MS, false));
        assertEquals("起点不明", -1, ChannelRules.untilDarkForChannel(true, -1, false));
        assertEquals("车机要睡", -1, ChannelRules.untilDarkForChannel(true, 5_000, true));
    }

    @Test
    public void aClosedCabinIsNotOpenedWhileTheScreenIsDarkButNotYetThirtySeconds() {
        w.screenDark = true;
        assertTrue("关着的座舱不开：算放开", ChannelRules.releasedByDark(w, rear));
        assertTrue(ChannelRules.releasedByDark(w, front));
        assertFalse("环视照登记表", ChannelRules.releasedByDark(w, surround));
        rear.device = Device.OPEN;
        assertFalse("开着的照旧", ChannelRules.releasedByDark(w, rear));
        rear.device = Device.OPENING;
        assertFalse("在开的照旧开完", ChannelRules.releasedByDark(w, rear));
        rear.device = Device.CLOSED;

        planAll();
        surround.declared.add(recS);
        rear.declared.add(recR);
        front.declared.add(recF);
        claim(Holder.RECORDING);
        assertEquals(Move.IDLE, run().move);
        assertEquals("只开了环视", 1, done.size());
        assertEquals(Move.OPEN, done.get(0).move);
        assertEquals(Collections.singletonList(SUR), done.get(0).keys);
        assertTrue(rear.device == Device.CLOSED && front.device == Device.CLOSED);

        w.sentry = 2;
        w.screenOn = false;
        assertEquals("黑满 30 秒：没有座舱可放，什么都不动", Move.IDLE, run().move);
        assertEquals(1, done.size());

        w.screenOn = true;
        w.screenDark = false;
        assertEquals(Move.IDLE, run().move);
        assertEquals("亮了：后座舱、前座舱一路一路开", 3, done.size());
        assertEquals(Collections.singletonList(REAR), done.get(1).keys);
        assertEquals(Collections.singletonList(FRONT), done.get(2).keys);
    }

    @Test
    public void recordingKeepsTheRecordOutputOfEveryPlannedLaneEvenInTheDark() {
        assertFalse(ChannelRules.keepsRecordOutput(w, rear));
        claim(Holder.RECORDING);
        assertFalse("不在计划里", ChannelRules.keepsRecordOutput(w, rear));
        w.recordPlan.add(REAR);
        assertTrue(ChannelRules.keepsRecordOutput(w, rear));
        w.screenOn = false;
        assertTrue("熄屏放开了也留着", ChannelRules.keepsRecordOutput(w, rear));
        drop(Holder.RECORDING);
        assertFalse("停了录不留", ChannelRules.keepsRecordOutput(w, rear));
    }

    @Test
    public void photoOpensClosedLanesWithTheSinkAndLeavesOpenOnesAlone() {
        streaming(surround, pvS);
        claim(Holder.PHOTO);
        assertEquals(Move.IDLE, run().move);
        assertEquals(2, done.size());
        assertEquals(Collections.singletonList(REAR), done.get(0).keys);
        assertEquals(set(Out.SINK), done.get(0).outputs);
        assertEquals(Collections.singletonList(FRONT), done.get(1).keys);
        assertEquals(set(Out.SINK), done.get(1).outputs);
        assertEquals("开着的环视什么都不改", 0, count(Move.APPLY));
        assertEquals(set(pvS), surround.session);

        drop(Holder.PHOTO);
        assertEquals(Move.IDLE, round().move);
        assertEquals("拍完：开着的路不动，出帧口不摘", 2, done.size());
        assertEquals(set(Out.SINK), rear.session);
    }

    @Test
    public void holdsAnUnwantedLaneThirtySecondsWithTheScreenOnAndTheForegroundService() {
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);

        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        Event held = event(Event.Type.HOLD_STARTED);
        assertNotNull(held);
        assertEquals(Arrays.asList(SUR, REAR, FRONT), held.keys);

        at(ChannelRules.HOLD_MS - 1);
        assertEquals(Move.IDLE, round().move);

        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("环视单独先关", Collections.singletonList(SUR), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
        assertEquals(ChannelRules.CLOSE_SURROUND_MAX_MS, d.maxMs);
        perform(d);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
        assertEquals(ChannelRules.CLOSE_CABINS_MAX_MS, d.maxMs);
        assertEquals("会话一次都没改", 0, count(Move.APPLY));
    }

    @Test
    public void noHoldWithoutTheForegroundService() {
        w.foregroundService = false;
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        Decision d = round();
        assertNull(event(Event.Type.HOLD_STARTED));
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.UNWANTED, d.why);
        perform(d);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.UNWANTED, d.why);
    }

    @Test
    public void screenOffClosesWhenNotRecordingEvenWithTheDevWakeLock() {
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);
        w.screenOn = false;
        Decision d = round();
        assertNull(event(Event.Type.HOLD_STARTED));
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SCREEN_OFF, d.why);
        perform(d);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
    }

    @Test
    public void noHoldWhenTheHeadUnitSleepsOrOnExit() {
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.holding(w, rear));

        w.sleepSince = w.now;
        assertFalse(ChannelRules.holding(w, rear));
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Why.SLEEP, d.why);

        w.sleepSince = 0;
        w.exitSince = w.now;
        assertFalse(ChannelRules.holding(w, rear));
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Why.EXIT, d.why);
    }

    @Test
    public void aClosedLaneIsNeverOpenedToHold() {
        streaming(surround, pvS);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.holding(w, surround));
        assertFalse(ChannelRules.shouldOpen(w, rear));
        assertFalse(ChannelRules.shouldOpen(w, front));
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertTrue(done.isEmpty());
    }

    @Test
    public void eachLaneHoldsOnItsOwn() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        assertEquals(Move.IDLE, round().move);

        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        assertEquals(Arrays.asList(REAR, FRONT), event(Event.Type.HOLD_STARTED).keys);

        at(20_000);
        claim(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        assertEquals(Arrays.asList(REAR, FRONT), event(Event.Type.HOLD_CANCELLED).keys);
        assertTrue("30 秒内回来，通道零变动", done.isEmpty());

        at(25_000);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        at(25_000 + ChannelRules.HOLD_MS - 1);
        assertEquals(Move.IDLE, round().move);
        at(25_000 + ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("关座舱前先关环视", Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        perform(d);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("座舱保持到点，一起关", Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
        perform(d);
        d = round();
        assertEquals("环视留给后视镜：照常开回来", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(EnumSet.of(Holder.MIRROR), d.forWhom);
        assertEquals("留着的预览不带回来", set(mirror), d.outputs);
    }

    @Test
    public void theStepInHandBlocksEverythingIncludingTheWaitForTheFirstFrame() {
        claim(Holder.PREVIEW);
        declarePreviews();
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        startOnly(d);
        at(500);
        opened(surround, d.outputs);
        Decision waiting = round();
        assertEquals(Move.WAIT, waiting.move);
        assertEquals(Why.STEP, waiting.why);
        assertEquals(ChannelRules.STEP_MAX_MS - 500, waiting.ms);
        at(3_000);
        frame(surround);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
    }

    @Test
    public void othersInFlightBlockEverythingForAtMostSixtySeconds() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        front.declared.add(pvF);

        rear.busySince = w.now;
        assertWait(Why.BUSY, REAR, round());
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertWait(Why.BUSY, REAR, round());
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals(Move.OPEN, round().move);

        rear.busySince = 0;
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDisconnect());
        assertWait(Why.LOSING, REAR, round());
    }

    @Test
    public void closesBeforeOpening() {
        w.foregroundService = false;
        claim(Holder.RECORDING);
        w.recordPlan.add(REAR);
        rear.declared.add(recR);
        streaming(surround, pvS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        perform(d);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(set(recR), d.outputs);
    }

    @Test
    public void theSurroundClosesAloneThenTheCabinsTogether() {
        w.foregroundService = false;
        streamingAll();
        Decision d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(ChannelRules.CLOSE_SURROUND_MAX_MS, d.maxMs);
        startOnly(d);
        at(100);
        assertWait(Why.STEP, SUR, round());
        at(200);
        closed(surround);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(ChannelRules.CLOSE_CABINS_MAX_MS, d.maxMs);
    }

    @Test
    public void aStuckSurroundCloseStopsHoldingTheCabinsAfterTenSeconds() {
        w.foregroundService = false;
        streamingAll();
        Decision d = round();
        startOnly(d);
        assertTrue("相机层登记着在关", surround.closingSince != 0);
        at(ChannelRules.CLOSE_SURROUND_MAX_MS - 1);
        assertEquals(Outcome.RUNNING, ChannelRules.outcome(w));
        assertWait(Why.STEP, SUR, round());
        at(ChannelRules.CLOSE_SURROUND_MAX_MS);
        assertEquals(Outcome.TIMED_OUT, ChannelRules.outcome(w));
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
    }

    @Test
    public void closingDoesNotWaitForQuiet() {
        w.foregroundService = false;
        streamingAll();
        w.lastOthersChangeAt = w.now;
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
    }

    @Test
    public void replay1014_aDarkReleaseClosesTheSurroundFirstThenTheCabinsThenOpensItAgain() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);
        Set<Holder> holders = EnumSet.copyOf(w.holders);

        w.sentry = 2;
        w.screenOn = false;
        Decision d = round();
        assertEquals("环视留着", ChannelRules.SurroundInDark.KEPT, w.surroundInDark);
        assertEquals(Move.CLOSE, d.move);
        assertEquals("先单独关环视", Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        assertEquals("环视单独关的封顶照旧", ChannelRules.CLOSE_SURROUND_MAX_MS, d.maxMs);
        startOnly(d);
        at(50);
        assertWait(Why.STEP, SUR, round());
        at(150);
        closed(surround);
        serviceSays(surround, true, true);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("座舱等环视关完，再一起关", Arrays.asList(REAR, FRONT), d.keys);
        assertEquals("原因照座舱自己的", Why.DARK_RELEASE, d.why);
        assertEquals(ChannelRules.CLOSE_CABINS_MAX_MS, d.maxMs);
        startOnly(d);
        at(250);
        closed(rear);
        closed(front);
        serviceSays(rear, true, true);
        serviceSays(front, true, true);
        d = round();
        assertEquals("座舱关完：开那一步照常开回环视", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.WANTED, d.why);
        assertEquals(EnumSet.of(Holder.RECORDING), d.forWhom);
        assertEquals("带着停放着的录制器的录像输出", set(recS), d.outputs);
        startOnly(d);
        at(450);
        opened(surround, d.outputs);
        frame(surround);
        assertEquals(Move.IDLE, round().move);

        assertEquals(3, done.size());
        assertEquals("登记表没动", holders, w.holders);
        assertEquals("救援梯子一次都没算", 0, surround.ladder.attempts());
        assertFalse(surround.lostForRescue);
        assertNull(surround.mark);
        assertTrue(ChannelRules.streaming(surround));
        assertTrue("座舱照旧熄屏放开", ChannelRules.releasedByDark(w, rear) && rear.device == Device.CLOSED);
    }

    @Test
    public void replay1014NotKept_theSurroundClosesFirstThenTheCabinsAndNothingReopens() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);
        Set<Holder> holders = EnumSet.copyOf(w.holders);

        w.sentry = 0;
        w.screenOn = false;
        Decision d = round();
        assertEquals(ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals(Event.Cause.DARK_ONSET, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(Move.CLOSE, d.move);
        assertEquals("环视先单独关", Collections.singletonList(SUR), d.keys);
        assertEquals("原因是熄屏，不写成座舱放开", Why.SCREEN_OFF, d.why);
        perform(d);
        serviceSays(surround, true, true);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
        perform(d);
        serviceSays(rear, true, true);
        serviceSays(front, true, true);
        assertEquals("什么都不开回来", Move.IDLE, round().move);
        at(ChannelRules.HOLD_MS);
        assertEquals(Move.IDLE, round().move);
        assertEquals(2, done.size());
        assertEquals(0, count(Move.OPEN));
        assertEquals("登记表没动", holders, w.holders);
        for (Lane lane : w.lanes) {
            assertTrue(lane.key + "：熄屏放开", ChannelRules.releasedByDark(w, lane));
            assertTrue(lane.key + "：录制器停放着", ChannelRules.keepsRecordOutput(w, lane));
        }
    }

    @Test
    public void replay1015_aHoldExpiryBesideTheMirrorClosesTheSurroundFirst() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror, recS);
        streaming(rear, pvR, recR);
        streaming(front, pvF, recF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        assertEquals(Arrays.asList(REAR, FRONT), event(Event.Type.HOLD_STARTED).keys);

        at(ChannelRules.HOLD_MS - 1);
        assertEquals(Move.IDLE, round().move);
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        perform(d);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
        perform(d);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(EnumSet.of(Holder.MIRROR), d.forWhom);
        assertEquals(set(mirror), d.outputs);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals("登记表没动", EnumSet.of(Holder.MIRROR), w.holders);
        assertEquals(0, surround.ladder.attempts());
        assertEquals(set(mirror), surround.session);
    }

    @Test
    public void theCabinsCloseBesideTheSurroundWhileTheCameraCannotBeUsed() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);
        w.cameraUsable = false;
        w.sentry = 2;
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("座舱在环视旁边关", Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals("环视一步不动", 0, count(Move.CLOSE, surround) + count(Move.OPEN, surround));
        assertEquals(set(recS), surround.session);
    }

    @Test
    public void theCabinsCloseBesideTheSurroundWhileAnOpenReportedTheCameraUnusable() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        w.unusableSince = w.now;
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
    }

    @Test
    public void anUnwantedSurroundClosesFirstAndIsNotOpenedAgain() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        at(10_000);
        drop(Holder.MIRROR);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.holding(w, surround));
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals("座舱先到点：保持着的环视先单独关", Why.SURROUND_FIRST, d.why);
        perform(d);
        serviceSays(surround, true, true);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
        perform(d);
        serviceSays(rear, true, true);
        serviceSays(front, true, true);
        assertEquals("保持要开着：环视不再开回来", Move.IDLE, round().move);
        at(ChannelRules.HOLD_MS + 20_000);
        assertEquals(Move.IDLE, round().move);
        assertEquals(0, count(Move.OPEN));

        w.foregroundService = false;
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.UNWANTED, d.why);
        perform(d);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.UNWANTED, d.why);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals(0, count(Move.OPEN));
    }

    @Test
    public void rescueAndLossClosesOfACabinLeaveTheSurroundAlone() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(front, recF);
        rear.declared.add(recR);
        rear.device = Device.OPEN;
        rear.deviceSince = w.now;
        configured(rear, set(recR));
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(Rescue.REOPEN, d.rescue);
        perform(d);

        at(1_000);
        ChannelRules.lossStarted(w, front, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
        front.busySince = w.now;
        assertWait(Why.LOSING, FRONT, round());
        at(3_000);
        serviceSays(front, true, true);
        ChannelRules.lossClosed(w, front);
        closed(front);
        at(3_300);
        d = round();
        assertEquals(CameraTaken.Verdict.ORDINARY, event(Event.Type.JUDGED).verdict);
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals("环视一步都没动", 0, count(Move.CLOSE, surround) + count(Move.OPEN, surround));
        assertEquals(0, count(Move.CLOSE));
    }

    @Test
    public void aSurroundOnTheRescueLadderIsNotClosedFirst() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        surround.progressAgeMs = CameraLiveness.STUCK_MS + 4_000;
        CameraLiveness.step(surround.ladder, true, Long.MAX_VALUE, T0 - 4_000);
        assertTrue(ChannelRules.rescuing(surround));
        keptInDark();
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
    }

    @Test
    public void aStuckSurroundFirstCloseStillLetsTheCabinsGoAndTheSurroundComesBackOnceClosed() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);
        w.sentry = 2;
        w.screenOn = false;
        Decision d = round();
        assertEquals(Why.SURROUND_FIRST, d.why);
        startOnly(d);
        at(ChannelRules.CLOSE_SURROUND_MAX_MS - 1);
        assertWait(Why.STEP, SUR, round());
        at(ChannelRules.CLOSE_SURROUND_MAX_MS);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
        perform(d);
        serviceSays(rear, true, true);
        serviceSays(front, true, true);
        assertEquals("环视还在关：不开它", Move.IDLE, round().move);
        at(ChannelRules.CLOSE_SURROUND_MAX_MS + 4_000);
        closed(surround);
        serviceSays(surround, true, true);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(set(recS), d.outputs);
        assertEquals(0, surround.ladder.attempts());
    }

    @Test
    public void cabinsWantedAgainWhileTheSurroundClosesStayOpenAndTheSurroundComesBack() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Why.SURROUND_FIRST, d.why);
        startOnly(d);
        at(ChannelRules.HOLD_MS + 100);
        claim(Holder.PREVIEW);
        closed(surround);
        serviceSays(surround, true, true);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(set(pvS, mirror), d.outputs);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals("座舱一次都没关", 0, count(Move.CLOSE, rear) + count(Move.CLOSE, front));
    }

    @Test
    public void opensSurroundThenRearThenFrontOneAtATime() {
        claim(Holder.PREVIEW);
        declarePreviews();
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(set(pvS), d.outputs);
        assertEquals(EnumSet.of(Holder.PREVIEW), d.forWhom);
        assertEquals(ChannelRules.STEP_MAX_MS, d.maxMs);
        startOnly(d);
        at(800);
        opened(surround, d.outputs);
        assertEquals("配好了还没出画面：下一路不开", Move.WAIT, round().move);
        at(1_100);
        frame(surround);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        startOnly(d);

        at(1_100 + ChannelRules.STEP_MAX_MS - 1);
        assertWait(Why.STEP, REAR, round());
        at(1_100 + ChannelRules.STEP_MAX_MS);
        d = round();
        assertEquals("满 15 秒还没出画面：先往下走", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        assertEquals("由救援接手，算第 1 次", 1, rear.ladder.attempts());
    }

    @Test
    public void aTakenLaneIsSkippedNotWaitedFor() {
        claim(Holder.PREVIEW);
        declarePreviews();
        rear.absent = true;
        assertEquals(Move.IDLE, run().move);
        assertEquals(2, done.size());
        assertEquals(Collections.singletonList(SUR), done.get(0).keys);
        assertEquals(Collections.singletonList(FRONT), done.get(1).keys);
        assertEquals(CameraTaken.Verdict.TAKEN, rear.mark);
        assertEquals(Condition.TAKEN, ChannelRules.condition(rear));
    }

    @Test
    public void nothingOpensWhileTheCameraCannotBeUsed() {
        w.cameraUsable = false;
        claim(Holder.RECORDING);
        planAll();
        surround.declared.add(recS);
        rear.declared.add(recR);
        front.declared.add(recF);
        Decision d = round();
        assertEquals(Move.IDLE, d.move);
        assertEquals(SUR, d.deferredKey);
        at(60_000);
        assertEquals(Move.IDLE, round().move);
        assertTrue(done.isEmpty());
        for (Lane lane : w.lanes) {
            assertEquals("不计次数", 0, lane.ladder.attempts());
        }
        w.cameraUsable = true;
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(set(recS), d.outputs);
    }

    @Test
    public void quietHoldsBackOpening() {
        claim(Holder.PREVIEW);
        declarePreviews();
        w.lastOthersChangeAt = w.now - (ChannelRules.QUIET_MS - 1);
        Decision d = round();
        assertWait(Why.QUIET, SUR, d);
        assertEquals(Move.OPEN, d.pending);
        assertEquals(1, d.ms);
        at(1);
        assertEquals(Move.OPEN, round().move);
    }

    @Test
    public void quietHoldsBackDeadRemovalApplyAndRescue() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, Out.SINK);
        streaming(front, pvF);
        rear.declared.add(pvR);
        surround.dead.add(pvS);
        surround.declared.remove(pvS);

        w.lastOthersChangeAt = w.now;
        Decision d = round();
        assertWait(Why.QUIET, SUR, d);
        assertEquals(Move.APPLY, d.pending);
        at(ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Why.DEAD, d.why);
        assertEquals(set(Out.SINK), d.outputs);
        assertEquals(set(pvS), d.removed);
        perform(d);

        w.lastOthersChangeAt = w.now;
        d = round();
        assertWait(Why.QUIET, REAR, d);
        assertEquals(Move.APPLY, d.pending);
        at(2 * ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Why.MISSING, d.why);
        perform(d);

        front.progressAgeMs = CameraLiveness.STUCK_MS;
        w.lastOthersChangeAt = w.now;
        d = round();
        assertWait(Why.QUIET, FRONT, d);
        assertEquals(Move.RESCUE, d.pending);
        at(3 * ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
    }

    @Test
    public void ourOwnOpenAndCloseDoNotCountAgainstQuiet() {
        claim(Holder.PREVIEW);
        declarePreviews();
        Decision d = round();
        startOnly(d);
        serviceSays(surround, false, true);
        at(400);
        opened(surround, d.outputs);
        frame(surround);
        d = round();
        assertEquals("我们自己开引起的那一声不挡", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        perform(d);
        serviceSays(surround, true, false);
        d = round();
        assertWait(Why.QUIET, FRONT, d);
        assertEquals(Move.OPEN, d.pending);
    }

    @Test
    public void aLiveOutputNobodyWantsStaysInTheSession() {
        claim(Holder.PREVIEW);
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, pvS, recS);
        streaming(rear, pvR, recR);
        streaming(front, pvF, recF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        assertTrue(done.isEmpty());

        w.sentry = 2;
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("关座舱前先关环视", Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        assertNull("熄屏不保持", event(Event.Type.HOLD_STARTED));
        perform(d);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("座舱一起关", Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
        assertEquals(ChannelRules.CLOSE_CABINS_MAX_MS, d.maxMs);
        perform(d);
        d = round();
        assertEquals("环视开回来接着录", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals("留着的预览跟着那一关走了：只带要的", set(recS), d.outputs);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals("会话一次都没为它改过", 0, count(Move.APPLY));
        assertEquals(set(recS), surround.session);
        assertEquals(ChannelRules.OutState.WANTED, ChannelRules.outState(w, surround, recS));
    }

    @Test
    public void theCabinsLeaveAtDarkAndComeBackOneAtATimeWithTheirRecordersWhenLit() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);

        w.sentry = 2;
        w.screenOn = false;
        Decision d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        perform(d);
        serviceSays(surround, true, true);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
        perform(d);
        serviceSays(rear, true, true);
        serviceSays(front, true, true);
        d = round();
        assertEquals("环视开回来，带着它的录像输出接着录", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(set(recS), d.outputs);
        perform(d);
        at(60_000);
        assertEquals("熄屏这段时间里什么都不动", Move.IDLE, round().move);
        assertTrue("录像输出还声明着（录制器停放着）", rear.declared.contains(recR));

        at(120_000);
        w.screenOn = true;
        w.screenOnAt = w.now;
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(set(recR), d.outputs);
        startOnly(d);
        assertWait(Why.STEP, REAR, round());
        at(120_400);
        opened(rear, d.outputs);
        frame(rear);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        assertEquals(set(recF), d.outputs);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals(0, count(Move.APPLY));
        assertEquals("环视只在座舱放开的那一下关了一次、开回来一次", 1, count(Move.CLOSE, surround));
        assertEquals(1, count(Move.OPEN, surround));
    }

    @Test
    public void theRecordOutputWaitCountsFromWhenTheLaneIsWantedAgain() {
        w.screenOn = false;
        keptInDark();
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        rear.record = RecordPrep.PREPARING;
        front.record = RecordPrep.PREPARING;
        assertEquals(Move.IDLE, round().move);
        assertEquals(0, rear.recordWantedSince);

        at(60_000);
        w.screenOn = true;
        Decision d = round();
        assertWait(Why.RECORD_OUTPUT, REAR, d);
        assertEquals(ChannelRules.RECORD_OUTPUT_WAIT_MS, d.ms);
        at(61_000);
        assertWait(Why.RECORD_OUTPUT, REAR, round());
        rear.record = RecordPrep.NONE;
        rear.declared.add(recR);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals("录制器建好了：带着它开", set(recR), d.outputs);
    }

    @Test
    public void deadOutputsAreRemovedBeforeOpening() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        surround.dead.add(pvS);
        surround.declared.remove(pvS);
        Decision d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.DEAD, d.why);
        assertEquals(set(pvS), d.removed);
        perform(d);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
    }

    @Test
    public void addingAnOutputDropsTheSpareOnesAlongTheWay() {
        claim(Holder.PREVIEW);
        streaming(surround, Out.SINK);
        streaming(rear, pvR);
        streaming(front, pvF);
        surround.declared.add(pvS);
        Decision d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Why.MISSING, d.why);
        assertEquals(set(pvS), d.outputs);
        assertEquals(set(pvS), d.added);
        assertEquals(set(Out.SINK), d.removed);
    }

    @Test
    public void aHeldLaneForcedToChangeKeepsItsRecordOutputInsteadOfTheSink() {
        streaming(surround, pvS, recS);
        surround.declared.remove(pvS);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.holding(w, surround));
        surround.dead.add(pvS);
        Decision d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Why.DEAD, d.why);
        assertEquals(set(recS), d.outputs);
        assertEquals(set(pvS), d.removed);
        assertTrue(d.added.isEmpty());
    }

    @Test
    public void stopRecordingThenHoldThenCloseNeverTouchesTheSession() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.RECORDING);
        assertEquals(Move.IDLE, round().move);
        at(10_000);
        assertEquals(Move.IDLE, round().move);
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        perform(d);
        d = round();
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals(0, count(Move.APPLY));
        assertEquals(2, done.size());
    }

    @Test
    public void aRecreatedMainScreenThatReattachesThePreviewChangesNothing() {
        claim(Holder.PREVIEW);
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, pvS, recS);
        streaming(rear, pvR, recR);
        streaming(front, pvF, recF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.RECORDING);
        assertEquals(Move.IDLE, round().move);

        drop(Holder.PREVIEW);
        for (Lane lane : w.lanes) {
            lane.declared.removeIf(out -> out.kind == Kind.PREVIEW);
        }
        assertEquals(Move.IDLE, round().move);

        at(2_000);
        claim(Holder.PREVIEW);
        surround.declared.add(pvS);
        rear.declared.add(pvR);
        front.declared.add(pvF);
        assertEquals(Move.IDLE, round().move);

        at(20_000);
        claim(Holder.RECORDING);
        assertEquals(Move.IDLE, round().move);
        assertTrue("通道零变动", done.isEmpty());
        assertEquals("录制器沿用", set(pvS, recS), surround.session);
    }

    @Test
    public void aCollectedCanvasAndANewOneCostOneApplyPerLaneAndKeepTheRecorder() {
        claim(Holder.PREVIEW);
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, pvS, recS);
        streaming(rear, pvR, recR);
        streaming(front, pvF, recF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.RECORDING);
        assertEquals(Move.IDLE, round().move);

        Out[] old = {pvS, pvR, pvF};
        Lane[] lanes = {surround, rear, front};
        for (int i = 0; i < lanes.length; i++) {
            lanes[i].dead.add(old[i]);
            lanes[i].declared.remove(old[i]);
            lanes[i].declared.add(new Out(Kind.PREVIEW, "new-" + lanes[i].cameraId));
        }
        claim(Holder.RECORDING);
        assertEquals(Move.IDLE, run().move);
        assertEquals(3, count(Move.APPLY));
        for (int i = 0; i < lanes.length; i++) {
            assertEquals(1, count(Move.APPLY, lanes[i]));
        }
        for (Decision d : done) {
            assertEquals(1, d.removed.size());
            assertEquals(Kind.PREVIEW, d.removed.iterator().next().kind);
        }
        assertTrue("录制器沿用", surround.session.contains(recS));
        assertTrue(rear.session.contains(recR));
        assertTrue(front.session.contains(recF));
    }

    @Test
    public void aColdStartWithRecordingOpensEveryLaneWithItsRecordOutput() {
        claim(Holder.RECORDING);
        planAll();
        surround.declared.add(recS);
        rear.declared.add(recR);
        front.declared.add(recF);
        assertEquals(Move.IDLE, run().move);
        assertEquals(3, count(Move.OPEN));
        assertEquals(0, count(Move.APPLY));
        assertEquals(set(recS), done.get(0).outputs);
        assertEquals(set(recR), done.get(1).outputs);
        assertEquals(set(recF), done.get(2).outputs);
    }

    @Test
    public void aRecordOutputNotReadyInTwoSecondsIsAddedLaterWithOneApply() {
        claim(Holder.RECORDING);
        planAll();
        surround.record = RecordPrep.PREPARING;
        rear.declared.add(recR);
        front.declared.add(recF);
        Decision d = round();
        assertWait(Why.RECORD_OUTPUT, SUR, d);
        assertEquals(Move.OPEN, d.pending);
        assertEquals(ChannelRules.RECORD_OUTPUT_WAIT_MS, d.ms);
        at(1_000);
        d = round();
        assertWait(Why.RECORD_OUTPUT, SUR, d);
        assertEquals("等的时候后面的路也不开", 1_000, d.ms);
        at(ChannelRules.RECORD_OUTPUT_WAIT_MS);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals("2 秒还没好：先开", set(Out.SINK), d.outputs);
        perform(d);
        assertEquals(Move.IDLE, run().move);
        assertEquals(set(recR), done.get(1).outputs);

        surround.record = RecordPrep.NONE;
        surround.declared.add(recS);
        d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(set(recS), d.outputs);
        assertEquals(set(Out.SINK), d.removed);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals(1, count(Move.APPLY));
    }

    @Test
    public void aServiceStartedInTheBackgroundNeitherReopensNorCounts() {
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        assertEquals(Move.IDLE, round().move);
        w.cameraUsable = false;
        ChannelRules.lossStarted(w, surround, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
        at(500);
        serviceSays(surround, true, true);
        ChannelRules.lossClosed(w, surround);
        closed(surround);
        at(800);
        Decision d = round();
        assertEquals(CameraTaken.Verdict.ORDINARY, event(Event.Type.JUDGED).verdict);
        assertEquals(Move.IDLE, d.move);
        assertEquals(SUR, d.deferredKey);
        at(60_000);
        assertEquals(Move.IDLE, round().move);
        assertEquals(0, surround.ladder.attempts());
        assertTrue(done.isEmpty());

        w.cameraUsable = true;
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(1, d.attempt);
    }

    @Test
    public void aMissingCameraAtColdStartIsTakenWithoutTryingAndOpensOnceWhenFree() {
        claim(Holder.PREVIEW);
        declarePreviews();
        rear.absent = true;
        assertEquals(Move.IDLE, run().move);
        assertEquals(0, count(Move.OPEN, rear));
        assertEquals(CameraTaken.Verdict.TAKEN, rear.mark);
        assertTrue(ChannelRules.askDue(w));
        ChannelRules.asked(w);

        at(60_000);
        serviceSays(rear, true, false);
        Decision d = round();
        Event released = event(Event.Type.RELEASED);
        assertNotNull(released);
        assertEquals(60_000, released.ms);
        assertWait(Why.QUIET, REAR, d);
        assertEquals(Move.OPEN, d.pending);
        at(60_000 + ChannelRules.QUIET_MS - 1);
        assertWait(Why.QUIET, REAR, round());
        at(60_000 + ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals(1, count(Move.OPEN, rear));
    }

    @Test
    public void recognizesOnlyWhatOthersHold() {
        rear.deviceSince = w.now - 100;
        serviceSays(rear, false, true);
        serviceSays(front, false, false);
        w.lastOthersChangeAt = 0;
        round();
        assertNull("刚关完：那一句还算我们的", rear.mark);
        assertEquals(CameraTaken.Verdict.TAKEN, front.mark);
        Event recognized = event(Event.Type.RECOGNIZED);
        assertEquals(Collections.singletonList(FRONT), recognized.keys);
        assertFalse(recognized.absent);

        at(ChannelRules.OWN_WORD_GRACE_MS - 100 - 1);
        round();
        assertNull(rear.mark);
        at(ChannelRules.OWN_WORD_GRACE_MS - 100);
        round();
        assertEquals("关完 0.5 秒还被占着：别人拿着", CameraTaken.Verdict.TAKEN, rear.mark);
        assertEquals(Collections.singletonList(REAR), event(Event.Type.RECOGNIZED).keys);
    }

    @Test
    public void anOldOursWordIsOursOnlyWhileItsRoundLivesAndJustAfterItsClose() {
        claim(Holder.PREVIEW);
        declarePreviews();
        serviceSays(surround, false, true);
        surround.held = true;
        Decision d = round();
        assertNull("那一轮还没结束：那一句还算我们的", surround.mark);
        assertEquals("被一轮占着的跳过，别的路照开", Collections.singletonList(REAR), d.keys);
        perform(d);

        at(1_000);
        surround.held = false;
        surround.ourCloseAt = w.now;
        round();
        assertNull("刚关完：还算我们的", surround.mark);
        at(1_000 + ChannelRules.OWN_WORD_GRACE_MS - 1);
        round();
        assertNull(surround.mark);
        at(1_000 + ChannelRules.OWN_WORD_GRACE_MS);
        assertEquals(Move.IDLE, run().move);
        assertEquals("关完 0.5 秒还被占着：别人拿着", CameraTaken.Verdict.TAKEN, surround.mark);
        assertEquals("一次也不试开", 0, count(Move.OPEN, surround));
        assertEquals("被拿着的跳过，不挡后面", 2, count(Move.OPEN));
        assertTrue(ChannelRules.askDue(w));
    }

    @Test
    public void aPendingPipelineOnlyRecognizesAndReleases() {
        claim(Holder.RECORDING);
        planAll();
        w.frontCabinOneShot = true;
        w.surroundInDark = ChannelRules.SurroundInDark.LIT;
        w.screenOn = false;
        w.sentry = 2;
        serviceSays(rear, false, false);
        front.absent = true;
        List<Event> marks = ChannelRules.settleMarks(w);
        assertEquals(CameraTaken.Verdict.TAKEN, rear.mark);
        assertEquals(CameraTaken.Verdict.TAKEN, front.mark);
        assertEquals(2, marks.size());
        for (Event event : marks) {
            assertEquals(Event.Type.RECOGNIZED, event.type);
        }
        assertEquals("环视留不留不判", ChannelRules.SurroundInDark.LIT, w.surroundInDark);
        assertNull("上一次读数不记", w.lastSentry);
        assertFalse("前座舱不去掉", w.frontCabinRetired);
        assertTrue("登记表的变化不收", w.changed.contains(Holder.RECORDING));
        assertEquals("不判、不记保持", 0, rear.unwantedSince);

        at(1_000);
        serviceSays(rear, true, false);
        marks = ChannelRules.settleMarks(w);
        assertNull(rear.mark);
        assertEquals(1, marks.size());
        assertEquals(Event.Type.RELEASED, marks.get(0).type);
        assertEquals(CameraTaken.Verdict.TAKEN, front.mark);

        events = ChannelRules.settle(w);
        assertEquals(ChannelRules.SurroundInDark.KEPT, w.surroundInDark);
        assertTrue(w.frontCabinRetired);
        assertTrue(w.changed.isEmpty());
    }

    @Test
    public void aRetiringPipelineClosesInOrderForARebuild() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        w.retireSince = w.now;
        assertTrue(ChannelRules.winding(w));
        assertFalse(ChannelRules.shouldOpen(w, rear));
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Why.REBUILD, d.why);
        assertEquals("环视单独先关", Collections.singletonList(SUR), d.keys);
        assertEquals(ChannelRules.CLOSE_SURROUND_MAX_MS, d.maxMs);
        perform(d);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Why.REBUILD, d.why);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);

        w.exitSince = w.now;
        streaming(surround, pvS);
        assertEquals("退出时照写退出", Why.EXIT, round().why);
    }

    @Test
    public void maxCamerasWhileAnotherIsTakenIsBlockedAndNotCounted() {
        claim(Holder.PREVIEW);
        declarePreviews();
        serviceSays(rear, false, false);
        w.lastOthersChangeAt = 0;
        Decision d = round();
        assertNotNull(event(Event.Type.RECOGNIZED));
        assertEquals(Collections.singletonList(SUR), d.keys);
        startOnly(d);
        serviceSays(surround, false, true);
        at(400);
        failedToOpen(surround, CameraTaken.Reason.ofAccess(CameraAccessException.MAX_CAMERAS_IN_USE));
        serviceSays(surround, true, true);
        assertWait(Why.JUDGING, SUR, round());

        at(700);
        d = round();
        Event judged = event(Event.Type.JUDGED);
        assertEquals(CameraTaken.Verdict.BLOCKED, judged.verdict);
        assertEquals(CameraTaken.Verdict.BLOCKED, surround.mark);
        assertEquals("不计次数", 0, surround.ladder.attempts());
        assertEquals("被拿着的跳过，不挡后面", Collections.singletonList(FRONT), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);

        at(10_000);
        serviceSays(rear, true, false);
        d = round();
        assertEquals(2, all(Event.Type.RELEASED).size());
        assertWait(Why.QUIET, SUR, d);
        at(10_000 + ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        perform(d);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
    }

    @Test
    public void error4RetriesEveryTwelveSecondsAndStopsAfterThreeRounds() {
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        List<Long> tries = new ArrayList<>();
        List<Long> gaveUp = new ArrayList<>();
        List<Long> stopped = new ArrayList<>();
        for (long t = 0; t <= 600_000; t += ChannelRules.TICK_MS) {
            at(t);
            Decision d = round();
            for (Event e : d.events) {
                if (e.type == Event.Type.GAVE_UP) {
                    gaveUp.add(t);
                } else if (e.type == Event.Type.STOPPED) {
                    stopped.add(t);
                }
            }
            if (d.move == Move.OPEN || d.move == Move.RESCUE) {
                startOnly(d);
                tries.add(t);
                failedToOpen(surround, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
                serviceSays(surround, true, true);
            }
        }
        assertEquals(Arrays.asList(0L, 12_000L, 24_000L, 96_000L, 108_000L, 120_000L,
                192_000L, 204_000L, 216_000L), tries);
        assertEquals(Arrays.asList(36_000L, 132_000L), gaveUp);
        assertEquals(Collections.singletonList(228_000L), stopped);
        assertTrue(surround.ladder.stopped());
        assertEquals(Condition.GAVE_UP, ChannelRules.condition(surround));
        assertTrue(ChannelRules.excludedFromPhoto(w, surround));
    }

    @Test
    public void cameraDisabledIsNotCountedAndWaitsForTheMainScreen() {
        w.mainForeground = false;
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        Decision d = round();
        startOnly(d);
        at(300);
        failedToOpen(surround, CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_DISABLED));
        at(600);
        d = round();
        assertEquals(CameraTaken.Verdict.UNUSABLE, event(Event.Type.JUDGED).verdict);
        assertEquals(ChannelRules.UnusableThen.WAIT_FOR_MAIN, event(Event.Type.JUDGED).unusableThen);
        assertEquals(Move.IDLE, d.move);
        assertEquals(SUR, d.deferredKey);
        assertEquals(0, surround.ladder.attempts());
        at(60_000);
        assertEquals(Move.IDLE, round().move);
        assertEquals(1, done.size());

        ChannelRules.mainCameForward(w);
        d = round();
        assertEquals(Move.OPEN, d.move);
        startOnly(d);
        at(60_300);
        failedToOpen(surround, CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISABLED));
        at(60_600);
        d = round();
        assertEquals(CameraTaken.Verdict.UNUSABLE, event(Event.Type.JUDGED).verdict);
        assertEquals(ChannelRules.UnusableThen.WAIT_FOR_MAIN, event(Event.Type.JUDGED).unusableThen);
        assertEquals(Move.IDLE, d.move);
        assertEquals(0, surround.ladder.attempts());
    }

    @Test
    public void cameraDisabledWithTheMainScreenInFrontAllAlongGoesOnTheLadder() {
        w.mainForeground = true;
        w.mainForwardAt = T0 - 60_000;
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        Decision d = round();
        startOnly(d);
        at(300);
        failedToOpen(surround, CameraTaken.Reason.ofAccess(CameraAccessException.CAMERA_DISABLED));
        at(600);
        d = round();
        Event judged = event(Event.Type.JUDGED);
        assertEquals(CameraTaken.Verdict.UNUSABLE, judged.verdict);
        assertEquals(ChannelRules.UnusableThen.LADDER, judged.unusableThen);
        assertEquals("不等主界面", 0, w.unusableSince);
        assertNull(d.deferredKey);
        assertEquals("算救援的第 1 次", 1, surround.ladder.attempts());
        assertEquals(Move.IDLE, d.move);
        at(CameraLiveness.RETRY_GAP_MS - 1);
        assertEquals(Move.IDLE, round().move);
        at(CameraLiveness.RETRY_GAP_MS);
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(2, d.attempt);
    }

    @Test
    public void aLossJudgedUnusableAfterTheMainScreenCameBackIsNotWaitedFor() {
        w.mainForeground = false;
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        assertEquals(Move.IDLE, round().move);
        ChannelRules.lossStarted(w, surround,
                CameraTaken.Reason.ofDeviceError(CameraDevice.StateCallback.ERROR_CAMERA_DISABLED));
        surround.busySince = w.now;
        at(2_000);
        w.mainForeground = true;
        ChannelRules.mainCameForward(w);
        assertWait(Why.LOSING, SUR, round());
        at(5_000);
        serviceSays(surround, true, true);
        ChannelRules.lossClosed(w, surround);
        closed(surround);
        at(5_300);
        Decision d = round();
        Event judged = event(Event.Type.JUDGED);
        assertEquals(CameraTaken.Verdict.UNUSABLE, judged.verdict);
        assertEquals(ChannelRules.UnusableThen.MAIN_CAME_BACK, judged.unusableThen);
        assertEquals(0, w.unusableSince);
        assertEquals("不计次数", 0, surround.ladder.attempts());
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
    }

    @Test
    public void anOpeningLaneWhoseOpenNeverAnswersIsNeverRescued() {
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        startOnly(d);
        surround.progressAgeMs = 20_000;
        at(ChannelRules.STEP_MAX_MS);
        assertEquals(Move.IDLE, round().move);
        assertEquals("开那一步到点：算第 1 次", 1, surround.ladder.attempts());
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertEquals("这一轮在开：不救", Move.IDLE, round().move);
        assertFalse(ChannelRules.heldByClose(w, surround));
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        surround.busySince = 0;
        assertEquals("在途过了 60 秒：照样不救", Move.IDLE, round().move);
        assertTrue(ChannelRules.heldByClose(w, surround));
        assertTrue(ChannelRules.cannotOpen(w, surround));
        at(10 * 60_000);
        assertEquals(Move.IDLE, round().move);
        assertEquals("不计次数", 1, surround.ladder.attempts());
        assertFalse(surround.ladder.gaveUp());

        opened(surround, set(mirror));
        frame(surround);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.streaming(surround));
        assertFalse(ChannelRules.heldByClose(w, surround));
    }

    @Test
    public void aStuckLossStopsBlockingAfterSixtySecondsAndIsJudgedThen() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        front.declared.add(pvF);
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDisconnect());
        rear.busySince = w.now;
        assertWait(Why.LOSING, REAR, round());
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertWait(Why.LOSING, REAR, round());
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        Decision d = round();
        assertEquals(CameraTaken.Verdict.TAKEN, event(Event.Type.JUDGED).verdict);
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
    }

    @Test
    public void headUnitSleepWaitsAtMostOneSecondThenClosesInOrder() {
        claim(Holder.PREVIEW);
        declarePreviews();
        perform(round());
        Decision d = round();
        assertEquals(Collections.singletonList(REAR), d.keys);
        startOnly(d);

        at(400);
        w.sleepSince = w.now;
        d = round();
        assertWait(Why.STEP, REAR, d);
        assertEquals(ChannelRules.SLEEP_GRACE_MS, d.ms);
        at(400 + ChannelRules.SLEEP_GRACE_MS - 1);
        assertEquals(Move.WAIT, round().move);
        at(400 + ChannelRules.SLEEP_GRACE_MS);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SLEEP, d.why);
        startOnly(d);
        at(1_500);
        assertWait(Why.SURROUND_CLOSING, SUR, round());
        at(1_600);
        closed(surround);
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("开到一半的后座舱一起关", Collections.singletonList(REAR), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.allClosed(w));

        w.sleepSince = 0;
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
    }

    @Test
    public void exitWaitsForTheStepInHandThenCloses() {
        claim(Holder.PREVIEW);
        declarePreviews();
        Decision open = round();
        startOnly(open);
        at(100);
        w.exitSince = w.now;
        assertWait(Why.STEP, SUR, round());
        at(1_500);
        assertWait(Why.STEP, SUR, round());
        at(2_000);
        opened(surround, open.outputs);
        frame(surround);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.EXIT, d.why);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertFalse(ChannelRules.askDue(w));
    }

    @Test
    public void deadOutputsCauseNoApplyWhenSleepingOrExiting() {
        claim(Holder.PREVIEW);
        streamingAll();
        surround.dead.add(pvS);
        w.sleepSince = w.now;
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        w.sleepSince = 0;
        w.exitSince = w.now;
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Why.EXIT, d.why);
    }

    @Test
    public void rescuesTheSurroundFirst() {
        claim(Holder.PREVIEW);
        streamingAll();
        rear.progressAgeMs = 9_000;
        surround.progressAgeMs = 9_000;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.NO_PROGRESS, d.why);
    }

    @Test
    public void theFirstRescueRebuildsOnlyIfTheSessionHadStreamed() {
        claim(Holder.MIRROR);
        streaming(surround, mirror);
        surround.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REBUILD, d.rescue);
        assertEquals(1, d.attempt);
        assertEquals(set(mirror), d.outputs);
        startOnly(d);
        at(500);
        configured(surround, d.outputs);
        at(ChannelRules.STEP_MAX_MS);
        surround.progressAgeMs = ChannelRules.STEP_MAX_MS - 500;
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(2, d.attempt);
    }

    @Test
    public void aSessionThatNeverStreamedIsReopenedAtTheFirstRescue() {
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        surround.device = Device.OPEN;
        surround.session.add(mirror);
        surround.sessionSince = w.now - 9_000;
        surround.progressAgeMs = 9_000;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(1, d.attempt);

        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        surround.declared.add(recS);
        at(CameraLiveness.RETRY_GAP_MS);
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(set(mirror, recS), d.outputs);
        assertEquals(0, count(Move.APPLY));
    }

    @Test
    public void replay1013_aSessionThatNeverFramedIsReopenedWithTheOutputsWantedNowNotReconfigured() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        rear.declared.add(recR);
        front.declared.add(recF);
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(set(recR), d.outputs);
        startOnly(d);
        at(100);
        opened(rear, d.outputs);
        at(6_700);
        claim(Holder.PREVIEW);
        rear.declared.add(pvR);
        front.declared.add(pvF);
        assertWait(Why.STEP, REAR, round());

        rear.progressAgeMs = ChannelRules.STEP_MAX_MS - 100;
        at(ChannelRules.STEP_MAX_MS);
        d = round();
        assertEquals("先往下走：排在后面的前座舱先开", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        assertEquals(set(pvF, recF), d.outputs);
        assertEquals("开那一步到点：后座舱算第 1 次", 1, rear.ladder.attempts());
        perform(d);

        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(2, d.attempt);
        assertEquals("重开带上现在要的输出", set(pvR, recR), d.outputs);
        assertEquals("一帧不出的会话不改输出", 0, count(Move.APPLY));
    }

    @Test
    public void aDeadOutputOnASessionThatNeverFramedIsLeftForTheReopenToDrop() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        Decision d = round();
        assertEquals(Collections.singletonList(REAR), d.keys);
        startOnly(d);
        at(100);
        opened(rear, d.outputs);
        rear.progressAgeMs = ChannelRules.STEP_MAX_MS - 100;
        at(ChannelRules.STEP_MAX_MS);
        rear.dead.add(pvR);
        rear.declared.remove(pvR);
        Out pvR2 = new Out(Kind.PREVIEW, "preview-1b");
        rear.declared.add(pvR2);
        d = round();
        assertEquals("不摘死输出，直接救", Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals("重开带新画布、丢掉死的", set(pvR2), d.outputs);
        assertEquals(0, count(Move.APPLY));
    }

    @Test
    public void aLateFirstFrameMakesTheSessionReconfigurableAgain() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.device = Device.OPEN;
        rear.deviceSince = w.now;
        configured(rear, set(Out.SINK));
        rear.declared.add(pvR);
        assertEquals("没出过画面：不改输出，也还不到救的时候", Move.IDLE, round().move);
        at(3_000);
        frame(rear);
        Decision d = round();
        assertEquals(Move.APPLY, d.move);
        assertEquals(Why.MISSING, d.why);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(set(pvR), d.added);
        assertEquals(set(Out.SINK), d.removed);
    }

    @Test
    public void aCameraStillClosingItsOldDeviceIsInFlightAfterItsStepTimesOut() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        w.recordPlan.add(REAR);
        streaming(surround, recS);
        rear.declared.add(recR);
        rear.device = Device.OPEN;
        rear.deviceSince = w.now;
        configured(rear, set(recR));
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals("这一路手上有设备：先下达关", ChannelRules.Half.CLOSE, d.half);
        startOnly(d);
        assertEquals(Device.CLOSING, rear.device);
        assertTrue(rear.reopenClose);

        w.recordPlan.add(FRONT);
        front.declared.add(recF);
        assertWait(Why.STEP, REAR, round());
        at(ChannelRules.STEP_MAX_MS);
        d = round();
        assertEquals(Outcome.NONE, ChannelRules.outcome(w));
        assertWait(Why.BUSY, REAR, d);
        assertEquals(ChannelRules.IN_FLIGHT_MAX_MS - ChannelRules.STEP_MAX_MS, d.ms);
        at(ChannelRules.STEP_MAX_MS + 5_000);
        assertWait(Why.BUSY, REAR, round());
        assertEquals("旧设备还在关：前座舱不开", 1, done.size());

        at(20_000);
        closed(rear);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        perform(d);
        d = round();
        assertEquals("后座舱照梯子再救（第 2 次）：关着的一路照开那样开", Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(Why.DOWN, d.why);
        assertNull(d.half);
        assertEquals(2, d.attempt);
    }

    @Test
    public void anOldDeviceThatNeverFinishesClosingHoldsOnlyItsOwnLane() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        front.declared.add(pvF);
        rear.declared.add(pvR);
        rear.held = true;
        rear.outstandingSince = w.now;
        rear.closingSince = w.now;
        assertWait(Why.BUSY, REAR, round());
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertWait(Why.BUSY, REAR, round());
        assertFalse("60 秒以内照旧算在起来", ChannelRules.cannotOpen(w, rear));
        assertFalse(ChannelRules.heldByClose(w, rear));
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        Decision d = round();
        assertEquals("别的路照常：后座舱跳过，开前座舱", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        assertTrue(ChannelRules.heldByClose(w, rear));
        assertTrue("录像那一侧不再算它在起来", ChannelRules.cannotOpen(w, rear));
        perform(d);

        at(10 * 60_000);
        assertEquals(Move.IDLE, run().move);
        assertEquals("10 分钟以后也不开它", 0, count(Move.OPEN, rear));
        assertEquals("不救", 0, count(Move.RESCUE, rear));
        assertEquals("不计次数", 0, rear.ladder.attempts());
        assertTrue(ChannelRules.heldByClose(w, rear));
        drop(Holder.PREVIEW);
        assertFalse("没人要了：不算在等它", ChannelRules.heldByClose(w, rear));
        claim(Holder.PREVIEW);

        rear.held = false;
        rear.outstandingSince = 0;
        rear.closingSince = 0;
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertFalse(ChannelRules.cannotOpen(w, rear));
    }

    @Test
    public void aCameraWhoseOldDeviceNeverFinishesClosingHoldsOnlyItself() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        w.recordPlan.add(REAR);
        streaming(surround, recS);
        rear.declared.add(recR);
        rear.device = Device.OPEN;
        rear.deviceSince = w.now;
        configured(rear, set(recR));
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        int attempts = rear.ladder.attempts();
        startOnly(d);
        w.recordPlan.add(FRONT);
        front.declared.add(recF);

        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertWait(Why.BUSY, REAR, round());
        assertEquals("旧设备还在关：前座舱不开", 1, done.size());
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        d = round();
        assertEquals("满 60 秒：别的路照常", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        perform(d);
        assertTrue(ChannelRules.heldByClose(w, rear));
        assertTrue("关了、还没结束的那一轮：被它占着", ChannelRules.camHeld(rear));

        rear.busySince = 0;
        rear.progressAgeMs = 3 * 60_000;
        at(3 * 60_000);
        assertEquals(Move.IDLE, run().move);
        assertEquals("不再救", 1, count(Move.RESCUE, rear));
        assertEquals("不计次数", attempts, rear.ladder.attempts());
        assertFalse(rear.ladder.gaveUp());

        closed(rear);
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertNull("关着的一路的重开不分两半", d.half);
        assertEquals(attempts + 1, d.attempt);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.streaming(rear));
        assertFalse(ChannelRules.heldByClose(w, rear));
    }

    private Decision stuckRearReopen() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        rear.device = Device.OPEN;
        rear.deviceSince = w.now;
        configured(rear, set(pvR));
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(Collections.singletonList(REAR), d.keys);
        return d;
    }

    @Test
    public void aReopenClosesFirstThenOpensInTheSameStepOnceTheRoundEndedAndTheGapPassed() {
        Decision d = stuckRearReopen();
        assertEquals(Why.NO_PROGRESS, d.why);
        assertEquals("手上有设备：先下达关", ChannelRules.Half.CLOSE, d.half);
        startOnly(d);
        assertEquals(Device.CLOSING, rear.device);
        assertTrue(w.step.split);
        assertTrue(ChannelRules.reopenPending(w, rear));
        assertWait(Why.STEP, REAR, round());

        at(100);
        rear.device = Device.CLOSED;
        rear.deviceSince = w.now;
        assertWait(Why.STEP, REAR, round());
        closed(rear);
        Decision wait = round();
        assertWait(Why.STEP, REAR, wait);
        assertEquals("关完了，等到离下达关满 300 ms", ChannelRules.REOPEN_GAP_MS - 100, wait.ms);
        at(ChannelRules.REOPEN_GAP_MS - 1);
        assertWait(Why.STEP, REAR, round());

        at(ChannelRules.REOPEN_GAP_MS);
        Decision open = round();
        assertEquals(Move.RESCUE, open.move);
        assertEquals(ChannelRules.Half.OPEN, open.half);
        assertEquals(Rescue.REOPEN, open.rescue);
        assertEquals("带着这一步的输出", d.outputs, open.outputs);
        startOnly(open);
        assertEquals("不另起一步", T0, w.step.startedAt);
        assertEquals(T0 + ChannelRules.REOPEN_GAP_MS, w.step.openedAt);
        assertFalse(ChannelRules.reopenPending(w, rear));
        assertEquals(1, count(Move.RESCUE, rear));
        assertWait(Why.STEP, REAR, round());
        at(1_000);
        assertWait(Why.STEP, REAR, round());
        assertEquals("开的那一半只下达这一次", Device.OPENING, rear.device);

        at(1_200);
        opened(rear, open.outputs);
        frame(rear);
        assertEquals(Outcome.DONE, ChannelRules.outcome(w));
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.streaming(rear));
    }

    @Test
    public void aSlowCloseHalfIsFollowedByTheOpenHalfAtOnce() {
        Decision d = stuckRearReopen();
        startOnly(d);
        at(5_000);
        assertWait(Why.STEP, REAR, round());
        closed(rear);
        Decision open = round();
        assertEquals(ChannelRules.Half.OPEN, open.half);
        startOnly(open);
        assertEquals(T0 + 5_000, w.step.openedAt);
        assertEquals(T0, w.step.startedAt);
        at(ChannelRules.STEP_MAX_MS);
        assertEquals("封顶照旧从下达关算", Outcome.TIMED_OUT, ChannelRules.outcome(w));
    }

    @Test
    public void theOpenHalfIsDroppedOnExit() {
        assertOpenHalfDropped(() -> w.exitSince = w.now, Why.EXIT);
        assertEquals("退出：照次序关别的路（环视先）", Move.CLOSE, lastDecision.move);
        assertEquals(Collections.singletonList(SUR), lastDecision.keys);
    }

    @Test
    public void theOpenHalfIsDroppedWhenThePipelineRetires() {
        assertOpenHalfDropped(() -> w.retireSince = w.now, Why.REBUILD);
        assertEquals(Move.CLOSE, lastDecision.move);
    }

    @Test
    public void theOpenHalfIsDroppedWhenTheHeadUnitSleeps() {
        assertOpenHalfDropped(() -> w.sleepSince = w.now, Why.SLEEP);
        assertEquals(Move.CLOSE, lastDecision.move);
    }

    @Test
    public void theOpenHalfIsDroppedWhileTheCameraIsUnusable() {
        assertOpenHalfDropped(() -> w.cameraUsable = false, Why.UNUSABLE);
        assertEquals("用不了相机：先不开", REAR, lastDecision.deferredKey);
        w.cameraUsable = true;
        at(CameraLiveness.RETRY_GAP_MS);
        Decision d = round();
        assertEquals("能用了：照救援梯子再救（关着的一路照开那样开）", Move.RESCUE, d.move);
        assertNull(d.half);
        assertEquals(Why.DOWN, d.why);
    }

    @Test
    public void theOpenHalfIsDroppedWhileTheScreenIsUnknown() {
        assertOpenHalfDropped(() -> w.screenKnown = false, Why.SCREEN_UNKNOWN);
    }

    @Test
    public void theOpenHalfIsDroppedWhenTheLaneIsNoLongerWanted() {
        assertOpenHalfDropped(() -> drop(Holder.PREVIEW), Why.UNWANTED);
        assertEquals("没人要了：梯子归零", 0, rear.ladder.attempts());
    }

    @Test
    public void theOpenHalfOfADarkCabinIsDroppedUnlessDriving() {
        assertOpenHalfDropped(() -> w.screenDark = true, Why.DARK_RELEASE);
        assertTrue("关着的座舱在黑屏里放开，不开", ChannelRules.releasedByDark(w, rear));
    }

    @Test
    public void whileDrivingTheOpenHalfOfADarkCabinIsStillIssued() {
        Decision d = stuckRearReopen();
        startOnly(d);
        w.driving = true;
        w.screenDark = true;
        at(100);
        closed(rear);
        assertFalse("两半之间：还在我们的一步里", ChannelRules.releasedByDark(w, rear));
        assertTrue(ChannelRules.wanted(w, rear));
        at(ChannelRules.REOPEN_GAP_MS);
        Decision open = round();
        assertEquals(ChannelRules.Half.OPEN, open.half);
    }

    private Decision lastDecision;

    private void assertOpenHalfDropped(Runnable change, Why why) {
        Decision d = stuckRearReopen();
        startOnly(d);
        at(50);
        closed(rear);
        change.run();
        assertEquals(Outcome.DROPPED, ChannelRules.outcome(w));
        assertEquals(why, ChannelRules.reopenBlocked(w, rear));
        lastDecision = round();
        assertNull("这一步当场结束", w.step);
        assertTrue("开的那一半不再下达：" + lastDecision, lastDecision.half != ChannelRules.Half.OPEN);
        assertEquals(Device.CLOSED, rear.device);
        assertEquals(1, count(Move.RESCUE, rear));
    }

    @Test
    public void anOpenHalfThatFailsIsAReopenFailure() {
        Decision d = stuckRearReopen();
        int attempts = rear.ladder.attempts();
        startOnly(d);
        at(100);
        closed(rear);
        at(ChannelRules.REOPEN_GAP_MS);
        startOnly(round());
        at(400);
        failedToOpen(rear, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
        assertEquals(ChannelRules.Failure.Origin.REOPEN, rear.failure.origin);
        assertEquals(Outcome.FAILED, ChannelRules.outcome(w));
        serviceSays(rear, true, true);
        at(400 + ChannelRules.JUDGE_DELAY_MS);
        round();
        assertEquals(CameraTaken.Verdict.ORDINARY, event(Event.Type.JUDGED).verdict);
        assertEquals("救的时候算过了", attempts, rear.ladder.attempts());
    }

    @Test
    public void aReopenOfAClosedLaneIsAPlainOpen() {
        claim(Holder.PREVIEW);
        streamingAll();
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
        at(1_000);
        ChannelRules.lossClosed(w, rear);
        closed(rear);
        serviceSays(rear, true, true);
        at(1_000 + ChannelRules.JUDGE_DELAY_MS);
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(Why.DOWN, d.why);
        assertNull(d.half);
        startOnly(d);
        assertFalse(w.step.split);
        assertEquals(Device.OPENING, rear.device);
        assertFalse(rear.reopenClose);
    }

    @Test
    public void aWordInTheGapBetweenTheHalvesStaysOurs() {
        Decision d = stuckRearReopen();
        startOnly(d);
        at(100);
        closed(rear);
        serviceSays(rear, false, true);
        rear.absent = true;
        at(900);
        Decision open = round();
        assertNull("不认成被拿着", rear.mark);
        assertNull(event(Event.Type.RECOGNIZED));
        assertEquals(ChannelRules.Half.OPEN, open.half);
        startOnly(open);
        at(1_000);
        failedToOpen(rear, CameraTaken.Reason.ofNotListed());
        at(1_000 + ChannelRules.JUDGE_DELAY_MS);
        round();
        assertEquals("开不起来再判：不在列表里，被拿着", CameraTaken.Verdict.TAKEN, event(Event.Type.JUDGED).verdict);
        assertEquals(ChannelRules.Failure.Origin.REOPEN, event(Event.Type.JUDGED).failure.origin);
    }

    @Test
    public void aFreeWordDoesNotReleaseAHeldCamera() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(front, pvF);
        rear.declared.add(pvR);
        rear.held = true;
        rear.outstandingSince = w.now - ChannelRules.IN_FLIGHT_MAX_MS;
        rear.closingSince = rear.outstandingSince;
        serviceSays(rear, true, false);
        at(ChannelRules.QUIET_MS);
        assertEquals(Move.IDLE, run().move);
        assertEquals("说空闲了也不开", 0, count(Move.OPEN, rear));
        assertNull(rear.mark);
        assertTrue(ChannelRules.heldByClose(w, rear));

        at(ChannelRules.QUIET_MS + 1_000);
        rear.held = false;
        rear.outstandingSince = 0;
        rear.closingSince = 0;
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
    }

    @Test
    public void aHeldLaneIsNeitherRescuedNorCounted() {
        claim(Holder.PREVIEW);
        streamingAll();
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
        at(1_000);
        ChannelRules.lossClosed(w, rear);
        rear.held = true;
        rear.outstandingSince = w.now;
        rear.closingSince = w.now;
        serviceSays(rear, true, true);
        at(1_000 + ChannelRules.JUDGE_DELAY_MS);
        round();
        assertEquals(CameraTaken.Verdict.ORDINARY, event(Event.Type.JUDGED).verdict);
        assertTrue(rear.lostForRescue);

        at(10 * 60_000);
        assertEquals(Move.IDLE, run().move);
        assertEquals("不救", 0, count(Move.RESCUE, rear));
        assertEquals("不计次数", 0, rear.ladder.attempts());
        assertFalse(rear.ladder.gaveUp());
        assertFalse(rear.ladder.stopped());

        rear.held = false;
        rear.outstandingSince = 0;
        rear.closingSince = 0;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(1, d.attempt);
    }

    @Test
    public void aBusyWordWhileTheCameraIsHeldIsStillOurs() {
        rear.deviceSince = w.now - 120_000;
        rear.held = true;
        rear.outstandingSince = w.now - 120_000;
        rear.closingSince = rear.outstandingSince;
        serviceSays(rear, false, true);
        w.lastOthersChangeAt = 0;
        round();
        assertNull("被一轮占着：那一句还算我们的", rear.mark);
        assertNull(event(Event.Type.RECOGNIZED));
        at(1_000);
        rear.held = false;
        rear.outstandingSince = 0;
        rear.closingSince = 0;
        round();
        assertEquals("结束了还被占着：别人拿着", CameraTaken.Verdict.TAKEN, rear.mark);
        assertEquals(Collections.singletonList(REAR), event(Event.Type.RECOGNIZED).keys);
    }

    @Test
    public void anOpenHeldLaneIsOnlyRebuiltNeverReopened() {
        claim(Holder.PREVIEW);
        streamingAll();
        rear.held = true;
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals("本会话出过画面：第一次救重建会话，不开新句柄", Rescue.REBUILD, d.rescue);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        rear.firstFrameAt = 0;
        rear.progressAgeMs = CameraLiveness.STUCK_MS + CameraLiveness.RETRY_GAP_MS;
        at(CameraLiveness.RETRY_GAP_MS);
        assertEquals("不重开", Move.IDLE, run().move);
        assertEquals(1, count(Move.RESCUE, rear));
    }

    @Test
    public void anOwnOpenStillOutstandingIsNeverRescuedAndTheOthersGoOn() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        rear.declared.add(pvR);
        front.declared.add(pvF);
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        startOnly(d);
        rear.progressAgeMs = ChannelRules.STEP_MAX_MS;
        at(ChannelRules.STEP_MAX_MS);
        d = round();
        assertEquals("开那一步到点：先往下走", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        assertEquals("算第 1 次", 1, rear.ladder.attempts());
        perform(d);

        at(ChannelRules.IN_FLIGHT_MAX_MS + 10_000);
        rear.busySince = 0;
        rear.progressAgeMs = ChannelRules.IN_FLIGHT_MAX_MS + 10_000;
        assertEquals(Move.IDLE, run().move);
        assertEquals("不救", 0, count(Move.RESCUE, rear));
        assertEquals("不计次数", 1, rear.ladder.attempts());
        assertTrue(ChannelRules.heldByClose(w, rear));
        assertFalse("这一路手上那一轮：不算被占着", ChannelRules.camHeld(rear));
    }

    @Test
    public void aLaneThatIsOnlyHeldIsNotRescued() {
        streaming(surround, pvS);
        surround.progressAgeMs = 20_000;
        assertEquals(Move.IDLE, round().move);
        assertTrue(ChannelRules.holding(w, surround));
        assertEquals(0, surround.ladder.attempts());
    }

    @Test
    public void aRegisterChangeLiftsAStop() {
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        round();
        stopLadder(surround);
        at(1_000);
        assertEquals(Move.IDLE, round().move);
        assertEquals(Condition.GAVE_UP, ChannelRules.condition(surround));

        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        Decision d = round();
        Event lifted = event(Event.Type.STOP_LIFTED);
        assertNotNull(lifted);
        assertEquals(Event.Cause.NEEDS_CHANGED, lifted.cause);
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(1, d.attempt);
    }

    @Test
    public void onlyAChangeAmongItsOwnWantersLiftsAStop() {
        claim(Holder.PREVIEW);
        rear.declared.add(pvR);
        round();
        stopLadder(rear);
        at(1_000);
        round();
        assertEquals(Condition.GAVE_UP, ChannelRules.condition(rear));

        claim(Holder.SIDE_VIEW);
        round();
        assertNull("盲区画面不要座舱：不解除", event(Event.Type.STOP_LIFTED));
        drop(Holder.SIDE_VIEW);
        round();
        assertNull(event(Event.Type.STOP_LIFTED));
        assertEquals(Condition.GAVE_UP, ChannelRules.condition(rear));

        drop(Holder.PREVIEW);
        claim(Holder.PREVIEW);
        round();
        Event lifted = event(Event.Type.STOP_LIFTED);
        assertNotNull("要它的预览变过：解除", lifted);
        assertEquals(Collections.singletonList(REAR), lifted.keys);
        assertEquals(Event.Cause.NEEDS_CHANGED, lifted.cause);
    }

    @Test
    public void theServiceSayingFreeOrTheScreenComingOnLiftsAStop() {
        claim(Holder.MIRROR);
        surround.declared.add(mirror);
        round();
        stopLadder(surround);
        at(1_000);
        assertEquals(Move.IDLE, round().move);

        at(5_000);
        serviceSays(surround, true, false);
        Decision d = round();
        assertEquals(Event.Cause.SERVICE_FREE, event(Event.Type.STOP_LIFTED).cause);
        assertWait(Why.QUIET, SUR, d);
        assertEquals(Move.RESCUE, d.pending);
        at(5_000 + ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(1, d.attempt);

        at(10_000);
        stopLadder(surround);
        assertEquals(Move.IDLE, round().move);
        at(11_000);
        w.screenOnAt = w.now;
        d = round();
        assertEquals(Event.Cause.SCREEN_ON, event(Event.Type.STOP_LIFTED).cause);
        assertEquals(Move.RESCUE, d.move);
        assertEquals(1, d.attempt);
    }

    @Test
    public void replayA_rearCabinTakenWhileRecording() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);

        serviceSays(front, true, false);
        serviceSays(surround, true, false);
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDisconnect());
        rear.busySince = w.now;
        for (long t = 0; t < 5_409; t += 500) {
            at(t);
            assertWait(Why.LOSING, REAR, round());
        }
        at(5_409);
        ChannelRules.lossClosed(w, rear);
        closed(rear);
        assertWait(Why.JUDGING, REAR, round());
        at(5_709);
        Decision d = round();
        assertEquals(CameraTaken.Verdict.TAKEN, event(Event.Type.JUDGED).verdict);
        assertEquals("被拿着从丢的那一刻算", T0, rear.markSince);
        assertEquals(0, rear.ladder.attempts());
        assertEquals(Move.IDLE, d.move);
        assertTrue("0 和 2 一步都没动", done.isEmpty());
        assertTrue(ChannelRules.askDue(w));
        ChannelRules.asked(w);

        long freeAt = 561_982;
        at(freeAt);
        serviceSays(rear, true, false);
        d = round();
        assertNotNull(event(Event.Type.RELEASED));
        assertWait(Why.QUIET, REAR, d);
        at(freeAt + ChannelRules.QUIET_MS - 1);
        assertWait(Why.QUIET, REAR, round());
        at(freeAt + ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(set(recR), d.outputs);
    }

    @Test
    public void replayB_freeSaidJustBeforeTheCloseReturnsIsOrdinary() {
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDisconnect());
        rear.busySince = w.now;
        at(9_622);
        serviceSays(rear, true, true);
        at(9_627);
        ChannelRules.lossClosed(w, rear);
        closed(rear);
        at(9_927);
        Decision d = round();
        assertEquals(CameraTaken.Verdict.ORDINARY, event(Event.Type.JUDGED).verdict);
        assertNull(rear.mark);
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(Rescue.REOPEN, d.rescue);
        assertEquals(Why.DOWN, d.why);
        assertEquals(1, d.attempt);
    }

    @Test
    public void replayC_error4AfterASpuriousFreeIsOrdinary() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        assertEquals(Move.IDLE, round().move);

        serviceSays(front, true, false);
        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDisconnect());
        rear.busySince = w.now;
        serviceSays(surround, true, false);
        at(7_975);
        ChannelRules.lossClosed(w, rear);
        closed(rear);
        at(8_275);
        assertEquals(Move.IDLE, round().move);
        assertEquals(CameraTaken.Verdict.TAKEN, rear.mark);

        at(14_114);
        ChannelRules.lossStarted(w, surround, CameraTaken.Reason.ofDeviceError(DEVICE_ERROR));
        surround.busySince = w.now;
        at(15_270);
        ChannelRules.lossClosed(w, surround);
        closed(surround);
        at(15_570);
        Decision d = round();
        assertEquals(CameraTaken.Verdict.ORDINARY, event(Event.Type.JUDGED).verdict);
        assertNull(surround.mark);
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Rescue.REOPEN, d.rescue);
    }

    @Test
    public void replayD_aReleaseTogetherWithASpuriousFreeOpensTheRearAloneAfterQuiet() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(front, recF);
        rear.declared.add(recR);
        rear.mark = CameraTaken.Verdict.TAKEN;
        rear.markSince = T0 - 180_000;
        rear.serviceFree = Boolean.FALSE;
        rear.serviceWordOurs = true;
        rear.serviceWordAt = T0 - 200_000;
        assertEquals(Move.IDLE, round().move);

        serviceSays(rear, true, false);
        serviceSays(surround, true, false);
        Decision d = round();
        assertNotNull(event(Event.Type.RELEASED));
        assertWait(Why.QUIET, REAR, d);
        at(ChannelRules.QUIET_MS - 1);
        assertWait(Why.QUIET, REAR, round());
        at(ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals("只开了 1", 1, count(Move.OPEN));
    }

    @Test
    public void replayE_aHandoverConflictBlocksTheSurroundUntilBothAreFree() {
        claim(Holder.PREVIEW);
        streamingAll();
        assertEquals(Move.IDLE, round().move);

        ChannelRules.lossStarted(w, rear, CameraTaken.Reason.ofDisconnect());
        rear.busySince = w.now;
        ChannelRules.lossStarted(w, surround, CameraTaken.Reason.ofDisconnect());
        surround.busySince = w.now;
        at(50);
        serviceSays(surround, true, true);
        at(1_000);
        ChannelRules.lossClosed(w, surround);
        closed(surround);
        assertWait(Why.LOSING, REAR, round());
        assertNull("还有丢失没关完：等它一起判", surround.mark);
        at(5_400);
        ChannelRules.lossClosed(w, rear);
        closed(rear);
        at(5_700);
        Decision d = round();
        List<Event> judged = all(Event.Type.JUDGED);
        assertEquals(2, judged.size());
        assertEquals("先判 TAKEN", Collections.singletonList(REAR), judged.get(0).keys);
        assertEquals(CameraTaken.Verdict.TAKEN, judged.get(0).verdict);
        assertEquals(CameraTaken.Verdict.BLOCKED, judged.get(1).verdict);
        assertEquals(CameraTaken.Verdict.BLOCKED, surround.mark);
        assertEquals(Move.IDLE, d.move);

        for (long t = 10_000; t < 60_000; t += ChannelRules.TICK_MS) {
            at(t);
            assertEquals(Move.IDLE, round().move);
        }
        assertTrue("被拿着的时候一次也不试开", done.isEmpty());

        at(60_000);
        serviceSays(rear, true, false);
        d = round();
        assertEquals(2, all(Event.Type.RELEASED).size());
        assertWait(Why.QUIET, SUR, d);
        at(60_000 + ChannelRules.QUIET_MS);
        d = round();
        assertEquals(Collections.singletonList(SUR), d.keys);
        perform(d);
        d = round();
        assertEquals(Collections.singletonList(REAR), d.keys);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertEquals(1, count(Move.OPEN, surround));
        assertEquals(1, count(Move.OPEN, rear));
    }

    @Test
    public void asksEveryThirtySecondsOnlyWhileATakenLaneIsWanted() {
        claim(Holder.PREVIEW);
        declarePreviews();
        rear.absent = true;
        round();
        assertTrue(ChannelRules.askDue(w));
        ChannelRules.asked(w);
        assertEquals(1, rear.asks);
        at(ChannelRules.ASK_EVERY_MS - 1);
        assertFalse(ChannelRules.askDue(w));
        at(ChannelRules.ASK_EVERY_MS);
        assertTrue(ChannelRules.askDue(w));
        drop(Holder.PREVIEW);
        round();
        assertFalse("没人要后座舱：不问", ChannelRules.askDue(w));
    }

    @Test
    public void asksAtOnceWhenATakenLaneBecomesWantedAgain() {
        claim(Holder.PREVIEW);
        declarePreviews();
        rear.absent = true;
        round();
        ChannelRules.asked(w);
        drop(Holder.PREVIEW);
        round();
        at(40_000);
        assertFalse(ChannelRules.askDue(w));
        claim(Holder.PREVIEW);
        assertTrue("刚变成有人要、上一次问已超过 30 秒：马上问", ChannelRules.askDue(w));
        ChannelRules.asked(w);
        at(50_000);
        assertFalse(ChannelRules.askDue(w));
    }

    @Test
    public void anOpenIsDoneOnItsFirstFrameAndFailedOnAnOpenFailure() {
        claim(Holder.PREVIEW);
        declarePreviews();
        assertEquals(Outcome.NONE, ChannelRules.outcome(w));
        Decision d = round();
        startOnly(d);
        assertEquals(Outcome.RUNNING, ChannelRules.outcome(w));
        at(300);
        opened(surround, d.outputs);
        assertEquals("配好了还没出画面", Outcome.RUNNING, ChannelRules.outcome(w));
        frame(surround);
        assertEquals(Outcome.DONE, ChannelRules.outcome(w));
        ChannelRules.finish(w, Outcome.DONE);
        assertNull(w.step);

        d = round();
        assertEquals(Collections.singletonList(REAR), d.keys);
        startOnly(d);
        at(500);
        ChannelRules.openFailed(w, rear, CameraTaken.Reason.ofNotListed());
        assertEquals(Outcome.FAILED, ChannelRules.outcome(w));
    }

    @Test
    public void anApplyIsDoneOnlyOnTheFirstFrameOfTheNewSession() {
        claim(Holder.PREVIEW);
        streaming(surround, Out.SINK);
        surround.declared.add(pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        Decision d = round();
        assertEquals(Move.APPLY, d.move);
        startOnly(d);
        assertEquals("旧会话出过的画面不算", Outcome.RUNNING, ChannelRules.outcome(w));
        at(300);
        configured(surround, d.outputs);
        assertEquals(Outcome.RUNNING, ChannelRules.outcome(w));
        frame(surround);
        assertEquals(Outcome.DONE, ChannelRules.outcome(w));
    }

    @Test
    public void aStuckApplyIsNotRepeatedAndTheRescueTakesOver() {
        claim(Holder.PREVIEW);
        streaming(surround, Out.SINK);
        surround.declared.add(pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        Decision d = round();
        assertEquals(Move.APPLY, d.move);
        startOnly(d);
        at(ChannelRules.STEP_MAX_MS - 1);
        assertWait(Why.STEP, SUR, round());
        at(ChannelRules.STEP_MAX_MS);
        surround.progressAgeMs = ChannelRules.STEP_MAX_MS;
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(1, count(Move.APPLY));
    }

    @Test
    public void conditionAndPhotoExclusion() {
        streaming(surround, pvS);
        assertEquals(Condition.STREAMING, ChannelRules.condition(surround));
        assertFalse(ChannelRules.excludedFromPhoto(w, surround));
        assertEquals(Condition.BRINGING_UP, ChannelRules.condition(front));
        assertFalse("亮着、谁都没登记：照拍（拍照刚登记那一下读到的是上一轮的登记表）",
                ChannelRules.excludedFromPhoto(w, front));

        rear.mark = CameraTaken.Verdict.BLOCKED;
        assertEquals(Condition.TAKEN, ChannelRules.condition(rear));
        assertTrue(ChannelRules.excludedFromPhoto(w, rear));

        front.lostForRescue = true;
        assertEquals(Condition.RESCUING, ChannelRules.condition(front));
        assertFalse(ChannelRules.excludedFromPhoto(w, front));
        stopLadder(front);
        assertEquals(Condition.GAVE_UP, ChannelRules.condition(front));
        assertTrue(ChannelRules.excludedFromPhoto(w, front));

        stopLadder(surround);
        assertEquals("停手的那一路在出画面就照拍", Condition.STREAMING, ChannelRules.condition(surround));
        assertFalse(ChannelRules.excludedFromPhoto(w, surround));
    }

    @Test
    public void aPhotoDoesNotWaitForALaneWhoseRoundIsStuck() {
        rear.held = true;
        rear.outstandingSince = w.now;
        rear.closingSince = w.now;
        at(ChannelRules.IN_FLIGHT_MAX_MS - 1);
        assertFalse("60 秒以内照等", ChannelRules.excludedFromPhoto(w, rear));
        at(ChannelRules.IN_FLIGHT_MAX_MS);
        assertTrue("还没人要它也不等", ChannelRules.excludedFromPhoto(w, rear));
        claim(Holder.PHOTO);
        assertTrue(ChannelRules.excludedFromPhoto(w, rear));
        assertEquals("不会被救到停手", Condition.BRINGING_UP, ChannelRules.condition(rear));

        rear.held = false;
        rear.outstandingSince = 0;
        rear.closingSince = 0;
        assertFalse(ChannelRules.excludedFromPhoto(w, rear));
    }

    @Test
    public void aDarkPhotoOpensNothingAndUsesOnlyAStreamingSurround() {
        w.screenOn = false;
        claim(Holder.PHOTO);
        assertTrue(ChannelRules.excludedFromPhoto(w, rear));
        assertTrue(ChannelRules.excludedFromPhoto(w, front));
        assertTrue("没在出画面的环视：不为拍照开", ChannelRules.excludedFromPhoto(w, surround));
        assertEquals(Move.IDLE, run().move);
        assertTrue("一路都不开", done.isEmpty());
        keptInDark();
        assertTrue("环视留着也不为拍照开", ChannelRules.excludedFromPhoto(w, surround));
        assertEquals(Move.IDLE, run().move);
        assertTrue(done.isEmpty());

        w.driving = true;
        assertFalse(ChannelRules.excludedFromPhoto(w, surround));
        assertTrue(ChannelRules.excludedFromPhoto(w, rear));
        assertEquals(Move.IDLE, run().move);
        assertEquals(1, done.size());
        assertEquals(Collections.singletonList(SUR), done.get(0).keys);
        assertEquals(set(Out.SINK), done.get(0).outputs);

        w.driving = false;
        assertTrue(ChannelRules.streaming(surround));
        assertFalse("在出画面的环视照拍", ChannelRules.excludedFromPhoto(w, surround));
        streaming(rear, pvR);
        assertFalse("还在出画面的照拍", ChannelRules.excludedFromPhoto(w, rear));
    }

    @Test
    public void sessionOutputsAreWantedKeptOrDead() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS, recS);
        assertEquals(ChannelRules.OutState.WANTED, ChannelRules.outState(w, surround, pvS));
        assertEquals("没人要了、消费者还活着：留着", ChannelRules.OutState.KEPT, ChannelRules.outState(w, surround, recS));
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        assertEquals("又开录了：要的", ChannelRules.OutState.WANTED, ChannelRules.outState(w, surround, recS));
        w.screenOn = false;
        assertEquals("熄屏时主界面看不见：预览留着", ChannelRules.OutState.KEPT, ChannelRules.outState(w, surround, pvS));
        surround.dead.add(pvS);
        assertEquals("画布被系统收走：死的", ChannelRules.OutState.DEAD, ChannelRules.outState(w, surround, pvS));
        streaming(rear, Out.SINK);
        assertEquals("出帧口在会话里就算要的", ChannelRules.OutState.WANTED, ChannelRules.outState(w, rear, Out.SINK));
    }

    @Test
    public void outputsAreIdentifiedByTheirConsumer() {
        Object canvas = new Object();
        Out once = new Out(Kind.PREVIEW, canvas);
        Out again = new Out(Kind.PREVIEW, canvas);
        assertEquals(once, again);
        assertEquals(once.hashCode(), again.hashCode());
        assertFalse(once.equals(new Out(Kind.PREVIEW, new Object())));
        assertFalse(once.equals(new Out(Kind.MIRROR, canvas)));
    }

    @Test
    public void lanesAreKeptInOpenOrder() {
        List<String> keys = new ArrayList<>();
        for (Lane lane : w.lanes) {
            keys.add(lane.key);
        }
        assertEquals(Arrays.asList(SUR, REAR, FRONT), keys);
    }

    @Test
    public void constantsFollowTheTable() {
        assertEquals(2_000L, ChannelRules.TICK_MS);
        assertEquals(3_000L, ChannelRules.QUIET_MS);
        assertEquals(CameraTaken.QUIET_MS, ChannelRules.QUIET_MS);
        assertEquals(30_000L, ChannelRules.ASK_EVERY_MS);
        assertEquals(CameraTaken.ASK_EVERY_MS, ChannelRules.ASK_EVERY_MS);
        assertEquals(30_000L, ChannelRules.HOLD_MS);
        assertEquals(1_000L, ChannelRules.SLEEP_GRACE_MS);
        assertEquals(15_000L, ChannelRules.STEP_MAX_MS);
        assertEquals(2_000L, ChannelRules.RECORD_OUTPUT_WAIT_MS);
        assertEquals(10_000L, ChannelRules.CLOSE_SURROUND_MAX_MS);
        assertEquals(30_000L, ChannelRules.CLOSE_CABINS_MAX_MS);
        assertEquals("先停录、再释放：收尾最多等 5 秒（项目所有者 2026-11-02）", 5_000L, ChannelRules.SEAL_MAX_MS);
        assertEquals("按次序关：收尾 + 环视 + 收尾 + 座舱", 50_000L, ChannelRules.ORDERED_CLOSE_MAX_MS);
        assertEquals(300L, ChannelRules.JUDGE_DELAY_MS);
        assertEquals(60_000L, ChannelRules.IN_FLIGHT_MAX_MS);
        assertEquals("退出最多等：在途封顶 + 按次序关 + 5 秒", 115_000L, ChannelRules.EXIT_WAIT_MAX_MS);
        assertEquals("唤醒锁最多拉：等在途 1 秒 + 按次序关", 51_000L, ChannelRules.WAKE_HOLD_MAX_MS);
        assertEquals("梯子上的数字不变", 8_000L, CameraLiveness.STUCK_MS);
        assertEquals(12_000L, CameraLiveness.RETRY_GAP_MS);
        assertEquals(3, CameraLiveness.MAX_ATTEMPTS);
        assertEquals(60_000L, CameraLiveness.COOL_OFF_MS);
        assertEquals(3, CameraLiveness.MAX_CYCLES);
    }

    @Test
    public void surroundInDarkFollowsItsTable() {
        final ChannelRules.SurroundInDark LIT = ChannelRules.SurroundInDark.LIT;
        final ChannelRules.SurroundInDark KEPT = ChannelRules.SurroundInDark.KEPT;
        final ChannelRules.SurroundInDark RELEASED = ChannelRules.SurroundInDark.RELEASED;
        row("亮着：照亮着算，记下读数", LIT, true, false, true, false, 0, null, LIT, 0, null);
        row("亮着：读不到不动上一次", LIT, true, false, true, false, null, 2, LIT, 2, null);
        row("通道刚算黑，布防：留着", LIT, false, false, true, false, 2, 0, KEPT, 2, Event.Cause.DARK_ONSET);
        row("通道刚算黑，开：留着", LIT, false, false, true, false, 1, null, KEPT, 1, Event.Cause.DARK_ONSET);
        row("通道刚算黑，关：放开", LIT, false, false, true, false, 0, 2, RELEASED, 0, Event.Cause.DARK_ONSET);
        row("通道刚算黑，读不到：放开，上一次记成关", LIT, false, false, true, false, null, 2, RELEASED, 0,
                Event.Cause.DARK_ONSET);
        row("留着，读不到：不算关", KEPT, false, false, true, false, null, 2, KEPT, 2, null);
        row("留着，读到关：放开", KEPT, false, false, true, false, 0, 2, RELEASED, 0, Event.Cause.SENTRY_OFF);
        row("留着，布防变开：不变", KEPT, false, false, true, false, 1, 2, KEPT, 1, null);
        row("放开，关变布防：留着", RELEASED, false, false, true, false, 2, 0, KEPT, 2, Event.Cause.SENTRY_ON);
        row("放开，关变开：留着（不等布防）", RELEASED, false, false, true, false, 1, 0, KEPT, 1, Event.Cause.SENTRY_ON);
        row("放开，第一次读到布防：只当底", RELEASED, false, false, true, false, 2, null, RELEASED, 2, null);
        row("放开，读不到：不算开", RELEASED, false, false, true, false, null, 0, RELEASED, 0, null);
        row("放开，一直布防：不是变成开", RELEASED, false, false, true, false, 2, 2, RELEASED, 2, null);
        row("留着，车机要睡：放开，上一次不动", KEPT, false, true, true, false, 0, 2, RELEASED, 2,
                Event.Cause.ANDROID_OFF);
        row("照亮着算直接到车机要睡、没读到过：上一次记成关", LIT, false, true, true, false, null, null, RELEASED, 0,
                Event.Cause.ANDROID_OFF);
        row("照亮着算直接到车机要睡、这一下读到布防：记下它", LIT, false, true, true, false, 2, null, RELEASED, 2,
                Event.Cause.ANDROID_OFF);
        row("放开，睡着时哨兵变了：上一次不动", RELEASED, false, true, true, false, 2, 0, RELEASED, 0, null);
        row("屏幕不知道：不判", KEPT, false, false, false, false, 0, 2, KEPT, 2, null);
        row("屏幕不知道，亮着：不记底", RELEASED, true, false, false, false, 2, null, RELEASED, null, null);
        row("屏幕不知道也照判车机要睡", KEPT, false, true, false, false, 2, 2, RELEASED, 2, Event.Cause.ANDROID_OFF);
        row("在开车：照亮着算", RELEASED, false, false, true, true, 0, 2, LIT, 0, null);
        row("在开车，安卓熄屏：不算车机要睡", KEPT, false, true, true, true, 2, 2, LIT, 2, null);
    }

    private void row(String name, ChannelRules.SurroundInDark was, boolean lit, boolean androidOff, boolean known,
                     boolean driving, Integer sentry, Integer last, ChannelRules.SurroundInDark want, Integer wantLast,
                     Event.Cause wantCause) {
        w.surroundInDark = was;
        w.screenOn = lit;
        w.androidOff = androidOff;
        w.screenKnown = known;
        w.driving = driving;
        w.sentry = sentry;
        w.lastSentry = last;
        w.surroundCause = Event.Cause.SENTRY_ON;
        List<Event> out = new ArrayList<>();
        ChannelRules.judgeSurroundInDark(w, out);
        assertEquals(name, want, w.surroundInDark);
        assertEquals(name + "：上一次读数", wantLast, w.lastSentry);
        assertTrue(name, out.size() <= 1);
        assertEquals(name + "：那一行", wantCause, out.isEmpty() ? null : out.get(0).cause);
        assertEquals(name + "：发给录像协调器的原因和那一行同一个", wantCause, w.surroundCause);
    }

    @Test
    public void theSurroundCauseIsKeptWithoutASurroundLane() {
        World bare = new World(new ArrayList<>());
        bare.keepWhenDark = true;
        bare.surroundInDark = ChannelRules.SurroundInDark.RELEASED;
        bare.screenOn = false;
        bare.sentry = 2;
        bare.lastSentry = 0;
        List<Event> out = new ArrayList<>();
        ChannelRules.judgeSurroundInDark(bare, out);
        assertTrue(out.isEmpty());
        assertEquals(ChannelRules.SurroundInDark.KEPT, bare.surroundInDark);
        assertEquals(Event.Cause.SENTRY_ON, bare.surroundCause);
        assertEquals(ChannelRules.SurroundInDark.KEPT, ChannelRules.surroundVerdict(bare));
    }

    @Test
    public void theSurroundVerdictIsTheReleaseDecisionNamed() {
        for (boolean lit : new boolean[]{true, false}) {
            for (boolean driving : new boolean[]{true, false}) {
                for (boolean keep : new boolean[]{true, false}) {
                    for (ChannelRules.SurroundInDark latch : ChannelRules.SurroundInDark.values()) {
                        w.screenOn = lit;
                        w.screenDark = !lit;
                        w.driving = driving;
                        w.keepWhenDark = keep;
                        w.surroundInDark = latch;
                        String name = "亮着=" + lit + " 开车=" + driving + " 熄屏持续录制=" + keep + " " + latch;
                        ChannelRules.SurroundInDark want = lit || driving ? ChannelRules.SurroundInDark.LIT
                                : keep && latch == ChannelRules.SurroundInDark.KEPT ? ChannelRules.SurroundInDark.KEPT
                                : ChannelRules.SurroundInDark.RELEASED;
                        assertEquals(name, want, ChannelRules.surroundVerdict(w));
                        assertEquals(name, ChannelRules.surroundVerdict(w) == ChannelRules.SurroundInDark.RELEASED,
                                ChannelRules.releasedByDark(w, surround));
                    }
                }
            }
        }
    }

    @Test
    public void theSurroundIsKeptAtThirtySecondsOnlyWithSettingSentryAndRecording() {
        for (boolean keep : new boolean[]{true, false}) {
            for (int sentry : new int[]{2, 0}) {
                for (boolean recording : new boolean[]{true, false}) {
                    String name = "熄屏持续录制" + (keep ? "开" : "关") + "、哨兵 " + sentry + (recording ? "、在录" : "、没在录");
                    w.holders.clear();
                    w.recordPlan.clear();
                    if (recording) {
                        claim(Holder.RECORDING);
                        planAll();
                    }
                    w.keepWhenDark = keep;
                    w.sentry = sentry;
                    w.screenOn = true;
                    ChannelRules.settle(w);
                    w.screenOn = false;
                    ChannelRules.settle(w);
                    boolean kept = keep && sentry == 2;
                    assertEquals(name, kept, ChannelRules.surroundKept(w));
                    assertEquals(name, !kept, ChannelRules.releasedByDark(w, surround));
                    assertEquals(name, kept && recording, ChannelRules.wanted(w, surround));
                    assertTrue(name + "：座舱照旧放开", ChannelRules.releasedByDark(w, rear));
                }
            }
        }
    }

    @Test
    public void aSentryChangeInTheFirstThirtySecondsWaitsForTheDecision() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        w.sentry = 2;
        assertEquals(Move.IDLE, round().move);
        w.screenDark = true;
        w.sentry = 0;
        assertEquals("黑了不到 30 秒：不判、不动", Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.LIT, w.surroundInDark);
        assertNull(event(Event.Type.SURROUND_IN_DARK));
        w.screenOn = false;
        Decision d = round();
        assertEquals("30 秒那一下照那时的读数：关 → 放开", ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals(Event.Cause.DARK_ONSET, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Why.SCREEN_OFF, d.why);

        w.screenOn = true;
        w.screenDark = false;
        assertEquals(Move.IDLE, round().move);
        w.screenDark = true;
        assertEquals(Move.IDLE, round().move);
        w.sentry = 2;
        assertEquals(Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.LIT, w.surroundInDark);
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        assertEquals("30 秒那一下：布防 → 留着", ChannelRules.SurroundInDark.KEPT, w.surroundInDark);
        assertTrue(ChannelRules.wanted(w, surround));
    }

    @Test
    public void anUnreadableSentryAtThirtySecondsReleases_butNeverClosesAKeptSurround() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        w.sentry = 2;
        assertEquals(Move.IDLE, round().move);
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.KEPT, w.surroundInDark);
        w.sentry = null;
        at(60_000);
        assertEquals("留着的不算关", Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.KEPT, w.surroundInDark);
        assertNull(event(Event.Type.SURROUND_IN_DARK));
        assertTrue(ChannelRules.wanted(w, surround));

        w.screenOn = true;
        at(120_000);
        assertEquals(Move.IDLE, round().move);
        w.screenOn = false;
        Decision d = round();
        assertEquals("读不到算没开：放开", ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals("上一次读数记成关：之后布防算变成开", Integer.valueOf(0), w.lastSentry);
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SCREEN_OFF, d.why);
    }

    @Test
    public void replay1024_sentryOffStraightToArmedOpensTheSurroundWithItsParkedRecorder() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        w.sentry = 0;
        assertEquals(Move.IDLE, round().move);
        w.screenOn = false;
        assertEquals(Move.IDLE, run().move);
        assertEquals(2, done.size());
        assertEquals(Why.SCREEN_OFF, done.get(0).why);
        assertEquals(Collections.singletonList(SUR), done.get(0).keys);
        assertEquals(Why.DARK_RELEASE, done.get(1).why);
        serviceSays(surround, true, true);
        serviceSays(rear, true, true);
        serviceSays(front, true, true);

        at(64_000);
        w.sentry = 2;
        Decision d = round();
        assertEquals(Event.Cause.SENTRY_ON, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(EnumSet.of(Holder.RECORDING), d.forWhom);
        assertEquals("带着停放着的录制器的录像输出", set(recS), d.outputs);
        perform(d);
        assertEquals(Move.IDLE, round().move);
        assertTrue("座舱一步不动", rear.device == Device.CLOSED && front.device == Device.CLOSED);
        assertEquals(1, count(Move.OPEN));
    }

    @Test
    public void aSentryRiseOpensNothingWithoutTheSettingOrRecording() {
        surround.declared.add(recS);
        surround.declared.add(mirror);
        w.sentry = 0;
        round();
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        w.keepWhenDark = false;
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        w.sentry = 2;
        assertEquals("熄屏持续录制关着：不开", Move.IDLE, round().move);
        assertEquals(Event.Cause.SENTRY_ON, event(Event.Type.SURROUND_IN_DARK).cause);
        assertFalse(ChannelRules.surroundKept(w));

        w.keepWhenDark = true;
        drop(Holder.RECORDING);
        claim(Holder.MIRROR);
        claim(Holder.PHOTO);
        assertEquals("录像不要它：超级镜子、拍照黑着不算，不开", Move.IDLE, round().move);
        assertTrue(ChannelRules.surroundKept(w));
        assertTrue(done.isEmpty());
    }

    @Test
    public void aSentryRiseBeforeRecordingIsClaimedOpensWhenItIs() {
        surround.declared.add(recS);
        w.sentry = 0;
        round();
        w.screenOn = false;
        round();
        w.sentry = 2;
        assertEquals("还没在录：不开", Move.IDLE, round().move);
        at(4_500);
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(set(recS), d.outputs);
    }

    @Test
    public void aSentryRiseWhileTheCameraCannotBeUsedOnlyDefers() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        surround.declared.add(recS);
        w.sentry = 0;
        round();
        w.screenOn = false;
        round();
        w.cameraUsable = false;
        w.sentry = 1;
        Decision d = round();
        assertEquals(Move.IDLE, d.move);
        assertEquals("先不开", SUR, d.deferredKey);
        assertTrue(done.isEmpty());
    }

    @Test
    public void sentryOffAfterThirtySecondsReleasesTheSurroundAtOnce() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        w.sentry = 2;
        round();
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        at(600_000);
        w.sentry = 0;
        Decision d = round();
        assertEquals(Event.Cause.SENTRY_OFF, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SCREEN_OFF, d.why);
        assertEquals(ChannelRules.CLOSE_SURROUND_MAX_MS, d.maxMs);
        assertTrue(ChannelRules.keepsRecordOutput(w, surround));
    }

    @Test
    public void androidOffReleasesTheSurroundAndAWakeWithSentryStillOnBringsNothing() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        w.sentry = 2;
        round();
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        w.androidOff = true;
        Decision d = round();
        assertEquals(Event.Cause.ANDROID_OFF, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SCREEN_OFF, d.why);
        perform(d);
        serviceSays(surround, true, true);

        at(3_600_000);
        w.androidOff = false;
        assertEquals("哨兵模式还布防着：不是变成开", Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals(1, done.size());
    }

    @Test
    public void aWakeWithSentryTurnedOnDuringTheSleepOpensTheSurround() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        surround.declared.add(recS);
        round();
        assertEquals(ChannelRules.SurroundInDark.LIT, w.surroundInDark);
        assertNull(w.lastSentry);
        w.screenDark = true;
        w.screenOn = false;
        w.androidOff = true;
        round();
        assertEquals(ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals(Integer.valueOf(0), w.lastSentry);
        at(3_600_000);
        w.androidOff = false;
        w.sentry = 2;
        Decision d = round();
        assertEquals(Event.Cause.SENTRY_ON, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
    }

    @Test
    public void aWorldStartingDarkKeepsNothingUntilASentryRise() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        surround.declared.add(recS);
        w.screenOn = false;
        w.screenDark = true;
        w.sentry = 2;
        assertEquals("哨兵模式布防着：只当底，不开", Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals(Integer.valueOf(2), w.lastSentry);
        w.sentry = 0;
        assertEquals(Move.IDLE, round().move);
        w.sentry = 1;
        Decision d = round();
        assertEquals(Move.OPEN, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
    }

    @Test
    public void inChannelDarkOnlyTheRecordOutputIsWanted() {
        Out side = new Out(Kind.SIDE, "side");
        claim(Holder.RECORDING);
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        claim(Holder.SIDE_VIEW);
        planAll();
        streaming(surround, recS, pvS);
        surround.declared.add(mirror);
        surround.declared.add(side);
        keptInDark();
        w.screenOn = false;
        assertEquals(set(recS), ChannelRules.wantedOutputs(w, surround));
        assertEquals(EnumSet.of(Holder.RECORDING), ChannelRules.wantedBy(w, surround));
        assertEquals("会话不改", Move.IDLE, round().move);
        assertEquals(set(recS, pvS), surround.session);
        w.screenOn = true;
        assertEquals("亮屏又都要了", set(recS, pvS, mirror, side), ChannelRules.wantedOutputs(w, surround));
    }

    @Test
    public void theCabinsNeverOpenWhileDarkForAnyHolder() {
        planAll();
        declarePreviews();
        rear.declared.add(mirror);
        w.mirrorCabin = true;
        w.screenDark = true;
        for (Holder holder : Holder.values()) {
            w.holders.clear();
            claim(holder);
            w.screenOn = true;
            assertFalse(holder + "：黑了不到 30 秒，关着的后座舱不开", ChannelRules.wanted(w, rear));
            assertFalse(ChannelRules.wanted(w, front));
            w.screenOn = false;
            assertFalse(holder + "：通道算黑，后座舱放开", ChannelRules.wanted(w, rear));
            assertFalse(ChannelRules.wanted(w, front));
        }

        w.holders.clear();
        w.screenOn = true;
        w.screenDark = false;
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        assertEquals(Move.IDLE, round().move);
        w.screenDark = true;
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals("第一次：重建会话（不开设备）", Rescue.REBUILD, d.rescue);
        startOnly(d);
        at(500);
        configured(rear, d.outputs);
        at(ChannelRules.STEP_MAX_MS);
        rear.progressAgeMs = CameraLiveness.STUCK_MS + ChannelRules.STEP_MAX_MS;
        assertEquals("黑着：不重开", Move.IDLE, round().move);
        at(ChannelRules.STEP_MAX_MS + CameraLiveness.RETRY_GAP_MS);
        assertEquals(Move.IDLE, round().move);
        assertEquals("只救了那一次", 1, count(Move.RESCUE));

        w.screenDark = false;
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Rescue.REOPEN, d.rescue);
    }

    @Test
    public void whileDrivingAStalledCabinInTheDarkIsStillReopened() {
        claim(Holder.PREVIEW);
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
        w.driving = true;
        assertEquals(Move.IDLE, round().move);
        w.screenDark = true;
        rear.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals(Rescue.REBUILD, d.rescue);
        startOnly(d);
        at(500);
        configured(rear, d.outputs);
        at(ChannelRules.STEP_MAX_MS);
        rear.progressAgeMs = CameraLiveness.STUCK_MS + ChannelRules.STEP_MAX_MS;
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
        assertEquals("在开车：照以前重开", Rescue.REOPEN, d.rescue);
    }

    @Test
    public void aKeptSurroundStalledInTheDarkIsStillReopened() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        keptInDark();
        w.screenDark = true;
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        surround.progressAgeMs = CameraLiveness.STUCK_MS;
        Decision d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Rescue.REBUILD, d.rescue);
        startOnly(d);
        at(500);
        configured(surround, d.outputs);
        at(ChannelRules.STEP_MAX_MS);
        surround.progressAgeMs = CameraLiveness.STUCK_MS + ChannelRules.STEP_MAX_MS;
        d = round();
        assertEquals(Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals("环视不归这一道：重开", Rescue.REOPEN, d.rescue);
    }

    @Test
    public void noCameraOpensOrReopensWhileTheScreenIsUnknownButApplyAndFirstRebuildsGoOn() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        declarePreviews();
        streaming(surround, pvS);
        surround.declared.add(mirror);
        streaming(front, pvF);
        front.progressAgeMs = CameraLiveness.STUCK_MS;
        w.screenKnown = false;
        Decision d = round();
        assertEquals("改输出照做", Move.APPLY, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        perform(d);
        d = round();
        assertEquals("第一次重建会话照做", Move.RESCUE, d.move);
        assertEquals(Collections.singletonList(FRONT), d.keys);
        assertEquals(Rescue.REBUILD, d.rescue);
        startOnly(d);
        at(500);
        configured(front, d.outputs);
        at(ChannelRules.STEP_MAX_MS + CameraLiveness.RETRY_GAP_MS);
        front.progressAgeMs = CameraLiveness.STUCK_MS + ChannelRules.STEP_MAX_MS;
        d = round();
        assertWait(Why.SCREEN_UNKNOWN, REAR, d);
        assertEquals(Move.OPEN, d.pending);
        assertFalse("不写「先不开」", d.deferralKnown);
        assertEquals(0, count(Move.OPEN));
        assertEquals("不重开", 1, count(Move.RESCUE));

        w.screenKnown = true;
        d = round();
        assertEquals("知道了：照常开", Move.OPEN, d.move);
        assertEquals(Collections.singletonList(REAR), d.keys);
    }

    @Test
    public void theSurroundIsNotClosedFirstWhileTheScreenIsUnknown() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        w.screenKnown = false;
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
    }

    @Test
    public void theSurroundIsNotClosedFirstWhileHeld() {
        claim(Holder.PREVIEW);
        claim(Holder.MIRROR);
        streaming(surround, pvS, mirror);
        streaming(rear, pvR);
        streaming(front, pvF);
        surround.held = true;
        assertEquals(Move.IDLE, round().move);
        drop(Holder.PREVIEW);
        assertEquals(Move.IDLE, round().move);
        at(ChannelRules.HOLD_MS);
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals("座舱在环视旁边关", Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.HOLD_OVER, d.why);
        assertFalse("开着的环视不算在等它", ChannelRules.heldByClose(w, surround));
    }

    @Test
    public void whileDrivingTheDarkLeavesTheSurroundAsTodayAndDecidesWhenDrivingEnds() {
        Out side = new Out(Kind.SIDE, "side");
        claim(Holder.RECORDING);
        claim(Holder.SIDE_VIEW);
        w.recordPlan.add(SUR);
        streaming(surround, recS, side);
        w.sentry = 0;
        w.driving = true;
        assertEquals(Move.IDLE, round().move);
        w.screenDark = true;
        w.screenOn = false;
        assertEquals(Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.LIT, w.surroundInDark);
        assertNull(event(Event.Type.SURROUND_IN_DARK));
        assertFalse(ChannelRules.releasedByDark(w, surround));
        assertEquals(set(recS, side), ChannelRules.wantedOutputs(w, surround));
        assertEquals(EnumSet.of(Holder.RECORDING, Holder.SIDE_VIEW), ChannelRules.wantedBy(w, surround));
        assertFalse(ChannelRules.excludedFromPhoto(w, surround));
        assertTrue("座舱照旧放开", ChannelRules.releasedByDark(w, rear));
        w.androidOff = true;
        assertEquals("安卓熄屏也不放开环视", Move.IDLE, round().move);
        assertEquals(ChannelRules.SurroundInDark.LIT, w.surroundInDark);

        w.androidOff = false;
        w.driving = false;
        Decision d = round();
        assertEquals(Event.Cause.DARK_ONSET, event(Event.Type.SURROUND_IN_DARK).cause);
        assertEquals(ChannelRules.SurroundInDark.RELEASED, w.surroundInDark);
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SCREEN_OFF, d.why);
    }

    @Test
    public void aLaneStillWritingIsSealedBeforeItCloses() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        surround.writing = true;
        assertEquals(Move.IDLE, round().move);

        at(1_000);
        w.screenOn = false;
        Decision d = round();
        assertEquals("先收尾，不关", Move.SEAL, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals("带着关的原因（退出录像那一行照它写）", Why.SCREEN_OFF, d.why);
        perform(d);
        assertNull("收尾不算一步", w.step);
        assertEquals(T0 + 1_000, surround.sealAskedAt);
        assertEquals("相机不动", Device.OPEN, surround.device);

        at(1_300);
        d = round();
        assertWait(Why.SEALING, SUR, d);
        assertEquals(ChannelRules.SEAL_MAX_MS - 300, d.ms);

        at(1_500);
        surround.writing = false;
        d = round();
        assertEquals("封好了：照原样关", Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SCREEN_OFF, d.why);
        perform(d);
        round();
        assertEquals("关了，收尾的账清掉", 0, surround.sealAskedAt);
        assertNull(event(Event.Type.SEAL_CALLED_OFF));
    }

    @Test
    public void aSealThatTakesTooLongStopsHoldingTheClose() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        surround.writing = true;
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.SEAL, d.move);
        perform(d);
        at(ChannelRules.SEAL_MAX_MS - 1);
        assertWait(Why.SEALING, SUR, round());
        at(ChannelRules.SEAL_MAX_MS);
        d = round();
        assertEquals("满 5 秒：照常关", Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
    }

    @Test
    public void aLaneThatIsNotWritingClosesWithoutASeal() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(0, surround.sealAskedAt);
    }

    @Test
    public void aSealIsCalledOffWhenTheLaneIsWantedAgain() {
        claim(Holder.RECORDING);
        w.recordPlan.add(SUR);
        streaming(surround, recS);
        surround.writing = true;
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.SEAL, d.move);
        perform(d);

        at(400);
        surround.writing = false;
        w.screenOn = true;
        d = round();
        Event off = event(Event.Type.SEAL_CALLED_OFF);
        assertNotNull("不关了，报一次", off);
        assertEquals(Collections.singletonList(SUR), off.keys);
        assertEquals(400, off.ms);
        assertEquals(0, surround.sealAskedAt);
        assertEquals("相机不动", Move.IDLE, d.move);
        assertEquals(Device.OPEN, surround.device);
        assertEquals("只叫过一次收尾", 1, count(Move.SEAL));
        assertEquals(0, count(Move.CLOSE));
    }

    @Test
    public void theSurroundClosedFirstForTheCabinsIsSealedFirstToo() {
        claim(Holder.RECORDING);
        planAll();
        streaming(surround, recS);
        streaming(rear, recR);
        streaming(front, recF);
        surround.writing = true;
        rear.writing = true;
        front.writing = true;
        keptInDark();
        w.screenOn = false;
        Decision d = round();
        assertEquals(Move.SEAL, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        perform(d);

        at(500);
        surround.writing = false;
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Collections.singletonList(SUR), d.keys);
        assertEquals(Why.SURROUND_FIRST, d.why);
        perform(d);

        d = round();
        assertEquals("座舱：先收尾", Move.SEAL, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
        perform(d);
        at(900);
        rear.writing = false;
        assertWait(Why.SEALING, FRONT, round());
        at(1_000);
        front.writing = false;
        d = round();
        assertEquals(Move.CLOSE, d.move);
        assertEquals(Arrays.asList(REAR, FRONT), d.keys);
        assertEquals(Why.DARK_RELEASE, d.why);
    }

    private void at(long ms) {
        w.now = T0 + ms;
    }

    @Test
    public void withTheOneShotRuleOnlyTheFrontCabinIsRetiredWhenTheChannelGoesDark() {
        w.frontCabinOneShot = true;
        claim(Holder.PREVIEW);
        claim(Holder.PHOTO);
        claim(Holder.RECORDING);
        planAll();
        round();
        assertTrue("亮着：不去掉", retiredEvents().isEmpty());
        w.screenOn = false;
        round();
        assertEquals(Collections.singletonList(Collections.singletonList(FRONT)), retiredEvents());
        assertTrue(w.frontCabinRetired);
        round();
        assertTrue("只报一次", retiredEvents().isEmpty());

        w.screenOn = true;
        assertTrue(ChannelRules.wanted(w, surround));
        assertFalse("前座舱亮屏也不回来", ChannelRules.wanted(w, front));
        assertTrue("不拍前座舱", ChannelRules.excludedFromPhoto(w, front));
        front.declared.add(recF);
        front.declared.add(pvF);
        assertFalse("前座舱的录像输出不再留着", ChannelRules.keepsRecordOutput(w, front));
        assertTrue(ChannelRules.wantedOutputs(w, front).isEmpty());

        assertTrue("后座舱亮屏回来", ChannelRules.wanted(w, rear));
        assertTrue("后座舱接着录", ChannelRules.keepsRecordOutput(w, rear));
        assertFalse(ChannelRules.excludedFromPhoto(w, rear));
    }

    @Test
    public void theMirrorStillGetsTheRearCabinAfterTheFrontCabinIsRetired() {
        w.frontCabinOneShot = true;
        w.screenOn = false;
        round();
        assertTrue(w.frontCabinRetired);
        w.screenOn = true;
        w.mirrorCabin = true;
        claim(Holder.MIRROR);
        assertTrue(ChannelRules.wanted(w, rear));
        assertFalse(ChannelRules.wanted(w, front));
    }

    @Test
    public void withoutTheOneShotRuleTheCabinsComeBackWhenTheScreenTurnsOn() {
        claim(Holder.PREVIEW);
        w.screenOn = false;
        round();
        assertFalse(w.frontCabinRetired);
        assertTrue(retiredEvents().isEmpty());
        w.screenOn = true;
        assertTrue(ChannelRules.wanted(w, rear));
        assertTrue(ChannelRules.wanted(w, front));
    }

    @Test
    public void nothingIsRetiredWhenTheFrontCabinIsNotEnabled() {
        World noFront = new World(Arrays.asList(front, rear, surround),
                new LinkedHashSet<>(Arrays.asList(SUR, REAR)));
        noFront.frontCabinOneShot = true;
        noFront.holders.add(Holder.PREVIEW);
        noFront.screenOn = false;
        noFront.now = T0;
        assertTrue(ChannelRules.settle(noFront).stream()
                .noneMatch(e -> e.type == Event.Type.FRONT_CABIN_RETIRED));
        assertFalse(noFront.frontCabinRetired);
        noFront.screenOn = true;
        assertTrue(ChannelRules.wanted(noFront, rear));
    }

    private List<List<String>> retiredEvents() {
        List<List<String>> out = new ArrayList<>();
        for (Event event : events) {
            if (event.type == Event.Type.FRONT_CABIN_RETIRED) {
                out.add(event.keys);
            }
        }
        return out;
    }

    private void claim(Holder holder) {
        if (w.holders.add(holder)) {
            w.changed.add(holder);
        }
    }

    private void drop(Holder holder) {
        if (w.holders.remove(holder)) {
            w.changed.add(holder);
        }
    }

    private void planAll() {
        w.recordPlan.addAll(Arrays.asList(SUR, REAR, FRONT));
    }

    private void declarePreviews() {
        surround.declared.add(pvS);
        rear.declared.add(pvR);
        front.declared.add(pvF);
    }

    private static Set<Out> set(Out... outs) {
        return new LinkedHashSet<>(Arrays.asList(outs));
    }

    private Decision round() {
        ChannelRules.finish(w, ChannelRules.outcome(w));
        events = ChannelRules.settle(w);
        return ChannelRules.next(w);
    }

    private Decision run() {
        for (int i = 0; i < 30; i++) {
            Decision d = round();
            if (d.move == Move.IDLE || d.move == Move.WAIT) {
                return d;
            }
            perform(d);
        }
        fail("30 步还没停下来");
        return null;
    }

    private void perform(Decision d) {
        startOnly(d);
        if (d.move == Move.SEAL) {
            return;
        }
        for (String key : d.keys) {
            Lane lane = w.lane(key);
            if (d.move == Move.CLOSE) {
                closed(lane);
            } else if (d.half == ChannelRules.Half.CLOSE) {
                closed(lane);
                w.now = Math.max(w.now, w.step.startedAt + ChannelRules.REOPEN_GAP_MS);
                Decision open = round();
                assertEquals("关完、满 300 ms：同一步里下达开的那一半", ChannelRules.Half.OPEN, open.half);
                perform(open);
            } else if (d.move == Move.APPLY || d.rescue == Rescue.REBUILD) {
                configured(lane, d.outputs);
                frame(lane);
            } else {
                opened(lane, d.outputs);
                frame(lane);
            }
        }
    }

    private void startOnly(Decision d) {
        assertTrue("只有一步才照做：" + d, d.move != Move.IDLE && d.move != Move.WAIT);
        ChannelRules.begin(w, d);
        if (d.half != ChannelRules.Half.OPEN) {
            done.add(d);
        }
        if (d.move == Move.SEAL) {
            return;
        }
        for (String key : d.keys) {
            Lane lane = w.lane(key);
            lane.busySince = w.now;
            if (d.move == Move.OPEN || d.move == Move.RESCUE && d.rescue == Rescue.REOPEN
                    && d.half != ChannelRules.Half.CLOSE) {
                lane.device = Device.OPENING;
                lane.deviceSince = w.now;
                if (lane.outstandingSince == 0) {
                    lane.outstandingSince = w.now;
                }
            } else if (d.move == Move.CLOSE || d.half == ChannelRules.Half.CLOSE) {
                lane.device = Device.CLOSING;
                lane.deviceSince = w.now;
                if (lane.outstandingSince == 0) {
                    lane.outstandingSince = w.now;
                }
                lane.closingSince = lane.outstandingSince;
                lane.held = true;
            }
        }
    }

    private void failedToOpen(Lane lane, CameraTaken.Reason reason) {
        lane.busySince = 0;
        lane.outstandingSince = 0;
        lane.closingSince = 0;
        lane.held = false;
        ChannelRules.openFailed(w, lane, reason);
    }

    private void opened(Lane lane, Set<Out> outputs) {
        lane.device = Device.OPEN;
        lane.deviceSince = w.now;
        lane.outstandingSince = 0;
        lane.closingSince = 0;
        configured(lane, outputs);
    }

    private void configured(Lane lane, Set<Out> outputs) {
        lane.session.clear();
        lane.session.addAll(outputs);
        lane.dead.retainAll(outputs);
        lane.sessionSince = w.now;
        lane.firstFrameAt = 0;
        lane.progressAgeMs = 0;
        lane.busySince = 0;
    }

    private void frame(Lane lane) {
        if (lane.firstFrameAt == 0) {
            lane.firstFrameAt = w.now;
        }
        lane.progressAgeMs = 0;
    }

    private void closed(Lane lane) {
        lane.device = Device.CLOSED;
        lane.deviceSince = w.now;
        lane.busySince = 0;
        lane.closingSince = 0;
        lane.outstandingSince = 0;
        lane.held = false;
        lane.session.clear();
        lane.dead.clear();
        lane.sessionSince = 0;
        lane.firstFrameAt = 0;
        lane.progressAgeMs = 0;
    }

    private void streaming(Lane lane, Out... outs) {
        lane.device = Device.OPEN;
        lane.deviceSince = w.now - 60_000;
        lane.session.clear();
        lane.session.addAll(Arrays.asList(outs));
        for (Out out : outs) {
            if (out.kind != Kind.SINK) {
                lane.declared.add(out);
            }
        }
        lane.sessionSince = w.now - 60_000;
        lane.firstFrameAt = w.now - 59_000;
        lane.progressAgeMs = 0;
        lane.serviceFree = Boolean.FALSE;
        lane.serviceWordOurs = true;
        lane.serviceWordAt = w.now - 60_000;
    }

    private void streamingAll() {
        streaming(surround, pvS);
        streaming(rear, pvR);
        streaming(front, pvF);
    }

    private void serviceSays(Lane lane, boolean free, boolean ours) {
        lane.serviceFree = free;
        lane.serviceWordOurs = ours;
        lane.serviceWordAt = w.now;
        lane.absent = false;
        if (!ours) {
            w.lastOthersChangeAt = w.now;
        }
    }

    private void stopLadder(Lane lane) {
        lane.ladder.released();
        long t = 0;
        while (!lane.ladder.stopped()) {
            CameraLiveness.step(lane.ladder, true, Long.MAX_VALUE, t);
            t += CameraLiveness.COOL_OFF_MS;
            assertTrue("梯子该停手了", t < 100 * CameraLiveness.COOL_OFF_MS);
        }
        lane.stoppedAt = w.now;
    }

    private void assertWait(Why why, String key, Decision d) {
        assertEquals(d.toString(), Move.WAIT, d.move);
        assertEquals(d.toString(), why, d.why);
        assertEquals(d.toString(), key, d.key());
    }

    private int count(Move move) {
        int n = 0;
        for (Decision d : done) {
            if (d.move == move) {
                n++;
            }
        }
        return n;
    }

    private int count(Move move, Lane lane) {
        int n = 0;
        for (Decision d : done) {
            if (d.move == move && d.keys.contains(lane.key)) {
                n++;
            }
        }
        return n;
    }

    private Event event(Event.Type type) {
        for (Event e : events) {
            if (e.type == type) {
                return e;
            }
        }
        return null;
    }

    private List<Event> all(Event.Type type) {
        List<Event> out = new ArrayList<>();
        for (Event e : events) {
            if (e.type == type) {
                out.add(e);
            }
        }
        return out;
    }
}
