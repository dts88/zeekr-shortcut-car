/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.storage;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.camera.StoragePlan;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class FootageLocks {

    private static final String TAG = "FootageLocks";

    public static final String FILE_NAME = "locked.txt";
    private static final String TMP_SUFFIX = ".tmp";
    private static final String OLD_SUFFIX = ".old";
    private static final String HEADER =
            "# Zeekr Shortcut: locked footage, one file name per line. Never deleted automatically.";

    private static final Object GUARD = new Object();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "FootageLocks");
        thread.setDaemon(true);
        return thread;
    });
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private FootageLocks() {
    }

    static Set<String> parse(String text) {
        Set<String> names = new TreeSet<>();
        if (text == null) {
            return names;
        }
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (StoragePlan.isOwnClip(line) || StoragePlan.isOwnPhoto(line)) {
                names.add(line);
            }
        }
        return names;
    }

    static String format(Collection<String> names) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        for (String name : new TreeSet<>(names)) {
            sb.append(name).append('\n');
        }
        return sb.toString();
    }

    public static Set<String> read(File dir) {
        if (dir == null) {
            return new TreeSet<>();
        }
        File file = new File(dir, FILE_NAME);
        if (!file.isFile()) {
            file = new File(dir, FILE_NAME + OLD_SUFFIX);
            if (!file.isFile()) {
                return new TreeSet<>();
            }
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return parse(sb.toString());
        } catch (IOException e) {
            AppLog.w(TAG, "读不出锁定清单 " + file + ": " + e);
            return null;
        }
    }

    public static boolean enabled(Context context) {
        return new AppConfig(context).isFootageLockEnabled();
    }

    public static Set<String> protectedNames(Context context, File dir) {
        return enabled(context) ? read(dir) : Collections.<String>emptySet();
    }

    public static Set<String> shown(Context context, File dir) {
        if (!enabled(context)) {
            return new TreeSet<>();
        }
        Set<String> names = read(dir);
        return names != null ? names : new TreeSet<String>();
    }

    public static Object guard() {
        return GUARD;
    }

    public interface Result {
        void done(boolean ok);
    }

    public static void set(File dir, Collection<String> names, boolean locked, Result result) {
        final List<String> copy = new ArrayList<>(names);
        IO.execute(() -> {
            boolean ok;
            synchronized (GUARD) {
                ok = update(dir, copy, locked);
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant((locked ? "锁定影像：锁上 " : "锁定影像：解开 ")
                    + copy.size() + " 个文件" + (ok ? "" : "（没写进去）") + " " + copy);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (result != null) {
                    result.done(ok);
                }
                if (ok) {
                    for (Runnable listener : LISTENERS) {
                        listener.run();
                    }
                }
            });
        });
    }

    public static void forget(File dir, Collection<String> deletedNames) {
        if (deletedNames.isEmpty()) {
            return;
        }
        Set<String> current = read(dir);
        if (current == null) {
            return;
        }
        List<String> listed = new ArrayList<>();
        for (String name : deletedNames) {
            if (current.contains(name)) {
                listed.add(name);
            }
        }
        if (!listed.isEmpty()) {
            update(dir, listed, false);
            AppLog.i(TAG, "清单里拿掉已删掉的 " + listed.size() + " 个文件");
        }
    }

    public interface Deletion<T> {
        T run(Set<String> keep);
    }

    public interface Deleted<T> {
        void done(T result);
    }

    public static <T> void deleteUnlocked(Context context, File dir, Collection<String> shown,
                                          Deletion<T> deletion, Deleted<T> deleted) {
        final Context app = context.getApplicationContext();
        final Set<String> fallback = new TreeSet<>(shown);
        IO.execute(() -> {
            T result = deleteNow(dir, enabled(app), fallback, deletion);
            new Handler(Looper.getMainLooper()).post(() -> deleted.done(result));
        });
    }

    static <T> T deleteNow(File dir, boolean enabled, Set<String> shown, Deletion<T> deletion) {
        synchronized (GUARD) {
            Set<String> keep = enabled ? read(dir) : Collections.<String>emptySet();
            return deletion.run(keep != null ? keep : shown);
        }
    }

    private static boolean update(File dir, Collection<String> names, boolean locked) {
        if (dir == null || !dir.isDirectory()) {
            return false;
        }
        Set<String> current = read(dir);
        if (current == null) {
            return false;
        }
        boolean changed = locked ? current.addAll(names) : current.removeAll(names);
        if (!changed) {
            return true;
        }
        File file = new File(dir, FILE_NAME);
        File old = new File(dir, FILE_NAME + OLD_SUFFIX);
        if (current.isEmpty()) {
            return (!file.exists() || file.delete()) && (!old.exists() || old.delete());
        }
        File tmp = new File(dir, FILE_NAME + TMP_SUFFIX);
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(format(current).getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (IOException e) {
            AppLog.w(TAG, "锁定清单写不进 " + tmp + ": " + e);
            tmp.delete();
            return false;
        }
        return replace(tmp, file, old, File::renameTo);
    }

    interface Rename {
        boolean to(File from, File to);
    }

    static boolean replace(File tmp, File file, File old, Rename rename) {
        if (rename.to(tmp, file)) {
            old.delete();
            return true;
        }
        boolean moved = file.exists() && (!old.exists() || old.delete()) && rename.to(file, old);
        if (moved && rename.to(tmp, file)) {
            old.delete();
            return true;
        }
        boolean restored = !moved || rename.to(old, file);
        tmp.delete();
        AppLog.w(TAG, "锁定清单没换上，原来那份留着" + (restored ? "" : "，在 " + old));
        return false;
    }

    public static final class Usage {
        public final int files;
        public final long bytes;

        Usage(int files, long bytes) {
            this.files = files;
            this.bytes = bytes;
        }
    }

    public static Usage usage(File dir) {
        Set<String> names = read(dir);
        int files = 0;
        long bytes = 0;
        if (names != null && dir != null) {
            for (String name : names) {
                File file = new File(dir, name);
                if (file.isFile()) {
                    files++;
                    bytes += file.length();
                }
            }
        }
        return new Usage(files, bytes);
    }

    public static void addListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }
}
