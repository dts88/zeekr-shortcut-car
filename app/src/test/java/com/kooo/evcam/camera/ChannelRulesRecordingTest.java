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

import com.kooo.evcam.camera.ChannelRules.PipelineReport;
import com.kooo.evcam.camera.ChannelRules.RecordPhase;
import com.kooo.evcam.camera.ChannelRules.RecordStop;
import com.kooo.evcam.camera.ChannelRules.ReportStep;

import org.junit.Test;

public class ChannelRulesRecordingTest {

    @Test
    public void preparingAndRecordingCountAsRecording() {
        assertTrue(RecordPhase.PREPARING.recording());
        assertTrue(RecordPhase.RECORDING.recording());
        assertFalse(RecordPhase.STOPPING.recording());
        assertFalse(RecordPhase.IDLE.recording());
    }

    @Test
    public void aLaneJoiningIsJustNoted() {
        assertEquals(ReportStep.NOTE, ChannelRules.onPipelineReport(RecordPhase.PREPARING, PipelineReport.STARTED));
        assertEquals(ReportStep.NOTE, ChannelRules.onPipelineReport(RecordPhase.RECORDING, PipelineReport.STARTED));
    }

    @Test
    public void aStartThatFailsEverywhereEndsTheAttemptAsStartFailed() {
        assertEquals(ReportStep.END, ChannelRules.onPipelineReport(RecordPhase.PREPARING, PipelineReport.START_FAILED));
        RecordStop why = ChannelRules.endReason(RecordPhase.PREPARING, PipelineReport.START_FAILED);
        assertEquals(RecordStop.START_FAILED, why);
        assertTrue(ChannelRules.resumesAfter(why));
    }

    @Test
    public void aRebuildThatFailsLaterStopsAsUnknown() {
        assertEquals(ReportStep.END, ChannelRules.onPipelineReport(RecordPhase.RECORDING, PipelineReport.START_FAILED));
        assertEquals(RecordStop.UNKNOWN, ChannelRules.endReason(RecordPhase.RECORDING, PipelineReport.START_FAILED));
    }

    @Test
    public void aPipelineThatStopsByItselfEndsTheAttempt() {
        assertEquals(ReportStep.END, ChannelRules.onPipelineReport(RecordPhase.PREPARING, PipelineReport.STOPPED));
        assertEquals(ReportStep.END, ChannelRules.onPipelineReport(RecordPhase.RECORDING, PipelineReport.STOPPED));
        RecordStop why = ChannelRules.endReason(RecordPhase.RECORDING, PipelineReport.STOPPED);
        assertEquals(RecordStop.UNKNOWN, why);
        assertTrue(ChannelRules.resumesAfter(why));
    }

    @Test
    public void theCleanupReportSettlesTheStop() {
        assertEquals(ReportStep.SETTLED, ChannelRules.onPipelineReport(RecordPhase.STOPPING, PipelineReport.STOPPED));
    }

    @Test
    public void reportsFromAnEndedAttemptAreIgnored() {
        assertEquals(ReportStep.IGNORE, ChannelRules.onPipelineReport(RecordPhase.STOPPING, PipelineReport.STARTED));
        assertEquals(ReportStep.IGNORE, ChannelRules.onPipelineReport(RecordPhase.STOPPING, PipelineReport.START_FAILED));
        assertEquals(ReportStep.IGNORE, ChannelRules.onPipelineReport(RecordPhase.IDLE, PipelineReport.STARTED));
        assertEquals(ReportStep.IGNORE, ChannelRules.onPipelineReport(RecordPhase.IDLE, PipelineReport.START_FAILED));
        assertEquals("重复的收拾完了", ReportStep.IGNORE, ChannelRules.onPipelineReport(RecordPhase.IDLE, PipelineReport.STOPPED));
    }

    @Test
    public void theCameraStopBudgetLeavesHalfOfTheDeadline() {
        assertTrue(CodecVideoRecorder.STOP_BUDGET_MS > 0);
        assertTrue(CodecVideoRecorder.STOP_GRACE_MS > 0);
        assertTrue((CodecVideoRecorder.STOP_BUDGET_MS + CodecVideoRecorder.STOP_GRACE_MS) * 2
                <= ChannelRules.STOP_DEADLINE_MS);
    }

