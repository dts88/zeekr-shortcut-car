/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;


import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class AppLog {
    private static final int MAX_BUFFER_LINES = 5000;
    private static final Object LOCK = new Object();
    private static final List<String> BUFFER = new ArrayList<>();
    
    private static final String CURRENT_SESSION_LOG = "current_session.log";
    private static final String PREVIOUS_SESSION_LOG = "previous_session.log";
    
    private static Context sAppContext = null;
    
    private static Thread.UncaughtExceptionHandler sDefaultHandler = null;


    private AppLog() {
    }

    public static void init(Context context) {
        if (context == null) {
            return;
        }
        
        sAppContext = context.getApplicationContext();
        
        rotateSessionLogs(context);
        
        installCrashHandler(context);
    }

    private static boolean sCrashHandlerInstalled;

    public static synchronized void installCrashHandler(Context context) {
        if (context != null && sAppContext == null) {
            sAppContext = context.getApplicationContext();
        }
        if (sCrashHandlerInstalled) {
            return;
        }
        sCrashHandlerInstalled = true;
        setupCrashHandler();
    }
    
    private static void setupCrashHandler() {
        sDefaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            com.kooo.evcam.recovery.CrashHold.noteCrash(sAppContext);
            try {
                String crashInfo = "!!! APPLICATION CRASH !!!\n" +
                        "Thread: " + thread.getName() + "\n" +
                        "Exception: " + throwable.getClass().getName() + "\n" +
                        "Message: " + throwable.getMessage() + "\n" +
                        "Stack trace:\n" + Log.getStackTraceString(throwable);
                
                addToBuffer(Log.ERROR, "CRASH", crashInfo);
                
                if (sAppContext != null) {
                    saveToPersistentLog(sAppContext);
                    Log.e("AppLog", "Crash log saved successfully");
                }
                com.kooo.evcam.blackbox.BlackBox.flush(1500);
            } catch (Throwable e) {
                Log.e("AppLog", "Failed to save crash log", e);
            }
            
            if (sDefaultHandler != null) {
                sDefaultHandler.uncaughtException(thread, throwable);
            }
        });
        
        Log.i("AppLog", "Crash handler installed for automatic log saving");
    }
    
    private static void rotateSessionLogs(Context context) {
        if (context == null) return;
        
        File logDir = getLogDirectory(context);
        File currentLog = new File(logDir, CURRENT_SESSION_LOG);
        File previousLog = new File(logDir, PREVIOUS_SESSION_LOG);
        
        if (currentLog.exists() && currentLog.length() > 0) {
            if (previousLog.exists()) {
                if (!previousLog.delete()) {
                    Log.w("AppLog", "Failed to delete old previous session log");
                }
            }
            boolean renamed = currentLog.renameTo(previousLog);
            if (renamed) {
                Log.i("AppLog", "Previous session log saved: " + previousLog.getAbsolutePath());
            } else {
                Log.w("AppLog", "Failed to rename current session log to previous");
            }
        }
    }
    
    private static File getLogDirectory(Context context) {
        File logDir = new File(context.getFilesDir(), "logs");
        if (!logDir.exists()) {
            logDir.mkdirs();
        }
        return logDir;
    }
    
    public static void saveToPersistentLog(Context context) {
        if (context == null) return;
        
        List<String> snapshot;
        synchronized (LOCK) {
            snapshot = new ArrayList<>(BUFFER);
        }
        
        if (snapshot.isEmpty()) return;
        
        File logDir = getLogDirectory(context);
        File currentLog = new File(logDir, CURRENT_SESSION_LOG);
        
        try (OutputStreamWriter writer = new OutputStreamWriter(
                new FileOutputStream(currentLog), StandardCharsets.UTF_8)) {
            for (String line : snapshot) {
                writer.write(line);
                writer.write('\n');
            }
            Log.d("AppLog", "Current session log saved: " + snapshot.size() + " lines");
        } catch (IOException e) {
            Log.w("AppLog", "Failed to save current session log: " + e.getMessage());
        }
    }


    public static List<String> getPreviousSessionLogs(Context context) {
        List<String> logs = new ArrayList<>();
        if (context == null) return logs;
        
        File logDir = getLogDirectory(context);
        File previousLog = new File(logDir, PREVIOUS_SESSION_LOG);
        
        if (!previousLog.exists()) return logs;
        
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new java.io.FileInputStream(previousLog), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                logs.add(line);
            }
        } catch (IOException e) {
            Log.w("AppLog", "Failed to read previous session log: " + e.getMessage());
        }
        
        return logs;
    }

    public static List<String> tail(int n) {
        synchronized (LOCK) {
            int from = Math.max(0, BUFFER.size() - Math.max(0, n));
            return new ArrayList<>(BUFFER.subList(from, BUFFER.size()));
        }
    }

    public static void d(String tag, String message) {
        logInternal(Log.DEBUG, tag, message, null);
    }

    public static void i(String tag, String message) {
        logInternal(Log.INFO, tag, message, null);
    }

    public static void w(String tag, String message) {
        logInternal(Log.WARN, tag, message, null);
    }

    public static void w(String tag, String message, Throwable tr) {
        logInternal(Log.WARN, tag, message, tr);
    }

    public static void e(String tag, String message) {
        logInternal(Log.ERROR, tag, message, null);
    }

    public static void e(String tag, String message, Throwable tr) {
        logInternal(Log.ERROR, tag, message, tr);
    }

    private static void logInternal(int level, String tag, String message, Throwable tr) {
        String safeTag = tag == null ? "AppLog" : tag;
        String safeMessage = message == null ? "" : message;
        if (tr != null) {
            safeMessage = safeMessage + "\n" + Log.getStackTraceString(tr);
        }
        Log.println(level, safeTag, safeMessage);
        addToBuffer(level, safeTag, safeMessage);
    }

    private static void addToBuffer(int level, String tag, String message) {
        String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        String levelLabel = levelToLabel(level);
        String line = timestamp + " " + levelLabel + "/" + tag + ": " + message;
        synchronized (LOCK) {
            BUFFER.add(line);
            if (BUFFER.size() > MAX_BUFFER_LINES) {
                int removeCount = BUFFER.size() - MAX_BUFFER_LINES;
                BUFFER.subList(0, removeCount).clear();
            }
        }
        if (level >= Log.WARN) {
            persistWarning(line, tag, message);
        }
    }

    private static String levelToLabel(int level) {
        switch (level) {
            case Log.ERROR:
                return "E";
            case Log.WARN:
                return "W";
            case Log.INFO:
                return "I";
            case Log.DEBUG:
                return "D";
            default:
                return String.valueOf(level);
        }
    }

    private static final String WARNINGS_LOG = "warnings.log";
    private static final long WARNINGS_LOG_LIMIT_BYTES = 512L * 1024L;
    private static final int WARNING_LINES = 12;
    private static final WarningGroups WARNING_GROUPS = new WarningGroups();
    private static Handler warningWriter;

    private static void persistWarning(String line, String tag, String message) {
        final Context context = sAppContext;
        if (context == null) {
            return;
        }
        int newline = message.indexOf('\n');
        String first = newline >= 0 ? message.substring(0, newline) : message;
        String note = WARNING_GROUPS.offer(tag, first, android.os.SystemClock.uptimeMillis());
        if (note == null) {
            return;
        }
        String[] lines = line.split("\n", WARNING_LINES + 1);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, WARNING_LINES); i++) {
            text.append(lines[i]).append('\n');
        }
        text.append(note);
        final String entry = text.toString();
        warningWriter().post(() -> appendWarning(context, entry));
    }

    private static synchronized Handler warningWriter() {
        if (warningWriter == null) {
            HandlerThread thread = new HandlerThread("AppLog-warnings");
            thread.start();
            warningWriter = new Handler(thread.getLooper());
        }
        return warningWriter;
    }

    private static void appendWarning(Context context, String entry) {
        try {
            File file = new File(getLogDirectory(context), WARNINGS_LOG);
            if (file.length() > WARNINGS_LOG_LIMIT_BYTES) {
                byte[] all = java.nio.file.Files.readAllBytes(file.toPath());
                int from = all.length / 2;
                while (from < all.length && all[from] != '\n') {
                    from++;
                }
                java.nio.file.Files.write(file.toPath(),
                        java.util.Arrays.copyOfRange(all, Math.min(all.length, from + 1), all.length));
            }
            try (OutputStreamWriter writer = new OutputStreamWriter(
                    new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
                writer.write(entry);
            }
        } catch (IOException | RuntimeException e) {
            Log.w("AppLog", "warnings.log write failed: " + e);
        }
    }

    public static List<String> readWarnings(Context context, int maxEntries) {
        List<String> entries = new ArrayList<>();
        if (context == null) {
            return entries;
        }
        File file = new File(getLogDirectory(context), WARNINGS_LOG);
        if (!file.isFile()) {
            return entries;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new java.io.FileInputStream(file), StandardCharsets.UTF_8))) {
            StringBuilder current = null;
            String line;
            while ((line = reader.readLine()) != null) {
                boolean starts = line.length() > 10 && Character.isDigit(line.charAt(0))
                        && line.charAt(4) == '-';
                if (starts || current == null) {
                    if (current != null) {
                        entries.add(current.toString());
                    }
                    current = new StringBuilder(line);
                } else {
                    current.append('\n').append(line);
                }
            }
            if (current != null) {
                entries.add(current.toString());
            }
        } catch (IOException e) {
            Log.w("AppLog", "warnings.log read failed: " + e);
        }
        int from = Math.max(0, entries.size() - Math.max(0, maxEntries));
        return new ArrayList<>(entries.subList(from, entries.size()));
    }
}
