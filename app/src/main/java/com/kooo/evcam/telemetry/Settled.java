/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

/**
 * 稳住了才算：读数变了要持续 {@link #settleMs} 才换过去，中途跳回来的不算（后排座位有没有人，
 * {@link VehicleStateMapper#SEAT_SETTLE_MS}：坐下时有不到 0.15 秒的反跳）。
 *
 * <p>第一个读数马上算（刚连上，或者读不到之后又读到）；读不到马上算读不到，不等。和 {@link MinimumOn} 是一对：
 * 那个让一闪而过的至少显示一阵，这个让一闪而过的不显示。</p>
 *
 * <p>到点要有人再算一次才会换：要等多久由 {@link VehicleStateMapper#republishAfterMs} 告诉来源。</p>
 */
final class Settled {

    private final long settleMs;
    /** 此刻算数的（null = 读不到）。 */
    private Boolean shown;
    /** 有一个和 {@link #shown} 不一样的读数正在等着稳住。 */
    private boolean pending;
    /** 那个读数从什么时候起。 */
    private long since;

    Settled(long settleMs) {
        this.settleMs = settleMs;
    }

    Boolean update(long nowMs, Boolean raw) {
        if (raw == null || shown == null || raw.equals(shown)) {
            shown = raw;
            pending = false;
        } else if (!pending) {
            pending = true;
            since = nowMs;
        } else if (nowMs - since >= settleMs) {
            shown = raw;
            pending = false;
        }
        return shown;
    }
}
