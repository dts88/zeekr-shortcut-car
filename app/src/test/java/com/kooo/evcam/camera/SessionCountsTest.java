/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SessionCountsTest {

    private static final long CONFIGURED = 1_000_000L;

    @Test
    public void nothingConfiguredYetIsNotConfigured() {
        SessionCounts counts = new SessionCounts();
        assertEquals(SessionCounts.Kind.NOT_CONFIGURED, counts.snapshot().kind());
        assertEquals(SessionCounts.Kind.NOT_CONFIGURED, SessionCounts.NONE.kind());
    }

    @Test
    public void noStartNoResultAndOneLateFailureIsTheHalHolding() {
        SessionCounts counts = new SessionCounts();
        counts.reset(CONFIGURED);
        counts.repeating(CONFIGURED + 10);
        assertEquals(SessionCounts.Kind.HAL_HOLDING, counts.snapshot().kind());
        counts.failed(CONFIGURED + 8_000, 0, 3);
        SessionCounts.Snapshot s = counts.snapshot();
        assertEquals(SessionCounts.Kind.HAL_HOLDING, s.kind());
        assertEquals(CONFIGURED, s.configuredAt);
        assertEquals(CONFIGURED + 10, s.repeatingAt);
        assertEquals(1, s.failures);
        assertEquals(CONFIGURED + 8_000, s.firstFailAt);
        assertEquals(0, s.firstFailReason);
        assertEquals(3, s.firstFailFrame);
    }

    @Test
    public void lostBuffersMeanOurOutputsCannotKeepUpEvenWhenCapturesStarted() {
        SessionCounts counts = new SessionCounts();
        counts.reset(CONFIGURED);
        counts.started();
        counts.failed(CONFIGURED + 1_000, 1, 1);
        counts.failed(CONFIGURED + 2_000, 1, 2);
        counts.lost("record");
        counts.lost("record");
        counts.lost("main-preview");
        SessionCounts.Snapshot s = counts.snapshot();
        assertEquals(SessionCounts.Kind.STARVING, s.kind());
        assertEquals(3, s.lostTotal());
        assertEquals(Long.valueOf(2), s.lost.get("record"));
        assertEquals("第一次失败的那一下留着", CONFIGURED + 1_000, s.firstFailAt);
        assertEquals(1, s.firstFailReason);
        assertEquals(1, s.firstFailFrame);
    }

    @Test
    public void startsWithoutResultsAreALateStartAndResultsMeanFramed() {
        SessionCounts counts = new SessionCounts();
        counts.reset(CONFIGURED);
        counts.started();
        assertEquals(SessionCounts.Kind.LATE_START, counts.snapshot().kind());
        counts.completed();
        assertEquals(SessionCounts.Kind.FRAMED, counts.snapshot().kind());
    }

    @Test
    public void repeatedFailuresWithoutStartsOrLostBuffersAreTheHalFailing() {
        SessionCounts counts = new SessionCounts();
        counts.reset(CONFIGURED);
        counts.failed(CONFIGURED + 500, 0, 1);
        counts.failed(CONFIGURED + 1_500, 0, 2);
        assertEquals(SessionCounts.Kind.HAL_FAILING, counts.snapshot().kind());
    }

    @Test
    public void lostBuffersBeforeAnyStartAreTheHalFailingNotOurOutputs() {
        SessionCounts counts = new SessionCounts();
        counts.reset(CONFIGURED);
        counts.failed(CONFIGURED + 1_000, 0, 0);
        counts.lost("main-preview");
        assertEquals("一次失败、丢了缓冲、没开始", SessionCounts.Kind.HAL_FAILING, counts.snapshot().kind());
        counts.failed(CONFIGURED + 2_000, 0, 1);
        assertEquals(SessionCounts.Kind.HAL_FAILING, counts.snapshot().kind());
        counts.started();
        assertEquals("开始过以后丢缓冲才算我们接不住", SessionCounts.Kind.STARVING, counts.snapshot().kind());
    }

    @Test
    public void classifyIsOneRuleInOrder() {
        assertEquals(SessionCounts.Kind.NOT_CONFIGURED, SessionCounts.classify(false, 3, 5, 2, 1));
        assertEquals(SessionCounts.Kind.FRAMED, SessionCounts.classify(true, 0, 1, 9, 9));
        assertEquals(SessionCounts.Kind.STARVING, SessionCounts.classify(true, 1, 0, 0, 1));
        assertEquals(SessionCounts.Kind.LATE_START, SessionCounts.classify(true, 1, 0, 3, 0));
        assertEquals(SessionCounts.Kind.HAL_HOLDING, SessionCounts.classify(true, 0, 0, 0, 0));
        assertEquals(SessionCounts.Kind.HAL_HOLDING, SessionCounts.classify(true, 0, 0, 1, 0));
        assertEquals(SessionCounts.Kind.HAL_FAILING, SessionCounts.classify(true, 0, 0, 2, 0));
        assertEquals(SessionCounts.Kind.HAL_FAILING, SessionCounts.classify(true, 0, 0, 0, 1));
    }

    @Test
    public void aNewSessionStartsOverAndANewDeviceForgetsTheOldOne() {
        SessionCounts counts = new SessionCounts();
        counts.reset(CONFIGURED);
        counts.repeating(CONFIGURED + 5);
        counts.repeating(CONFIGURED + 900);
        counts.completed();
        assertEquals(CONFIGURED + 5, counts.snapshot().repeatingAt);
        counts.reset(CONFIGURED + 10_000);
        SessionCounts.Snapshot s = counts.snapshot();
        assertEquals(0, s.results);
        assertEquals(0, s.repeatingAt);
        assertEquals(SessionCounts.Kind.HAL_HOLDING, s.kind());
        counts.clear();
        assertEquals(SessionCounts.Kind.NOT_CONFIGURED, counts.snapshot().kind());
    }
}
