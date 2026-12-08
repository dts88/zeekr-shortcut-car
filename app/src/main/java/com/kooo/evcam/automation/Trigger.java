/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import java.util.Objects;

public final class Trigger {

    public enum Kind {
        GET_IN, GEAR, STATE, ARRIVE, LEAVE
    }

    public final Kind kind;
    public final String gear;
    public final Setting setting;
    public final String value;
    public final String place;

    private Trigger(Kind kind, String gear, Setting setting, String value, String place) {
        this.kind = kind;
        this.gear = gear;
        this.setting = setting;
        this.value = value;
        this.place = place;
    }

    public static Trigger getIn() {
        return new Trigger(Kind.GET_IN, null, null, null, null);
    }

    public static Trigger gear(String gear) {
        return isGear(gear) ? new Trigger(Kind.GEAR, gear, null, null, null) : null;
    }

    public static Trigger state(Setting setting, String value) {
        return setting != null && !setting.range() && setting.code(value) != null
                ? new Trigger(Kind.STATE, null, setting, value, null) : null;
    }

    public static Trigger arrive(String place) {
        return place != null && !place.isEmpty() ? new Trigger(Kind.ARRIVE, null, null, null, place) : null;
    }

    public static Trigger leave(String place) {
        return place != null && !place.isEmpty() ? new Trigger(Kind.LEAVE, null, null, null, place) : null;
    }

    public boolean endsWhileLit() {
        return kind == Kind.GEAR || kind == Kind.STATE || kind == Kind.ARRIVE;
    }

    public String describe() {
        switch (kind) {
            case GET_IN:
                return "get-in";
            case GEAR:
                return "gear " + gear;
            case ARRIVE:
                return "arrive " + place;
            case LEAVE:
                return "leave " + place;
            default:
                return setting.key + "->" + value;
        }
    }

    static boolean isGear(String gear) {
        return "P".equals(gear) || "R".equals(gear) || "N".equals(gear) || "D".equals(gear);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Trigger)) {
            return false;
        }
        Trigger t = (Trigger) o;
        return kind == t.kind && Objects.equals(gear, t.gear) && setting == t.setting && Objects.equals(value, t.value)
                && Objects.equals(place, t.place);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, gear, setting, value, place);
    }

    @Override
    public String toString() {
        return describe();
    }
}
