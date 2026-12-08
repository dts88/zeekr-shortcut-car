/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CameraRounds {

    private static final CameraRounds PROCESS = new CameraRounds();

    public static CameraRounds process() {
        return PROCESS;
    }

    private final Map<String, CameraRound> live = new ConcurrentHashMap<>();
    private final Map<String, Long> closedAt = new ConcurrentHashMap<>();
    private int issued;

    CameraRounds() {
    }

    CameraRound issue(String cameraId, Object owner, String ownerKey, long now) {
        if (cameraId == null || live.containsKey(cameraId)) {
            return null;
        }
        CameraRound round = new CameraRound(++issued, cameraId, owner, ownerKey, now);
        live.put(cameraId, round);
        return round;
    }

    boolean end(CameraRound round, long now) {
        if (round == null || !live.remove(round.cameraId, round)) {
            return false;
        }
        if (round.closedOut()) {
            closedAt.put(round.cameraId, now);
        }
        return true;
    }

    public CameraRound live(String cameraId) {
        return cameraId == null ? null : live.get(cameraId);
    }

    public long closedAt(String cameraId) {
        Long at = cameraId == null ? null : closedAt.get(cameraId);
        return at == null ? 0 : at;
    }

    public boolean isLive(CameraRound round) {
        return round != null && live.get(round.cameraId) == round;
    }

    public List<String> liveIds() {
        List<String> ids = new ArrayList<>(live.keySet());
        Collections.sort(ids);
        return ids;
    }

    public List<String> closingIds() {
        List<String> ids = new ArrayList<>();
        for (CameraRound round : live.values()) {
            if (round.status().closing()) {
                ids.add(round.cameraId);
            }
        }
        Collections.sort(ids);
        return ids;
    }
}
