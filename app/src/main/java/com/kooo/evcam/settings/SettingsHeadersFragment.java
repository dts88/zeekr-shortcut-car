/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileStore;
import com.kooo.evcam.profile.QualityPreset;

public class SettingsHeadersFragment extends PreferenceFragmentCompat {

    private boolean builtUnlocked;
    private String selectedKey;

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        if (getParentFragment() instanceof SettingsShellFragment) {
            selectedKey = ((SettingsShellFragment) getParentFragment()).currentSection();
        }
        build();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        PreferenceRows.styleList(this, 0, 12);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (builtUnlocked != DeveloperMode.isUnlocked()) {
            build();
        } else {
            refreshStatus();
        }
    }

    void markSelected(String key) {
        selectedKey = key;
        PreferenceScreen screen = getPreferenceScreen();
        if (screen == null) {
            return;
        }
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference preference = screen.getPreference(i);
            if (preference instanceof HeaderRow) {
                ((HeaderRow) preference).setSelectedRow(key != null && key.equals(preference.getKey()));
            }
        }
    }

    CharSequence titleOf(String key) {
        Preference row = key == null || getPreferenceScreen() == null ? null : getPreferenceScreen().findPreference(key);
        return row == null ? null : row.getTitle();
    }

    int orderOf(String key) {
        Preference row = key == null || getPreferenceScreen() == null ? null : getPreferenceScreen().findPreference(key);
        return row instanceof HeaderRow ? ((HeaderRow) row).order : -1;
    }

    void refreshStatus() {
        PreferenceScreen screen = getPreferenceScreen();
        if (screen == null || getContext() == null) {
            return;
        }
        AppConfig config = new AppConfig(requireContext());
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            Preference row = screen.getPreference(i);
            if (row instanceof HeaderRow) {
                row.setSummary(statusOf(row.getKey(), config));
            }
        }
    }

    private void build() {
        builtUnlocked = DeveloperMode.isUnlocked();
        Context context = requireContext();

        setPreferencesFromResource(R.xml.preferences, null);
        PreferenceScreen source = getPreferenceScreen();

        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(context);
        int order = 0;
        for (int i = 0; i < source.getPreferenceCount(); i++) {
            Preference child = source.getPreference(i);
            String key = child.getKey();
            if (key == null || !(child instanceof PreferenceGroup)) {
                continue;
            }
            if (SettingsShellFragment.DEVELOPER_SECTION.equals(key) && !builtUnlocked) {
                continue;
            }
            HeaderRow row = new HeaderRow(context, order++);
            row.setKey(key);
            row.setTitle(child.getTitle());
            row.setPersistent(false);
            row.setIconSpaceReserved(true);
            int icon = iconFor(key);
            if (icon != 0) {
                row.setIcon(icon);
            }
            row.setSelectedRow(key.equals(selectedKey));
            row.setOnPreferenceClickListener(p -> {
                if (getParentFragment() instanceof SettingsShellFragment) {
                    ((SettingsShellFragment) getParentFragment()).showSection(key, row.order);
                }
                return true;
            });
            screen.addPreference(row);
        }
        setPreferenceScreen(screen);
        refreshStatus();
        if (getParentFragment() instanceof SettingsShellFragment) {
            ((SettingsShellFragment) getParentFragment()).refreshTitle();
        }
    }

    @Nullable
    private CharSequence statusOf(String key, AppConfig config) {
        Context context = requireContext();
        switch (key) {
            case "screen_recording":
                return getString(isRecording(context) ? R.string.header_recording_on : R.string.header_recording_off,
                        qualityName(context));
            case "screen_storage": {
                com.kooo.evcam.storage.StorageState.Snapshot state = com.kooo.evcam.storage.StorageState.current();
                if (!state.known) {
                    return null;
                }
                return state.root != null
                        ? getString(R.string.header_storage_free, StorageHelper.formatSize(state.freeBytes))
                        : getString(R.string.status_storage_none);
            }
            case "screen_rearview":
                return config.isRearViewEnabled()
                        ? SettingsRegistry.REARVIEW_VIEWS.label(context, config.getRearViewViews().key) : getString(R.string.opt_off);
            case "screen_side_view":
                return config.isSideViewEnabled()
                        ? SettingsRegistry.SIDE_VIEW_MODE.label(context, config.getSideViewMode()) : getString(R.string.opt_off);
            case "screen_floating": {
                int on = (config.isRecordingFloatingEnabled() ? 1 : 0)
                        + (config.isAccessoriesEnabled()
                        && (!config.getAccessories(com.kooo.evcam.button.Accessory.BUTTON).isEmpty()
                        || !config.getAccessories(com.kooo.evcam.button.Accessory.KNOB).isEmpty()) ? 1 : 0);
                return on == 0 ? getString(R.string.header_none_enabled) : getString(R.string.header_enabled_count, on);
            }
            case "screen_automation": {
                int on = AutomationRows.enabledCount(config);
                return on == 0 ? getString(R.string.header_none_enabled) : getString(R.string.header_enabled_count, on);
            }
            case "screen_update":
                return com.kooo.evcam.update.UpdateFlow.currentVersion(context);
            default:
                return null;
        }
    }

    private static boolean isRecording(Context context) {
        try {
            return com.kooo.evcam.camera.CameraKeeper.get(context).recordingWanted();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private String qualityName(Context context) {
        Profile profile = new ProfileStore(context).current();
        for (com.kooo.evcam.profile.CameraProfile camera : profile.cameras) {
            if (camera.enabled && !profile.quality.matches(camera.record)) {
                return getString(R.string.editor_camera_tuned);
            }
        }
        return getString(profile.quality == QualityPreset.SAVE_SPACE ? R.string.editor_quality_space
                : profile.quality == QualityPreset.SHARPEST ? R.string.editor_quality_sharp
                : R.string.editor_quality_balanced);
    }

    private static int iconFor(String key) {
        switch (key) {
            case "screen_recording":
                return R.drawable.ic_video;
            case "screen_storage":
                return R.drawable.ic_storage;
            case "screen_rearview":
                return R.drawable.ic_rearview;
            case "screen_side_view":
                return R.drawable.ic_side_view;
            case "screen_floating":
                return R.drawable.ic_floating;
            case "screen_automation":
                return R.drawable.ic_place;
            case "screen_general":
                return R.drawable.ic_settings;
            case "screen_developer":
                return R.drawable.ic_developer;
            case "screen_update":
                return R.drawable.ic_info;
            default:
                return 0;
        }
    }

    static final class HeaderRow extends Preference {

        final int order;
        private boolean selected;

        HeaderRow(Context context, int order) {
            super(context);
            this.order = order;
            setLayoutResource(R.layout.pref_header_row);
        }

        void setSelectedRow(boolean value) {
            if (value != selected) {
                selected = value;
                notifyChanged();
            }
        }

        @Override
        public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
            super.onBindViewHolder(holder);
            holder.itemView.setActivated(selected);
        }
    }
}
