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
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public class SharedSegmentNameTest {

    private static final long T0 = 5_000_000L;
    private static final long WALL0 = 1_791_700_000_000L;

    private static String format(long wallMs) {
        return SharedSegmentName.fileTime().format(new Date(wallMs));
    }

    private static SharedSegmentName.Name at(SharedSegmentName names, long afterMs) {
        return names.next(T0 + afterMs, WALL0 + afterMs);
    }

    @Test
    public void namesUseTheDigitsZeroToNineInEveryLanguage() throws Exception {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            String local = new SimpleDateFormat(SharedSegmentName.PATTERN, Locale.getDefault()).format(new Date(WALL0));
            assertFalse("前提：这个语言默认不写 0–9，不然这一条测不出东西：" + local, local.matches("[0-9]{8}_[0-9]{6}"));

            String text = new SharedSegmentName().next(T0, WALL0).text;
            assertTrue(text, text.matches("[0-9]{8}_[0-9]{6}"));
            assertEquals("读回来是同一刻（到秒）", WALL0 / 1000 * 1000, SharedSegmentName.parseTime(text).getTime());

            assertEquals(text, SharedSegmentName.asciiDigits(local));
            assertEquals(WALL0 / 1000 * 1000, SharedSegmentName.parseTime(local).getTime());
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    public void beforeAnySwitchTheSegmentIsZero() {
        assertEquals(0, new SharedSegmentName().count());
    }

    @Test
    public void theFirstLaneToSwitchMintsANameFromTheWallClock() {
        SharedSegmentName names = new SharedSegmentName();
        SharedSegmentName.Name first = at(names, 0);
        assertTrue(first.fresh);
        assertEquals(format(WALL0), first.text);
        assertEquals(1, first.count);
        assertEquals(1, names.count());
    }

    @Test
    public void lanesSwitchingWithinTenSecondsShareTheName() {
        SharedSegmentName names = new SharedSegmentName();
        String first = at(names, 0).text;
        SharedSegmentName.Name second = at(names, 1_200);
        SharedSegmentName.Name last = at(names, SharedSegmentName.SHARE_MS - 1);
        assertEquals(first, second.text);
        assertEquals(first, last.text);
        assertFalse(second.fresh);
        assertFalse(last.fresh);
        assertEquals(1, last.count);
        assertEquals(1, names.count());
    }

    @Test
    public void tenSecondsLaterItIsANewName() {
        SharedSegmentName names = new SharedSegmentName();
        String first = at(names, 0).text;
        SharedSegmentName.Name next = at(names, SharedSegmentName.SHARE_MS);
        assertTrue(next.fresh);
        assertNotEquals(first, next.text);
        assertEquals(format(WALL0 + SharedSegmentName.SHARE_MS), next.text);
        assertEquals(2, next.count);
    }

    @Test
    public void theWindowStartsAtTheMintAndDoesNotSlide() {
        SharedSegmentName names = new SharedSegmentName();
        at(names, 0);
        assertFalse(at(names, 6_000).fresh);
        assertTrue("从 0 秒那个名字算已经过了 10 秒", at(names, 12_000).fresh);
        assertEquals(2, names.count());
    }

    @Test
    public void theCountOnlyGrowsOnNewNames() {
        SharedSegmentName names = new SharedSegmentName();
        int fresh = 0;
        for (int segment = 0; segment < 3; segment++) {
            long start = segment * 60_000L;
            for (long lag : new long[] {0L, 800L, 2_500L}) {
                if (at(names, start + lag).fresh) {
                    fresh++;
                }
            }
            assertEquals("第 " + (segment + 1) + " 次分段", segment + 1, names.count());
        }
        assertEquals(3, fresh);
    }

    @Test
    public void aNewRecordingIntentStartsFromZero() {
        SharedSegmentName names = new SharedSegmentName();
        at(names, 0);
        at(names, 60_000);
        assertEquals(2, names.count());

        names.reset();
        assertEquals(0, names.count());
        SharedSegmentName.Name first = at(names, 62_000);
        assertTrue("上一次的名字才出了 2 秒，也不沿用", first.fresh);
        assertEquals(format(WALL0 + 62_000), first.text);
        assertEquals(1, first.count);
    }

    @Test
    public void aWallClockJumpNeitherSplitsNorStretchesASegment() {
        SharedSegmentName names = new SharedSegmentName();
        String first = names.next(T0, WALL0).text;

        SharedSegmentName.Name afterJump = names.next(T0 + 500, WALL0 + 20_500);
        assertFalse(afterJump.fresh);
        assertEquals(first, afterJump.text);

        long back = WALL0 - 3_600_000L;
        SharedSegmentName.Name later = names.next(T0 + SharedSegmentName.SHARE_MS, back);
        assertTrue(later.fresh);
        assertEquals(format(back), later.text);
        assertEquals(2, names.count());
    }

    @Test
    public void lanesAskingAtOnceGetOneName() throws InterruptedException {
        final SharedSegmentName names = new SharedSegmentName();
        final int threads = 3;
        final CountDownLatch go = new CountDownLatch(1);
        final AtomicInteger fresh = new AtomicInteger();
        final String[] got = new String[threads];
        Thread[] all = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            final int lane = i;
            all[i] = new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                SharedSegmentName.Name name = names.next(T0, WALL0);
                got[lane] = name.text;
                if (name.fresh) {
                    fresh.incrementAndGet();
                }
            });
            all[i].start();
        }
        go.countDown();
        for (Thread t : all) {
            t.join(5_000L);
        }
        assertEquals(1, fresh.get());
        assertEquals(1, names.count());
        for (String text : got) {
            assertEquals(format(WALL0), text);
        }
    }
}
