/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;


import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Map;
import java.util.List;
import java.util.Locale;

import androidx.appcompat.app.AppCompatActivity;

public class DiagnosticsActivity extends AppCompatActivity {

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        com.kooo.evcam.screen.ScreenState.touched(event, "ui");
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        com.kooo.evcam.screen.ScreenState.keyed(event, "ui");
        return super.dispatchKeyEvent(event);
    }

    private static final String TAG = "DiagnosticsActivity";

    private TextView reportView;
    private Button saveButton;
    private Button copyButton;
    private Button sendPhoneButton;
    private Button refreshButton;


    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile String report = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diagnostics);

        reportView = findViewById(R.id.diagnostics_report);
        saveButton = findViewById(R.id.diagnostics_save);
        copyButton = findViewById(R.id.diagnostics_copy);
        sendPhoneButton = findViewById(R.id.diagnostics_send_phone);
        refreshButton = findViewById(R.id.diagnostics_refresh);

        View close = findViewById(R.id.diagnostics_close);
        if (close != null) {
            close.setOnClickListener(v -> finish());
        }
        if (refreshButton != null) {
            refreshButton.setOnClickListener(v -> runCollection());
        }
        if (saveButton != null) {
            saveButton.setOnClickListener(v -> saveInBackground(null));
        }
        if (copyButton != null) {
            copyButton.setOnClickListener(v -> copyReport());
        }
        if (sendPhoneButton != null) {
            sendPhoneButton.setOnClickListener(v -> sendToPhone());
        }

        runCollection();
    }

    private void runCollection() {
        setButtonsEnabled(false);
        if (reportView != null) {
            reportView.setText(R.string.diag_collecting);
        }
        final FrameGapWatch gaps = new FrameGapWatch();
        gaps.start();
        new Thread(() -> {
            String result;
            try {
                result = DiagnosticsCollector.collect(getApplicationContext());
            } catch (Throwable t) {
                AppLog.e(TAG, "采集诊断信息失败", t);
                result = getString(R.string.diag_collect_failed);
            }
            final String finalResult = result;
            mainHandler.post(() -> {
                report = finalResult;
                if (reportView != null) {
                    long setStart = android.os.SystemClock.uptimeMillis();
                    reportView.setText(finalResult);
                    AppLog.i(TAG, "report text set in "
                            + (android.os.SystemClock.uptimeMillis() - setStart)
                            + "ms (" + finalResult.length() + " chars)");
                }
                setButtonsEnabled(true);
                gaps.stopAfter(2000L);
            });
        }).start();
    }

    private final class FrameGapWatch implements android.view.Choreographer.FrameCallback {
        private final long startMs = android.os.SystemClock.uptimeMillis();
        private long stopAtMs = Long.MAX_VALUE;
        private long lastFrameNanos;
        private long longestGapMs;
        private int gapsOver100Ms;

        void start() {
            android.view.Choreographer.getInstance().postFrameCallback(this);
        }

        void stopAfter(long delayMs) {
            stopAtMs = android.os.SystemClock.uptimeMillis() + delayMs;
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            if (lastFrameNanos != 0L) {
                long gapMs = (frameTimeNanos - lastFrameNanos) / 1_000_000L;
                longestGapMs = Math.max(longestGapMs, gapMs);
                if (gapMs > 100L) {
                    gapsOver100Ms++;
                }
            }
            lastFrameNanos = frameTimeNanos;
            if (android.os.SystemClock.uptimeMillis() < stopAtMs && !isDestroyed()) {
                android.view.Choreographer.getInstance().postFrameCallback(this);
            } else {
                AppLog.i(TAG, "UI while generating the report: longest gap between frames "
                        + longestGapMs + "ms, " + gapsOver100Ms + " gaps over 100ms, watched "
                        + (android.os.SystemClock.uptimeMillis() - startMs) + "ms");
            }
        }
    }

    private void setButtonsEnabled(boolean enabled) {
        if (saveButton != null) {
            saveButton.setEnabled(enabled);
        }
        if (copyButton != null) {
            copyButton.setEnabled(enabled);
        }
        if (sendPhoneButton != null) {
            sendPhoneButton.setEnabled(enabled);
        }
        if (refreshButton != null) {
            refreshButton.setEnabled(enabled);
        }
    }

    private File saveReport() {
        if (report == null || report.isEmpty()) {
            toast(getString(R.string.diag_not_ready));
            return null;
        }
        try {
            File dir = StorageHelper.getExportDir(this);
            if (dir != null && !dir.exists() && !dir.mkdirs()) {
                toast(getString(R.string.diag_mkdir_failed, dir.getAbsolutePath()));
                return null;
            }
            String name = "zeekr_diagnostics_"
                    + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                    + ".json";
            File out = new File(dir, name);

            String json = DiagnosticsJson.build(this, report);

            FileOutputStream fos = new FileOutputStream(out);
            OutputStreamWriter writer = new OutputStreamWriter(fos, Charset.forName("UTF-8"));
            try {
                writer.write(json);
                writer.flush();
            } finally {
                writer.close();
            }

            AppLog.i(TAG, "诊断报告已保存: " + out.getAbsolutePath()
                    + "（" + out.length() / 1024 + " KB）");
            toast(getString(R.string.diag_saved, out.getAbsolutePath()));
            return out;
        } catch (Exception e) {
            AppLog.e(TAG, "保存诊断报告失败", e);
            String reason = com.kooo.evcam.ui.FailureReason.of(this, e);
            toast(reason != null ? getString(R.string.diag_save_failed, reason)
                    : getString(R.string.diag_cannot_save));
            return null;
        }
    }

    private void copyReport() {
        if (report == null || report.isEmpty()) {
            toast(getString(R.string.diag_not_ready));
            return;
        }
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) {
                toast(getString(R.string.diag_clipboard_unavailable));
                return;
            }
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.diag_clip_label), report));
            toast(getString(R.string.diag_copied));
        } catch (Exception e) {
            AppLog.e(TAG, "复制失败", e);
            toast(getString(R.string.diag_copy_failed));
        }
    }

    private void saveInBackground(java.util.function.Consumer<File> then) {
        toast(getString(R.string.diag_exporting));
        new Thread(() -> {
            File out = saveReport();
            mainHandler.post(() -> {
                if (then != null && out != null) {
                    then.accept(out);
                }
            });
        }, "diagnostics-save").start();
    }

    private void sendToPhone() {
        saveInBackground(file -> com.kooo.evcam.share.PhoneShare.show(this, file,
                getString(R.string.diag_send_phone_note)));
    }

    private void toast(String message) {
        Context app = getApplicationContext();
        mainHandler.post(() -> Toast.makeText(app, message, Toast.LENGTH_LONG).show());
    }
}
