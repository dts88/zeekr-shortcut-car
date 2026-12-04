/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class SampleRing {

    static final long KEEP_MS = 15_000L;
    static final long MAX_MS = 60_000L;
    static final long MAX_BYTES = 64L * 1024 * 1024;

    static final long QUEUE_MS = 3_000L;
    static final long QUEUE_MIN_BYTES = 4L * 1024 * 1024;
    static final long QUEUE_MAX_BYTES = 24L * 1024 * 1024;
    static final int QUEUE_HEADROOM = 2;

    static final long SYNC_SLACK_MS = 3_000L;

    static long queueBytesFor(long bitrateBps) {
        long bytes = Math.max(0L, bitrateBps) / 8L * QUEUE_MS / 1000L * QUEUE_HEADROOM;
        return Math.max(QUEUE_MIN_BYTES, Math.min(QUEUE_MAX_BYTES, bytes));
    }

    static final int FLAG_KEY_FRAME = 1;
    static final int FLAG_CODEC_CONFIG = 2;

    static final class Sample {
        final long seq;
        final long ptsUs;
        final int flags;
        final boolean keyframe;
        final boolean config;
        final boolean audio;
        final byte[] data;
        final long queuedAtMs;
        private long writtenAtMs = -1L;

        Sample(long seq, long ptsUs, int flags, byte[] data, long queuedAtMs) {
            this(seq, ptsUs, flags, data, queuedAtMs, false);
        }

        Sample(long seq, long ptsUs, int flags, byte[] data, long queuedAtMs, boolean audio) {
            this.seq = seq;
            this.ptsUs = ptsUs;
            this.flags = flags;
            this.audio = audio;
            this.keyframe = !audio && (flags & FLAG_KEY_FRAME) != 0;
            this.config = !audio && (flags & FLAG_CODEC_CONFIG) != 0 && !keyframe;
            this.data = data;
            this.queuedAtMs = queuedAtMs;
        }

        boolean picture() {
            return !audio && !config;
        }
    }

    private final ArrayDeque<Object> queue = new ArrayDeque<>();
    private final ArrayDeque<Sample> kept = new ArrayDeque<>();
    private long queuedBytes;
    private int queuedSamples;
    private long keptBytes;
    private long queueCapBytes = QUEUE_MIN_BYTES;
    private long nextSeq;
    private long syncedThroughSeq = -1L;
    private long highBytes;
    private long highUs;

    synchronized void setQueueCapBytes(long bytes) {
        queueCapBytes = Math.max(1L, bytes);
        notifyAll();
    }

    synchronized long queueCapBytes() {
        return queueCapBytes;
    }

    synchronized Sample offerSample(long ptsUs, int flags, byte[] data, long nowMs) {
        Sample sample = new Sample(nextSeq++, ptsUs, flags, data, nowMs);
        queue.addLast(sample);
        queuedBytes += data.length;
        queuedSamples++;
        highBytes = Math.max(highBytes, queuedBytes);
        highUs = Math.max(highUs, queuedSpanUs());
        trimKept();
        return sample;
    }

    synchronized Sample offerAudio(long ptsUs, byte[] data, long nowMs) {
        Sample sample = new Sample(nextSeq++, ptsUs, 0, data, nowMs, true);
        queue.addLast(sample);
        queuedBytes += data.length;
        queuedSamples++;
        highBytes = Math.max(highBytes, queuedBytes);
        trimKept();
        return sample;
    }

    synchronized void offerCommand(Object command) {
        if (command instanceof Sample) {
            throw new IllegalArgumentException("samples go through offerSample");
        }
        queue.addLast(command);
    }

    synchronized boolean hasRoom() {
        return queuedBytes < queueCapBytes && queuedSpanUs() < QUEUE_MS * 1000L;
    }

    synchronized boolean isDrained() {
        return queuedBytes <= queueCapBytes / 2 && queuedSpanUs() <= QUEUE_MS * 1000L / 2;
    }

    synchronized boolean awaitRoom(long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + Math.max(0L, timeoutMs) * 1_000_000L;
        while (!hasRoom()) {
            long leftMs = (deadline - System.nanoTime()) / 1_000_000L;
            if (leftMs <= 0) {
                return false;
            }
            wait(leftMs);
        }
        return true;
    }

    synchronized Object peek() {
        return queue.peekFirst();
    }

    synchronized void done(Object command) {
        removeEntry(command);
    }

    synchronized void written(Sample sample, long nowMs) {
        if (!removeQueued(sample)) {
            return;
        }
        sample.writtenAtMs = nowMs;
        if (!kept.isEmpty() || sample.keyframe) {
            kept.addLast(sample);
            keptBytes += sample.data.length;
        }
        trimKept();
        notifyAll();
    }

    synchronized void discard(Sample sample) {
        if (removeQueued(sample)) {
            notifyAll();
        }
    }

    synchronized List<Sample> keptSnapshot() {
        return new ArrayList<>(kept);
    }

    synchronized boolean keptIsEmpty() {
        return kept.isEmpty();
    }

    synchronized void rewritten(long nowMs) {
        if (kept.isEmpty()) {
            return;
        }
        for (Sample sample : kept) {
            sample.writtenAtMs = nowMs;
        }
        syncedThroughSeq = Math.min(syncedThroughSeq, kept.peekFirst().seq - 1);
    }

    synchronized void clearKept() {
        kept.clear();
        keptBytes = 0;
    }

    synchronized long syncPoint(long nowMs) {
        Sample newest = lastPicture(kept);
        if (newest == null) {
            return -1L;
        }
        long newestPtsUs = newest.ptsUs;
        long point = -1L;
        for (Sample sample : kept) {
            if (sample.writtenAtMs > nowMs - SYNC_SLACK_MS
                    || sample.ptsUs > newestPtsUs - SYNC_SLACK_MS * 1000L) {
                break;
            }
            point = sample.seq;
        }
        return point;
    }

    synchronized void markSynced(long seq) {
        if (seq > syncedThroughSeq) {
            syncedThroughSeq = seq;
        }
        trimKept();
    }

    synchronized List<Object> abandon() {
        List<Object> out = new ArrayList<>(kept.size() + queue.size());
        out.addAll(kept);
        out.addAll(queue);
        kept.clear();
        keptBytes = 0;
        Iterator<Object> it = queue.iterator();
        while (it.hasNext()) {
            if (it.next() instanceof Sample) {
                it.remove();
            }
        }
        queuedBytes = 0;
        queuedSamples = 0;
        notifyAll();
        return out;
    }

    synchronized void clear() {
        queue.clear();
        kept.clear();
        queuedBytes = 0;
        queuedSamples = 0;
        keptBytes = 0;
        syncedThroughSeq = -1L;
        highBytes = 0;
        highUs = 0;
        notifyAll();
    }

    synchronized int queuedSamples() {
        return queuedSamples;
    }

    synchronized long queuedBytes() {
        return queuedBytes;
    }

    synchronized long queuedMs() {
        return queuedSpanUs() / 1000L;
    }

    synchronized long highBytes() {
        return highBytes;
    }

    synchronized long highMs() {
        return highUs / 1000L;
    }

    synchronized long keptBytes() {
        return keptBytes;
    }

    synchronized long keptMs() {
        return keptSpanUs() / 1000L;
    }

    private boolean removeQueued(Sample sample) {
        if (!removeEntry(sample)) {
            return false;
        }
        queuedBytes -= sample.data.length;
        queuedSamples--;
        return true;
    }

    private boolean removeEntry(Object entry) {
        if (queue.peekFirst() == entry) {
            queue.pollFirst();
            return true;
        }
        Iterator<Object> it = queue.iterator();
        while (it.hasNext()) {
            if (it.next() == entry) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    private long queuedSpanUs() {
        Sample first = null;
        for (Object entry : queue) {
            if (entry instanceof Sample && ((Sample) entry).picture()) {
                first = (Sample) entry;
                break;
            }
        }
        if (first == null) {
            return 0L;
        }
        Sample last = first;
        Iterator<Object> it = queue.descendingIterator();
        while (it.hasNext()) {
            Object entry = it.next();
            if (entry instanceof Sample && ((Sample) entry).picture()) {
                last = (Sample) entry;
                break;
            }
        }
        return Math.max(0L, last.ptsUs - first.ptsUs);
    }

    private long keptSpanUs() {
        Sample last = lastPicture(kept);
        return last == null ? 0L : Math.max(0L, last.ptsUs - kept.peekFirst().ptsUs);
    }

    private static Sample lastPicture(ArrayDeque<Sample> samples) {
        Iterator<Sample> it = samples.descendingIterator();
        while (it.hasNext()) {
            Sample sample = it.next();
            if (!sample.audio) {
                return sample;
            }
        }
        return null;
    }

    static long pictureSpanMs(List<Sample> samples) {
        Sample first = null;
        Sample last = null;
        for (Sample sample : samples) {
            if (sample.audio) {
                continue;
            }
            if (first == null) {
                first = sample;
            }
            last = sample;
        }
        return first == null ? 0L : Math.max(0L, last.ptsUs - first.ptsUs) / 1000L;
    }

    private void trimKept() {
        if (kept.isEmpty()) {
            return;
        }
        Sample newest = lastPicture(kept);
        long keepFromUs = (newest != null ? newest.ptsUs : kept.peekLast().ptsUs) - KEEP_MS * 1000L;
        int cut = 0;
        int i = 0;
        for (Sample sample : kept) {
            if (sample.keyframe) {
                cut = i;
            }
            if (sample.ptsUs >= keepFromUs || sample.seq > syncedThroughSeq) {
                break;
            }
            i++;
        }
        dropKept(cut);

        while (keptBytes + queuedBytes > MAX_BYTES || keptSpanUs() > MAX_MS * 1000L) {
            int next = secondKeyframeIndex();
            if (next < 0) {
                break;
            }
            dropKept(next);
        }
    }

    private int secondKeyframeIndex() {
        int i = 0;
        for (Sample sample : kept) {
            if (i > 0 && sample.keyframe) {
                return i;
            }
            i++;
        }
        return -1;
    }

    private void dropKept(int count) {
        for (int i = 0; i < count; i++) {
            Sample sample = kept.pollFirst();
            if (sample == null) {
                break;
            }
            keptBytes -= sample.data.length;
        }
    }

    static final class Backpressure {

        static final long NOTE_GAP_MS = 5 * 60 * 1000L;

        static final class Summary {
            final int episodes;
            final long fullMs;
            final long droppedFrames;
            final long deepestMs;
            final long deepestBytes;

            Summary(int episodes, long fullMs, long droppedFrames, long deepestMs, long deepestBytes) {
                this.episodes = episodes;
                this.fullMs = fullMs;
                this.droppedFrames = droppedFrames;
                this.deepestMs = deepestMs;
                this.deepestBytes = deepestBytes;
            }
        }

        private long fullSinceMs = -1L;
        private int episodes;
        private long fullMs;
        private long dropped;
        private long deepestMs;
        private long deepestBytes;
        private long lastNoteMs = -1L;
        private volatile int totalEpisodes;
        private volatile long totalDropped;

        void reset() {
            fullSinceMs = -1L;
            episodes = 0;
            fullMs = 0;
            dropped = 0;
            deepestMs = 0;
            deepestBytes = 0;
            lastNoteMs = -1L;
            totalEpisodes = 0;
            totalDropped = 0;
        }

        boolean dropped(long nowMs, long queuedMs, long queuedBytes) {
            boolean started = fullSinceMs < 0;
            if (started) {
                fullSinceMs = nowMs;
                episodes++;
                totalEpisodes++;
            }
            dropped++;
            totalDropped++;
            deepestMs = Math.max(deepestMs, queuedMs);
            deepestBytes = Math.max(deepestBytes, queuedBytes);
            return started;
        }

        Summary admitted(long nowMs, boolean drained) {
            if (fullSinceMs < 0 || !drained) {
                return null;
            }
            fullMs += Math.max(0L, nowMs - fullSinceMs);
            fullSinceMs = -1L;
            if (lastNoteMs >= 0 && nowMs - lastNoteMs < NOTE_GAP_MS) {
                return null;
            }
            return take(nowMs);
        }

        Summary flush(long nowMs) {
            if (fullSinceMs >= 0) {
                fullMs += Math.max(0L, nowMs - fullSinceMs);
                fullSinceMs = -1L;
            }
            return episodes == 0 ? null : take(nowMs);
        }

        boolean isFull() {
            return fullSinceMs >= 0;
        }

        int totalEpisodes() {
            return totalEpisodes;
        }

        long totalDropped() {
            return totalDropped;
        }

        private Summary take(long nowMs) {
            Summary summary = new Summary(episodes, fullMs, dropped, deepestMs, deepestBytes);
            episodes = 0;
            fullMs = 0;
            dropped = 0;
            deepestMs = 0;
            deepestBytes = 0;
            lastNoteMs = nowMs;
            return summary;
        }
    }
}
