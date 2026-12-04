/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class SettingSpec {

    public static final class Entry {
        public final String value;
        public final String displayName;
        public final int nameRes;
        public final boolean developerOnly;

        public Entry(String value, String displayName) {
            this(value, displayName, 0);
        }

        public Entry(String value, String displayName, int nameRes) {
            this(value, displayName, nameRes, false);
        }

        private Entry(String value, String displayName, int nameRes, boolean developerOnly) {
            this.value = value;
            this.displayName = displayName;
            this.nameRes = nameRes;
            this.developerOnly = developerOnly;
        }

        public Entry forDevelopers() {
            return new Entry(value, displayName, nameRes, true);
        }
    }

    public final String key;
    public final String label;
    public final String defaultValue;

    private final List<Entry> entries;
    private final SettingSpec forEveryone;

    private SettingSpec(String key, String label, String defaultValue, List<Entry> entries) {
        this.key = key;
        this.label = label;
        this.defaultValue = defaultValue;
        this.entries = Collections.unmodifiableList(entries);
        List<Entry> everyone = new ArrayList<>();
        for (Entry e : entries) {
            if (!e.developerOnly) {
                everyone.add(e);
            }
        }
        this.forEveryone = everyone.size() == entries.size() ? this
                : new SettingSpec(key, label, defaultValue, everyone);
    }

    public static Entry entry(String value, String displayName) {
        return new Entry(value, displayName);
    }

    public static Entry entry(String value, String displayName, int nameRes) {
        return new Entry(value, displayName, nameRes);
    }

    public static SettingSpec of(String key, String label, String defaultValue, Entry... entries) {
        if (entries == null || entries.length == 0) {
            throw new IllegalArgumentException(key + ": 至少要有一个取值");
        }
        List<Entry> list = new ArrayList<>();
        boolean defaultIsValid = false;
        for (Entry e : entries) {
            if (e == null || e.value == null) {
                throw new IllegalArgumentException(key + ": 取值不能为 null");
            }
            for (Entry seen : list) {
                if (seen.value.equals(e.value)) {
                    throw new IllegalArgumentException(key + ": 取值重复 " + e.value);
                }
            }
            list.add(e);
            if (e.value.equals(defaultValue)) {
                if (e.developerOnly) {
                    throw new IllegalArgumentException(key + ": 默认值 " + defaultValue + " 只给开发者");
                }
                defaultIsValid = true;
            }
        }
        if (!defaultIsValid) {
            throw new IllegalArgumentException(
                    key + ": 默认值 " + defaultValue + " 不在取值列表里");
        }
        return new SettingSpec(key, label, defaultValue, list);
    }

    public SettingSpec offeredTo(boolean developer) {
        return developer ? this : forEveryone;
    }

    public String[] values() {
        String[] out = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            out[i] = entries.get(i).value;
        }
        return out;
    }

    public String[] displayNames() {
        String[] out = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            out[i] = entries.get(i).displayName;
        }
        return out;
    }

    public String label(android.content.Context context, String value) {
        int index = indexOf(sanitize(value));
        if (index < 0) {
            return "";
        }
        Entry entry = entries.get(index);
        return entry.nameRes != 0 ? context.getString(entry.nameRes) : entry.displayName;
    }

    public int[] nameResIds() {
        int[] out = new int[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            out[i] = entries.get(i).nameRes;
        }
        return out;
    }

    public int size() {
        return entries.size();
    }

    public boolean isValid(String value) {
        for (Entry e : entries) {
            if (e.value.equals(value)) {
                return true;
            }
        }
        return false;
    }

    public int indexOf(String value) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).value.equals(value)) {
                return i;
            }
        }
        return -1;
    }

    public String valueAt(int index) {
        if (index < 0 || index >= entries.size()) {
            return defaultValue;
        }
        return entries.get(index).value;
    }

    public String displayNameOf(String value) {
        for (Entry e : entries) {
            if (e.value.equals(value)) {
                return e.displayName;
            }
        }
        return String.valueOf(value);
    }

    public String sanitize(String stored) {
        return isValid(stored) ? stored : defaultValue;
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "SettingSpec[%s, %d 项, 默认 %s]",
                key, entries.size(), defaultValue);
    }
}
