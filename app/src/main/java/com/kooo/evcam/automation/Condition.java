/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.automation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

public final class Condition {

    public enum Kind {
        GEAR_IS,
        BATTERY_AT_LEAST,
        BATTERY_BELOW,
        STATE_IS,
        TIME_BETWEEN,
        WEEKDAYS,
        IN_PLACES,
        NOT_IN_PLACES
    }

    public final Kind kind;
    public final String gear;
    public final int number;
    public final Setting setting;
    public final String value;
    public final int from;
    public final int to;
    public final int days;
    public final List<String> places;

    private Condition(Kind kind, String gear, int number, Setting setting, String value, int from, int to, int days) {
        this(kind, gear, number, setting, value, from, to, days, Collections.emptyList());
    }

    private Condition(Kind kind, String gear, int number, Setting setting, String value, int from, int to, int days,
                      List<String> places) {
        this.kind = kind;
        this.gear = gear;
        this.number = number;
        this.setting = setting;
        this.value = value;
        this.from = from;
        this.to = to;
        this.days = days;
        this.places = places;
    }

    public static Condition gearIs(String gear) {
        return Trigger.isGear(gear) ? new Condition(Kind.GEAR_IS, gear, 0, null, null, 0, 0, 0) : null;
    }

    public static Condition batteryAtLeast(int percent) {
        return percent >= 0 && percent <= 100
                ? new Condition(Kind.BATTERY_AT_LEAST, null, percent, null, null, 0, 0, 0) : null;
    }

    public static Condition batteryBelow(int percent) {
        return percent >= 0 && percent <= 100
                ? new Condition(Kind.BATTERY_BELOW, null, percent, null, null, 0, 0, 0) : null;
    }

    public static Condition stateIs(Setting setting, String value) {
        return setting != null && !setting.range() && setting.code(value) != null
                ? new Condition(Kind.STATE_IS, null, 0, setting, value, 0, 0, 0) : null;
    }

    public static Condition timeBetween(int from, int to) {
        return from >= 0 && from < 1440 && to >= 0 && to < 1440 && from != to
                ? new Condition(Kind.TIME_BETWEEN, null, 0, null, null, from, to, 0) : null;
    }

    public static Condition weekdays(int days) {
        int d = days & 0x7F;
        return d != 0 ? new Condition(Kind.WEEKDAYS, null, 0, null, null, 0, 0, d) : null;
    }

    public static Condition inPlaces(List<String> places) {
        List<String> ids = ids(places);
        return ids == null ? null : new Condition(Kind.IN_PLACES, null, 0, null, null, 0, 0, 0, ids);
    }

    public static Condition notInPlaces(List<String> places) {
        List<String> ids = ids(places);
        return ids == null ? null : new Condition(Kind.NOT_IN_PLACES, null, 0, null, null, 0, 0, 0, ids);
    }

    private static List<String> ids(List<String> places) {
        if (places == null) {
            return null;
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String id : places) {
            if (id != null && !id.isEmpty()) {
                set.add(id);
            }
        }
        return set.isEmpty() ? null : Collections.unmodifiableList(new ArrayList<>(set));
    }

    Condition withoutPlace(String id) {
        if (places.isEmpty()) {
            return this;
        }
        List<String> rest = new ArrayList<>(places);
        rest.remove(id);
        return kind == Kind.IN_PLACES ? inPlaces(rest) : notInPlaces(rest);
    }

    interface Facts {
        String gear();

        Integer battery();

        Integer state(Setting setting);

        int minuteOfDay();

        int weekday();

        Boolean inPlace(String id);
    }

    Boolean holds(Facts facts) {
        switch (kind) {
            case GEAR_IS: {
                String g = facts.gear();
                return g == null ? null : gear.equals(g);
            }
            case BATTERY_AT_LEAST: {
                Integer b = facts.battery();
                return b == null ? null : b >= number;
            }
            case BATTERY_BELOW: {
                Integer b = facts.battery();
                return b == null ? null : b < number;
            }
            case STATE_IS: {
                Integer v = facts.state(setting);
                return v == null ? null : v.equals(setting.code(value));
            }
            case TIME_BETWEEN: {
                int m = facts.minuteOfDay();
                return from < to ? m >= from && m < to : m >= from || m < to;
            }
            case IN_PLACES:
            case NOT_IN_PLACES: {
                boolean unsure = false;
                for (String id : places) {
                    Boolean in = facts.inPlace(id);
                    if (Boolean.TRUE.equals(in)) {
                        return kind == Kind.IN_PLACES;
                    }
                    unsure |= in == null;
                }
                return unsure ? null : kind == Kind.NOT_IN_PLACES;
            }
            default:
                return (days & (1 << facts.weekday())) != 0;
        }
    }

    boolean needsPlace() {
        return !places.isEmpty();
    }

    boolean needsBattery() {
        return kind == Kind.BATTERY_AT_LEAST || kind == Kind.BATTERY_BELOW;
    }

    public String describe() {
        switch (kind) {
            case GEAR_IS:
                return "gear=" + gear;
            case BATTERY_AT_LEAST:
                return "battery>=" + number;
            case BATTERY_BELOW:
                return "battery<" + number;
            case STATE_IS:
                return setting.key + "=" + value;
            case TIME_BETWEEN:
                return String.format(java.util.Locale.US, "%02d:%02d-%02d:%02d", from / 60, from % 60, to / 60, to % 60);
            case IN_PLACES:
                return "in " + String.join("|", places);
            case NOT_IN_PLACES:
                return "not in " + String.join("|", places);
            default:
                return "days=" + Integer.toBinaryString(days);
        }
    }
}