    @Test
    public void onlyTheStorageSideStopsResume() {
        java.util.Set<RecordStop> resuming = java.util.EnumSet.of(RecordStop.NO_DATA, RecordStop.WRITE_STALLED,
                RecordStop.START_FAILED, RecordStop.UNKNOWN);
        for (RecordStop why : RecordStop.values()) {
            assertEquals(why.name(), resuming.contains(why), ChannelRules.resumesAfter(why));
        }
    }

    @Test
    public void theResumeBudgetRunsOutAfterThreeTries() {
        for (int tried = 0; tried < ChannelRules.RESUME_TRIES; tried++) {
            assertTrue("第 " + (tried + 1) + " 次还该让试", ChannelRules.resumeAllowed(tried));
        }
        assertFalse("三次都没成，不再试", ChannelRules.resumeAllowed(ChannelRules.RESUME_TRIES));
        assertEquals(60_000L, ChannelRules.RESUME_COUNTS_MS);
    }

    @Test
    public void aStartWaitingForTheDiskChecksEveryTwoSecondsForTwoMinutes() {
        assertEquals("没在等盘：照旧", ChannelRules.START_RETRY_MS, ChannelRules.nextStartCheckMs(0, 1_000L));
        assertFalse(ChannelRules.inFastDiskWait(0, 1_000L));

        long since = 8_002_505L;
        assertEquals(ChannelRules.DISK_FAST_EVERY_MS, ChannelRules.nextStartCheckMs(since, since));
        assertTrue("2 秒后又拒：不再说", ChannelRules.inFastDiskWait(since, since + 2_000L));
        assertEquals(ChannelRules.DISK_FAST_EVERY_MS,
                ChannelRules.nextStartCheckMs(since, since + ChannelRules.DISK_FAST_FOR_MS - 1));
        assertFalse("2 分钟过了：照旧每次都说", ChannelRules.inFastDiskWait(since, since + ChannelRules.DISK_FAST_FOR_MS));
        assertEquals("之后照旧 30 秒", ChannelRules.START_RETRY_MS,
                ChannelRules.nextStartCheckMs(since, since + ChannelRules.DISK_FAST_FOR_MS));
    }

    @Test
    public void autoStartIsLookedAtOnceWhenTheAppStartsWithTheScreenLit() {
        assertTrue(ChannelRules.autoStartMoment(false, true, false));
        assertFalse("这一趟看过、人开过或停过：不再看", ChannelRules.autoStartMoment(true, true, false));
    }

    @Test
    public void theScreenComingOnIsNotAStart() {
        assertFalse(ChannelRules.autoStartMoment(false, false, false));
    }

    @Test
    public void theForegroundServiceStaysForBootRecordingOrAWantedRecording() {
        assertTrue("开机自启动开着", ChannelRules.foregroundServiceNeeded(false, true, false, false, false, false));
        assertTrue("在录", ChannelRules.foregroundServiceNeeded(false, false, true, false, false, false));
        assertTrue("这一趟要录：接回时相机从后台开", ChannelRules.foregroundServiceNeeded(false, false, false, true, false, false));
        assertFalse("都不是", ChannelRules.foregroundServiceNeeded(false, false, false, false, false, false));
        assertFalse("退出了", ChannelRules.foregroundServiceNeeded(true, true, true, true, false, false));
    }

    @Test
    public void theForegroundServiceStopsWhileParkedUnlessItRecords() {
        assertFalse("开机自启动开着、停车着：停", ChannelRules.foregroundServiceNeeded(false, true, false, false, true, false));
        assertFalse("没立着「这一趟要录」：哨兵开了也没有要接的", ChannelRules.foregroundServiceNeeded(false, true, false, false, true, true));
        assertTrue("在录：留", ChannelRules.foregroundServiceNeeded(false, true, true, true, true, false));
        assertTrue("这一趟要录、哨兵变成开还接得上：留", ChannelRules.foregroundServiceNeeded(false, false, false, true, true, true));
        assertFalse("这一趟要录、接不上了：停，人回来再接", ChannelRules.foregroundServiceNeeded(false, true, false, true, true, false));
        assertFalse("退出了", ChannelRules.foregroundServiceNeeded(true, true, true, true, true, true));
        assertFalse("开机自启动关着、没立着「这一趟要录」：哨兵开了也没有要接的",
                ChannelRules.foregroundServiceNeeded(false, false, false, false, true, true));
    }

