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

import com.kooo.evcam.camera.ChannelRules.DarkOutlook;
import com.kooo.evcam.camera.ChannelRules.DarkStart;
import com.kooo.evcam.camera.ChannelRules.Event.Cause;
import com.kooo.evcam.camera.ChannelRules.RecordInDark;
import com.kooo.evcam.camera.ChannelRules.RecordStep;

import org.junit.Test;

public class RecordInDarkTest {

    private static final boolean[] BOTH = {false, true};
    private static final Integer[] ANY_SENTRY = {0, 1, 2, null};
    private static final Cause[] ANY_CAUSE = {Cause.DARK_ONSET, Cause.SENTRY_ON, Cause.SENTRY_OFF, Cause.ANDROID_OFF, null};

    @Test
    public void nothingStopsUntilTheChannelCountsTheScreenDark() {
        for (boolean sleeps : BOTH) {
            for (boolean keep : BOTH) {
                for (boolean surround : BOTH) {
                    for (boolean driving : BOTH) {
                        for (boolean kept : BOTH) {
                            assertEquals(RecordInDark.LIT,
                                    ChannelRules.recordInDark(false, sleeps, keep, surround, driving, kept));
                        }
                    }
                }
            }
        }
    }

    @Test
    public void theHeadUnitSleepingStopsWhateverElse() {
        for (boolean keep : BOTH) {
            for (boolean surround : BOTH) {
                for (boolean kept : BOTH) {
                    assertEquals(RecordInDark.SLEEPS, ChannelRules.recordInDark(true, true, keep, surround, false, kept));
                }
            }
        }
    }

    @Test
    public void keepRecordingOffStopsAtThirtySecondsEvenWhileDriving() {
        for (boolean surround : BOTH) {
            for (boolean driving : BOTH) {
                for (boolean kept : BOTH) {
                    assertEquals(RecordInDark.SETTING_OFF,
                            ChannelRules.recordInDark(true, false, false, surround, driving, kept));
                }
            }
        }
    }

    @Test
    public void aPlanWithoutTheSurroundStopsAtThirtySeconds() {
        for (boolean driving : BOTH) {
            for (boolean kept : BOTH) {
                assertEquals(RecordInDark.NO_SURROUND, ChannelRules.recordInDark(true, false, true, false, driving, kept));
            }
        }
    }

    @Test
    public void drivingOrAKeptSurroundKeepsRecordingTheSurround() {
        assertEquals(RecordInDark.KEEP, ChannelRules.recordInDark(true, false, true, true, true, false));
        assertEquals(RecordInDark.KEEP, ChannelRules.recordInDark(true, false, true, true, false, true));
        assertEquals(RecordInDark.KEEP, ChannelRules.recordInDark(true, false, true, true, true, true));
        assertEquals(RecordInDark.RELEASED, ChannelRules.recordInDark(true, false, true, true, false, false));
    }

    @Test
    public void everythingButLitAndKeepStops() {
        for (RecordInDark verdict : RecordInDark.values()) {
            assertEquals(verdict.name(), verdict != RecordInDark.LIT && verdict != RecordInDark.KEEP, verdict.stops());
        }
    }

    @Test
    public void aStopResumesOnLitWhenKeepRecordingOrAutoRecordIsOn() {
        assertTrue(ChannelRules.resumesOnLit(true, false));
        assertTrue(ChannelRules.resumesOnLit(false, true));
        assertTrue(ChannelRules.resumesOnLit(true, true));
        assertFalse(ChannelRules.resumesOnLit(false, false));
    }

    @Test
    public void theHeadUnitSleepsWhenAndroidIsOffAndTheCarIsParked() {
        assertTrue(ChannelRules.headUnitSleeps(true, false));
        assertFalse("在开车", ChannelRules.headUnitSleeps(true, true));
        assertFalse("安卓还亮着：车机醒着", ChannelRules.headUnitSleeps(false, false));
        assertFalse(ChannelRules.headUnitSleeps(false, true));
    }

    @Test
    public void drivingMeansAKnownGearOtherThanParkOrElseAMovingSpeed() {
        assertFalse(ChannelRules.driving("P", 0f));
        assertFalse("P 挡、车速读成别的也不算", ChannelRules.driving("P", 30f));
        assertTrue("D 挡等红灯", ChannelRules.driving("D", 0f));
        assertTrue(ChannelRules.driving("R", null));
        assertTrue("挡位读不到，在走", ChannelRules.driving(null, 12f));
        assertFalse(ChannelRules.driving(null, 0f));
        assertFalse("都读不到", ChannelRules.driving(null, null));
    }

