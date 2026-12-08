/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import java.util.ArrayList;
import java.util.List;

public final class CameraRound {

    public enum Phase {
        OPENING,
        OPEN,
        CLOSING,
        LOSING
    }

    public enum Action {
        ADOPT,
        OPEN_FAILED,
        LOST,
        CLOSE_LATE,
        IGNORE,
        STRAY
    }

    public static final class Call {
        enum State {
            CALLING,
            PENDING,
            THREW,
            ANSWERED
        }

        State state = State.CALLING;

        boolean outstanding() {
            return state == State.CALLING || state == State.PENDING;
        }
    }

    public static final class Status {
        public final Phase phase;
        public final long outstandingSince;
        public final boolean inOpenCamera;
        public final boolean openPending;
        public final boolean cancelled;

        Status(Phase phase, long outstandingSince, boolean inOpenCamera, boolean openPending, boolean cancelled) {
            this.phase = phase;
            this.outstandingSince = outstandingSince;
            this.inOpenCamera = inOpenCamera;
            this.openPending = openPending;
            this.cancelled = cancelled;
        }

        public boolean closing() {
            return phase == Phase.CLOSING || phase == Phase.LOSING;
        }

        public String kinds() {
            StringBuilder sb = new StringBuilder();
            switch (phase) {
                case OPENING:
                    sb.append("opening");
                    break;
                case CLOSING:
                    sb.append("closing");
                    break;
                case LOSING:
                    sb.append("closing-lost");
                    break;
                default:
                    break;
            }
            if (phase != Phase.OPEN) {
                if (inOpenCamera) {
                    sb.append(" openCamera");
                } else if (openPending) {
                    sb.append(" open-pending");
                }
            }
            return sb.toString();
        }
    }

    public final int number;
    public final String cameraId;
    final Object owner;
    public final String ownerKey;
    public final long since;

    private boolean beforeCall = true;
    private Call current;
    private final List<Object> devices = new ArrayList<>();
    private Object adopted;
    private Object losing;
    private int jobs;
    private boolean cancelled;
    private boolean kicked;
    private boolean lost;
    private long outstandingSince;
    private boolean ended;

    CameraRound(int number, String cameraId, Object owner, String ownerKey, long now) {
        this.number = number;
        this.cameraId = cameraId;
        this.owner = owner;
        this.ownerKey = ownerKey;
        this.since = now;
        this.outstandingSince = now;
    }

    synchronized Call beginCall(long now) {
        beforeCall = false;
        if (cancelled || ended) {
            touch(now);
            return null;
        }
        current = new Call();
        touch(now);
        return current;
    }

    synchronized void noCall(long now) {
        beforeCall = false;
        touch(now);
    }

    synchronized void returned(Call call, long now) {
        if (call.state == Call.State.CALLING) {
            call.state = Call.State.PENDING;
        }
        touch(now);
    }

    synchronized void threw(Call call, long now) {
        if (call.state == Call.State.CALLING) {
            call.state = Call.State.THREW;
        }
        touch(now);
    }

    synchronized Action opened(Call call, Object device, long now) {
        Action action;
        if (ended || call.state == Call.State.THREW) {
            action = Action.STRAY;
        } else if (call.outstanding()) {
            call.state = Call.State.ANSWERED;
            received(device);
            if (!cancelled) {
                adopted = device;
                action = Action.ADOPT;
            } else {
                action = Action.CLOSE_LATE;
            }
        } else {
            action = holds(device) ? Action.IGNORE : Action.STRAY;
        }
        touch(now);
        return action;
    }

    synchronized Action failed(Call call, Object device, boolean kicked, long now) {
        Action action;
        if (ended || call.state == Call.State.THREW) {
            action = Action.STRAY;
        } else if (call.outstanding()) {
            call.state = Call.State.ANSWERED;
            received(device);
            action = cancelled ? Action.CLOSE_LATE : Action.OPEN_FAILED;
        } else if (device != null && device == adopted) {
            adopted = null;
            losing = device;
            this.kicked = kicked;
            lost = true;
            action = Action.LOST;
        } else {
            action = holds(device) ? Action.IGNORE : Action.STRAY;
        }
        touch(now);
        return action;
    }

    synchronized void closed(Object device, long now) {
        for (int i = 0; i < devices.size(); i++) {
            if (devices.get(i) == device) {
                devices.remove(i);
                break;
            }
        }
        if (adopted == device) {
            adopted = null;
        }
        if (losing == device) {
            losing = null;
            kicked = false;
        }
        touch(now);
    }

    synchronized boolean closeRequested(long now) {
        if (ended) {
            return false;
        }
        cancelled = true;
        jobs++;
        adopted = null;
        touch(now);
        return true;
    }

    synchronized void closeDone(long now) {
        if (jobs > 0) {
            jobs--;
        }
        touch(now);
    }

    synchronized boolean takeEnd() {
        if (ended || beforeCall || current != null && current.outstanding() || !devices.isEmpty() || jobs > 0) {
            return false;
        }
        ended = true;
        return true;
    }

    public synchronized boolean ended() {
        return ended;
    }

    public synchronized boolean cancelled() {
        return cancelled;
    }

    public synchronized boolean holdsInService() {
        return losing == null || !kicked;
    }

    public synchronized boolean holdsDevice() {
        return !ended && adopted != null;
    }

    public synchronized boolean closedOut() {
        return cancelled || lost;
    }

    public synchronized Phase phase() {
        return phaseNow();
    }

    public synchronized long outstandingSince() {
        return outstandingSince;
    }

    public synchronized Status status() {
        return new Status(phaseNow(), outstandingSince, current != null && current.state == Call.State.CALLING,
                current != null && current.state == Call.State.PENDING, cancelled);
    }

    private Phase phaseNow() {
        if (losing != null) {
            return Phase.LOSING;
        }
        if (cancelled || holdsOtherThan(adopted)) {
            return Phase.CLOSING;
        }
        if (beforeCall || current != null && current.outstanding()) {
            return Phase.OPENING;
        }
        if (adopted != null) {
            return Phase.OPEN;
        }
        return Phase.CLOSING;
    }

    private void touch(long now) {
        if (ended) {
            return;
        }
        if (phaseNow() == Phase.OPEN) {
            outstandingSince = 0;
        } else if (outstandingSince == 0) {
            outstandingSince = now;
        }
    }

    private void received(Object device) {
        if (device != null && !holds(device)) {
            devices.add(device);
        }
    }

    private boolean holds(Object device) {
        for (Object d : devices) {
            if (d == device) {
                return true;
            }
        }
        return false;
    }

    private boolean holdsOtherThan(Object device) {
        for (Object d : devices) {
            if (d != device) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return "round " + number + " camera " + cameraId + " " + ownerKey + " " + phase();
    }
}
