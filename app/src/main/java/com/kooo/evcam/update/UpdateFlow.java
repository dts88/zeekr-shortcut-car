/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;

import java.io.File;
import java.util.Locale;

public final class UpdateFlow {

    private static final String TAG = "UpdateFlow";
    private static final String CACHE_DIR = "update";

    private UpdateFlow() {
    }

    public static void start(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        AlertDialog checking = message(activity,
                activity.getString(R.string.upd_checking), false);
        com.kooo.evcam.AppConfig config = new com.kooo.evcam.AppConfig(activity);
        final boolean includeBeta = config.isUpdateBetaEnabled();
        final boolean includeAlpha = includeBeta && config.isUpdateAlphaEnabled();
        new Thread(() -> {
            GithubReleases.Release release = null;
            String error = null;
            try {
                release = GithubReleases.fetchLatest(includeBeta, includeAlpha, currentVersion(activity));
            } catch (Exception e) {
                AppLog.w(TAG, "检查更新失败", e);
                error = failureText(activity, e,
                        R.string.upd_check_failed, R.string.upd_cannot_check);
            }
            final GithubReleases.Release found = release;
            final String failure = error;
            post(activity, () -> {
                dismiss(checking);
                if (failure != null) {
                    toast(activity, failure);
                } else if (found == null) {
                    toast(activity, activity.getString(includeBeta
                            ? R.string.upd_none : R.string.upd_none_release));
                } else {
                    compareAndOffer(activity, found);
                }
            });
        }, "update-check").start();
    }

    private static void compareAndOffer(Activity activity, GithubReleases.Release release) {
        String current = currentVersion(activity);
        if (!VersionName.isNewer(release.tagName, current)) {
            toast(activity, activity.getString(R.string.upd_up_to_date, current));
            return;
        }

        String size = release.apkBytes > 0
                ? activity.getString(R.string.upd_size_suffix,
                        String.format(Locale.US, "%.1f", release.apkBytes / 1024f / 1024f))
                : "";
        String message = release.notes.isEmpty()
                ? activity.getString(R.string.upd_found_msg, release.tagName, size, current)
                : activity.getString(R.string.upd_found_msg_notes,
                        release.tagName, size, current, release.notes);
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(activity, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.upd_found_title)
                .setMessage(message)
                .setPositiveButton(R.string.upd_download, (d, w) -> UpdateInstallGuide.show(
                        activity, () -> download(activity, release)))
                .setNegativeButton(R.string.upd_later, null));
    }

    private static void download(Activity activity, GithubReleases.Release release) {
        File dir = new File(activity.getCacheDir(), CACHE_DIR);
        clear(dir);
        File target = new File(dir, release.apkName);

        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        TextView label = new TextView(activity);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                activity.getResources().getDimension(R.dimen.text_body));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24,
                activity.getResources().getDisplayMetrics());
        box.setPadding(pad, pad, pad, pad);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        label.setText(R.string.upd_connecting);
        bar.setIndeterminate(true);

        AlertDialog dialog = com.kooo.evcam.ui.CamDialogs.style(new MaterialAlertDialogBuilder(activity, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(activity.getString(R.string.upd_download_title, release.tagName))
                .setView(box)
                .setCancelable(false)
                .create());
        dialog.show();
        AppLog.i(TAG, "开始下载 " + release.apkName + "：" + release.apkUrl
                + "，存到 " + target);

        new Thread(() -> {
            String error = null;
            try {
                GithubReleases.download(release, target, (done, total) -> post(activity, () -> {
                    if (total > 0) {
                        int percent = (int) (done * 100 / total);
                        bar.setIndeterminate(false);
                        bar.setProgress(percent);
                        label.setText(activity.getString(R.string.upd_downloading_pct,
                                percent,
                                String.format(Locale.US, "%.1f", done / 1024f / 1024f),
                                String.format(Locale.US, "%.1f", total / 1024f / 1024f)));
                    } else {
                        label.setText(activity.getString(R.string.upd_downloading_size,
                                String.format(Locale.US, "%.1f", done / 1024f / 1024f)));
                    }
                }));
            } catch (Exception e) {
                AppLog.e(TAG, "下载失败", e);
                error = failureText(activity, e,
                        R.string.upd_download_failed, R.string.upd_cannot_download);
            }
            final String failure = error;
            post(activity, () -> {
                dismiss(dialog);
                if (failure != null) {
                    com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(activity, R.style.Theme_Cam_MaterialAlertDialog)
                            .setTitle(R.string.upd_download_failed_title)
                            .setMessage(failure)
                            .setPositiveButton(R.string.action_got_it, null));
                } else {
                    install(activity, target);
                }
            });
        }, "update-download").start();
    }

    private static void install(Activity activity, File apk) {
        if (!apk.isFile() || apk.length() == 0) {
            toast(activity, activity.getString(R.string.upd_apk_missing));
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AppLog.i(TAG, "canRequestPackageInstalls="
                    + activity.getPackageManager().canRequestPackageInstalls());
        }

        Uri uri;
        try {
            uri = FileProvider.getUriForFile(activity,
                    activity.getPackageName() + ".fileprovider", apk);
        } catch (IllegalArgumentException e) {
            AppLog.e(TAG, "FileProvider 拿不到 URI", e);
            toast(activity, activity.getString(R.string.upd_cannot_open_apk));
            return;
        }

        AppLog.i(TAG, "下载完成，打开安装界面：" + apk + "（" + apk.length() + " 字节）");
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(intent);
        } catch (SecurityException e) {
            AppLog.e(TAG, "安装界面被拒绝打开", e);
            askForInstallPermission(activity);
        } catch (Exception e) {
            AppLog.e(TAG, "打不开安装界面", e);
            toast(activity, activity.getString(R.string.upd_no_installer));
        }
    }

    private static void askForInstallPermission(Activity activity) {
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(activity, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.upd_need_install_title)
                .setMessage(R.string.upd_need_install_msg)
                .setPositiveButton(R.string.upd_go_settings,
                        (d, w) -> openInstallPermission(activity))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private static void openInstallPermission(Activity activity) {
        try {
            Intent intent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName()))
                    : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (Exception e) {
            toast(activity, activity.getString(R.string.upd_no_settings_page));
        }
    }

    private static void clear(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (!file.delete()) {
                AppLog.w(TAG, "旧的安装包删不掉: " + file);
            }
        }
    }

    private static String failureText(Context context, Exception e, int withReason, int withoutReason) {
        String reason;
        if (e instanceof GithubReleases.Failure) {
            GithubReleases.Failure failure = (GithubReleases.Failure) e;
            reason = context.getString(failure.messageRes, failure.args);
        } else {
            reason = com.kooo.evcam.ui.FailureReason.of(context, e);
        }
        return reason != null
                ? context.getString(withReason, reason) : context.getString(withoutReason);
    }

    public static String currentVersion(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private static AlertDialog message(Activity activity, String text, boolean cancelable) {
        AlertDialog dialog = com.kooo.evcam.ui.CamDialogs.style(new MaterialAlertDialogBuilder(activity, R.style.Theme_Cam_MaterialAlertDialog)
                .setMessage(text)
                .setCancelable(cancelable)
                .create());
        dialog.show();
        return dialog;
    }

    private static void dismiss(AlertDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (IllegalArgumentException e) {
            }
        }
    }

    private static void post(Activity activity, Runnable action) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                action.run();
            }
        });
    }

    private static void toast(Context context, String text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