    @Test
    public void beforeTheChannelCountsTheScreenDarkTheStartRuleIsTheSettings() {
        for (boolean bySentryRise : BOTH) {
            for (boolean usable : BOTH) {
                for (boolean kept : BOTH) {
                    assertEquals(DarkStart.SLEEPS,
                            ChannelRules.startsInDark(false, true, true, true, false, kept, bySentryRise, usable));
                    assertEquals(DarkStart.NO_SURROUND,
                            ChannelRules.startsInDark(false, false, true, false, false, kept, bySentryRise, usable));
                    assertEquals(DarkStart.SETTING_OFF,
                            ChannelRules.startsInDark(false, false, false, true, false, kept, bySentryRise, usable));
                    assertEquals(DarkStart.STARTS,
                            ChannelRules.startsInDark(false, false, true, true, false, kept, bySentryRise, usable));
                    assertEquals("在开车：照亮着算", DarkStart.STARTS,
                            ChannelRules.startsInDark(true, false, true, true, true, kept, bySentryRise, usable));
                }
            }
        }
    }

    @Test
    public void afterThirtySecondsOnlyASentryRiseWithAUsableCameraStarts() {
        for (boolean bySentryRise : BOTH) {
            for (boolean usable : BOTH) {
                assertEquals(DarkStart.RELEASED,
                        ChannelRules.startsInDark(true, false, true, true, false, false, bySentryRise, usable));
            }
        }
        assertEquals(DarkStart.NO_SENTRY_RISE, ChannelRules.startsInDark(true, false, true, true, false, true, false, true));
        assertEquals(DarkStart.STARTS, ChannelRules.startsInDark(true, false, true, true, false, true, true, true));
        assertEquals(DarkStart.CAMERA_UNUSABLE,
                ChannelRules.startsInDark(true, false, true, true, false, true, true, false));
    }

    @Test
    public void theRecordingSideStopsOnAStopAndStartsOnlyOnASentryRise() {
        for (RecordInDark verdict : RecordInDark.values()) {
            for (Cause cause : ANY_CAUSE) {
                for (boolean busy : BOTH) {
                    assertEquals("亮着", RecordStep.NOTHING, ChannelRules.onRecordVerdict(verdict, cause, false, busy));
                }
                assertEquals(verdict + " " + cause, verdict.stops() ? RecordStep.STOP : RecordStep.NOTHING,
                        ChannelRules.onRecordVerdict(verdict, cause, true, true));
                assertEquals(verdict + " " + cause,
                        verdict == RecordInDark.KEEP && cause == Cause.SENTRY_ON ? RecordStep.START : RecordStep.NOTHING,
                        ChannelRules.onRecordVerdict(verdict, cause, true, false));
            }
        }
    }

    @Test
    public void theRecordButtonTextFollowsTheSameRules() {
        for (Integer sentry : ANY_SENTRY) {
            boolean on = sentry != null && sentry != 0;
            for (boolean auto : BOTH) {
                assertEquals(on ? DarkOutlook.CONTINUE : DarkOutlook.PAUSE,
                        ChannelRules.darkOutlook(true, true, false, sentry, auto));
                assertEquals("在开车", DarkOutlook.CONTINUE, ChannelRules.darkOutlook(true, true, true, sentry, auto));
                assertEquals("计划里没有环视", DarkOutlook.PAUSE, ChannelRules.darkOutlook(true, false, false, sentry, auto));
                assertEquals("熄屏持续录制关着", auto ? DarkOutlook.PAUSE : DarkOutlook.STOP,
                        ChannelRules.darkOutlook(false, true, true, sentry, auto));
            }
        }
    }

    @Test
    public void theSentryKeyShowsOnlyWhenSentryIsTheOneThingMissing() {
        for (boolean auto : BOTH) {
            assertTrue(ChannelRules.onlySentryMissing(true, true, false, 0, auto));
            assertFalse("哨兵模式开着", ChannelRules.onlySentryMissing(true, true, false, 1, auto));
            assertFalse("布防", ChannelRules.onlySentryMissing(true, true, false, 2, auto));
            assertFalse("读不到：也写不了", ChannelRules.onlySentryMissing(true, true, false, null, auto));
            assertFalse("在开车：熄屏本来就接着录", ChannelRules.onlySentryMissing(true, true, true, 0, auto));
            assertFalse("计划里没有环视：开了也不录", ChannelRules.onlySentryMissing(true, false, false, 0, auto));
            assertFalse("熄屏持续录制关着：开了也不录", ChannelRules.onlySentryMissing(false, true, false, 0, auto));
            for (boolean keep : BOTH) {
                for (boolean surround : BOTH) {
                    for (boolean driving : BOTH) {
                        if (!ChannelRules.onlySentryMissing(keep, surround, driving, 0, auto)) {
                            continue;
                        }
                        assertFalse(ChannelRules.darkOutlook(keep, surround, driving, 0, auto) == DarkOutlook.CONTINUE);
                        assertEquals(DarkOutlook.CONTINUE, ChannelRules.darkOutlook(keep, surround, driving, 1, auto));
                        assertEquals(DarkOutlook.CONTINUE, ChannelRules.darkOutlook(keep, surround, driving, 2, auto));
                    }
                }
            }
        }
    }
}
