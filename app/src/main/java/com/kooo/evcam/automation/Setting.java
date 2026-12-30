/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import com.kooo.evcam.button.CarMoves;
import com.kooo.evcam.telemetry.Signal;

public enum Setting {
    SENTRY("sentry", CarMoves.Target.SENTRY, new String[]{"on", "off"}, new int[]{1, 0}, 0),
    DRIVE_MODE("drive_mode", CarMoves.Target.DRIVE_MODE, new String[]{"comfort", "standard", "sport", "snow"},
            new int[]{Signal.DRIVE_MODE_COMFORT, Signal.DRIVE_MODE_STANDARD, Signal.DRIVE_MODE_SPORT,
                    Signal.DRIVE_MODE_SNOW}, Setting.PARK_ONLY),
    CIRCULATION("circulation", CarMoves.Target.CIRCULATION, new String[]{"auto", "outer", "inner"},
            new int[]{CarMoves.CIRCULATION_AUTO, CarMoves.CIRCULATION_OUTER, CarMoves.CIRCULATION_INNER}, 0),
    REAR_CLIMATE("rear_climate", CarMoves.Target.REAR_CLIMATE, new String[]{"on", "off"}, new int[]{1, 0}, 0),
    HILL_DESCENT("hill_descent", CarMoves.Target.HILL_DESCENT, new String[]{"on", "off"}, new int[]{1, 0},
            Setting.WAIT_AVAILABLE),
    TAILGATE_LIMIT("tailgate_limit", CarMoves.Target.TAILGATE_LIMIT, CarMoves.TAILGATE_MIN, CarMoves.TAILGATE_MAX,
            Setting.PARK_ONLY | Setting.ONCE),
    LOW_SPEED_BRAKING("low_speed_braking", CarMoves.Target.LOW_SPEED_BRAKING, new String[]{"on", "off"},
            new int[]{1, 0}, Setting.SAFETY),
    FRONT_CLIMATE("front_climate", CarMoves.Target.FRONT_CLIMATE, new String[]{"on", "off"}, new int[]{1, 0},
            Setting.READ_ONLY),
    PARK_COMFORT("park_comfort", CarMoves.Target.PARK_COMFORT, new String[]{"on", "off"}, new int[]{1, 0},
            Setting.PARK_ONLY);

    static final int PARK_ONLY = 1;
    static final int WAIT_AVAILABLE = 2;
    static final int SAFETY = 4;
    static final int READ_ONLY = 8;
    static final int ONCE = 16;

    public final String key;
    public final CarMoves.Target target;
    private final String[] keys;
    private final int[] codes;
    private final int min;
    private final int max;
    private final int flags;

    Setting(String key, CarMoves.Target target, String[] keys, int[] codes, int flags) {
        this.key = key;
        this.target = target;
        this.keys = keys;
        this.codes = codes;
        this.min = 0;
        this.max = 0;
        this.flags = flags;
    }

    Setting(String key, CarMoves.Target target, int min, int max, int flags) {
        this.key = key;
        this.target = target;
        this.keys = null;
        this.codes = null;
        this.min = min;
        this.max = max;
        this.flags = flags;
    }

    public boolean range() {
        return keys == null;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public String[] valueNames() {
        return keys == null ? new String[0] : keys.clone();
    }

    public Integer code(String value) {
        if (keys == null) {
            try {
                int n = Integer.parseInt(value);
                return n >= min && n <= max ? n : null;
            } catch (NumberFormatException | NullPointerException e) {
                return null;
            }
        }
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(value)) {
                return codes[i];
            }
        }
        return null;
    }

    public String value(Integer code) {
        if (code == null) {
            return null;
        }
        if (keys == null) {
            return code >= min && code <= max ? String.valueOf(code) : null;
        }
        for (int i = 0; i < codes.length; i++) {
            if (codes[i] == code) {
                return keys[i];
            }
        }
        return null;
    }

    public boolean parkOnly() {
        return (flags & PARK_ONLY) != 0;
    }

    public boolean waitsUntilAvailable() {
        return (flags & WAIT_AVAILABLE) != 0;
    }

    public boolean readOnly() {
        return (flags & READ_ONLY) != 0;
    }

    int maxWrites() {
        return (flags & ONCE) != 0 ? 1 : RunRules.MAX_WRITES;
    }

    public boolean restorable() {
        return (flags & ONCE) == 0;
    }

    public boolean isSafetyOff(String value) {
        return (flags & SAFETY) != 0 && "off".equals(value);
    }

    public static Setting of(String key) {
        for (Setting s : values()) {
            if (s.key.equals(key)) {
                return s;
            }
        }
        return null;
    }
}
