/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;
import com.kooo.evcam.automation.Change;
import com.kooo.evcam.automation.Condition;
import com.kooo.evcam.automation.Place;
import com.kooo.evcam.automation.PlaceStore;
import com.kooo.evcam.automation.Rule;
import com.kooo.evcam.automation.Setting;
import com.kooo.evcam.automation.Trigger;
import com.kooo.evcam.button.DeviceLabel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

final class AutomationTexts {

    private AutomationTexts() {
    }

    static String settingName(Context c, Setting s) {
        switch (s) {
            case SENTRY:
                return c.getString(R.string.auto_setting_sentry);
            case DRIVE_MODE:
                return c.getString(R.string.auto_setting_drive_mode);
            case CIRCULATION:
                return c.getString(R.string.auto_setting_circulation);
            case REAR_CLIMATE:
                return c.getString(R.string.auto_setting_rear_climate);
            case HILL_DESCENT:
                return c.getString(R.string.auto_setting_hill_descent);
            case LOW_SPEED_BRAKING:
                return c.getString(R.string.auto_setting_low_speed_braking);
            case TAILGATE_LIMIT:
                return c.getString(R.string.auto_setting_tailgate_limit);
            case PARK_COMFORT:
                return c.getString(R.string.auto_setting_park_comfort);
            case FRONT_CLIMATE:
            default:
                return c.getString(R.string.auto_setting_front_climate);
        }
    }

    static String valueName(Context c, String value) {
        switch (value) {
            case "on":
                return c.getString(R.string.auto_value_on);
            case "off":
                return c.getString(R.string.auto_value_off);
            case "comfort":
                return c.getString(R.string.auto_value_comfort);
            case "standard":
                return c.getString(R.string.auto_value_standard);
            case "sport":
                return c.getString(R.string.auto_value_sport);
            case "snow":
                return c.getString(R.string.auto_value_snow);
            case "auto":
                return c.getString(R.string.auto_value_auto);
            case "outer":
                return c.getString(R.string.auto_value_outer);
            case "inner":
                return c.getString(R.string.auto_value_inner);
            default:
                return value;
        }
    }

    static boolean onOff(Setting s) {
        String[] values = s.valueNames();
        return values.length == 2 && "on".equals(values[0]) && "off".equals(values[1]);
    }

    private static String opposite(String value) {
        return "on".equals(value) ? "off" : "on";
    }

    private static String placesJson;
    private static List<Place> placesParsed = new ArrayList<>();

    static synchronized List<Place> places(Context c) {
        String json = new AppConfig(c).getAutomationPlaces();
        if (!json.equals(placesJson)) {
            placesJson = json;
            placesParsed = PlaceStore.parse(json);
        }
        return placesParsed;
    }

    static String placeName(Context c, String id) {
        List<Place> places = places(c);
        int i = PlaceStore.indexOf(places, id);
        if (i < 0) {
            return c.getString(R.string.auto_place_deleted);
        }
        return placeName(c, places.get(i), i);
    }

    static String placeName(Context c, Place p, int index) {
        return p.name.isEmpty() ? c.getString(R.string.auto_place_default_name, index + 1) : p.name;
    }

    static String placeNames(Context c, List<String> ids) {
        return placeNames(c, ids, id -> placeName(c, id));
    }

