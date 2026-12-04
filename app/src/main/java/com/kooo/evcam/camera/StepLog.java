/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;
import android.os.SystemClock;

import com.kooo.evcam.AppLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class StepLog {

    private static final String TAG = "StepLog";
    private static final String DIR = "channel";
    private static final String FILE = "steps.log";
    private static final String HISTORY_FILE = "history.txt";

    private static final Object LOCK = new Object();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "step-log");
        thread.setDaemon(true);
        return thread;
    });
    private static int lines = -1;

    private static final CameraHistory HISTORY = new CameraHistory();
    private static volatile File historyFile;
    private static final AtomicBoolean HISTORY_SAVE_QUEUED = new AtomicBoolean();

    private StepLog() {
    }

    public static CameraHistory history() {
        return HISTORY;
    }

    public static void loadHistory(Context context) {
        if (context == null) {
            return;
        }
        final Context app = context.getApplicationContext();
        final boolean rebooted = com.kooo.evcam.blackbox.BlackBox.rebootedSinceLastRun();
        try {
            WRITER.execute(() -> {
                File file = new File(new File(app.getFilesDir(), DIR), HISTORY_FILE);
                String text = null;
                if (file.isFile()) {
                    try {
                        text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                    } catch (IOException e) {
                        AppLog.w(TAG, "cannot read the camera history: " + e.getMessage());
                    }
                }
                HISTORY.restore(text, rebooted, System.currentTimeMillis(), SystemClock.elapsedRealtime());
                historyFile = file;
                saveHistoryNow();
            });
        } catch (RuntimeException e) {
            AppLog.w(TAG, "cannot queue the camera history load: " + e);
        }
    }

    public static void deviceOpened(String cameraId) {
        HISTORY.opened(cameraId, System.currentTimeMillis());
        historyChanged();
    }

    public static void deviceClosed(String cameraId, long ms, String why) {
        HISTORY.closed(cameraId, System.currentTimeMillis(), SystemClock.elapsedRealtime(), ms, why);
        historyChanged();
    }

    public static void cameraReset(String cameraId, CameraHistory.Reset why) {
        HISTORY.reset(cameraId, why, System.currentTimeMillis(), SystemClock.elapsedRealtime());
        historyChanged();
    }

    private static void historyChanged() {
        if (historyFile == null || !HISTORY_SAVE_QUEUED.compareAndSet(false, true)) {
            return;
        }
        try {
            WRITER.execute(() -> {
                HISTORY_SAVE_QUEUED.set(false);
                saveHistoryNow();
            });
        } catch (RuntimeException e) {
            HISTORY_SAVE_QUEUED.set(false);
            AppLog.w(TAG, "cannot queue a camera history save: " + e);
        }
    }

    private static void saveHistoryNow() {
        File file = historyFile;
        if (file == null) {
            return;
        }
        File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            AppLog.w(TAG, "cannot create " + dir);
            return;
        }
        File tmp = new File(dir, HISTORY_FILE + ".tmp");
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(tmp, false), StandardCharsets.UTF_8)) {
            writer.write(HISTORY.encode(SystemClock.elapsedRealtime()));
        } catch (IOException e) {
            AppLog.w(TAG, "cannot write the camera history: " + e.getMessage());
            return;
        }
        if (!tmp.renameTo(file)) {
            AppLog.w(TAG, "cannot replace " + file);
        }
    }

    public static void append(Context context, StepStats.Entry entry) {
        if (context == null || entry == null) {
            return;
        }
        final Context app = context.getApplicationContext();
        final String line = entry.encode();
        try {
            WRITER.execute(() -> appendNow(file(app), line));
        } catch (RuntimeException e) {
            AppLog.w(TAG, "cannot queue a step: " + e);
        }
    }

    public static List<StepStats.Entry> read(Context context) {
        if (context == null) {
            return Collections.emptyList();
        }
        synchronized (LOCK) {
            return StepStats.parseAll(readLines(file(context)));
        }
    }

    private static File file(Context context) {
        return new File(new File(context.getApplicationContext().getFilesDir(), DIR), FILE);
    }

    private static void appendNow(File file, String line) {
        synchronized (LOCK) {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                AppLog.w(TAG, "cannot create " + dir);
                return;
            }
            if (lines < 0) {
                lines = readLines(file).size();
            }
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
                writer.write(line);
                writer.write('\n');
                lines++;
            } catch (IOException e) {
                AppLog.w(TAG, "cannot write a step: " + e.getMessage());
                return;
            }
            if (lines > 2 * StepStats.MAX) {
                List<String> all = readLines(file);
                List<String> keep = all.subList(Math.max(0, all.size() - StepStats.MAX), all.size());
                try (Writer writer = new OutputStreamWriter(new FileOutputStream(file, false), StandardCharsets.UTF_8)) {
                    for (String one : keep) {
                        writer.write(one);
                        writer.write('\n');
                    }
                    lines = keep.size();
                } catch (IOException e) {
                    AppLog.w(TAG, "cannot trim the step log: " + e.getMessage());
                    lines = -1;
                }
            }
        }
    }

    private static List<String> readLines(File file) {
        if (!file.isFile()) {
            return new ArrayList<>();
        }
        try {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            List<String> lines = new ArrayList<>();
            for (String line : text.split("\n")) {
                if (!line.isEmpty()) {
                    lines.add(line);
                }
            }
            return lines;
        } catch (IOException e) {
            AppLog.w(TAG, "cannot read the step log: " + e.getMessage());
            return new ArrayList<>();
        }
    }
}
