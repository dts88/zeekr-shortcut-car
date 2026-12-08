/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

final class RemoteMove {

    static final long QUIET_MS = 60_000L;

    enum Change { NONE, STARTED, ENDED }

    enum End { PERSON, SLEEP, QUIET }

    private boolean active;
    private long startedAt;
    private long endedAt;
    private End end;
    private long stillSince;
    private String gear;
    private Boolean powered;
    private int drive;
    private int reverse;
    private int neutral;
    private int powerOn;
    private int powerOff;
    private Integer sentryAtStart;
    private Integer sentryNow;

    Change readings(boolean dark, boolean androidOff, String gear, Boolean seatTaken, Boolean ignitionLow,
                    Integer sentry, long now) {
        if (!active) {
            if (!dark || androidOff || gear == null || "P".equals(gear) || !Boolean.FALSE.equals(seatTaken)) {
                return Change.NONE;
            }
            start(gear, ignitionLow, sentry, now);
            return Change.STARTED;
        }
        if (stillSince != 0 && now - stillSince >= QUIET_MS) {
            return finish(End.QUIET, stillSince);
        }
        if (!dark) {
            return finish(End.PERSON, now);
        }
        if (androidOff) {
            return finish(End.SLEEP, now);
        }
        if (gear != null && !gear.equals(this.gear)) {
            count(gear);
            this.gear = gear;
        }
        if (ignitionLow != null) {
            boolean on = !ignitionLow;
            if (powered != null && powered != on) {
                if (on) {
                    powerOn++;
                } else {
                    powerOff++;
                }
            }
            powered = on;
        }
        if (sentry != null) {
            sentryNow = sentry;
        }
        boolean still = "P".equals(this.gear) && Boolean.FALSE.equals(powered);
        if (!still) {
            stillSince = 0;
        } else if (stillSince == 0) {
            stillSince = now;
        }
        return Change.NONE;
    }

    Change headUnitSleeps(long now) {
        if (!active) {
            return Change.NONE;
        }
        return finish(stillSince != 0 && now - stillSince >= QUIET_MS ? End.QUIET : End.SLEEP,
                stillSince != 0 && now - stillSince >= QUIET_MS ? stillSince : now);
    }

    boolean active() {
        return active;
    }

    String gear() {
        return gear;
    }

    End end() {
        return end;
    }

    long durationMs(long now) {
        return (active ? now : endedAt) - startedAt;
    }

    long quietLagMs(long now) {
        return end == End.QUIET ? Math.max(0, now - endedAt) : 0;
    }

    int drive() {
        return drive;
    }

    int reverse() {
        return reverse;
    }

    int neutral() {
        return neutral;
    }

    int powerOn() {
        return powerOn;
    }

    int powerOff() {
        return powerOff;
    }

    String sentryAtStart() {
        return sentryText(sentryAtStart);
    }

    String sentryNow() {
        return sentryText(sentryNow);
    }

    static String sentryText(Integer code) {
        return com.kooo.evcam.telemetry.Sentry.token(code);
    }

    private void start(String gear, Boolean ignitionLow, Integer sentry, long now) {
        active = true;
        startedAt = now;
        endedAt = 0;
        end = null;
        stillSince = 0;
        this.gear = gear;
        powered = ignitionLow == null ? null : !ignitionLow;
        drive = 0;
        reverse = 0;
        neutral = 0;
        powerOn = 0;
        powerOff = 0;
        count(gear);
        sentryAtStart = sentry;
        sentryNow = sentry;
    }

    private void count(String gear) {
        switch (gear) {
            case "D":
                drive++;
                break;
            case "R":
                reverse++;
                break;
            case "N":
                neutral++;
                break;
            default:
                break;
        }
    }

    private Change finish(End how, long at) {
        active = false;
        end = how;
        endedAt = Math.max(startedAt, at);
        return Change.ENDED;
    }
}
