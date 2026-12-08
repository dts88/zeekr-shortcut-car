/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

public class KeepAliveWorker extends Worker {
    private static final String TAG = "KeepAliveWorker";

    public KeepAliveWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppLog.d(TAG, "定时保活任务执行 - 确保应用进程活跃");
        com.kooo.evcam.blackbox.BlackBox.attach(getApplicationContext(), "WorkManager");
        com.kooo.evcam.blackbox.BlackBox.noteImportant("保活任务执行");
        if (UserExit.blocks(getApplicationContext(), "KeepAliveWorker")
                || !new AppConfig(getApplicationContext()).isAutoStartOnBoot()) {
            KeepAliveManager.stopKeepAliveWork(getApplicationContext());
            return Result.success();
        }
        AppLog.d(TAG, "应用进程保持活跃");
        com.kooo.evcam.recovery.Recovery.restore(getApplicationContext(), "keep-alive-task");
        return Result.success();
    }
}
