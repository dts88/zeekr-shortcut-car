/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

public class KeepAliveManager {
    private static final String TAG = "KeepAliveManager";
    private static final String KEEP_ALIVE_WORK_NAME = "keep_alive_work";

    public static void startKeepAliveWork(Context context) {
        if (!new AppConfig(context).isAutoStartOnBoot()) {
            stopKeepAliveWork(context);
            return;
        }
        AppLog.d(TAG, "启动定时保活任务（每15分钟）");

        PeriodicWorkRequest keepAliveWork = new PeriodicWorkRequest.Builder(
                KeepAliveWorker.class,
                15,
                TimeUnit.MINUTES
        ).build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                KEEP_ALIVE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                keepAliveWork
        );

        AppLog.d(TAG, "定时保活任务已启动");
    }

    public static void stopKeepAliveWork(Context context) {
        AppLog.d(TAG, "停止定时保活任务");
        WorkManager.getInstance(context).cancelUniqueWork(KEEP_ALIVE_WORK_NAME);
    }
}
