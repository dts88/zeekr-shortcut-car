/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

public final class Heartbeat {

    private volatile long lastMs;
    private volatile long count;
    private volatile boolean armed;

    private volatile String task;
    private volatile long taskSinceMs;

    private volatile String slowestOp;
    private volatile long slowestOpMs = -1L;

    private long markMs = -1L;
    private long markCount;

    public void beat(long nowMs) {
        lastMs = nowMs;
        count++;
    }

    public void arm(long nowMs, long graceMs) {
        rebase(nowMs, graceMs);
        armed = true;
    }

    public void rebase(long nowMs, long graceMs) {
        lastMs = nowMs + Math.max(0L, graceMs);
    }

    public void disarm() {
        armed = false;
    }

    public boolean isArmed() {
        return armed;
    }

    public long ageMs(long nowMs) {
        return nowMs - lastMs;
    }

    public long count() {
        return count;
    }

    public void beginTask(String name, long nowMs) {
        taskSinceMs = nowMs;
        task = name;
    }

    public void endTask() {
        task = null;
    }

    public String task() {
        return task;
    }

    public long taskAgeMs(long nowMs) {
        return nowMs - taskSinceMs;
    }

    public void noteOp(String name, long tookMs) {
        if (tookMs > slowestOpMs) {
            slowestOpMs = tookMs;
            slowestOp = name;
        }
    }

    public String takeSlowestOp() {
        String name = slowestOp;
        long took = slowestOpMs;
        slowestOp = null;
        slowestOpMs = -1L;
        return name == null ? null : name + " " + took + "ms";
    }

    public float takeRate(long nowMs) {
        long c = count;
        if (markMs < 0 || nowMs <= markMs) {
            markMs = nowMs;
            markCount = c;
            return -1f;
        }
        float rate = (c - markCount) * 1000f / (nowMs - markMs);
        markMs = nowMs;
        markCount = c;
        return rate;
    }
}
