/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.content.SharedPreferences;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.profile.ProfileStore;
import com.kooo.evcam.update.VersionName;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class SettingsBackup {

    private static final String TAG = "SettingsBackup";

    static final String KIND = "zeekr_shortcut_settings";
    static final int FORMAT = 1;
    static final String FILE_PREFIX = "zeekr_settings_";
    static final String FILE_SUFFIX = ".json";
    private static final String FILE_TIME = "yyyyMMdd_HHmmss";
    private static final long MAX_FILE_BYTES = 1024L * 1024L;

    private static final String TYPE_BOOLEAN = "boolean";
    private static final String TYPE_INT = "int";
    private static final String TYPE_LONG = "long";
    private static final String TYPE_FLOAT = "float";
    private static final String TYPE_STRING = "string";
    private static final String TYPE_STRING_SET = "string_set";

    private static final List<String> STORES = Collections.unmodifiableList(
            Arrays.asList(AppConfig.PREF_NAME, ProfileStore.FILE));

    private SettingsBackup() {
    }

    public static JSONObject snapshot(Context context) throws JSONException {
        Context app = context.getApplicationContext();
        JSONObject root = new JSONObject();
        root.put("kind", KIND);
        root.put("format", FORMAT);
        root.put("app_version", appVersion(app));
        root.put("exported_at", System.currentTimeMillis());
        JSONObject stores = new JSONObject();
        for (String store : STORES) {
            stores.put(store, encode(store, prefs(app, store).getAll()));
        }
        root.put("stores", stores);
        return root;
    }

    public static File export(Context context) throws IOException, JSONException {
        File dir = folder(context);
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new IOException("cannot create " + dir);
        }
        File out = new File(dir, fileName(System.currentTimeMillis()));
        byte[] bytes = snapshot(context).toString(2).getBytes(StandardCharsets.UTF_8);
        try (OutputStream stream = new FileOutputStream(out)) {
            stream.write(bytes);
            stream.flush();
        }
        AppLog.i(TAG, "设置已导出: " + out.getAbsolutePath() + "（" + bytes.length + " 字节）");
        com.kooo.evcam.blackbox.BlackBox.note("导出设置: " + out.getName());
        return out;
    }

    public static File folder(Context context) {
        return StorageHelper.getExportDir(context);
    }

    public static final class Backup {

        public enum Status {
            OK,
            OTHER_VERSION,
            UNREADABLE
        }

        public final File file;
        public final Status status;
        public final String appVersion;
        public final long exportedAt;
        final Map<String, Map<String, Object>> values;

        Backup(File file, Status status, String appVersion, long exportedAt,
               Map<String, Map<String, Object>> values) {
            this.file = file;
            this.status = status;
            this.appVersion = appVersion;
            this.exportedAt = exportedAt;
            this.values = values;
        }
    }

    public static List<File> list(Context context) {
        File dir = folder(context);
        File[] found = dir == null ? null : dir.listFiles((d, name) -> isSettingsFile(name));
        List<File> files = new ArrayList<>();
        if (found != null) {
            for (File file : found) {
                if (file.isFile()) {
                    files.add(file);
                }
            }
        }
        Collections.sort(files, (a, b) -> b.getName().compareTo(a.getName()));
        return files;
    }

    public static Backup read(Context context, File file) {
        String version = "";
        long exportedAt = 0L;
        try {
            if (file.length() > MAX_FILE_BYTES) {
                throw new IOException("too large: " + file.length());
            }
            JSONObject root = new JSONObject(readText(file));
            if (!KIND.equals(root.optString("kind"))) {
                throw new JSONException("not a settings file");
            }
            version = root.optString("app_version", "");
            exportedAt = root.optLong("exported_at", 0L);
            if (!compatible(root.optInt("format", -1), version, appVersion(context))) {
                return new Backup(file, Backup.Status.OTHER_VERSION, version, exportedAt, null);
            }
            JSONObject stores = root.getJSONObject("stores");
            Map<String, Map<String, Object>> values = new TreeMap<>();
            for (String store : STORES) {
                values.put(store, decode(store, stores.getJSONObject(store)));
            }
            return new Backup(file, Backup.Status.OK, version, exportedAt, values);
        } catch (Exception e) {
            AppLog.w(TAG, "读不了设置文件 " + file.getName() + ": " + e);
            return new Backup(file, Backup.Status.UNREADABLE, version, exportedAt, null);
        }
    }

    public static boolean apply(Context context, Backup backup) {
        if (backup == null || backup.status != Backup.Status.OK || backup.values == null) {
            return false;
        }
        Context app = context.getApplicationContext();
        boolean ok = true;
        int count = 0;
        for (String store : STORES) {
            SharedPreferences prefs = prefs(app, store);
            SharedPreferences.Editor editor = prefs.edit();
            boolean settingsOnly = AppConfig.PREF_NAME.equals(store);
            for (String key : prefs.getAll().keySet()) {
                if (!settingsOnly || !AppConfig.isRuntimeState(key)) {
                    editor.remove(key);
                }
            }
            Map<String, Object> values = backup.values.get(store);
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                put(editor, entry.getKey(), entry.getValue());
                count++;
            }
            ok &= editor.commit();
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant("导入设置: " + backup.file.getName() + "（版本 "
                + backup.appVersion + "，" + count + " 项）" + (ok ? "" : "，写入失败"));
        return ok;
    }

    public static int currentMajor(Context context) {
        return VersionName.major(appVersion(context));
    }

    static boolean compatible(int format, String fileVersion, String appVersion) {
        int major = VersionName.major(fileVersion);
        return format == FORMAT && major >= 0 && major == VersionName.major(appVersion);
    }

    static boolean isSettingsFile(String name) {
        return name != null && name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX);
    }

    static String fileName(long wallMs) {
        return FILE_PREFIX + new SimpleDateFormat(FILE_TIME, Locale.US).format(new Date(wallMs)) + FILE_SUFFIX;
    }

    static boolean carries(String store, String key) {
        return !AppConfig.PREF_NAME.equals(store) || !AppConfig.isRuntimeState(key);
    }

    private static JSONObject encode(String store, Map<String, ?> all) throws JSONException {
        JSONObject out = new JSONObject();
        for (Map.Entry<String, ?> entry : new TreeMap<>(all).entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            String type = typeOf(value);
            if (type == null || !carries(store, key)) {
                continue;
            }
            JSONObject item = new JSONObject();
            item.put("type", type);
            if (value instanceof Set) {
                JSONArray array = new JSONArray();
                for (Object element : new TreeSet<>(stringSet(value))) {
                    array.put(element);
                }
                item.put("value", array);
            } else if (value instanceof Float) {
                item.put("value", Double.parseDouble(value.toString()));
            } else {
                item.put("value", value);
            }
            out.put(key, item);
        }
        return out;
    }

    private static Map<String, Object> decode(String store, JSONObject in) throws JSONException {
        Map<String, Object> out = new TreeMap<>();
        Iterator<String> keys = in.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!carries(store, key)) {
                continue;
            }
            JSONObject item = in.getJSONObject(key);
            String type = item.getString("type");
            Object value;
            switch (type) {
                case TYPE_BOOLEAN:
                    value = item.getBoolean("value");
                    break;
                case TYPE_INT:
                    value = item.getInt("value");
                    break;
                case TYPE_LONG:
                    value = item.getLong("value");
                    break;
                case TYPE_FLOAT:
                    value = (float) item.getDouble("value");
                    break;
                case TYPE_STRING:
                    value = item.getString("value");
                    break;
                case TYPE_STRING_SET:
                    JSONArray array = item.getJSONArray("value");
                    Set<String> set = new HashSet<>();
                    for (int i = 0; i < array.length(); i++) {
                        set.add(array.getString(i));
                    }
                    value = set;
                    break;
                default:
                    throw new JSONException("unknown type " + type + " for " + key);
            }
            out.put(key, value);
        }
        return out;
    }

    private static String typeOf(Object value) {
        if (value instanceof Boolean) {
            return TYPE_BOOLEAN;
        }
        if (value instanceof Integer) {
            return TYPE_INT;
        }
        if (value instanceof Long) {
            return TYPE_LONG;
        }
        if (value instanceof Float) {
            return TYPE_FLOAT;
        }
        if (value instanceof String) {
            return TYPE_STRING;
        }
        if (value instanceof Set) {
            return TYPE_STRING_SET;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> stringSet(Object value) {
        return (Set<String>) value;
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Set) {
            editor.putStringSet(key, (Set<String>) value);
        }
    }

    private static SharedPreferences prefs(Context app, String store) {
        return app.getSharedPreferences(store, Context.MODE_PRIVATE);
    }

    private static String appVersion(Context context) {
        try {
            String name = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return name != null ? name : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static String readText(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
