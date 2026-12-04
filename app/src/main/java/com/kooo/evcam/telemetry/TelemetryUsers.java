/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class TelemetryUsers {

    enum Change {
        NONE,
        START_CORE,
        START_FULL,
        FLOATS_ON,
        FLOATS_OFF,
        STOP
    }

    private boolean core;
    private boolean parked;
    private final Set<String> full = new LinkedHashSet<>();

    Change keepCore() {
        if (core) {
            return Change.NONE;
        }
        core = true;
        return full.isEmpty() ? Change.START_CORE : Change.NONE;
    }

    Change acquire(String who) {
        boolean first = full.isEmpty();
        if (!full.add(who) || !first) {
            return Change.NONE;
        }
        if (core && parked) {
            return Change.NONE;
        }
        return core ? Change.FLOATS_ON : Change.START_FULL;
    }

    Change release(String who) {
        if (!full.remove(who) || !full.isEmpty()) {
            return Change.NONE;
        }
        if (core && parked) {
            return Change.NONE;
        }
        return core ? Change.FLOATS_OFF : Change.STOP;
    }

    Change park() {
        if (parked) {
            return Change.NONE;
        }
        parked = true;
        return core && !full.isEmpty() ? Change.FLOATS_OFF : Change.NONE;
    }

    Change unpark() {
        if (!parked) {
            return Change.NONE;
        }
        parked = false;
        return core && !full.isEmpty() ? Change.FLOATS_ON : Change.NONE;
    }

    boolean full() {
        return !full.isEmpty() && !(core && parked);
    }

    boolean parked() {
        return parked;
    }

    boolean core() {
        return core;
    }

    List<String> names() {
        return new ArrayList<>(full);
    }
}
