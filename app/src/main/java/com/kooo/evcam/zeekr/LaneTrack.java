/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class LaneTrack {

    public static final class Clip {
        public final String path;
        public final long startEpochMs;
        public final long durationMs;
        public final long sizeBytes;

        Clip(String path, long startEpochMs, long durationMs, long sizeBytes) {
            this.path = path;
            this.startEpochMs = startEpochMs;
            this.durationMs = durationMs;
            this.sizeBytes = sizeBytes;
        }

        public long endEpochMs() {
            return startEpochMs + durationMs;
        }
    }

    public static final class Hit {
        public final int index;
        public final Clip clip;
        public final long offsetMs;

        Hit(int index, Clip clip, long offsetMs) {
            this.index = index;
            this.clip = clip;
            this.offsetMs = offsetMs;
        }
    }

    public static final LaneTrack EMPTY = new LaneTrack(new ArrayList<>());

    private final List<Clip> clips;

    private LaneTrack(List<Clip> sorted) {
        this.clips = Collections.unmodifiableList(sorted);
    }

    public static LaneTrack of(List<RecordingTimeline.Source> sources) {
        List<Clip> list = new ArrayList<>();
        if (sources != null) {
            for (RecordingTimeline.Source source : sources) {
                if (source != null && source.durationMs > 0) {
                    list.add(new Clip(source.path, source.startEpochMs, source.durationMs,
                            source.sizeBytes));
                }
            }
        }
        Collections.sort(list, (a, b) -> Long.compare(a.startEpochMs, b.startEpochMs));
        return new LaneTrack(list);
    }

    public static LaneTrack of(RecordingTimeline.Session session) {
        List<Clip> list = new ArrayList<>();
        for (RecordingTimeline.Segment segment : session.segments) {
            list.add(new Clip(segment.path, segment.startEpochMs, segment.durationMs,
                    segment.sizeBytes));
        }
        return new LaneTrack(list);
    }

    public LaneTrack shownIn(RecordingTimeline.Session session) {
        long from = session.startEpochMs;
        long to = session.endEpochMs();
        List<Clip> list = new ArrayList<>();
        for (Clip clip : clips) {
            if (clip.endEpochMs() > from && clip.startEpochMs < to) {
                list.add(clip);
            }
        }
        return new LaneTrack(list);
    }

    public LaneTrack belongingTo(List<RecordingTimeline.Session> sessions, int index,
                                 long maxGapMs) {
        List<Clip> list = new ArrayList<>();
        for (Clip clip : clips) {
            if (recordingOf(clip, sessions, maxGapMs) == index) {
                list.add(clip);
            }
        }
        return new LaneTrack(list);
    }

    public List<LaneTrack> byRecording(List<RecordingTimeline.Session> sessions, long maxGapMs) {
        List<List<Clip>> lists = new ArrayList<>();
        for (int i = 0; i < sessions.size(); i++) {
            lists.add(new ArrayList<>());
        }
        for (Clip clip : clips) {
            int index = recordingOf(clip, sessions, maxGapMs);
            if (index >= 0) {
                lists.get(index).add(clip);
            }
        }
        List<LaneTrack> tracks = new ArrayList<>();
        for (List<Clip> list : lists) {
            tracks.add(new LaneTrack(list));
        }
        return tracks;
    }

    static int recordingOf(Clip clip, List<RecordingTimeline.Session> sessions, long maxGapMs) {
        long limit = Math.max(0L, maxGapMs);
        int lo = 0;
        int hi = sessions.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sessions.get(mid).endEpochMs() + limit < clip.startEpochMs) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        int best = -1;
        long bestCloseness = Long.MIN_VALUE;
        for (int i = lo; i < sessions.size(); i++) {
            RecordingTimeline.Session session = sessions.get(i);
            if (session.startEpochMs - clip.endEpochMs() > limit) {
                break;
            }
            long closeness = closeness(clip, session.startEpochMs, session.endEpochMs());
            if (closeness > bestCloseness) {
                best = i;
                bestCloseness = closeness;
            }
        }
        return best;
    }

    public LaneTrack attachedTo(RecordingTimeline.Session session, int segment) {
        List<Clip> list = new ArrayList<>();
        if (segment >= 0) {
            for (Clip clip : clips) {
                if (attachedSegment(clip, session) == segment) {
                    list.add(clip);
                }
            }
        }
        return new LaneTrack(list);
    }

    static int attachedSegment(Clip clip, RecordingTimeline.Session session) {
        int best = -1;
        long bestCloseness = Long.MIN_VALUE;
        for (int i = 0; i < session.segments.size(); i++) {
            RecordingTimeline.Segment segment = session.segments.get(i);
            long closeness = closeness(clip, segment.startEpochMs,
                    segment.startEpochMs + segment.durationMs);
            if (closeness > 0) {
                return -1;
            }
            if (closeness > bestCloseness) {
                best = i;
                bestCloseness = closeness;
            }
        }
        return best;
    }

    private static long closeness(Clip clip, long from, long to) {
        return Math.min(clip.endEpochMs(), to) - Math.max(clip.startEpochMs, from);
    }

    public boolean isEmpty() {
        return clips.isEmpty();
    }

    public int size() {
        return clips.size();
    }

    public Clip clip(int index) {
        return clips.get(index);
    }

    public List<Clip> clips() {
        return clips;
    }

    public long totalBytes() {
        long bytes = 0L;
        for (Clip clip : clips) {
            bytes += clip.sizeBytes;
        }
        return bytes;
    }

    public Hit at(long epochMs) {
        for (int i = 0; i < clips.size(); i++) {
            Clip clip = clips.get(i);
            if (epochMs >= clip.startEpochMs && epochMs < clip.endEpochMs()) {
                return new Hit(i, clip, epochMs - clip.startEpochMs);
            }
        }
        return null;
    }

    public Hit atOrAfter(long epochMs) {
        Hit hit = at(epochMs);
        if (hit != null) {
            return hit;
        }
        for (int i = 0; i < clips.size(); i++) {
            Clip clip = clips.get(i);
            if (clip.startEpochMs >= epochMs) {
                return new Hit(i, clip, 0L);
            }
        }
        return null;
    }
}
