/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import com.kooo.evcam.profile.ProfileMigration;
import com.kooo.evcam.profile.ProfileStore;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import androidx.annotation.Nullable;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.MainActivity;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.overlay.OverlayCoordinator;
import com.kooo.evcam.button.ButtonAction;
import com.kooo.evcam.service.RecordingFloatingService;
import com.kooo.evcam.zeekr.DiagnosticsActivity;
import com.kooo.evcam.zeekr.RearViewMirrorService;
import com.kooo.evcam.zeekr.SideViewService;

public class SettingsPreferenceFragment extends PreferenceFragmentCompat {

    private static final String TAG = "SettingsPreference";

    private AppConfig appConfig;
    private final androidx.activity.result.ActivityResultLauncher<String> micPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                    this::onMicPermission);
    private SentryAlertRows sentryAlerts;
    private final java.util.List<AccessoryRows> accessoryRows = new java.util.ArrayList<>();
    private AutomationRows automationRows;
    private PlaceRows placeRows;
    private final androidx.activity.result.ActivityResultLauncher<String[]> bluetoothPermissions =
            registerForActivityResult(
                    new androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {
                        for (AccessoryRows rows : accessoryRows) {
                            rows.onPermissions();
                        }
                    });
    private boolean boundUnlocked;
    private static final String EXTERNAL_PREFIX = "external:";
    private static final String EXTERNAL_MISSING = "external-missing";
    private List<StorageHelper.VolumeInfo> storageVolumes;
    private static final String EXTRA_DIALOG_STATUS = "cam_dialog_status";
    private static final String SWITCH_SWIPE = "swipe";
    private static final String SWITCH_TAP = "tap";
    private static final String ROW_OFF = "off";
    private static final String CHANNEL_STABLE = "stable";
    private static final String CHANNEL_BETA = "beta";
    private static final String CHANNEL_ALPHA = "alpha";

    private static final String ARG_SECTION = "section";
    private static final String ARG_ROWS = "rows";

    public static SettingsPreferenceFragment forSection(String screenKey) {
        SettingsPreferenceFragment fragment = new SettingsPreferenceFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SECTION, screenKey);
        fragment.setArguments(args);
        return fragment;
    }

    public static SettingsPreferenceFragment forRows(String... keys) {
        SettingsPreferenceFragment fragment = new SettingsPreferenceFragment();
        Bundle args = new Bundle();
        args.putStringArray(ARG_ROWS, keys);
        fragment.setArguments(args);
        return fragment;
    }

    private void keepOnly(String[] keys) {
        androidx.preference.PreferenceScreen all = getPreferenceScreen();
        androidx.preference.PreferenceScreen picked =
                getPreferenceManager().createPreferenceScreen(requireContext());
        int order = 0;
        for (String key : keys) {
            Preference pref = all.findPreference(key);
            if (pref == null || pref.getParent() == null) {
                continue;
            }
            pref.getParent().removePreference(pref);
            pref.setOrder(order++);
            picked.addPreference(pref);
        }
        setPreferenceScreen(picked);
    }

    private static void hideSubPages(androidx.preference.PreferenceGroup group) {
        if (group == null) {
            return;
        }
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference child = group.getPreference(i);
            if (child instanceof androidx.preference.PreferenceScreen) {
                child.setVisible(false);
            } else if (child instanceof androidx.preference.PreferenceGroup) {
                hideSubPages((androidx.preference.PreferenceGroup) child);
            }
        }
    }

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        String section = rootKey;
        if (section == null && getArguments() != null) {
            section = getArguments().getString(ARG_SECTION);
        }
        String[] only = getArguments() != null ? getArguments().getStringArray(ARG_ROWS) : null;
        setPreferencesFromResource(R.xml.preferences, only != null ? null : section);
        if (only != null && getContext() != null) {
            keepOnly(only);
        }
        hideSubPages(getPreferenceScreen());
        if (getContext() == null) {
            return;
        }
        appConfig = new AppConfig(getContext());
        boundUnlocked = DeveloperMode.isUnlocked();

        bindRecording();
        bindStorage();
        bindRearView();
        bindSideView();
        bindFloating();
        bindAutomation();
        bindInterface();
        bindSystem();
        if (boundUnlocked) {
            bindAdvanced();
            bindDeveloper();
        }
        bindUpdate();
        tagExperimental();
        syncRows();

        PreferenceRows.apply(getPreferenceScreen());
        getPreferenceManager().setPreferenceComparisonCallback(
                new androidx.preference.PreferenceManager.SimplePreferenceComparisonCallback());
    }

    @Override
    public void onViewCreated(@androidx.annotation.NonNull android.view.View view,
                              @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        boolean inSetup = getArguments() != null && getArguments().getStringArray(ARG_ROWS) != null;
        PreferenceRows.styleList(this, inSetup ? 0 : 28, inSetup ? 8 : 16);
        PreferenceRows.animateChanges(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        SettingsShellFragment shell = shell();
        if (!DeveloperMode.isUnlocked() && getArguments() != null && shell != null
                && String.valueOf(getArguments().getString(ARG_SECTION))
                        .startsWith(SettingsShellFragment.DEVELOPER_SECTION)) {
            shell.showSection(SettingsShellFragment.DEFAULT_SECTION);
            return;
        }
        if (appConfig != null && boundUnlocked != DeveloperMode.isUnlocked()) {
            onCreatePreferences(null, null);
            return;
        }
        updateSavedIn();
        if (sentryAlerts != null) {
            sentryAlerts.refresh();
        }
        refreshRearViewWindow();
        refreshOverlayRows();
        refreshRecordQuality();
        syncRows();
        if (placeRows != null) {
            placeRows.resume();
        }
        SwitchNavPreference speedLimit = findPreference("pref_speed_limit_on_button");
        if (speedLimit != null && getContext() != null) {
            speedLimit.setValue(SpeedLimitDataFragment.summary(getContext()));
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (placeRows != null) {
            placeRows.pause();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        com.kooo.evcam.zeekr.RearViewWindowEditor.cancel();
        com.kooo.evcam.zeekr.SideViewPlacementEditor.cancel();
    }

    private void bindRecording() {
        bindCarModel();
        bindRecordQuality();

        onClick("pref_profile_editor",
                pref -> openFragment(new ProfileEditorFragment(), R.string.set_profile_editor_title));
        bindFootageAudio();

        bindSwitch("pref_auto_record", appConfig.isAutoStartRecording(),
                value -> appConfig.setAutoStartRecording(value));

        bindSwitch("pref_photo_via_jpeg", appConfig.isPhotoViaJpegEnabled(),
                enabled -> {
                    appConfig.setPhotoViaJpegEnabled(enabled);
                    toast(getString(R.string.msg_restart_required));
                });

        bindSwitch("pref_watermark", appConfig.isTimestampWatermarkEnabled(),
                value -> appConfig.setTimestampWatermarkEnabled(value));

        bindLicensePlate();

        bindSwitch("pref_info_bar", appConfig.isInfoBarEnabled(),
                value -> appConfig.setInfoBarEnabled(value));
        onClick("pref_info_bar", pref ->
                openFragment(new VehicleInfoFragment(), R.string.set_vehicle_info_title));
        SwitchNavPreference infoBar = findPreference("pref_info_bar");
        if (infoBar != null) {
            infoBar.setValue(getString(R.string.set_info_bar_value, appConfig.getInfoBarItems().size()));
        }

        if (findPreference(SentryAlertRows.MODE_KEY) != null) {
            sentryAlerts = new SentryAlertRows(this, this::requestSync);
            sentryAlerts.bind();
        }
    }

    private void bindCarModel() {
        bindSegmented("pref_car_model", SettingsRegistry.CAR_MODEL,
                SettingsRegistry.CAR_MODEL.sanitize(appConfig.getCarModel()), value -> {
                    appConfig.setCarModel(value);
                    new ProfileStore(requireContext()).select(ProfileMigration.presetIdFor(value));
                    toast(getString(R.string.msg_stream_changed, nameOf(SettingsRegistry.CAR_MODEL, value)));
                    refreshRecordQuality();
                });
    }

    private void bindRecordQuality() {
        SegmentedPreference pref = findPreference("pref_record_quality");
        if (pref == null) {
            return;
        }
        com.kooo.evcam.profile.QualityPreset[] presets = com.kooo.evcam.profile.QualityPreset.values();
        CharSequence[] names = new CharSequence[presets.length];
        String[] values = new String[presets.length];
        for (int i = 0; i < presets.length; i++) {
            values[i] = presets[i].key;
            names[i] = getString(presets[i] == com.kooo.evcam.profile.QualityPreset.SAVE_SPACE
                    ? R.string.editor_quality_space
                    : presets[i] == com.kooo.evcam.profile.QualityPreset.SHARPEST
                            ? R.string.editor_quality_sharp : R.string.editor_quality_balanced);
        }
        pref.setOptions(names, values);
        refreshRecordQuality();
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            if (getContext() == null) {
                return false;
            }
            ProfileStore store = new ProfileStore(requireContext());
            com.kooo.evcam.profile.Profile profile = store.current();
            com.kooo.evcam.profile.QualityPreset.fromKey(String.valueOf(newValue)).applyTo(profile);
            store.save(profile);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("设置变更: pref_record_quality → " + newValue);
            pref.setNote(recordQualityNote(profile));
            requestSync();
            return true;
        });
    }

    private void refreshRecordQuality() {
        SegmentedPreference pref = findPreference("pref_record_quality");
        if (pref == null || getContext() == null) {
            return;
        }
        com.kooo.evcam.profile.Profile profile = new ProfileStore(requireContext()).current();
        pref.setValue(profile.quality.key);
        pref.setNote(recordQualityNote(profile));
    }

    private CharSequence recordQualityNote(com.kooo.evcam.profile.Profile profile) {
        RecordingBudget budget = new RecordingBudget(requireContext(), profile);
        long perHour = budget.bytesPerHourFor(null);
        if (perHour <= 0) {
            return null;
        }
        String size = String.format(java.util.Locale.US, "%.1f",
                com.kooo.evcam.camera.StorageBudget.gigabytesPerHour(perHour));
        com.kooo.evcam.storage.StorageState.Snapshot state = com.kooo.evcam.storage.StorageState.current();
        long free = state.known && state.root != null ? state.freeBytes : 0;
        int hours = Math.round(com.kooo.evcam.camera.StorageBudget.hours(free, perHour));
        String text = hours > 0
                ? getResources().getQuantityString(R.plurals.set_record_quality_hours, hours, size, String.valueOf(hours))
                : getString(R.string.set_record_quality_per_hour, size);
        return budget.tuned() ? getString(R.string.set_record_quality_custom, text) : text;
    }

    private void bindStorage() {
        bindStorageLocation();

        bindStorageLimits();
        bindFootageLock();
        updateSavedIn();
    }

    private void bindFootageLock() {
        SwitchChipsPreference pref = findPreference("pref_footage_lock");
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setChecked(appConfig.isFootageLockEnabled());
        pref.setOptionsLabel(getString(R.string.set_footage_lock_auto));
        pref.addOption(getString(R.string.set_footage_lock_flash_chip), appConfig.isFlashLockEnabled(), on -> {
            appConfig.setFlashLockEnabled(on);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: pref_footage_lock_flash → " + (on ? "开" : "关"));
            com.kooo.evcam.storage.AutoLock.get().settingsChanged(getContext());
        });
        pref.addOption(getString(R.string.set_footage_lock_hazard_chip), appConfig.isHazardLockEnabled(), on -> {
            appConfig.setHazardLockEnabled(on);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: pref_footage_lock_hazard → " + (on ? "开" : "关"));
            com.kooo.evcam.storage.AutoLock.get().settingsChanged(getContext());
        });
        pref.setOptionsNote(getString(R.string.set_footage_lock_hazard_note));
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            if (Boolean.TRUE.equals(newValue)) {
                applyFootageLock(pref, true);
                return true;
            }
            final Context context = getContext() != null ? getContext().getApplicationContext() : null;
            if (context == null) {
                return false;
            }
            new Thread(() -> {
                com.kooo.evcam.storage.FootageLocks.Usage videos =
                        com.kooo.evcam.storage.FootageLocks.usage(StorageHelper.getVideoDir(context));
                com.kooo.evcam.storage.FootageLocks.Usage photos =
                        com.kooo.evcam.storage.FootageLocks.usage(StorageHelper.getPhotoDir(context));
                if (!isAdded()) {
                    return;
                }
                requireActivity().runOnUiThread(() -> confirmFootageLockOff(pref,
                        videos.files + photos.files, videos.bytes + photos.bytes));
            }, "footage-lock-off").start();
            return false;
        });
        updateFootageLocked();
    }

    private void confirmFootageLockOff(SwitchPreferenceCompat pref, int files, long bytes) {
        if (files == 0 || getContext() == null) {
            applyFootageLock(pref, false);
            return;
        }
        com.kooo.evcam.ui.CamDialogs.showDestructive(new MaterialAlertDialogBuilder(getContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_footage_lock_off_title)
                .setMessage(getResources().getQuantityString(R.plurals.dlg_footage_lock_off_msg,
                        files, files, StorageHelper.formatSize(bytes)))
                .setPositiveButton(R.string.dlg_footage_lock_off_ok, (dialog, which) -> applyFootageLock(pref, false))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void applyFootageLock(SwitchPreferenceCompat pref, boolean on) {
        appConfig.setFootageLockEnabled(on);
        pref.setChecked(on);
        com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: pref_footage_lock → " + (on ? "开" : "关"));
        com.kooo.evcam.storage.AutoLock.get().settingsChanged(getContext());
        updateFootageLocked();
    }

    private void updateFootageLocked() {
        SwitchChipsPreference pref = findPreference("pref_footage_lock");
        if (pref == null || getContext() == null) {
            return;
        }
        pref.setValue(getString(R.string.info_reading));
        final Context context = getContext().getApplicationContext();
        final boolean on = appConfig.isFootageLockEnabled();
        new Thread(() -> {
            com.kooo.evcam.storage.FootageLocks.Usage videos =
                    com.kooo.evcam.storage.FootageLocks.usage(StorageHelper.getVideoDir(context));
            com.kooo.evcam.storage.FootageLocks.Usage photos =
                    com.kooo.evcam.storage.FootageLocks.usage(StorageHelper.getPhotoDir(context));
            if (!isAdded()) {
                return;
            }
            int files = videos.files + photos.files;
            String size = StorageHelper.formatSize(videos.bytes + photos.bytes);
            final String result = files == 0 ? getString(R.string.set_footage_locked_none)
                    : on ? getString(R.string.set_footage_locked_value, files, size)
                    : getString(R.string.set_footage_locked_value_unprotected, files, size);
            requireActivity().runOnUiThread(() -> pref.setValue(result));
        }, "footage-locked").start();
    }

    private void confirmInternalStorage(ListPreference pref) {
        if (getContext() == null) {
            return;
        }
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(getContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_internal_title)
                .setMessage(R.string.dlg_internal_msg)
                .setPositiveButton(R.string.dlg_internal_ok, (dialog, which) ->
                        applyStorageLocation(pref, AppConfig.STORAGE_INTERNAL))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void bindStorageLocation() {
        ListPreference pref = findPreference("pref_storage_location");
        if (pref == null || getContext() == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setSummary(getString(R.string.info_checking_storage));

        final Context context = getContext().getApplicationContext();
        new Thread(() -> {
            final List<StorageHelper.VolumeInfo> volumes =
                    StorageHelper.listExternalVolumes(context);
            if (!isAdded()) {
                return;
            }
            requireActivity().runOnUiThread(() -> populateStorageLocation(pref, volumes));
        }, "storage-volumes").start();
    }

    private void populateStorageLocation(ListPreference pref,
                                         List<StorageHelper.VolumeInfo> volumes) {
        storageVolumes = volumes;

        List<String> labels = new ArrayList<>();
        List<String> values = new ArrayList<>();
        for (int i = 0; i < volumes.size(); i++) {
            labels.add(volumes.get(i).describe());
            values.add(EXTERNAL_PREFIX + i);
        }
        String current = currentStorageValue(volumes);
        if (EXTERNAL_MISSING.equals(current)) {
            labels.add(getString(R.string.storage_external_missing));
            values.add(EXTERNAL_MISSING);
        }
        labels.add(getString(StorageHelper.isInternalStorageAllowed()
                ? R.string.opt_internal_storage : R.string.opt_internal_storage_locked));
        values.add(AppConfig.STORAGE_INTERNAL);

        pref.setEntries(labels.toArray(new String[0]));
        pref.setEntryValues(values.toArray(new String[0]));
        pref.setValue(current);
        showStorageSummary(pref);

        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            String value = String.valueOf(newValue);
            if (EXTERNAL_MISSING.equals(value)) {
                return false;
            }
            if (AppConfig.STORAGE_INTERNAL.equals(value)) {
                if (!StorageHelper.isInternalStorageAllowed()) {
                    explainInternalStorageIsGated();
                    return false;
                }
                confirmInternalStorage(pref);
            } else {
                applyStorageLocation(pref, value);
            }
            return false;
        });
        updateSavedIn();
    }

    private String currentStorageValue(List<StorageHelper.VolumeInfo> volumes) {
        if (!appConfig.isUsingExternalSdCard()) {
            return AppConfig.STORAGE_INTERNAL;
        }
        if (volumes.isEmpty()) {
            return EXTERNAL_MISSING;
        }
        String pinned = appConfig.getCustomSdCardPath();
        if (pinned != null && !pinned.isEmpty()) {
            for (int i = 0; i < volumes.size(); i++) {
                if (pinned.equals(volumes.get(i).root.getAbsolutePath())) {
                    return EXTERNAL_PREFIX + i;
                }
            }
        }
        return EXTERNAL_PREFIX + "0";
    }

    private void showStorageSummary(ListPreference pref) {
        String[] fallback = StorageHelper.recordingFallback();
        pref.setSummary(fallback != null
                ? com.kooo.evcam.ui.StatusLine.fallbackText(pref.getContext(), fallback)
                : pref.getEntry());
    }

    private void explainInternalStorageIsGated() {
        if (getContext() == null) {
            return;
        }
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(getContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_internal_locked_title)
                .setMessage(R.string.dlg_internal_locked_msg)
                .setPositiveButton(R.string.action_got_it, null));
    }

    private void applyStorageLocation(ListPreference pref, String value) {
        if (value.startsWith(EXTERNAL_PREFIX)) {
            int index = Integer.parseInt(value.substring(EXTERNAL_PREFIX.length()));
            if (storageVolumes != null && index < storageVolumes.size()) {
                appConfig.setCustomSdCardPath(
                        storageVolumes.get(index).root.getAbsolutePath());
            }
            appConfig.setStorageLocation(AppConfig.STORAGE_EXTERNAL_SD);
        } else {
            appConfig.setCustomSdCardPath(null);
            appConfig.setStorageLocation(AppConfig.STORAGE_INTERNAL);
        }
        StorageHelper.clearCache();
        com.kooo.evcam.storage.StorageState.refresh(pref.getContext(), "storage-setting");
        pref.setValue(value);
        showStorageSummary(pref);
        toast(getString(R.string.msg_storage_changed, pref.getEntry()));
        updateSavedIn();
    }

    private void bindStorageLimits() {
        Preference pref = findPreference("pref_storage_limits");
        if (pref == null) {
            return;
        }
        showStorageLimits(pref);
        pref.setOnPreferenceClickListener(preference -> {
            editStorageLimits(pref);
            return true;
        });
    }

    private void showStorageLimits(Preference pref) {
        String limits = getString(R.string.set_storage_limits_value,
                describeLimit(appConfig.getVideoStorageLimitGb()), describeLimit(appConfig.getPhotoStorageLimitGb()));
        if (pref instanceof ValueActionPreference) {
            ((ValueActionPreference) pref).setValue(limits);
            pref.setSummary(storageKeepNote());
        } else {
            pref.setSummary(limits);
        }
    }

    private CharSequence storageKeepNote() {
        int limit = appConfig.getVideoStorageLimitGb();
        if (limit <= 0 || getContext() == null) {
            return null;
        }
        long perHour = new RecordingBudget(requireContext(), new ProfileStore(requireContext()).current())
                .bytesPerHourFor(null);
        if (perHour <= 0) {
            return null;
        }
        float hours = limit / com.kooo.evcam.camera.StorageBudget.gigabytesPerHour(perHour);
        return getString(R.string.set_storage_limits_keep, String.format(java.util.Locale.US, "%.1f", hours));
    }

    private void editStorageLimits(Preference pref) {
        Context context = requireContext();
        android.widget.EditText video = limitInput(context, appConfig.getVideoStorageLimitGb());
        android.widget.EditText photo = limitInput(context, appConfig.getPhotoStorageLimitGb());
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout box = new android.widget.LinearLayout(context);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(limitRow(context, R.string.set_storage_limits_video, video));
        box.addView(limitRow(context, R.string.set_storage_limits_photo, photo));
        android.widget.TextView note = com.kooo.evcam.ui.CamDialogs.note(context,
                getString(R.string.set_storage_limits_message));
        note.setPadding(0, pad / 2, 0, 0);
        box.addView(note);

        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.set_storage_limits_title)
                .setView(box)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    Integer videoGb = parseLimit(video);
                    Integer photoGb = parseLimit(photo);
                    if (videoGb == null || photoGb == null) {
                        toast(getString(R.string.msg_enter_number));
                        return;
                    }
                    appConfig.setVideoStorageLimitGb(videoGb);
                    appConfig.setPhotoStorageLimitGb(photoGb);
                    showStorageLimits(pref);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private static android.widget.EditText limitInput(Context context, int current) {
        android.widget.EditText input = com.kooo.evcam.ui.CamDialogs.input(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(current > 0 ? String.valueOf(current) : "");
        input.setSelectAllOnFocus(true);
        return input;
    }

    private static android.view.View limitRow(Context context, int labelRes, android.widget.EditText input) {
        float density = context.getResources().getDisplayMetrics().density;
        android.widget.LinearLayout row = new android.widget.LinearLayout(context);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(6 * density), 0, Math.round(6 * density));
        android.widget.TextView label = new android.widget.TextView(context);
        label.setTextAppearance(R.style.TextAppearance_Cam_Row);
        label.setText(labelRes);
        label.setMinWidth(Math.round(96 * density));
        row.addView(label);
        row.addView(input, new android.widget.LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.TextView unit = new android.widget.TextView(context);
        unit.setTextAppearance(R.style.TextAppearance_Cam_Row);
        unit.setText("GB");
        unit.setPaddingRelative(Math.round(12 * density), 0, 0, 0);
        row.addView(unit);
        return row;
    }

    private static Integer parseLimit(android.widget.EditText input) {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(text));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void bindLicensePlate() {
        SwitchNavPreference pref = findPreference("pref_license_plate");
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setChecked(appConfig.isLicensePlateEnabled());
        showLicensePlate(pref);
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean on = Boolean.TRUE.equals(newValue);
            if (on && appConfig.getLicensePlateRaw().isEmpty()) {
                editLicensePlate(pref, true);
                return false;
            }
            showPlateStamp(on);
            return true;
        });
        pref.setOnPreferenceClickListener(preference -> {
            editLicensePlate(pref, false);
            return true;
        });
    }

    private void editLicensePlate(SwitchNavPreference pref, boolean turnOn) {
        showTextDialog("pref_license_plate", getString(R.string.set_plate_title), getString(R.string.set_plate_hint),
                appConfig.getLicensePlateRaw(), raw -> {
                    String clean = LicensePlate.sanitize(raw);
                    appConfig.setLicensePlate(clean);
                    if (!clean.equals(raw.trim()) && !clean.isEmpty()) {
                        toast(getString(R.string.msg_plate_cleaned, clean));
                    }
                    boolean on = !clean.isEmpty() && (turnOn || pref.isChecked());
                    if (on != pref.isChecked()) {
                        showPlateStamp(on);
                        pref.setChecked(on);
                    }
                    showLicensePlate(pref);
                });
    }

    private void showPlateStamp(boolean on) {
        appConfig.setLicensePlateEnabled(on);
        com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: pref_license_plate → " + (on ? "开" : "关"));
    }

    private void showLicensePlate(SwitchNavPreference pref) {
        String plate = appConfig.getLicensePlateRaw();
        pref.setValue(plate.isEmpty() ? getString(R.string.set_plate_empty) : plate);
    }

    private String describeLimit(int gigabytes) {
        return gigabytes > 0 ? gigabytes + " GB" : getString(R.string.info_unlimited);
    }

    private void updateSavedIn() {
        ListPreference pref = findPreference("pref_storage_location");
        if (pref == null || getContext() == null) {
            return;
        }
        final Context context = getContext().getApplicationContext();
        final boolean recording = com.kooo.evcam.camera.CameraKeeper.get(requireContext()).isRecording();
        final String noDrive = getString(R.string.set_storage_usage_no_drive);
        final String failed = getString(R.string.info_read_failed);
        new Thread(() -> {
            String where;
            try {
                java.io.File dir = StorageHelper.savedVideoDir(context, recording);
                where = dir != null ? dir.getAbsolutePath() : noDrive;
            } catch (Throwable t) {
                where = failed;
            }
            final String found = where;
            if (isAdded()) {
                requireActivity().runOnUiThread(() -> {
                    if (isAdded()) {
                        pref.getExtras().putCharSequence(EXTRA_DIALOG_STATUS,
                                getString(R.string.set_storage_saved_in, found));
                    }
                });
            }
        }, "storage-saved-in").start();
    }

    private void bindRearView() {
        bindRearViewRow();
        bindSwitch("pref_rearview_camera_label", appConfig.isRearViewCameraLabelEnabled(), on -> {
            appConfig.setRearViewCameraLabelEnabled(on);
            RearViewMirrorService.refreshCameraLabel();
        });
        bindSwitchMode();

        LinkCategory head = findPreference("cat_rearview");
        if (head != null) {
            head.setLink(getString(R.string.set_rearview_guide_title),
                    () -> com.kooo.evcam.ui.RearViewGuide.show(getActivity()));
        }

        bindFisheye();
        bindRearViewWindow();
    }

    private void bindRearViewRow() {
        SegmentedPreference pref = findPreference("pref_rearview");
        if (pref == null) {
            return;
        }
        setOffOptions(pref, SettingsRegistry.REARVIEW_VIEWS);
        pref.setValue(rearViewRowValue());
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            Context context = getContext();
            if (context == null) {
                return false;
            }
            String value = String.valueOf(newValue);
            boolean wasOn = appConfig.isRearViewEnabled();
            if (ROW_OFF.equals(value)) {
                OverlayCoordinator.setRearViewEnabled(context, false);
            } else if (!wasOn && !OverlayCoordinator.canShowOverlay(context)) {
                askForOverlay(context);
                return false;
            } else {
                com.kooo.evcam.zeekr.MirrorViews views = com.kooo.evcam.zeekr.MirrorViews.fromKey(value);
                if (views != appConfig.getRearViewViews()) {
                    appConfig.setRearViewViews(views);
                    applyRearViewViews();
                }
                if (!wasOn) {
                    OverlayCoordinator.setRearViewEnabled(context, true);
                    toast(getString(R.string.msg_rearview_on));
                    com.kooo.evcam.ui.RearViewGuide.showOnce(getActivity());
                }
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant("设置变更: pref_rearview → " + value);
            requestSync();
            return true;
        });
    }

    private String rearViewRowValue() {
        return appConfig.isRearViewEnabled() ? appConfig.getRearViewViews().key : ROW_OFF;
    }

    private void bindSwitchMode() {
        SegmentedPreference pref = findPreference("pref_rearview_switch_mode");
        if (pref == null) {
            return;
        }
        pref.setOptions(new CharSequence[]{
                getString(R.string.opt_rearview_switch_swipe), getString(R.string.opt_rearview_switch_tap)},
                new String[]{SWITCH_SWIPE, SWITCH_TAP});
        pref.setValue(appConfig.isRearViewButtonMode() ? SWITCH_TAP : SWITCH_SWIPE);
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean tap = SWITCH_TAP.equals(newValue);
            appConfig.setRearViewButtonMode(tap);
            com.kooo.evcam.blackbox.BlackBox.noteImportant(
                    "设置变更: pref_rearview_switch_mode → " + (tap ? "点按切换" : "滑动切换"));
            if (getContext() == null) {
                return true;
            }
            if (tap) {
                Toast.makeText(getContext(), R.string.set_rearview_button_mode_summary, Toast.LENGTH_LONG).show();
            }
            if (appConfig.isRearViewEnabled()) {
                RearViewMirrorService.applyButtonMode(getContext());
            }
            return true;
        });
    }

    private void bindFisheye() {
        SwitchNavPreference pref = findPreference("pref_rearview_fisheye");
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setChecked(appConfig.isRearViewFisheyeCorrection());
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean on = Boolean.TRUE.equals(newValue);
            appConfig.setRearViewFisheyeCorrection(on);
            com.kooo.evcam.blackbox.BlackBox.noteImportant(
                    "开关变更: pref_rearview_fisheye → " + (on ? "开" : "关"));
            pushCorrection();
            return true;
        });
        showFov(pref);
        pref.setOnPreferenceClickListener(preference -> {
            editFov(pref);
            return true;
        });
    }

    private void showFov(SwitchNavPreference pref) {
        pref.setValue(getString(R.string.set_rearview_fisheye_value, Math.round(appConfig.getRearViewFov())));
    }

    private void editFov(SwitchNavPreference pref) {
        SliderDialog.Slider fov = new SliderDialog.Slider(null,
                (int) FisheyeProjectionBounds.MIN,
                (int) com.kooo.evcam.zeekr.FisheyeProjection.maxFovFor(appConfig.getFisheyeProjection()),
                Math.round(appConfig.getRearViewFov()), "°", getString(R.string.set_rearview_fov_summary),
                true, true, value -> {
                    appConfig.setRearViewFov(value);
                    pushCorrection();
                });
        SliderDialog.show(requireContext(), getString(R.string.set_rearview_fov_title),
                java.util.Collections.singletonList(fov), () -> showFov(pref));
    }

    private void bindRearViewWindow() {
        ValueActionPreference pref = findPreference("pref_rearview_window");
        if (pref == null) {
            return;
        }
        showRearViewWindow(pref);
        pref.setOnPreferenceClickListener(preference -> {
            if (getContext() != null) {
                com.kooo.evcam.zeekr.RearViewWindowEditor.show(requireContext(), appConfig, (width, height) -> {
                    if (isAdded()) {
                        showRearViewWindow(pref);
                    }
                });
            }
            return true;
        });
        pref.setAction(getString(R.string.action_reset), this::confirmRearViewReset);
    }

    private void showRearViewWindow(ValueActionPreference pref) {
        android.util.DisplayMetrics metrics =
                requireContext().getApplicationContext().getResources().getDisplayMetrics();
        pref.setValue(getString(R.string.set_rearview_window_value,
                appConfig.getRearViewWidth(metrics.widthPixels), appConfig.getRearViewHeight(metrics.heightPixels)));
    }

    private void confirmRearViewReset() {
        if (getContext() == null) {
            return;
        }
        com.kooo.evcam.ui.CamDialogs.showDestructive(new MaterialAlertDialogBuilder(
                requireContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_rearview_reset_title)
                .setMessage(R.string.set_rearview_reset_summary)
                .setPositiveButton(R.string.action_reset, (dialog, which) -> resetRearView())
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void resetRearView() {
        appConfig.resetRearViewLayout();
        SwitchPreferenceCompat label = findPreference("pref_rearview_camera_label");
        if (label != null) {
            label.setChecked(appConfig.isRearViewCameraLabelEnabled());
        }
        SwitchNavPreference fisheye = findPreference("pref_rearview_fisheye");
        if (fisheye != null) {
            fisheye.setChecked(appConfig.isRearViewFisheyeCorrection());
            showFov(fisheye);
        }
        refreshRearViewWindow();
        if (getContext() != null && appConfig.isRearViewEnabled()) {
            RearViewMirrorService.stop(getContext());
            RearViewMirrorService.start(getContext());
        }
        toast(getString(R.string.msg_rearview_reset));
    }

    private void refreshRearViewWindow() {
        ValueActionPreference pref = findPreference("pref_rearview_window");
        if (pref != null && getContext() != null) {
            showRearViewWindow(pref);
        }
    }

    private void applyRearViewViews() {
        android.content.Context context = getContext();
        if (context == null) {
            return;
        }
        com.kooo.evcam.camera.CameraKeeper.get(context).checkPipeline();
        com.kooo.evcam.camera.CameraKeeper.factsChanged();
        if (appConfig.isRearViewEnabled()) {
            RearViewMirrorService.applyLaneMode(context);
        }
    }

    private void pushCorrection() {
        if (getContext() != null && appConfig.isRearViewEnabled()) {
            RearViewMirrorService.applyCorrection(getContext());
        }
    }

    private void pushSize() {
        if (getContext() != null && appConfig.isRearViewEnabled()) {
            RearViewMirrorService.applySize(getContext());
        }
    }

    private void bindSideView() {
        bindSideViewRow();
        bindSegmented("pref_side_view_target", SettingsRegistry.SIDE_VIEW_TARGET,
                appConfig.getSideViewTarget(), value -> {
                    appConfig.setSideViewTarget(value);
                    SideViewService.applyConfig();
                });
        bindSlider("pref_side_view_min_speed", 0, AppConfig.SIDE_VIEW_MAX_MIN_SPEED,
                appConfig.getSideViewMinSpeed(), " km/h", value -> {
                    appConfig.setSideViewMinSpeed(value);
                    SideViewService.applyConfig();
                });
        bindSideViewPlacement();

        bindSwitch("pref_hud_mirror", appConfig.isHudMirrored(), value -> {
            appConfig.setHudMirrored(value);
            SideViewService.applyConfig();
        });
        bindHudPlace();
        bindHudPair("pref_hud_brightness", R.string.set_hud_brightness_title, this::showHudBrightness, () -> java.util.Arrays.asList(
                hudSlider(R.string.set_hud_opacity_title, 0, AppConfig.HUD_MIN_OPACITY, 100, appConfig.getHudOpacity(),
                        appConfig::setHudOpacity),
                hudSlider(R.string.set_hud_night_title, R.string.set_hud_night_summary, AppConfig.HUD_MIN_NIGHT, 100,
                        appConfig.getHudNight(), appConfig::setHudNight)));
        bindHudPair("pref_hud_contrast_pair", R.string.set_hud_contrast_pair_title, this::showHudContrast, () -> java.util.Arrays.asList(
                hudSlider(R.string.set_hud_contrast_title, R.string.set_hud_contrast_summary, AppConfig.HUD_MIN_CONTRAST,
                        AppConfig.HUD_MAX_CONTRAST, appConfig.getHudContrast(), appConfig::setHudContrast),
                hudSlider(R.string.set_hud_contrast_night_title, R.string.set_hud_contrast_night_summary,
                        AppConfig.HUD_MIN_CONTRAST, AppConfig.HUD_MAX_CONTRAST, appConfig.getHudContrastNight(),
                        appConfig::setHudContrastNight)));
    }

    private SliderDialog.Slider hudSlider(int titleRes, int noteRes, int min, int max, int current, IntSetter setter) {
        return new SliderDialog.Slider(getString(titleRes), min, max, current, "%",
                noteRes == 0 ? null : getString(noteRes), true, false, value -> {
                    setter.set(value);
                    SideViewService.applyConfig();
                });
    }

    private interface SliderList {
        java.util.List<SliderDialog.Slider> make();
    }

    private void bindHudPair(String key, int titleRes, java.util.function.Consumer<ValueActionPreference> show,
                             SliderList sliders) {
        ValueActionPreference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        show.accept(pref);
        pref.setOnPreferenceClickListener(preference -> {
            SliderDialog.show(requireContext(), getString(titleRes), sliders.make(), () -> show.accept(pref));
            return true;
        });
    }

    private void showHudBrightness(ValueActionPreference pref) {
        pref.setValue(getString(R.string.set_hud_brightness_value, appConfig.getHudOpacity(), appConfig.getHudNight()));
    }

    private void showHudContrast(ValueActionPreference pref) {
        pref.setValue(getString(R.string.set_hud_contrast_pair_value, appConfig.getHudContrast(),
                appConfig.getHudContrastNight()));
    }

    private void bindHudPlace() {
        ValueActionPreference pref = findPreference("pref_hud_place");
        if (pref == null) {
            return;
        }
        showHudPlace(pref);
        pref.setOnPreferenceClickListener(preference -> {
            Context context = requireContext();
            HudSketchView sketch = new HudSketchView(context);
            sketch.set(appConfig.getHudHeight(), appConfig.getHudShape(), appConfig.getHudEdge(),
                    appConfig.getHudVertical(), appConfig.getHudFade());
            java.util.List<SliderDialog.Slider> sliders = java.util.Arrays.asList(
                    hudSlider(R.string.set_hud_height_title, R.string.set_hud_height_summary, AppConfig.HUD_MIN_HEIGHT,
                            AppConfig.HUD_MAX_HEIGHT, appConfig.getHudHeight(), appConfig::setHudHeight)
                            .watch(sketch::setHeightPercent),
                    hudSlider(R.string.set_hud_shape_title, R.string.set_hud_shape_summary, AppConfig.HUD_MIN_SHAPE,
                            AppConfig.HUD_MAX_SHAPE, appConfig.getHudShape(), appConfig::setHudShape)
                            .watch(sketch::setShapePercent),
                    hudSlider(R.string.set_hud_edge_title, R.string.set_hud_edge_summary, 0, 100, appConfig.getHudEdge(),
                            appConfig::setHudEdge).watch(sketch::setEdgePercent),
                    hudSlider(R.string.set_hud_vertical_title, R.string.set_hud_vertical_summary, 0, 100,
                            appConfig.getHudVertical(), appConfig::setHudVertical).watch(sketch::setVerticalPercent),
                    hudSlider(R.string.set_hud_fade_title, R.string.set_hud_fade_summary, 0, AppConfig.HUD_MAX_FADE,
                            appConfig.getHudFade(), appConfig::setHudFade).watch(sketch::setFadePercent));
            SliderDialog.show(context, getString(R.string.set_hud_place_title), getString(R.string.dlg_hud_place_note),
                    sketch, sliders, () -> showHudPlace(pref));
            return true;
        });
    }

    private void showHudPlace(ValueActionPreference pref) {
        pref.setValue(getString(R.string.set_hud_place_value, appConfig.getHudHeight(), appConfig.getHudEdge()));
    }

    private void bindSideViewPlacement() {
        ValueActionPreference pref = findPreference("pref_side_view_place");
        if (pref == null) {
            return;
        }
        showSideViewPlacement(pref);
        pref.setOnPreferenceClickListener(preference -> {
            if (getContext() != null) {
                com.kooo.evcam.zeekr.SideViewPlacementEditor.show(requireContext(), appConfig, () -> {
                    if (isAdded()) {
                        showSideViewPlacement(pref);
                    }
                });
            }
            return true;
        });
        pref.setAction(getString(R.string.action_reset), () -> {
            appConfig.resetSideViewPlacement();
            SideViewService.applyPlacement();
            showSideViewPlacement(pref);
        });
    }

    private void showSideViewPlacement(ValueActionPreference pref) {
        android.util.DisplayMetrics metrics =
                requireContext().getApplicationContext().getResources().getDisplayMetrics();
        com.kooo.evcam.zeekr.SideViewPlacement.Rect rect = com.kooo.evcam.zeekr.SideViewPlacement.compute(
                metrics.widthPixels, metrics.heightPixels, com.kooo.evcam.zeekr.LaneCycle.LEFT,
                appConfig.getSideViewPlacement());
        pref.setValue(getString(R.string.set_side_view_place_value, rect.width, rect.height));
    }

    private void bindSideViewRow() {
        SegmentedPreference pref = findPreference("pref_side_view");
        if (pref == null) {
            return;
        }
        setOffOptions(pref, SettingsRegistry.SIDE_VIEW_MODE);
        showSideViewRow(pref);
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            Context context = getContext();
            if (context == null) {
                return false;
            }
            String value = String.valueOf(newValue);
            boolean wasOn = appConfig.isSideViewEnabled();
            if (ROW_OFF.equals(value)) {
                OverlayCoordinator.setSideViewEnabled(context, false);
            } else if (!wasOn && !OverlayCoordinator.canShowOverlay(context)) {
                askForOverlay(context);
                return false;
            } else {
                if (!value.equals(appConfig.getSideViewMode())) {
                    appConfig.setSideViewMode(value);
                    SideViewService.applyConfig();
                }
                if (!wasOn) {
                    OverlayCoordinator.setSideViewEnabled(context, true);
                }
            }
            com.kooo.evcam.blackbox.BlackBox.noteImportant("设置变更: pref_side_view → " + value);
            pref.setNote(sideViewNote(value));
            requestSync();
            return true;
        });
    }

    private void showSideViewRow(SegmentedPreference pref) {
        String value = appConfig.isSideViewEnabled() ? appConfig.getSideViewMode() : ROW_OFF;
        pref.setValue(value);
        pref.setNote(sideViewNote(value));
    }

    private CharSequence sideViewNote(String value) {
        return ROW_OFF.equals(value) ? null : getString(sideViewModeNote(value));
    }

    private static int sideViewModeNote(String mode) {
        if (AppConfig.SIDE_VIEW_MODE_FULL.equals(mode)) {
            return R.string.set_side_view_mode_full_note;
        }
        return AppConfig.SIDE_VIEW_MODE_MINIMAL.equals(mode)
                ? R.string.set_side_view_mode_minimal_note : R.string.set_side_view_mode_standard_note;
    }

    private String nameOf(SettingSpec spec, String value) {
        int index = spec.indexOf(spec.sanitize(value));
        return index >= 0 ? localizedNames(spec)[index] : "";
    }


    private void bindFloating() {
        bindOverlaySwitch("pref_recording_floating", appConfig.isRecordingFloatingEnabled(),
                OverlayCoordinator::setRecordButtonEnabled, on -> requestSync());
        SwitchChipsPreference floating = findPreference("pref_recording_floating");
        if (floating != null) {
            floating.addOption(getString(R.string.set_floating_duration_title),
                    appConfig.isFloatingDurationVisible(), on -> {
                        appConfig.setFloatingDurationVisible(on);
                        com.kooo.evcam.blackbox.BlackBox.noteImportant(
                                "开关变更: pref_floating_duration → " + (on ? "开" : "关"));
                        pushFloatingStyle();
                    });
            floating.addOption(getString(R.string.set_floating_lock_title),
                    appConfig.isFloatingPositionLocked(), on -> {
                        appConfig.setFloatingPositionLocked(on);
                        com.kooo.evcam.blackbox.BlackBox.noteImportant(
                                "开关变更: pref_floating_lock → " + (on ? "开" : "关"));
                    });
        }

        bindFloatingAction("pref_floating_tap", appConfig::getFloatingTapAction, appConfig::setFloatingTapAction);
        bindFloatingAction("pref_floating_long_press", appConfig::getFloatingLongPressAction,
                appConfig::setFloatingLongPressAction);

        ValueActionPreference appearance = findPreference("pref_floating_appearance");
        if (appearance != null) {
            showFloatingAppearance(appearance);
            appearance.setOnPreferenceClickListener(preference -> {
                editFloatingAppearance(appearance);
                return true;
            });
            appearance.setAction(getString(R.string.action_reset), () -> confirmFloatingReset(appearance));
        }

        bindSwitch("pref_speed_limit_on_button", appConfig.isSpeedLimitOnButton(), on -> {
            appConfig.setSpeedLimitOnButton(on);
            pushFloatingStyle();
        });
        onClick("pref_speed_limit_on_button",
                pref -> openFragment(new SpeedLimitDataFragment(), R.string.set_speed_limit_data_title));
        SwitchNavPreference speedLimit = findPreference("pref_speed_limit_on_button");
        if (speedLimit != null) {
            speedLimit.setValue(SpeedLimitDataFragment.summary(requireContext()));
        }
        bindSegmented("pref_cluster_limit_size", SettingsRegistry.CLUSTER_LIMIT_SIZE,
                appConfig.getClusterLimitSizeValue(), value -> {
                    appConfig.setClusterLimitSize(value);
                    pushFloatingStyle();
                });
        bindAccessories();
    }

    private void bindAccessories() {
        detachAccessories();
        bindSwitch(AccessoryRows.SWITCH_KEY, appConfig.isAccessoriesEnabled(), on -> {
            appConfig.setAccessoriesEnabled(on);
            com.kooo.evcam.button.SmartButtons buttons = com.kooo.evcam.button.SmartButtons.get();
            if (buttons != null) {
                buttons.setEnabled(on);
            }
        });
        bindSegmented(AccessoryRows.PANEL_KEY, SettingsRegistry.KNOB_PANEL, appConfig.getKnobPanel(),
                appConfig::setKnobPanel);
        androidx.preference.PreferenceCategory category = findPreference(AccessoryRows.CATEGORY_KEY);
        if (category != null) {
            AccessoryRows rows = new AccessoryRows(this, category, bluetoothPermissions);
            accessoryRows.add(rows);
            rows.bind();
        }
    }

    private void detachAccessories() {
        for (AccessoryRows rows : accessoryRows) {
            rows.detach();
        }
        accessoryRows.clear();
    }

    private void bindAutomation() {
        detachAutomation();
        androidx.preference.PreferenceCategory category = findPreference(AutomationRows.CATEGORY_KEY);
        if (category != null) {
            automationRows = new AutomationRows(this, category);
            automationRows.bind();
        }
        androidx.preference.PreferenceCategory places = findPreference(PlaceRows.CATEGORY_KEY);
        if (places != null) {
            placeRows = new PlaceRows(this, places);
            placeRows.bind();
            if (isResumed()) {
                placeRows.resume();
            }
        }
    }

    private void detachAutomation() {
        if (automationRows != null) {
            automationRows.detach();
            automationRows = null;
        }
        if (placeRows != null) {
            placeRows.detach();
            placeRows = null;
        }
    }

    @Override
    public void onDestroy() {
        detachAccessories();
        detachAutomation();
        super.onDestroy();
    }

    private void showFloatingAppearance(ValueActionPreference pref) {
        pref.setValue(getString(R.string.set_floating_appearance_value,
                appConfig.getRecordingFloatingButtonSizeDp(), appConfig.getFloatingWindowAlpha()));
    }

    private void editFloatingAppearance(ValueActionPreference pref) {
        java.util.List<SliderDialog.Slider> sliders = java.util.Arrays.asList(
                new SliderDialog.Slider(getString(R.string.set_button_size_title), 48, 150,
                        appConfig.getRecordingFloatingButtonSizeDp(), " dp", null, true, false, value -> {
                            appConfig.setRecordingFloatingButtonSizeDp(value);
                            pushFloatingStyle();
                        }),
                new SliderDialog.Slider(getString(R.string.set_floating_alpha_title), 20, 100,
                        appConfig.getFloatingWindowAlpha(), "%", null, true, false, value -> {
                            appConfig.setFloatingWindowAlpha(value);
                            pushFloatingStyle();
                        }),
                new SliderDialog.Slider(getString(R.string.set_button_text_size_title), 8, 24,
                        appConfig.getRecordingFloatingTimeTextSizeSp(), " sp", null,
                        appConfig.isFloatingDurationVisible(), false, value -> {
                            appConfig.setRecordingFloatingTimeTextSizeSp(value);
                            pushFloatingStyle();
                        }));
        SliderDialog.show(requireContext(), getString(R.string.set_group_appearance), sliders,
                () -> showFloatingAppearance(pref));
    }

    private void confirmFloatingReset(ValueActionPreference pref) {
        if (getContext() == null) {
            return;
        }
        com.kooo.evcam.ui.CamDialogs.showDestructive(new MaterialAlertDialogBuilder(
                requireContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_floating_reset_title)
                .setMessage(R.string.set_reset_floating_summary)
                .setPositiveButton(R.string.action_reset, (dialog, which) -> {
                    appConfig.resetRecordingFloatingLayout();
                    sendToRecordingFloating(RecordingFloatingService.ACTION_RESET_POSITION, null);
                    showFloatingAppearance(pref);
                    toast(getString(R.string.msg_floating_reset));
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void bindFloatingAction(String key, java.util.function.Supplier<String> current, StringSetter onPick) {
        Preference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        PreferenceRows.markValue(pref);
        pref.setSummary(ButtonAction.forFloating(current.get()).label(requireContext()));
        pref.setOnPreferenceClickListener(p -> {
            Context context = getContext();
            if (context == null) {
                return true;
            }
            ButtonActionPicker.show(context, p.getTitle(), ButtonAction.forFloating(current.get()), picked -> {
                onPick.set(picked.key);
                p.setSummary(picked.label(context));
                com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: " + key + " → " + picked.key);
            });
            return true;
        });
    }

    private void pushFloatingStyle() {
        sendToRecordingFloating(RecordingFloatingService.ACTION_UPDATE_STYLE, null);
    }

    private void sendToRecordingFloating(String action, Intent extras) {
        if (getContext() == null) {
            return;
        }
        final Context context = getContext().getApplicationContext();
        new Thread(() -> {
            try {
                Intent intent = new Intent(context, RecordingFloatingService.class);
                intent.setAction(action);
                if (extras != null) {
                    intent.putExtras(extras);
                }
                context.startService(intent);
            } catch (Exception e) {
                AppLog.e(TAG, "录制悬浮服务指令失败: " + action, e);
            }
        }, "recording-floating-cmd").start();
    }

    private void bindLanguage() {
        bindEnum("pref_language", SettingsRegistry.LANGUAGE, appConfig.getLanguageMode(),
                value -> {
                    appConfig.setLanguageMode(value);
                    Languages.apply(value);
                });
    }

    private void bindInterface() {
        bindLanguage();
        bindSegmented("pref_rail_side", SettingsRegistry.ACTION_RAIL_SIDE,
                appConfig.getActionRailSide(), value -> {
                    appConfig.setActionRailSide(value);
                    appConfig.setRailSideChosen();
                });
        bindSwitch("pref_recording_stats", appConfig.isRecordingStatsEnabled(),
                value -> appConfig.setRecordingStatsEnabled(value));

        bindSwitch("pref_reduce_motion", appConfig.isReduceMotionWhileRecording(),
                value -> appConfig.setReduceMotionWhileRecording(value));

        bindInterfaceFisheye();
    }

    private void bindInterfaceFisheye() {
        ValueActionPreference pref = findPreference("pref_fisheye");
        if (pref == null) {
            return;
        }
        showInterfaceFisheye(pref);
        pref.setOnPreferenceClickListener(preference -> {
            editInterfaceFisheye(pref);
            return true;
        });
    }

    private void showInterfaceFisheye(ValueActionPreference pref) {
        String projection = SettingsRegistry.FISHEYE_PROJECTION.sanitize(appConfig.getFisheyeProjection());
        int fov = Math.round(com.kooo.evcam.zeekr.FisheyeProjection.clampFov(appConfig.getFisheyeFov(), projection));
        pref.setValue(getString(R.string.set_fisheye_value,
                nameOf(SettingsRegistry.FISHEYE_PROJECTION, projection), fov));
    }

    private void editInterfaceFisheye(ValueActionPreference pref) {
        Context context = requireContext();
        SettingSpec spec = SettingsRegistry.FISHEYE_PROJECTION;
        String[] values = spec.values();
        final String[] projection = {spec.sanitize(appConfig.getFisheyeProjection())};
        final SliderDialog.Slider[] fov = {fisheyeSlider(projection[0], Math.round(appConfig.getFisheyeFov()))};
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(context);
        holder.setPadding(pad, 0, pad, 0);
        holder.addView(SliderDialog.block(context, fov[0]));
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.set_rearview_fisheye_title)
                .setSingleChoiceItems(localizedNames(spec), Math.max(0, spec.indexOf(projection[0])),
                        (dialog, which) -> {
                            projection[0] = values[which];
                            fov[0] = fisheyeSlider(projection[0], fov[0].value());
                            holder.removeAllViews();
                            holder.addView(SliderDialog.block(context, fov[0]));
                        })
                .setView(holder)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    appConfig.setFisheyeProjection(projection[0]);
                    appConfig.setFisheyeFov(fov[0].value());
                    showInterfaceFisheye(pref);
                    pushCorrection();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private SliderDialog.Slider fisheyeSlider(String projection, int fov) {
        return new SliderDialog.Slider(getString(R.string.set_fisheye_fov_title),
                (int) FisheyeProjectionBounds.MIN, (int) com.kooo.evcam.zeekr.FisheyeProjection.maxFovFor(projection),
                fov, "°", getString(R.string.set_fisheye_fov_summary), true, false, value -> {
                });
    }

    private void bindSystem() {
        onClick("pref_diagnostics", pref ->
                startActivity(new Intent(getContext(), DiagnosticsActivity.class)));
        ValueActionPreference backup = findPreference("pref_settings_backup");
        if (backup != null) {
            backup.setSummary(getString(R.string.set_settings_import_summary,
                    SettingsBackup.currentMajor(requireContext())));
            backup.setValue(getString(R.string.action_import));
            backup.setOnPreferenceClickListener(preference -> {
                SettingsBackupFlow.startImport(requireActivity());
                return true;
            });
            backup.setAction(getString(R.string.action_export), () -> SettingsBackupFlow.export(requireActivity()));
        }
        Preference firstRun = findPreference("pref_first_run");
        if (firstRun != null) {
            firstRun.setOnPreferenceClickListener(preference -> {
                if (getActivity() instanceof com.kooo.evcam.MainActivity) {
                    ((com.kooo.evcam.MainActivity) getActivity()).showSetup();
                }
                return true;
            });
        }
        bindDriveSound();

        bindSwitch("pref_auto_start", appConfig.isAutoStartOnBoot(),
                value -> {
                    appConfig.setAutoStartOnBoot(value);
                    if (value) {
                        com.kooo.evcam.KeepAliveManager.startKeepAliveWork(requireContext());
                    } else {
                        com.kooo.evcam.KeepAliveManager.stopKeepAliveWork(requireContext());
                    }
                });
        bindScreenOffKeep();
    }

    private void bindScreenOffKeep() {
        SwitchNavPreference pref = findPreference("pref_screen_off_keep_recording");
        if (pref == null) {
            return;
        }
        pref.showSentryStatus();
        bindSwitch("pref_screen_off_keep_recording", appConfig.isScreenOffKeepRecording(),
                value -> appConfig.setScreenOffKeepRecording(value));
        showScreenOffFps(pref);
        pref.setOnPreferenceClickListener(preference -> {
            SettingSpec spec = SettingsRegistry.SCREEN_OFF_FPS;
            showChoice(getString(R.string.set_screen_off_fps_title), null, getString(R.string.set_screen_off_fps_note),
                    localizedNames(spec), spec.values(), spec.sanitize(appConfig.getScreenOffFpsChoice()), value -> {
                        appConfig.setScreenOffFpsChoice(value);
                        showScreenOffFps(pref);
                    });
            return true;
        });
    }

    private void showScreenOffFps(SwitchNavPreference pref) {
        pref.setValue(nameOf(SettingsRegistry.SCREEN_OFF_FPS, appConfig.getScreenOffFpsChoice()));
    }

    private void bindAdvanced() {
        bindEnum("pref_recording_mode", SettingsRegistry.RECORDING_MODE,
                appConfig.getRecordingMode(), value -> appConfig.setRecordingMode(value),
                this::showRecordingModeSummary);

        bindSwitch("pref_force_h264", appConfig.isForceH264Encoding(),
                value -> appConfig.setForceH264Encoding(value));

        onClick("pref_image_adjust", pref -> {
            if (getActivity() instanceof MainActivity) {
                MainActivity main = (MainActivity) getActivity();
                appConfig.setImageAdjustEnabled(true);
                main.setImageAdjustEnabled(true);
                main.showImageAdjustFloatingWindow();
            }
        });

        ValueActionPreference adjust = findPreference("pref_image_adjust");
        if (adjust != null) {
            adjust.setAction(getString(R.string.action_reset), () -> {
                if (getActivity() instanceof MainActivity) {
                    com.kooo.evcam.camera.ImageAdjustManager manager =
                            ((MainActivity) getActivity()).getImageAdjustManager();
                    if (manager != null) {
                        manager.resetToDefault();
                        toast(getString(R.string.msg_adjust_reset));
                    }
                }
            });
        }

        onClick("pref_camera_mapping", pref -> {
            if (getContext() != null) {
                SettingsDialogs.showCameraMappingDialog(
                        getContext(), appConfig, this::updateCameraMappingSummary);
            }
        });
        updateCameraMappingSummary();

    }

    private void showSideViewCalibration(ValueActionPreference pref) {
        pref.setValue(getString(R.string.dev_side_view_calibration_value,
                appConfig.getSideViewBack(), appConfig.getSideViewUp(), appConfig.getSideViewFov()));
    }

    private void editSideViewCalibration(ValueActionPreference pref) {
        int maxBack = Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_YAW_DEGREES);
        int maxUp = Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_PITCH_DEGREES);
        java.util.List<SliderDialog.Slider> sliders = java.util.Arrays.asList(
                new SliderDialog.Slider(getString(R.string.dev_side_view_back_title), -maxBack, maxBack,
                        appConfig.getSideViewBack(), "°", getString(R.string.dev_side_view_back_summary),
                        true, false, value -> {
                            appConfig.setSideViewBack(value);
                            SideViewService.applyAim();
                        }),
                new SliderDialog.Slider(getString(R.string.dev_side_view_up_title), -maxUp, maxUp,
                        appConfig.getSideViewUp(), "°", getString(R.string.dev_side_view_up_summary),
                        true, false, value -> {
                            appConfig.setSideViewUp(value);
                            SideViewService.applyAim();
                        }),
                new SliderDialog.Slider(getString(R.string.dev_side_view_fov_title),
                        Math.round(com.kooo.evcam.zeekr.SideViewProjection.MIN_FOV_DEGREES),
                        Math.round(com.kooo.evcam.zeekr.SideViewProjection.MAX_FOV_DEGREES),
                        appConfig.getSideViewFov(), "°", getString(R.string.dev_side_view_fov_summary),
                        true, false, value -> {
                            appConfig.setSideViewFov(value);
                            SideViewService.applyAim();
                        }));
        SliderDialog.show(requireContext(), getString(R.string.dev_side_view_calibration_title), sliders,
                () -> showSideViewCalibration(pref));
    }

    private void showRecordingModeSummary() {
        ListPreference pref = findPreference("pref_recording_mode");
        if (pref != null && getContext() != null) {
            pref.setSummary(getString(R.string.set_recording_mode_summary, pref.getEntry()));
        }
    }

    private void updateCameraMappingSummary() {
        Preference pref = findPreference("pref_camera_mapping");
        if (pref == null) {
            return;
        }
        pref.setSummary(getString(appConfig.hasCameraOverride()
                ? R.string.info_mapping_manual : R.string.info_mapping_auto));
    }

    private void bindDeveloper() {
        onClick("pref_permissions",
                pref -> openFragment(new PermissionsPreferenceFragment(), R.string.dev_permissions_title));

        SwitchPreferenceCompat brand = findPreference("pref_watermark_brand");
        if (brand != null) {
            brand.setPersistent(false);
            brand.setChecked(true);
            brand.setEnabled(false);
        }

        bindSwitch("pref_vehicle_status", appConfig.isVehicleStatusEnabled(),
                value -> appConfig.setVehicleStatusEnabled(value));

        bindSwitch("pref_raw_frame_dump", appConfig.isRawFrameDumpEnabled(),
                appConfig::setRawFrameDumpEnabled);

        bindSwitch("pref_gpu_fisheye_preview", appConfig.isGpuFisheyePreview(),
                appConfig::setGpuFisheyePreview);
        bindSwitch("pref_gpu_fisheye_video", appConfig.isGpuFisheyeVideo(),
                appConfig::setGpuFisheyeVideo);

        bindSwitch("pref_camera_holder_suspects", appConfig.isCameraHolderSuspectsEnabled(),
                appConfig::setCameraHolderSuspectsEnabled);

        ValueActionPreference calibration = findPreference("pref_side_view_calibration");
        if (calibration != null) {
            showSideViewCalibration(calibration);
            calibration.setOnPreferenceClickListener(preference -> {
                editSideViewCalibration(calibration);
                return true;
            });
        }

        bindSwitch("pref_playback_read_durations", appConfig.isPlaybackReadDurations(),
                appConfig::setPlaybackReadDurations);

        onClick("pref_repair_mp4", pref -> {
            if (getActivity() == null) {
                return;
            }
            boolean recording = com.kooo.evcam.camera.CameraKeeper.get(requireContext()).isRecording();
            com.kooo.evcam.repair.Mp4RepairFlow.start(getActivity(), recording);
        });

        onClick("pref_archive", pref -> {
            if (getActivity() == null) {
                return;
            }
            boolean recording = com.kooo.evcam.camera.CameraKeeper.get(requireContext()).isRecording();
            com.kooo.evcam.repair.ArchiveFlow.start(getActivity(), recording);
        });

    }

    @Override
    public void onDisplayPreferenceDialog(Preference preference) {
        if (preference instanceof ListPreference) {
            showChoiceDialog((ListPreference) preference);
            return;
        }
        super.onDisplayPreferenceDialog(preference);
    }

    private void showChoiceDialog(ListPreference pref) {
        CharSequence[] entries = pref.getEntries();
        CharSequence[] values = pref.getEntryValues();
        if (entries == null || values == null || entries.length != values.length) {
            super.onDisplayPreferenceDialog(pref);
            return;
        }
        String[] keys = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            keys[i] = values[i].toString();
        }
        CharSequence title = pref.getDialogTitle() != null
                ? pref.getDialogTitle() : pref.getTitle();
        showChoice(title, pref.getExtras().getCharSequence(EXTRA_DIALOG_STATUS), pref.getDialogMessage(),
                entries, keys, pref.getValue(), value -> {
                    if (pref.callChangeListener(value)) {
                        pref.setValue(value);
                    }
                });
    }

    private void showChoice(CharSequence title, CharSequence status, CharSequence note,
                            CharSequence[] entries, String[] values, String current, StringSetter onPick) {
        int index = -1;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                index = i;
                break;
            }
        }
        final int[] picked = {index};
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(
                requireContext(), R.style.Theme_Cam_MaterialAlertDialog);
        if (status == null) {
            builder.setTitle(title);
        } else {
            builder.setCustomTitle(titleWithStatus(title, status));
        }
        if (note != null) {
            int pad = (int) (24 * getResources().getDisplayMetrics().density);
            android.widget.TextView view = com.kooo.evcam.ui.CamDialogs.note(requireContext(), note);
            view.setPadding(pad, pad / 2, pad, pad / 2);
            builder.setView(view);
        }
        com.kooo.evcam.ui.CamDialogs.show(builder
                .setSingleChoiceItems(entries, picked[0], (d, which) -> picked[0] = which)
                .setPositiveButton(R.string.action_ok, (d, w) -> {
                    if (picked[0] < 0 || picked[0] >= values.length) {
                        return;
                    }
                    onPick.set(values[picked[0]]);
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private android.view.View titleWithStatus(CharSequence title, CharSequence status) {
        Context context = requireContext();
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout box = new android.widget.LinearLayout(context);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad / 2);
        android.widget.TextView heading = new android.widget.TextView(context);
        heading.setTextAppearance(R.style.TextAppearance_Cam_Title);
        heading.setText(title);
        box.addView(heading);
        android.widget.TextView line = com.kooo.evcam.ui.CamDialogs.note(context, status);
        line.setPadding(0, pad / 2, 0, 0);
        box.addView(line);
        return box;
    }

    private void showTextDialog(String key, CharSequence title, CharSequence message, String current,
                                StringSetter onSave) {
        final android.widget.EditText input =
                com.kooo.evcam.ui.CamDialogs.input(requireContext());
        input.setText(current);
        input.setSelectAllOnFocus(true);
        configureInput(key, input);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        android.widget.LinearLayout box = new android.widget.LinearLayout(requireContext());
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        if (message != null) {
            android.widget.TextView note = com.kooo.evcam.ui.CamDialogs.note(requireContext(), message);
            note.setPadding(0, pad / 2, 0, 0);
            box.addView(note);
        }

        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(R.string.action_save,
                        (dialog, which) -> onSave.set(input.getText().toString()))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void configureInput(String key, android.widget.EditText input) {
        if ("pref_license_plate".equals(key)) {
            input.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            input.setFilters(new android.text.InputFilter[]{
                    new android.text.InputFilter.LengthFilter(LicensePlate.MAX_LENGTH)});
            return;
        }
    }

    
    private void bindUpdate() {
        ValueActionPreference check = findPreference("pref_check_update");
        if (check != null && getContext() != null) {
            check.setValue(getString(R.string.set_check_update_summary,
                    com.kooo.evcam.update.UpdateFlow.currentVersion(getContext())));
            check.setAction(getString(R.string.action_check),
                    () -> com.kooo.evcam.update.UpdateFlow.start(getActivity()));
        }
        onClick("pref_check_update",
                pref -> com.kooo.evcam.update.UpdateFlow.start(getActivity()));

        SegmentedPreference channel = findPreference("pref_update_channel");
        if (channel != null) {
            channel.setOptions(new CharSequence[] {getString(R.string.opt_channel_stable),
                    getString(R.string.opt_channel_beta), getString(R.string.opt_channel_alpha)},
                    new String[] {CHANNEL_STABLE, CHANNEL_BETA, CHANNEL_ALPHA});
            String current = !appConfig.isUpdateBetaEnabled() ? CHANNEL_STABLE
                    : appConfig.isUpdateAlphaEnabled() ? CHANNEL_ALPHA : CHANNEL_BETA;
            channel.setValue(current);
            channel.setSummary(channelNote(current));
            channel.setOnPreferenceChangeListener((preference, newValue) -> {
                String value = String.valueOf(newValue);
                appConfig.setUpdateBetaEnabled(!CHANNEL_STABLE.equals(value));
                appConfig.setUpdateAlphaEnabled(CHANNEL_ALPHA.equals(value));
                com.kooo.evcam.blackbox.BlackBox.noteImportant("设置变更: pref_update_channel → " + value);
                channel.setSummary(channelNote(value));
                return true;
            });
        }
        onClick("pref_about", pref -> startActivity(new Intent(requireContext(),
                com.kooo.evcam.zeekr.AboutActivity.class)));
    }

    private CharSequence channelNote(String channel) {
        return getString(CHANNEL_ALPHA.equals(channel) ? R.string.set_update_alpha_summary
                : CHANNEL_BETA.equals(channel) ? R.string.set_update_channel_beta : R.string.set_update_channel_stable);
    }

    void syncRows() {
        if (appConfig == null || getPreferenceScreen() == null || getContext() == null) {
            return;
        }
        boolean mirror = appConfig.isRearViewEnabled();
        show("pref_rearview_switch_mode", mirror);
        show("pref_rearview_camera_label", mirror);
        show("cat_rearview_window", mirror);

        boolean side = appConfig.isSideViewEnabled();
        String target = appConfig.getSideViewTarget();
        boolean onCenter = AppConfig.sideViewOnCenter(target);
        boolean minimal = AppConfig.SIDE_VIEW_MODE_MINIMAL.equals(appConfig.getSideViewMode());
        show("pref_side_view_target", side);
        show("pref_side_view_min_speed", side);
        show("pref_side_view_place", side);
        show("cat_side_view_hud", side);
        CharSequence chosen = getString(R.string.reason_when, getString(R.string.set_side_view_target_title),
                nameOf(SettingsRegistry.SIDE_VIEW_TARGET, target));
        block("pref_side_view_min_speed", !onCenter ? chosen
                : minimal ? reason(R.string.set_side_view_title, R.string.opt_side_view_mode_minimal) : null);
        block("pref_side_view_place", !onCenter ? chosen : null);
        block("cat_side_view_hud", !AppConfig.sideViewOnHud(target) ? chosen : null);

        boolean floating = appConfig.isRecordingFloatingEnabled();
        show("pref_floating_tap", floating);
        show("pref_floating_long_press", floating);
        show("pref_floating_appearance", floating);
        show("pref_speed_limit_on_button", floating);
        show("pref_cluster_limit_size", floating && appConfig.isSpeedLimitOnButton());

        androidx.preference.PreferenceCategory accessories = findPreference(AccessoryRows.CATEGORY_KEY);
        if (accessories != null) {
            boolean on = appConfig.isAccessoriesEnabled();
            for (int i = 0; i < accessories.getPreferenceCount(); i++) {
                Preference row = accessories.getPreference(i);
                boolean visible = on && AccessoryRows.wanted(row, appConfig);
                if (!AccessoryRows.SWITCH_KEY.equals(row.getKey()) && row.isVisible() != visible) {
                    row.setVisible(visible);
                }
            }
        }

        boolean sound = appConfig.isDriveSoundEnabled();
        boolean many = SettingsRegistry.DRIVE_SOUND_STYLE.offeredTo(DeveloperMode.isUnlocked()).values().length > 4;
        show("pref_drive_sound_style", sound && !many);
        show("pref_drive_sound_style_all", sound && many);
        String style = appConfig.getDriveSoundStyle();
        show("pref_drive_sound_view", sound && com.kooo.evcam.sound.DriveSound.styleHasViews(style));
        show("pref_drive_sound_rpm", sound);
        show("pref_drive_sound_gearbox", sound && com.kooo.evcam.sound.DriveSound.styleChoosesGearbox(style));
        show("pref_drive_sound_standard", sound);
        show("pref_drive_sound_volume", sound);
        show("pref_drive_sound_output", sound);

        if (sentryAlerts != null) {
            sentryAlerts.syncRows();
        }
    }

    private void show(String key, boolean visible) {
        Preference pref = findPreference(key);
        if (pref != null && pref.isVisible() != visible) {
            pref.setVisible(visible);
        }
    }

    private CharSequence reason(int settingRes, int valueRes) {
        return getString(R.string.reason_when, getString(settingRes), getString(valueRes));
    }

    private final java.util.Map<String, CharSequence> ownSummaries = new java.util.HashMap<>();

    private void block(String key, @Nullable CharSequence reason) {
        Preference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        if (!ownSummaries.containsKey(key)) {
            ownSummaries.put(key, pref.getSummary());
        }
        CharSequence own = ownSummaries.get(key);
        pref.setEnabled(reason == null);
        pref.setSummary(reason == null ? own
                : android.text.TextUtils.isEmpty(own) ? reason : own + "\n" + reason);
    }

    private void tagExperimental() {
        for (String key : new String[] {"pref_info_bar", "cat_smart_buttons", "cat_drive_sound",
                "pref_vehicle_status", SentryAlertRows.CATEGORY_KEY}) {
            Preference pref = findPreference(key);
            if (pref != null && getContext() != null) {
                pref.setTitle(com.kooo.evcam.ui.TagSpan.append(requireContext(), pref.getTitle(),
                        R.string.tag_experimental));
            }
        }
    }

    private void requestSync() {
        android.view.View view = getView();
        if (view == null) {
            syncSection();
        } else {
            view.post(this::syncSection);
        }
    }

    private void syncSection() {
        if (!isAdded()) {
            return;
        }
        syncRows();
        SettingsShellFragment shell = shell();
        if (shell != null) {
            shell.refreshHeaders();
        }
    }

    @Nullable
    private SettingsShellFragment shell() {
        androidx.fragment.app.Fragment parent = getParentFragment();
        while (parent != null && !(parent instanceof SettingsShellFragment)) {
            parent = parent.getParentFragment();
        }
        return (SettingsShellFragment) parent;
    }

    boolean flash(String key) {
        Preference pref = findPreference(key);
        androidx.recyclerview.widget.RecyclerView list = getListView();
        if (pref == null || !pref.isVisible() || list == null) {
            return false;
        }
        scrollToPreference(pref);
        list.postDelayed(() -> {
            if (!(list.getAdapter() instanceof androidx.preference.PreferenceGroup.PreferencePositionCallback)) {
                return;
            }
            int position = ((androidx.preference.PreferenceGroup.PreferencePositionCallback) list.getAdapter())
                    .getPreferenceAdapterPosition(pref);
            androidx.recyclerview.widget.RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(position);
            if (holder != null) {
                com.kooo.evcam.ui.RowFlash.play(holder.itemView);
            }
        }, com.kooo.evcam.ui.Motion.FAST);
        return true;
    }

    private interface BoolSetter {
        void set(boolean value);
    }

    private interface IntSetter {
        void set(int value);
    }

    private interface StringSetter {
        void set(String value);
    }

    private interface Action {
        void run(Preference preference);
    }

    private void bindOverlaySwitch(String key, boolean current,
                                   OverlayToggle toggle, BoolSetter afterChange) {
        SwitchPreferenceCompat pref = findPreference(key);
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setChecked(current);
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            if (getContext() == null) {
                return false;
            }
            boolean on = Boolean.TRUE.equals(newValue);
            if (!toggle.apply(getContext(), on)) {
                askForOverlay(getContext());
                return false;
            }
            if (afterChange != null) {
                afterChange.set(on);
            }
            return true;
        });
    }

    private interface OverlayToggle {
        boolean apply(Context context, boolean enabled);
    }

    private void askForOverlay(Context context) {
        toast(getString(R.string.msg_need_overlay));
        WakeUpHelper.requestOverlayPermission(context);
    }

    private void refreshOverlayRows() {
        if (appConfig == null) {
            return;
        }
        SegmentedPreference mirror = findPreference("pref_rearview");
        if (mirror != null) {
            mirror.setValue(rearViewRowValue());
        }
        SegmentedPreference side = findPreference("pref_side_view");
        if (side != null) {
            showSideViewRow(side);
        }
    }

    private void bindFootageAudio() {
        SwitchPreferenceCompat pref = findPreference("pref_footage_audio");
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setChecked(appConfig.isFootageAudioEnabled() && hasMicPermission());
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean on = Boolean.TRUE.equals(newValue);
            if (on && !hasMicPermission()) {
                micPermission.launch(android.Manifest.permission.RECORD_AUDIO);
                return false;
            }
            setFootageAudio(on);
            return true;
        });
    }


    private void bindDriveSound() {
        bindSwitch("pref_drive_sound", appConfig.isDriveSoundEnabled(), value -> {
            appConfig.setDriveSoundEnabled(value);
            refreshDriveSound();
        });
        bindSwitch("pref_drive_sound_standard", appConfig.isDriveSoundStandardEnabled(), value -> {
            appConfig.setDriveSoundStandardEnabled(value);
            refreshDriveSound();
        });
        bindSegmented("pref_drive_sound_style", SettingsRegistry.DRIVE_SOUND_STYLE, appConfig.getDriveSoundStyle(),
                this::setDriveSoundStyle);
        bindEnum("pref_drive_sound_style_all", SettingsRegistry.DRIVE_SOUND_STYLE, appConfig.getDriveSoundStyle(),
                this::setDriveSoundStyle);
        bindSegmented("pref_drive_sound_view", SettingsRegistry.DRIVE_SOUND_VIEW, appConfig.getDriveSoundView(),
                value -> {
                    appConfig.setDriveSoundView(value);
                    refreshDriveSound();
                });
        bindSegmented("pref_drive_sound_rpm", SettingsRegistry.DRIVE_SOUND_RPM, appConfig.getDriveSoundRpm(),
                value -> {
                    appConfig.setDriveSoundRpm(value);
                    refreshDriveSound();
                });
        bindSegmented("pref_drive_sound_gearbox", SettingsRegistry.DRIVE_SOUND_GEARBOX, appConfig.getDriveSoundGearbox(),
                value -> {
                    appConfig.setDriveSoundGearbox(value);
                    refreshDriveSound();
                });
        bindSegmented("pref_drive_sound_volume", SettingsRegistry.DRIVE_SOUND_VOLUME, appConfig.getDriveSoundVolume(),
                value -> {
                    appConfig.setDriveSoundVolume(value);
                    refreshDriveSound();
                });
        bindSegmented("pref_drive_sound_output", SettingsRegistry.DRIVE_SOUND_OUTPUT, appConfig.getDriveSoundOutput(),
                value -> {
                    appConfig.setDriveSoundOutput(value);
                    refreshDriveSound();
                });
        bindSegmented("pref_drive_sound_exterior_volume", SettingsRegistry.DRIVE_SOUND_EXTERIOR_VOLUME,
                appConfig.getDriveSoundExteriorVolume(), value -> {
                    appConfig.setDriveSoundExteriorVolume(value);
                    refreshDriveSound();
                });

        bindEnum("pref_footage_audio_source", SettingsRegistry.FOOTAGE_AUDIO_SOURCE, appConfig.getFootageAudioSource(),
                value -> appConfig.setFootageAudioSource(value));
        bindEnum("pref_drive_sound_exterior_route", SettingsRegistry.DRIVE_SOUND_EXTERIOR_ROUTE,
                appConfig.getDriveSoundExteriorRoute(), value -> {
                    appConfig.setDriveSoundExteriorRoute(value);
                    refreshDriveSound();
                });
    }

    private void setDriveSoundStyle(String value) {
        appConfig.setDriveSoundStyle(value);
        refreshDriveSound();
        requestSync();
    }





    private void refreshDriveSound() {
        Context context = getContext();
        if (context != null) {
            com.kooo.evcam.sound.DriveSound.refresh(context);
        }
    }

    private void onMicPermission(boolean granted) {
        Context context = getContext();
        if (context == null || appConfig == null) {
            return;
        }
        if (!granted) {
            Toast.makeText(context, R.string.msg_footage_audio_no_permission, Toast.LENGTH_SHORT).show();
            return;
        }
        setFootageAudio(true);
        SwitchPreferenceCompat pref = findPreference("pref_footage_audio");
        if (pref != null) {
            pref.setChecked(true);
        }
    }

    private void setFootageAudio(boolean on) {
        appConfig.setFootageAudioEnabled(on);
        com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: pref_footage_audio → " + (on ? "开" : "关"));
        Context context = getContext();
        if (context != null) {
            com.kooo.evcam.camera.CameraKeeper.get(context).refreshForegroundService("footage-audio");
        }
    }

    private boolean hasMicPermission() {
        Context context = getContext();
        return context != null && androidx.core.content.ContextCompat.checkSelfPermission(context,
                android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void bindSwitch(String key, boolean current, BoolSetter setter) {
        SwitchPreferenceCompat pref = findPreference(key);
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setChecked(current);
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean on = Boolean.TRUE.equals(newValue);
            setter.set(on);
            com.kooo.evcam.blackbox.BlackBox.noteImportant("开关变更: " + key + " → " + (on ? "开" : "关"));
            requestSync();
            return true;
        });
    }

    private void bindSegmented(String key, SettingSpec spec, String current,
                               StringSetter setter) {
        SegmentedPreference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        spec = spec.offeredTo(DeveloperMode.isUnlocked());
        pref.setOptions(localizedNames(spec), spec.values());
        pref.setValue(spec.sanitize(current));
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            setter.set(String.valueOf(newValue));
            requestSync();
            return true;
        });
    }

    private void setOffOptions(SegmentedPreference pref, SettingSpec spec) {
        spec = spec.offeredTo(DeveloperMode.isUnlocked());
        String[] names = localizedNames(spec);
        String[] values = spec.values();
        CharSequence[] entries = new CharSequence[names.length + 1];
        String[] all = new String[values.length + 1];
        entries[0] = getString(R.string.opt_off);
        all[0] = ROW_OFF;
        System.arraycopy(names, 0, entries, 1, names.length);
        System.arraycopy(values, 0, all, 1, values.length);
        pref.setOptions(entries, all);
        pref.setOffValue(ROW_OFF);
    }

    private void bindEnum(String key, SettingSpec spec, String current, StringSetter setter) {
        bindEnum(key, spec, current, setter, null);
    }

    private void bindEnum(String key, SettingSpec spec, String current, StringSetter setter,
                          Runnable summary) {
        ListPreference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        spec = spec.offeredTo(DeveloperMode.isUnlocked());
        pref.setPersistent(false);
        pref.setEntries(localizedNames(spec));
        pref.setEntryValues(spec.values());
        pref.setValue(spec.sanitize(current));
        if (summary == null) {
            pref.setSummary(pref.getEntry());
        } else {
            summary.run();
        }
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            String value = String.valueOf(newValue);
            setter.set(value);
            pref.setValue(value);
            if (summary == null) {
                pref.setSummary(pref.getEntry());
            } else {
                summary.run();
            }
            return false;
        });
    }

    private void bindSlider(String key, int min, int max, int current,
                            String unit, IntSetter setter) {
        SeekBarPreference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        pref.setPersistent(false);
        pref.setMin(min);
        pref.setMax(Math.max(min, max));
        pref.setValue(Math.max(min, Math.min(max, current)));
        pref.setUpdatesContinuously(false);
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            setter.set((Integer) newValue);
            return true;
        });
    }

    private String[] localizedNames(SettingSpec spec) {
        String[] names = spec.displayNames();
        int[] res = spec.nameResIds();
        for (int i = 0; i < names.length; i++) {
            if (res[i] != 0) {
                names[i] = getString(res[i]);
            }
        }
        return names;
    }

    private void onClick(String key, Action action) {
        Preference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        pref.setOnPreferenceClickListener(preference -> {
            action.run(preference);
            return true;
        });
    }

    private void openFragment(androidx.fragment.app.Fragment fragment, int titleRes) {
        SettingsShellFragment shell = shell();
        if (shell != null) {
            shell.openDetail(fragment, getString(titleRes));
            return;
        }
        if (getActivity() == null) {
            return;
        }
        getActivity().getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment, fragment.getClass().getName())
                .addToBackStack(null)
                .commit();
    }

    private void toast(String message) {
        if (getContext() != null) {
            Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
        }
    }

    private static final class FisheyeProjectionBounds {
        static final float MIN = com.kooo.evcam.zeekr.FisheyeProjection.MIN_FOV_DEGREES;
    }
}
