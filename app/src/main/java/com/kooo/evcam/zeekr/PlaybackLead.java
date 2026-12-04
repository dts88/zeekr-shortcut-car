/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

public final class PlaybackLead {

    public enum AfterClip {
        NEXT_CLIP,
        SURROUND,
        END
    }

    private PlaybackLead() {
    }

    public static boolean cabinLeads(LaneTrack cabin, RecordingTimeline.Session session,
                                     long epochMs) {
        long end = session.endEpochMs();
        if (cabin == null || epochMs >= end) {
            return false;
        }
        LaneTrack.Hit hit = cabin.atOrAfter(epochMs);
        return hit != null && hit.clip.startEpochMs < end
                && hit.clip.startEpochMs - epochMs <= RecordingTimeline.DEFAULT_MAX_GAP_MS;
    }

    public static long clamp(RecordingTimeline.Session session, long epochMs) {
        long last = Math.max(session.startEpochMs, session.endEpochMs() - 1);
        return Math.max(session.startEpochMs, Math.min(epochMs, last));
    }

    public static AfterClip afterClip(boolean surround, LaneTrack track, int finished,
                                      RecordingTimeline.Session session) {
        boolean hasNext = finished + 1 < track.size();
        if (surround) {
            return hasNext ? AfterClip.NEXT_CLIP : AfterClip.END;
        }
        long end = track.clip(finished).endEpochMs();
        if (hasNext && cabinLeads(track, session, end)) {
            return AfterClip.NEXT_CLIP;
        }
        return session.endEpochMs() - end <= RecordingTimeline.DEFAULT_MAX_GAP_MS
                ? AfterClip.END : AfterClip.SURROUND;
    }
}
