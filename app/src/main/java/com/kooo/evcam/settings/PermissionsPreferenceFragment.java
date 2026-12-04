/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;

import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.WakeUpHelper;

public class PermissionsPreferenceFragment extends PreferenceFragmentCompat {

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        Context context = requireContext();
        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(context);
        setPreferenceScreen(screen);
        build(screen, context);
        PreferenceRows.apply(screen);
    }

    @Override
    public void onViewCreated(@androidx.annotation.NonNull android.view.View view,
                              @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        PreferenceRows.styleList(this, 28, 16);
    }

    @Override
    public void onResume() {
        super.onResume();
        PreferenceScreen screen = getPreferenceScreen();
        if (screen != null && getContext() != null) {
            screen.removeAll();
            build(screen, getContext());
            PreferenceRows.apply(screen);
        }
    }

    private void build(PreferenceScreen screen, Context context) {
        PreferenceCategory basic = category(screen, context, R.string.dev_perm_group_basic);
        add(basic, context, R.string.dev_perm_camera, R.string.dev_perm_camera_why,
                hasPermission(context, Manifest.permission.CAMERA), this::openAppSettings);
        add(basic, context, R.string.dev_perm_storage, R.string.dev_perm_storage_why,
                hasStoragePermission(context), this::openAppSettings);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(basic, context, R.string.dev_perm_notifications, R.string.dev_perm_notifications_why,
                    hasPermission(context, Manifest.permission.POST_NOTIFICATIONS),
                    this::openAppSettings);
        }
        add(basic, context, R.string.dev_perm_location, R.string.dev_perm_location_why,
                hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION), this::openAppSettings);
        if (new com.kooo.evcam.AppConfig(context).isFootageAudioEnabled()) {
            add(basic, context, R.string.dev_perm_microphone, R.string.dev_perm_microphone_why,
                    hasPermission(context, Manifest.permission.RECORD_AUDIO), this::openAppSettings);
        }

        PreferenceCategory advanced = category(screen, context, R.string.dev_perm_group_advanced);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(advanced, context, R.string.dev_perm_all_files, R.string.dev_perm_all_files_why,
                    Environment.isExternalStorageManager(), this::requestAllFiles);
        }
        add(advanced, context, R.string.dev_perm_overlay, R.string.dev_perm_overlay_why,
                WakeUpHelper.hasOverlayPermission(context), this::requestOverlay);
        add(advanced, context, R.string.dev_perm_usage_access, R.string.dev_perm_usage_access_why,
                com.kooo.evcam.camera.CameraHolderSuspects.hasUsageAccess(context),
                this::openUsageAccessSettings);
        add(advanced, context, R.string.dev_perm_battery, R.string.dev_perm_battery_why,
                isIgnoringBatteryOptimizations(context), null);
    }

    private PreferenceCategory category(PreferenceScreen screen, Context context, @StringRes int title) {
        PreferenceCategory category = new PreferenceCategory(context);
        category.setTitle(title);
        screen.addPreference(category);
        return category;
    }

    private void add(PreferenceCategory parent, Context context, @StringRes int title,
                     @StringRes int why, boolean granted, @Nullable Runnable onGrant) {
        Preference preference = new Preference(context);
        preference.setTitle(title);
        preference.setSummary(granted ? context.getString(R.string.dev_perm_granted)
                : context.getString(R.string.dev_perm_not_granted, context.getString(why)));
        boolean canGrant = !granted && onGrant != null;
        preference.setSelectable(canGrant);
        preference.setEnabled(onGrant != null);
        if (canGrant) {
            preference.setOnPreferenceClickListener(p -> {
                onGrant.run();
                return true;
            });
        }
        parent.addPreference(preference);
    }

    private boolean hasPermission(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasStoragePermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager()
                    || hasPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        return hasPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE);
    }

    private boolean isIgnoringBatteryOptimizations(Context context) {
        try {
            PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return power != null && power.isIgnoringBatteryOptimizations(context.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void openAppSettings() {
        launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + requireContext().getPackageName())));
    }

    private void requestAllFiles() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            launch(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + requireContext().getPackageName())));
        }
    }

    private void requestOverlay() {
        if (getContext() != null) {
            WakeUpHelper.requestOverlayPermission(getContext());
        }
    }

    private void openUsageAccessSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } catch (Throwable t) {
            AppLog.w("PermissionsPreference", "打不开使用情况访问设置页，改开应用详情: " + t);
            openAppSettings();
        }
    }

    private void launch(Intent intent) {
        try {
            startActivity(intent);
        } catch (Throwable t) {
            AppLog.w("PermissionsPreference", "打不开系统设置页: " + t);
            android.widget.Toast.makeText(getContext(),
                    R.string.dev_perm_settings_unavailable, android.widget.Toast.LENGTH_SHORT).show();
        }
    }
}
