/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.blackbox.BlackBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public final class OpenScreens implements Application.ActivityLifecycleCallbacks {

    private static final String TAG = "OpenScreens";

    private static final List<Activity> ALIVE = new ArrayList<>();
    private static final Set<Activity> SHOWN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static Application installedOn;

    private OpenScreens() {
    }

    public static synchronized void install(Application app) {
        if (app == null || installedOn == app) {
            return;
        }
        installedOn = app;
        ALIVE.clear();
        SHOWN.clear();
        app.registerActivityLifecycleCallbacks(new OpenScreens());
    }

    public static int count() {
        return ALIVE.size();
    }

    static int close(boolean hiddenOnly, String why) {
        int closed = 0;
        StringBuilder names = new StringBuilder();
        List<Activity> alive = new ArrayList<>(ALIVE);
        for (int i = alive.size() - 1; i >= 0; i--) {
            Activity activity = alive.get(i);
            if (activity.isFinishing() || (hiddenOnly && SHOWN.contains(activity))) {
                continue;
            }
            try {
                activity.finish();
                closed++;
                names.append(names.length() == 0 ? "" : ", ").append(activity.getClass().getSimpleName());
            } catch (RuntimeException e) {
                AppLog.w(TAG, "finish " + activity.getClass().getSimpleName() + " failed: " + e);
            }
        }
        if (closed > 0) {
            BlackBox.noteImportant("停车：关掉开着的界面 " + closed + " 个（" + names + "；" + why + "）"
                    + BlackBox.afterScreenOff());
        }
        return closed;
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
        if (!ALIVE.contains(activity)) {
            ALIVE.add(activity);
        }
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        SHOWN.add(activity);
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        SHOWN.remove(activity);
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        SHOWN.remove(activity);
        ALIVE.remove(activity);
    }
}
