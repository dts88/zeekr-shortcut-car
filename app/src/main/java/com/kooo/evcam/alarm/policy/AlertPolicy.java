/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm.policy;

public final class AlertPolicy {

    public static final long COOLDOWN_MS = 60_000L;

    public static final int MAX_PER_HOUR = 6;

    public static final long FAILURE_BACKOFF_MS = 5 * 60_000L;

    public enum Decision {
        ALLOW,
        OFF,
        NOT_PARKED,
        NOT_ARMED,
        COOLDOWN,
        HOURLY_CAP,
        FAILURE_BACKOFF
    }

    private boolean enabled;
    private boolean configured;
    private boolean parked;
    private boolean armed;
    private long lastSentAt;
    private long hourStart;
    private int sentThisHour;
    private long failureUntilMs;

    public AlertPolicy(boolean enabled) {
        this.enabled = enabled;
    }

    public synchronized void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public synchronized void setConfigured(boolean configured) {
        this.configured = configured;
    }

    public synchronized void setParked(boolean parked) {
        this.parked = parked;
    }

    public synchronized void setArmed(boolean armed) {
        this.armed = armed;
    }

    public synchronized Decision decide(long nowMs) {
        return decideLocked(nowMs);
    }

    public synchronized Decision reserve(long nowMs) {
        Decision decision = decideLocked(nowMs);
        if (decision == Decision.ALLOW) {
            noteSentLocked(nowMs);
        }
        return decision;
    }

    private Decision decideLocked(long nowMs) {
        if (!enabled || !configured) {
            return Decision.OFF;
        }
        if (!parked) {
            return Decision.NOT_PARKED;
        }
        if (!armed) {
            return Decision.NOT_ARMED;
        }
        rotateHour(nowMs);
        if (sentThisHour >= MAX_PER_HOUR) {
            return Decision.HOURLY_CAP;
        }
        if (failureUntilMs != 0 && nowMs < failureUntilMs) {
            return Decision.FAILURE_BACKOFF;
        }
        if (lastSentAt != 0 && nowMs - lastSentAt < COOLDOWN_MS) {
            return Decision.COOLDOWN;
        }
        return Decision.ALLOW;
    }

    public synchronized void noteSent(long nowMs) {
        noteSentLocked(nowMs);
    }

    private void noteSentLocked(long nowMs) {
        rotateHour(nowMs);
        lastSentAt = nowMs;
        sentThisHour++;
    }

    public synchronized void noteFailure(long nowMs) {
        failureUntilMs = nowMs + FAILURE_BACKOFF_MS;
    }

    public synchronized long lastSentAt() {
        return lastSentAt;
    }

    public synchronized int sentThisHour(long nowMs) {
        rotateHour(nowMs);
        return sentThisHour;
    }

    public synchronized long cooldownLeftMs(long nowMs) {
        long left = 0;
        if (failureUntilMs != 0) {
            left = Math.max(left, failureUntilMs - nowMs);
        }
        if (lastSentAt != 0) {
            left = Math.max(left, COOLDOWN_MS - (nowMs - lastSentAt));
        }
        return Math.max(0, left);
    }

    private void rotateHour(long nowMs) {
        if (hourStart == 0 || nowMs - hourStart >= 3_600_000L) {
            hourStart = nowMs;
            sentThisHour = 0;
        }
    }
}
