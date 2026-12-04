/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class RecorderRun {

    public enum Phase {
        NEW,
        PREPARED,
        RECORDING,
        STOPPING,
        STOPPED,
        PARKING,
        PARKED,
        REARMING,
        RELEASED
    }

    private Phase phase = Phase.NEW;
    private boolean writerAbandoned;

    public static boolean canStart(Phase phase, boolean writerAbandoned) {
        return phase == Phase.PREPARED && !writerAbandoned;
    }

    public static boolean canStop(Phase phase) {
        return phase == Phase.PREPARED || phase == Phase.RECORDING;
    }

    public static boolean canPark(Phase phase) {
        return phase == Phase.STOPPED;
    }

    public static boolean canRearm(Phase phase, boolean writerAbandoned) {
        return phase == Phase.PARKED && !writerAbandoned;
    }

    public static boolean canRelease(Phase phase) {
        return phase != Phase.RELEASED;
    }

    public synchronized boolean prepared() {
        return move(Phase.NEW, Phase.PREPARED);
    }

    public synchronized boolean start() {
        if (!canStart(phase, writerAbandoned)) {
            return false;
        }
        phase = Phase.RECORDING;
        return true;
    }

    public synchronized boolean beginStop() {
        if (!canStop(phase)) {
            return false;
        }
        phase = Phase.STOPPING;
        return true;
    }

    public synchronized boolean stopped() {
        return move(Phase.STOPPING, Phase.STOPPED);
    }

    public synchronized boolean beginPark() {
        if (!canPark(phase)) {
            return false;
        }
        phase = Phase.PARKING;
        return true;
    }

    public synchronized boolean parked() {
        return move(Phase.PARKING, Phase.PARKED);
    }

    public synchronized boolean beginRearm() {
        if (!canRearm(phase, writerAbandoned)) {
            return false;
        }
        phase = Phase.REARMING;
        return true;
    }

    public synchronized boolean rearmed() {
        return move(Phase.REARMING, Phase.PREPARED);
    }

    public synchronized boolean rearmFailed() {
        return move(Phase.REARMING, Phase.PARKED);
    }

    public synchronized Phase release() {
        Phase was = phase;
        phase = Phase.RELEASED;
        return was;
    }

    public synchronized void noteWriterAbandoned() {
        writerAbandoned = true;
    }

    public synchronized Phase phase() {
        return phase;
    }

    public synchronized boolean writerAbandoned() {
        return writerAbandoned;
    }

    @Override
    public synchronized String toString() {
        return writerAbandoned ? phase.name() + ", writer abandoned" : phase.name();
    }

    private boolean move(Phase from, Phase to) {
        if (phase != from) {
            return false;
        }
        phase = to;
        return true;
    }
}