    static String placeNames(Context c, List<String> ids, Function<String, String> names) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            out.add(names.apply(id));
        }
        return String.join(c.getString(R.string.auto_list_sep), out);
    }

    static String center(double lat, double lon) {
        return String.format(Locale.ROOT, "%.4f, %.4f", lat, lon);
    }

    static String centerShown(double lat, double lon) {
        return "\u2066" + center(lat, lon) + "\u2069";
    }

    static double[] parseCenter(String text) {
        if (text == null) {
            return null;
        }
        String[] parts = text.trim().split("\\s*[,，]\\s*|\\s+");
        if (parts.length != 2) {
            return null;
        }
        try {
            double lat = Double.parseDouble(parts[0]);
            double lon = Double.parseDouble(parts[1]);
            return Place.validLatitude(lat) && Place.validLongitude(lon) ? new double[] {lat, lon} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String trigger(Context c, Trigger t) {
        return trigger(c, t, id -> placeName(c, id));
    }

    static String trigger(Context c, Trigger t, Function<String, String> names) {
        switch (t.kind) {
            case GET_IN:
                return c.getString(R.string.auto_trigger_get_in);
            case GEAR:
                return c.getString(R.string.auto_trigger_gear, t.gear);
            case ARRIVE:
                return c.getString(R.string.auto_trigger_arrive, names.apply(t.place));
            case LEAVE:
                return c.getString(R.string.auto_trigger_leave, names.apply(t.place));
            case STATE:
            default:
                return onOff(t.setting)
                        ? c.getString(R.string.auto_trigger_state_switch, settingName(c, t.setting), valueName(c, t.value))
                        : c.getString(R.string.auto_trigger_state_value, settingName(c, t.setting), valueName(c, t.value));
        }
    }

    static boolean ends(Trigger t) {
        return t != null && t.endsWhileLit();
    }

    static String end(Context c, Trigger t) {
        return end(c, t, id -> placeName(c, id));
    }

    static String end(Context c, Trigger t, Function<String, String> names) {
        if (!ends(t)) {
            return null;
        }
        if (t.kind == Trigger.Kind.GEAR) {
            return c.getString(R.string.auto_end_gear, t.gear);
        }
        if (t.kind == Trigger.Kind.ARRIVE) {
            return c.getString(R.string.auto_end_arrive, names.apply(t.place));
        }
        return onOff(t.setting)
                ? c.getString(R.string.auto_end_state_switch, settingName(c, t.setting), valueName(c, opposite(t.value)))
                : c.getString(R.string.auto_end_state_value, settingName(c, t.setting), valueName(c, t.value));
    }

    static String condition(Context c, Condition k) {
        return condition(c, k, id -> placeName(c, id));
    }

    static String condition(Context c, Condition k, Function<String, String> names) {
        switch (k.kind) {
            case GEAR_IS:
                return c.getString(R.string.auto_cond_gear, k.gear);
            case BATTERY_AT_LEAST:
                return c.getString(R.string.auto_cond_battery_at_least, k.number);
            case BATTERY_BELOW:
                return c.getString(R.string.auto_cond_battery_below, k.number);
            case TIME_BETWEEN:
                return c.getString(R.string.auto_cond_time, time(k.from), time(k.to));
            case WEEKDAYS:
                return days(c, k.days);
            case IN_PLACES:
                return c.getString(R.string.auto_cond_in_places, placeNames(c, k.places, names));
            case NOT_IN_PLACES:
                return c.getString(R.string.auto_cond_not_in_places, placeNames(c, k.places, names));
            case STATE_IS:
            default:
                return onOff(k.setting)
                        ? c.getString(R.string.auto_cond_state_switch, settingName(c, k.setting), valueName(c, k.value))
                        : c.getString(R.string.auto_cond_state_value, settingName(c, k.setting), valueName(c, k.value));
        }
    }

    static String change(Context c, Change ch) {
        String value = ch.setting.range() ? c.getString(R.string.auto_value_percent, ch.value) : valueName(c, ch.value);
        return c.getString(R.string.auto_change, settingName(c, ch.setting), value);
    }

    static String time(int minuteOfDay) {
        return String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    static String days(Context c, int mask) {
        int d = mask & 0x7F;
        if (d == 0x7F) {
            return c.getString(R.string.auto_days_every);
        }
        if (d == 0x1F) {
            return c.getString(R.string.auto_days_weekdays);
        }
        if (d == 0x60) {
            return c.getString(R.string.auto_days_weekend);
        }
        String[] names = c.getResources().getStringArray(R.array.auto_day_names);
        List<String> picked = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            if ((d & (1 << i)) != 0) {
                picked.add(names[i]);
            }
        }
        return String.join(c.getString(R.string.auto_list_sep), picked);
    }

    static String defaultName(Context c, Rule r) {
        return r.changes.isEmpty() ? c.getString(R.string.auto_template_blank) : change(c, r.changes.get(0));
    }

    static String givenName(Rule r) {
        return r.name == null ? "" : DeviceLabel.clean(r.name);
    }

    static String title(Context c, Rule r) {
        String given = givenName(r);
        return given.isEmpty() ? defaultName(c, r) : given;
    }

    static String summary(Context c, Rule r) {
        List<String> parts = new ArrayList<>();
        parts.add(c.getString(R.string.auto_when, trigger(c, r.trigger)));
        for (Condition k : r.conditions) {
            parts.add(condition(c, k));
        }
        if (!givenName(r).isEmpty()) {
            List<String> changes = new ArrayList<>();
            for (Change ch : r.changes) {
                changes.add(change(c, ch));
            }
            parts.add(String.join(c.getString(R.string.auto_list_sep), changes));
        }
        String end = end(c, r.trigger);
        if (end != null && r.restores()) {
            parts.add(c.getString(R.string.auto_restore_short, end));
        }
        return String.join(c.getString(R.string.auto_summary_sep), parts);
    }

    static String restoreSummary(Context c, Rule r) {
        String end = end(c, r.trigger);
        boolean safety = hasSafetyOff(r);
        return c.getString(safety ? R.string.auto_restore_summary_safety : R.string.auto_restore_summary,
                end == null ? "" : end);
    }

    static boolean hasSafetyOff(Rule r) {
        return r.hasSafetyOff();
    }
}
