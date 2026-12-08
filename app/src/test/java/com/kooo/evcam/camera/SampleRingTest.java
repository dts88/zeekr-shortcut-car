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
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SampleRingTest {

    private static final long SEC = 1000L;
    private static final int KEY = SampleRing.FLAG_KEY_FRAME;
    private static final int CONFIG = SampleRing.FLAG_CODEC_CONFIG;

    private static SampleRing.Sample offer(SampleRing ring, long tMs, boolean key, int size) {
        return ring.offerSample(tMs * 1000L, key ? KEY : 0, new byte[size], tMs);
    }

    private static SampleRing.Sample writeHead(SampleRing ring, long nowMs) {
        Object head = ring.peek();
        assertTrue("队头应该是样本：" + head, head instanceof SampleRing.Sample);
        SampleRing.Sample sample = (SampleRing.Sample) head;
        ring.written(sample, nowMs);
        return sample;
    }

    private static SampleRing.Sample write(SampleRing ring, long tMs, boolean key, int size) {
        SampleRing.Sample sample = offer(ring, tMs, key, size);
        assertSame(sample, writeHead(ring, tMs));
        return sample;
    }

    private static List<SampleRing.Sample> fill(SampleRing ring, long untilMs) {
        List<SampleRing.Sample> out = new ArrayList<>();
        for (long t = 0; t <= untilMs; t += SEC) {
            out.add(write(ring, t, t % (3 * SEC) == 0, 10));
        }
        return out;
    }

    private static long firstKeptMs(SampleRing ring) {
        return ring.keptSnapshot().get(0).ptsUs / 1000L;
    }

    private static SampleRing.Sample offerAudio(SampleRing ring, long tMs, int size) {
        return ring.offerAudio(tMs * 1000L, new byte[size], tMs);
    }

    @Test
    public void audioSamplesAreNeverKeyframesAndDoNotCountAsQueuedPicture() {
        SampleRing ring = new SampleRing();
        offer(ring, 0, true, 10);
        SampleRing.Sample audio = offerAudio(ring, 500, 20);
        offerAudio(ring, 2_900, 20);
        offer(ring, SEC, false, 10);
        assertTrue(audio.audio);
        assertFalse(audio.keyframe);
        assertFalse(audio.config);
        assertEquals(SEC, ring.queuedMs());
        assertEquals(60L, ring.queuedBytes());
        assertEquals(4, ring.queuedSamples());
    }

    @Test
    public void keptSectionStartsAtAPictureKeyframeAndCarriesAudioAlong() {
        SampleRing ring = new SampleRing();
        offerAudio(ring, 0, 20);
        writeHead(ring, 0);
        assertTrue(ring.keptIsEmpty());
        write(ring, 10, true, 10);
        offerAudio(ring, 20, 20);
        writeHead(ring, 20);
        write(ring, SEC, false, 10);
        offerAudio(ring, 1_500, 20);
        writeHead(ring, 1_500);
        List<SampleRing.Sample> kept = ring.keptSnapshot();
        assertEquals(4, kept.size());
        assertTrue(kept.get(0).keyframe);
        assertTrue(kept.get(1).audio);
        assertEquals(SEC - 10, ring.keptMs());
        assertEquals(SEC - 10, SampleRing.pictureSpanMs(kept));
    }

    @Test
    public void trimmingCutsAtPictureKeyframesEvenWithAudioInBetween() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample last = null;
        for (long t = 0; t <= 30 * SEC; t += SEC) {
            last = write(ring, t, t % (3 * SEC) == 0, 10);
            offerAudio(ring, t + 500, 20);
            writeHead(ring, t + 500);
        }
        ring.markSynced(last.seq + 1);
        write(ring, 31 * SEC, false, 10);
        List<SampleRing.Sample> kept = ring.keptSnapshot();
        assertEquals(15 * SEC, kept.get(0).ptsUs / 1000L);
        assertTrue(kept.get(0).keyframe);
        assertFalse(kept.get(0).audio);
    }

    @Test
    public void syncPointIgnoresATrailingAudioSample() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample seventh = null;
        for (long t = 0; t <= 10 * SEC; t += SEC) {
            SampleRing.Sample s = write(ring, t, t % (3 * SEC) == 0, 10);
            if (t == 7 * SEC) {
                seventh = s;
            }
        }
        offerAudio(ring, 12_900, 20);
        writeHead(ring, 12_900);
        assertEquals("落盘算到 7 秒那一帧为止", seventh.seq, ring.syncPoint(30 * SEC));
    }

    @Test
    public void keepsLastFifteenSecondsEvenWhenSynced() {
        SampleRing ring = new SampleRing();
        List<SampleRing.Sample> written = fill(ring, 30 * SEC);
        ring.markSynced(written.get(written.size() - 1).seq);
        write(ring, 31 * SEC, false, 10);
        List<SampleRing.Sample> kept = ring.keptSnapshot();
        assertEquals(15 * SEC, kept.get(0).ptsUs / 1000L);
        assertTrue(kept.get(0).keyframe);
        assertEquals(31 * SEC, kept.get(kept.size() - 1).ptsUs / 1000L);
    }

    @Test
    public void keepsUnsyncedSamplesBeyondFifteenSeconds() {
        SampleRing ring = new SampleRing();
        List<SampleRing.Sample> written = fill(ring, 40 * SEC);
        assertEquals(0L, firstKeptMs(ring));
        assertEquals(40 * SEC, ring.keptMs());
        ring.markSynced(written.get(19).seq);
        write(ring, 41 * SEC, false, 10);
        assertEquals(18 * SEC, firstKeptMs(ring));
    }

    @Test
    public void cutsOnlyAtKeyframes() {
        SampleRing ring = new SampleRing();
        write(ring, 0, true, 10);
        write(ring, SEC, false, 10);
        write(ring, 2 * SEC, false, 10);
        write(ring, 3 * SEC, true, 10);
        SampleRing.Sample last = write(ring, 4 * SEC, false, 10);
        ring.markSynced(last.seq);
        write(ring, 30 * SEC, false, 10);
        assertEquals(3 * SEC, firstKeptMs(ring));
    }

    @Test
    public void dropsOldestGopWhenOverByteCap() {
        SampleRing ring = new SampleRing();
        int big = (int) (SampleRing.MAX_BYTES / 4) + 1;
        write(ring, 0, true, big);
        write(ring, SEC, false, big);
        write(ring, 2 * SEC, true, big);
        write(ring, 3 * SEC, false, big);
        assertTrue(ring.keptBytes() <= SampleRing.MAX_BYTES);
        write(ring, 4 * SEC, true, big);
        assertTrue(ring.keptBytes() <= SampleRing.MAX_BYTES);
        assertEquals(2 * SEC, firstKeptMs(ring));
    }

    @Test
    public void queuedBytesCountAgainstTheSameMemoryCap() {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(SampleRing.MAX_BYTES);
        int big = (int) (SampleRing.MAX_BYTES / 4) + 1;
        write(ring, 0, true, big);
        write(ring, SEC, true, big);
        write(ring, 2 * SEC, true, big);
        assertEquals(0L, firstKeptMs(ring));
        offer(ring, 3 * SEC, true, big);
        assertEquals(SEC, firstKeptMs(ring));
        assertTrue(ring.keptBytes() + ring.queuedBytes() <= SampleRing.MAX_BYTES);
        assertEquals(1, ring.queuedSamples());
    }

    @Test
    public void dropsOldestGopWhenOverTimeCap() {
        SampleRing ring = new SampleRing();
        fill(ring, SampleRing.MAX_MS + 5 * SEC);
        assertTrue(ring.keptMs() <= SampleRing.MAX_MS);
        assertTrue(ring.keptSnapshot().get(0).keyframe);
    }

    @Test
    public void keptStartsAtTheFirstKeyframe() {
        SampleRing ring = new SampleRing();
        write(ring, 0, false, 10);
        write(ring, SEC, false, 10);
        assertTrue(ring.keptIsEmpty());
        write(ring, 2 * SEC, true, 10);
        write(ring, 3 * SEC, false, 10);
        assertEquals(2, ring.keptSnapshot().size());
        assertEquals(20L, ring.keptBytes());
    }

    @Test
    public void clearEmptiesEverything() {
        SampleRing ring = new SampleRing();
        fill(ring, 10 * SEC);
        offer(ring, 11 * SEC, false, 10);
        ring.offerCommand("close");
        ring.clear();
        assertTrue(ring.keptIsEmpty());
        assertEquals(0L, ring.keptBytes());
        assertEquals(0L, ring.keptMs());
        assertEquals(0, ring.queuedSamples());
        assertEquals(0L, ring.queuedBytes());
        assertEquals(0L, ring.highBytes());
        assertNull(ring.peek());
    }

    @Test
    public void clearKeptLeavesTheQueue() {
        SampleRing ring = new SampleRing();
        fill(ring, 5 * SEC);
        offer(ring, 6 * SEC, false, 10);
        ring.clearKept();
        assertTrue(ring.keptIsEmpty());
        assertEquals(1, ring.queuedSamples());
    }

    @Test
    public void queueIsFullAtThreeSecondsOfMedia() {
        SampleRing ring = new SampleRing();
        offer(ring, 0, true, 10);
        offer(ring, SEC, false, 10);
        offer(ring, 2 * SEC, false, 10);
        assertEquals(2 * SEC, ring.queuedMs());
        assertTrue(ring.hasRoom());
        offer(ring, SampleRing.QUEUE_MS, false, 10);
        assertEquals(SampleRing.QUEUE_MS, ring.queuedMs());
        assertFalse(ring.hasRoom());
        writeHead(ring, 4 * SEC);
        assertEquals(2 * SEC, ring.queuedMs());
        assertTrue(ring.hasRoom());
    }

    @Test
    public void queueIsFullAtItsByteCap() {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(1000);
        offer(ring, 0, true, 600);
        assertTrue(ring.hasRoom());
        offer(ring, 33, false, 400);
        assertEquals(1000L, ring.queuedBytes());
        assertFalse(ring.hasRoom());
        writeHead(ring, 100);
        assertEquals(400L, ring.queuedBytes());
        assertTrue(ring.hasRoom());
    }

    @Test
    public void aFullQueueStillTakesEncodedSamples() {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(100);
        offer(ring, 0, true, 100);
        assertFalse(ring.hasRoom());
        offer(ring, 33, false, 50);
        offer(ring, 66, false, 50);
        assertEquals(3, ring.queuedSamples());
        assertEquals(200L, ring.queuedBytes());
    }

    @Test
    public void queueByteCapFollowsTheBitrate() {
        assertEquals(18_000_000L, SampleRing.queueBytesFor(24_000_000));
        assertEquals(SampleRing.QUEUE_MIN_BYTES, SampleRing.queueBytesFor(2_000_000));
        assertEquals(SampleRing.QUEUE_MIN_BYTES, SampleRing.queueBytesFor(0));
        assertEquals(SampleRing.QUEUE_MIN_BYTES, SampleRing.queueBytesFor(-1));
        assertEquals(SampleRing.QUEUE_MAX_BYTES, SampleRing.queueBytesFor(200_000_000));
        assertTrue(SampleRing.QUEUE_MAX_BYTES < SampleRing.MAX_BYTES);
    }

    @Test
    public void commandsAloneLeaveRoomAndDoNotCount() {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(10);
        ring.offerCommand("open");
        ring.offerCommand("track");
        assertTrue(ring.hasRoom());
        assertEquals(0, ring.queuedSamples());
        assertEquals(0L, ring.queuedBytes());
        assertEquals(0L, ring.queuedMs());
    }

    @Test
    public void codecConfigSamplesDoNotStretchTheQueue() {
        SampleRing ring = new SampleRing();
        ring.offerCommand("open b");
        SampleRing.Sample config = ring.offerSample(0L, CONFIG, new byte[30], 60 * SEC);
        assertTrue(config.config);
        assertFalse(config.keyframe);
        offer(ring, 60 * SEC, true, 10);
        offer(ring, 61 * SEC, false, 10);
        assertEquals(SEC, ring.queuedMs());
        assertEquals(SEC, ring.highMs());
        assertTrue(ring.hasRoom());
        assertTrue(ring.isDrained());
        assertEquals(3, ring.queuedSamples());
        assertEquals(50L, ring.queuedBytes());

        SampleRing alone = new SampleRing();
        alone.offerSample(0L, CONFIG, new byte[30], 0);
        assertEquals(0L, alone.queuedMs());
        assertTrue(alone.hasRoom());
    }

    @Test
    public void aKeyframeIsNeverTreatedAsConfigOnly() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample both = ring.offerSample(5 * SEC * 1000L, KEY | CONFIG, new byte[10], 0);
        assertTrue(both.keyframe);
        assertFalse(both.config);
    }

    @Test
    public void flagValuesMatchMediaCodec() {
        assertEquals(android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME, SampleRing.FLAG_KEY_FRAME);
        assertEquals(android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG, SampleRing.FLAG_CODEC_CONFIG);
    }

    @Test
    public void queuedLengthSkipsCommands() {
        SampleRing ring = new SampleRing();
        ring.offerCommand("open");
        offer(ring, 0, true, 10);
        ring.offerCommand("close");
        ring.offerCommand("open");
        offer(ring, 2 * SEC, true, 10);
        ring.offerCommand("close");
        assertEquals(2 * SEC, ring.queuedMs());
        assertEquals(2, ring.queuedSamples());
        assertEquals(20L, ring.queuedBytes());
    }

    @Test
    public void samplesGoThroughOfferSample() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample sample = offer(ring, 0, true, 10);
        try {
            ring.offerCommand(sample);
            fail("a sample is not a command");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void commandsAndSamplesComeOutInTheOrderTheyWentIn() {
        SampleRing ring = new SampleRing();
        ring.offerCommand("open a");
        ring.offerCommand("track a");
        SampleRing.Sample a1 = offer(ring, 0, true, 10);
        SampleRing.Sample a2 = offer(ring, 33, false, 10);
        ring.offerCommand("close a");
        ring.offerCommand("open b");
        ring.offerCommand("track b");
        SampleRing.Sample b1 = offer(ring, 66, true, 10);
        assertEquals(3, ring.queuedSamples());

        List<Object> order = new ArrayList<>();
        Object head;
        long now = 100;
        while ((head = ring.peek()) != null) {
            order.add(head);
            if (head instanceof SampleRing.Sample) {
                ring.written((SampleRing.Sample) head, now++);
            } else {
                if ("close a".equals(head)) {
                    ring.clearKept();
                }
                ring.done(head);
            }
        }
        List<Object> expected = new ArrayList<>();
        expected.add("open a");
        expected.add("track a");
        expected.add(a1);
        expected.add(a2);
        expected.add("close a");
        expected.add("open b");
        expected.add("track b");
        expected.add(b1);
        assertEquals(expected, order);
        assertEquals(0, ring.queuedSamples());
        List<SampleRing.Sample> kept = ring.keptSnapshot();
        assertEquals(1, kept.size());
        assertSame(b1, kept.get(0));
    }

    @Test
    public void discardDropsWithoutKeeping() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample sample = offer(ring, 0, true, 10);
        ring.discard(sample);
        assertTrue(ring.keptIsEmpty());
        assertEquals(0, ring.queuedSamples());
        assertEquals(0L, ring.queuedBytes());
        assertNull(ring.peek());
    }

    @Test
    public void abandonHandsOverEverythingUnsyncedAndKeepsTheCommands() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample k0 = write(ring, 0, true, 10);
        SampleRing.Sample k1 = write(ring, SEC, false, 10);
        SampleRing.Sample q0 = offer(ring, 2 * SEC, false, 10);
        ring.offerCommand("close a");
        ring.offerCommand("open b");
        ring.offerCommand("track b");
        SampleRing.Sample q1 = offer(ring, 3 * SEC, true, 10);
        ring.offerCommand("close stop");

        List<Object> handed = ring.abandon();
        List<Object> expected = new ArrayList<>();
        expected.add(k0);
        expected.add(k1);
        expected.add(q0);
        expected.add("close a");
        expected.add("open b");
        expected.add("track b");
        expected.add(q1);
        expected.add("close stop");
        assertEquals(expected, handed);

        assertTrue(ring.keptIsEmpty());
        assertEquals(0L, ring.keptBytes());
        assertEquals(0, ring.queuedSamples());
        assertEquals(0L, ring.queuedBytes());
        assertTrue(ring.hasRoom());
        List<Object> left = new ArrayList<>();
        Object head;
        while ((head = ring.peek()) != null) {
            left.add(head);
            ring.done(head);
        }
        List<Object> commands = new ArrayList<>();
        commands.add("close a");
        commands.add("open b");
        commands.add("track b");
        commands.add("close stop");
        assertEquals(commands, left);
    }

    @Test
    public void writtenAfterAbandonOrClearIsIgnored() {
        SampleRing ring = new SampleRing();
        SampleRing.Sample inHand = offer(ring, 0, true, 10);
        ring.abandon();
        ring.written(inHand, 10);
        assertTrue(ring.keptIsEmpty());
        assertEquals(0L, ring.queuedBytes());
        assertEquals(0, ring.queuedSamples());

        SampleRing.Sample other = offer(ring, SEC, true, 10);
        ring.clear();
        ring.written(other, 20);
        assertTrue(ring.keptIsEmpty());
        assertEquals(0L, ring.queuedBytes());
        assertEquals(0, ring.queuedSamples());
    }

    @Test
    public void highWaterMarkRemembersTheDeepest() {
        SampleRing ring = new SampleRing();
        offer(ring, 0, true, 10);
        offer(ring, SEC, false, 10);
        offer(ring, 2 * SEC, false, 10);
        writeHead(ring, 2 * SEC);
        writeHead(ring, 2 * SEC);
        writeHead(ring, 2 * SEC);
        assertEquals(0, ring.queuedSamples());
        offer(ring, 3 * SEC, false, 10);
        assertEquals(30L, ring.highBytes());
        assertEquals(2 * SEC, ring.highMs());
        ring.clear();
        assertEquals(0L, ring.highBytes());
        assertEquals(0L, ring.highMs());
    }

    @Test
    public void awaitRoomGivesUpAfterItsTimeout() throws InterruptedException {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(100);
        offer(ring, 0, true, 100);
        long start = System.nanoTime();
        assertFalse(ring.awaitRoom(30));
        assertTrue((System.nanoTime() - start) / 1_000_000L >= 25);
    }

    @Test
    public void awaitRoomReturnsAtOnceWhenThereIsRoom() throws InterruptedException {
        SampleRing ring = new SampleRing();
        assertTrue(ring.awaitRoom(10_000));
    }

    @Test
    public void awaitRoomWakesWhenTheWriterWrites() throws Exception {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(100);
        offer(ring, 0, true, 100);
        Thread writer = new Thread(() -> {
            try {
                Thread.sleep(50);
            } catch (InterruptedException ignored) {
            }
            writeHead(ring, 50);
        });
        writer.start();
        assertTrue(ring.awaitRoom(10_000));
        writer.join(10_000);
        assertEquals(0, ring.queuedSamples());
    }

    @Test
    public void syncCountsWhatWasWrittenLongEnoughBefore() {
        SampleRing ring = new SampleRing();
        List<SampleRing.Sample> written = fill(ring, 10 * SEC);
        assertEquals(written.get(7).seq, ring.syncPoint(10 * SEC));
        assertEquals(-1L, ring.syncPoint(2 * SEC));
    }

    @Test
    public void aBurstAfterAStallIsNotCountedUntilTheSlackPasses() {
        SampleRing ring = new SampleRing();
        List<SampleRing.Sample> written = new ArrayList<>();
        for (long t = 0; t <= 10 * SEC; t += SEC) {
            offer(ring, t, t % (3 * SEC) == 0, 10);
        }
        for (int i = 0; i <= 10; i++) {
            written.add(writeHead(ring, 20 * SEC));
        }
        assertEquals(-1L, ring.syncPoint(20 * SEC));
        assertEquals(written.get(7).seq, ring.syncPoint(23 * SEC));
    }

    @Test
    public void syncedSamplesOlderThanKeepAreDropped() {
        SampleRing ring = new SampleRing();
        fill(ring, 30 * SEC);
        assertEquals(0L, firstKeptMs(ring));
        long point = ring.syncPoint(31 * SEC);
        assertEquals(0L, firstKeptMs(ring));
        ring.markSynced(point);
        assertEquals(15 * SEC, firstKeptMs(ring));
    }

    @Test
    public void rewrittenSamplesWaitForASyncOnTheNewDrive() {
        SampleRing ring = new SampleRing();
        fill(ring, 30 * SEC);
        ring.markSynced(ring.syncPoint(31 * SEC));
        assertEquals(15 * SEC, firstKeptMs(ring));
        ring.rewritten(40 * SEC);
        assertEquals(-1L, ring.syncPoint(41 * SEC));
        for (long t = 31 * SEC; t <= 50 * SEC; t += SEC) {
            write(ring, t, t % (3 * SEC) == 0, 10);
        }
        assertEquals(15 * SEC, firstKeptMs(ring));
        ring.markSynced(ring.syncPoint(51 * SEC));
        assertEquals(33 * SEC, firstKeptMs(ring));
    }

    @Test
    public void backpressureNotesTheFirstEpisodeThenSummarises() {
        SampleRing.Backpressure bp = new SampleRing.Backpressure();
        assertTrue(bp.dropped(1_000, 3_000, 9_000_000));
        assertFalse(bp.dropped(1_033, 3_010, 9_100_000));
        assertTrue(bp.isFull());
        SampleRing.Backpressure.Summary first = bp.admitted(1_500, true);
        assertNotNull(first);
        assertEquals(1, first.episodes);
        assertEquals(500L, first.fullMs);
        assertEquals(2L, first.droppedFrames);
        assertEquals(3_010L, first.deepestMs);
        assertEquals(9_100_000L, first.deepestBytes);
        assertFalse(bp.isFull());

        assertTrue(bp.dropped(2_000, 3_000, 8_000_000));
        assertNull(bp.admitted(2_600, true));
        assertTrue(bp.dropped(3_000, 3_000, 8_000_000));
        assertNull(bp.admitted(3_100, true));
        SampleRing.Backpressure.Summary rest = bp.flush(4_000);
        assertNotNull(rest);
        assertEquals(2, rest.episodes);
        assertEquals(700L, rest.fullMs);
        assertEquals(2L, rest.droppedFrames);
        assertNull(bp.flush(5_000));

        assertEquals(3, bp.totalEpisodes());
        assertEquals(4L, bp.totalDropped());
    }

    @Test
    public void hoveringAtTheCapIsOneEpisode() {
        SampleRing.Backpressure bp = new SampleRing.Backpressure();
        assertTrue(bp.dropped(0, 3_000, 1));
        for (long t = 33; t < 1_000; t += 66) {
            assertNull(bp.admitted(t, false));
            assertTrue(bp.isFull());
            assertFalse(bp.dropped(t + 33, 3_000, 1));
        }
        SampleRing.Backpressure.Summary summary = bp.admitted(1_200, true);
        assertNotNull(summary);
        assertEquals(1, summary.episodes);
        assertEquals(1_200L, summary.fullMs);
        assertEquals(1, bp.totalEpisodes());
    }

    @Test
    public void drainedMeansBelowHalfOfBothCaps() {
        SampleRing ring = new SampleRing();
        ring.setQueueCapBytes(1000);
        assertTrue(ring.isDrained());
        offer(ring, 0, true, 400);
        offer(ring, SEC, false, 50);
        assertTrue(ring.isDrained());
        offer(ring, 2 * SEC, false, 10);
        assertFalse(ring.isDrained());
        writeHead(ring, 2 * SEC);
        writeHead(ring, 2 * SEC);
        assertTrue(ring.isDrained());
        offer(ring, 2 * SEC + 33, false, 600);
        assertFalse(ring.isDrained());
    }

    @Test
    public void backpressureNotesAgainAfterTheGap() {
        SampleRing.Backpressure bp = new SampleRing.Backpressure();
        bp.dropped(0, 3_000, 1);
        assertNotNull(bp.admitted(100, true));
        bp.dropped(SampleRing.Backpressure.NOTE_GAP_MS, 3_000, 1);
        SampleRing.Backpressure.Summary later = bp.admitted(SampleRing.Backpressure.NOTE_GAP_MS + 200, true);
        assertNotNull(later);
        assertEquals(1, later.episodes);
        assertEquals(200L, later.fullMs);
    }

    @Test
    public void flushClosesAnEpisodeStillRunning() {
        SampleRing.Backpressure bp = new SampleRing.Backpressure();
        assertNull(bp.flush(0));
        bp.dropped(1_000, 3_000, 1);
        SampleRing.Backpressure.Summary summary = bp.flush(1_800);
        assertNotNull(summary);
        assertEquals(800L, summary.fullMs);
        assertFalse(bp.isFull());
        assertNull(bp.admitted(2_000, true));
    }

    @Test
    public void resetStartsOver() {
        SampleRing.Backpressure bp = new SampleRing.Backpressure();
        bp.dropped(0, 3_000, 1);
        bp.admitted(10, true);
        bp.dropped(20, 3_000, 1);
        bp.reset();
        assertEquals(0, bp.totalEpisodes());
        assertEquals(0L, bp.totalDropped());
        assertFalse(bp.isFull());
        bp.dropped(30, 3_000, 1);
        assertNotNull(bp.admitted(40, true));
    }
}
