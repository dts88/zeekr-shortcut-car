/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.profile;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ProfileStore {

    private static final String TAG = "ProfileStore";

    public static final String FILE = "profiles";

    private static final String KEY_CURRENT = "current";

    private final Context context;
    private final SharedPreferences prefs;

    public ProfileStore(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public Profile current() {
        return byId(currentId());
    }

    public String currentId() {
        String id = prefs.getString(KEY_CURRENT, null);
        return id != null ? id : ProfileMigration.presetIdFor(new AppConfig(context).getCarModel());
    }

    public Profile byId(String id) {
        Profile stored = load(id);
        if (!stored.cameras.isEmpty()) {
            return stored;
        }
        ProfileMigration.Snapshot snapshot = snapshot(context);
        snapshot.carModel = ProfileMigration.carModelFor(id);
        Profile seeded = ProfileMigration.migrate(snapshot);
        save(seeded);
        AppLog.i(TAG, "配置 " + id + " 第一次使用，从旧设置翻译出初值:\n" + seeded);
        return seeded;
    }

    public void select(String id) {
        prefs.edit().putString(KEY_CURRENT, id).apply();
        AppLog.i(TAG, "当前配置切换为 " + id);
    }

    public Profile reset(String id) {
        String prefix = id + ".";
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(prefix)) {
                editor.remove(key);
            }
        }
        editor.apply();
        return byId(id);
    }

    public void save(Profile profile) {
        edit(profile).apply();
    }

    public void saveNow(Profile profile) {
        edit(profile).commit();
    }

    private SharedPreferences.Editor edit(Profile profile) {
        SharedPreferences.Editor editor = prefs.edit();
        String prefix = profile.id + ".";
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(prefix)) {
                editor.remove(key);
            }
        }
        for (Map.Entry<String, String> entry : profile.toMap().entrySet()) {
            editor.putString(prefix + entry.getKey(), entry.getValue());
        }
        return editor;
    }

    public Profile load(String id) {
        String prefix = id + ".";
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith(prefix) && entry.getValue() instanceof String) {
                values.put(entry.getKey().substring(prefix.length()), (String) entry.getValue());
            }
        }
        return Profile.fromMap(values);
    }

    public static ProfileMigration.Snapshot snapshot(Context context) {
        AppConfig config = new AppConfig(context);
        ProfileMigration.Snapshot snapshot = new ProfileMigration.Snapshot();
        snapshot.carModel = config.getCarModel();
        return snapshot;
    }
}