    @Test
    public void theSentryFactOnlyMattersWhileParked() {
        assertTrue(ChannelRules.foregroundServiceNeeded(false, true, false, false, false, true));
        assertTrue(ChannelRules.foregroundServiceNeeded(false, false, false, true, false, false));
        assertFalse(ChannelRules.foregroundServiceNeeded(false, false, false, false, false, true));
    }

    @Test
    public void aSentryRiseCanStartOnlyUntilTheHeadUnitHasSlept() {
        assertTrue(ChannelRules.sentryCanStartWhileParked(true, true, false));
        assertFalse("车机睡过：前台服务不为它留着", ChannelRules.sentryCanStartWhileParked(true, true, true));
        assertFalse("熄屏持续录制关着", ChannelRules.sentryCanStartWhileParked(false, true, false));
        assertFalse("计划里没有环视", ChannelRules.sentryCanStartWhileParked(true, false, false));
    }

    @Test
    public void aStartInTheDarkWaitsForTheScreen() {
        assertFalse(ChannelRules.autoStartMoment(false, true, true));
    }

    @Test
    public void aStartInTheDarkIsOwedUntilTheScreenIsLit() {
        boolean owed = ChannelRules.startLookOwed(false, true, true);
        assertTrue("黑着时启动：欠着", owed);
        assertTrue("还黑着再看一眼（不是启动）：还欠着", ChannelRules.startLookOwed(false, owed, true));
        assertTrue("亮屏那一眼不是启动，欠着的补上", ChannelRules.autoStartMoment(false, owed, false));
        assertFalse("亮了、看过了：不欠了", ChannelRules.startLookOwed(false, owed, false));

        assertFalse("亮着时启动：当场看，不欠", ChannelRules.startLookOwed(false, true, false));
        assertFalse("不是启动、也没欠着：不欠", ChannelRules.startLookOwed(false, false, true));
        assertFalse("这一趟看过、人开过或停过：不欠", ChannelRules.startLookOwed(true, true, true));
        assertFalse("欠着的时候人停过：不补", ChannelRules.autoStartMoment(true, true, false));
    }

    @Test
    public void darkFpsOnlyWhileTheSurroundIsKeptInTheDark() {
        assertEquals(3, ChannelRules.darkFps(ChannelRules.SurroundInDark.KEPT, 3));
        assertEquals(10, ChannelRules.darkFps(ChannelRules.SurroundInDark.KEPT, 10));
        assertEquals("跟随视频流配置", 0, ChannelRules.darkFps(ChannelRules.SurroundInDark.KEPT, 0));
        assertEquals("亮着、黑了不到 30 秒、在开车", 0, ChannelRules.darkFps(ChannelRules.SurroundInDark.LIT, 3));
        assertEquals("放开了（录像也停）", 0, ChannelRules.darkFps(ChannelRules.SurroundInDark.RELEASED, 3));
    }

    @Test
    public void darkFpsGoesDownAtTheNextSegmentAndBackUpAtOnce() {
        assertEquals(ChannelRules.FpsChange.NONE, ChannelRules.darkFpsChange(0, 0));
        assertEquals(ChannelRules.FpsChange.NONE, ChannelRules.darkFpsChange(3, 3));
        assertEquals(ChannelRules.FpsChange.NEXT_SEGMENT, ChannelRules.darkFpsChange(0, 3));
        assertEquals(ChannelRules.FpsChange.NEXT_SEGMENT, ChannelRules.darkFpsChange(0, 10));
        assertEquals(ChannelRules.FpsChange.NEXT_SEGMENT, ChannelRules.darkFpsChange(10, 3));
        assertEquals(ChannelRules.FpsChange.CUT_NOW, ChannelRules.darkFpsChange(3, 0));
        assertEquals(ChannelRules.FpsChange.CUT_NOW, ChannelRules.darkFpsChange(10, 0));
        assertEquals(ChannelRules.FpsChange.CUT_NOW, ChannelRules.darkFpsChange(3, 10));
    }
}
