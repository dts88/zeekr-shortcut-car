/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.res.Resources;

import androidx.preference.DialogPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;
import androidx.preference.TwoStatePreference;
import androidx.recyclerview.widget.RecyclerView;

import com.kooo.evcam.R;

final class PreferenceRows {

    interface OwnLayout {
    }

    private static final String EXTRA_ROW = "cam_row";
    private static final String ROW_VALUE = "value";
    private static final String ROW_PRIMARY = "primary";

    private PreferenceRows() {
    }

    static void markValue(Preference preference) {
        preference.getExtras().putString(EXTRA_ROW, ROW_VALUE);
    }

    static void markPrimary(Preference preference) {
        preference.getExtras().putString(EXTRA_ROW, ROW_PRIMARY);
    }

    static void apply(PreferenceGroup group) {
        if (group == null) {
            return;
        }
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference preference = group.getPreference(i);
            preference.setIconSpaceReserved(false);
            if (preference instanceof OwnLayout) {
                if (preference instanceof PreferenceGroup) {
                    apply((PreferenceGroup) preference);
                }
                continue;
            }
            String row = preference.peekExtras() != null
                    ? preference.peekExtras().getString(EXTRA_ROW) : null;
            if (ROW_PRIMARY.equals(row)) {
                preference.setLayoutResource(R.layout.pref_row_primary);
            } else if (ROW_VALUE.equals(row)) {
                preference.setLayoutResource(R.layout.pref_row_value);
            } else if (preference instanceof PreferenceCategory) {
                preference.setLayoutResource(R.layout.pref_category);
                apply((PreferenceGroup) preference);
            } else if (preference instanceof PreferenceGroup) {
                apply((PreferenceGroup) preference);
            } else if (preference instanceof SeekBarPreference) {
                preference.setLayoutResource(R.layout.pref_row_seekbar);
            } else if (preference instanceof SwitchPreferenceCompat) {
                preference.setLayoutResource(R.layout.pref_row);
                preference.setWidgetLayoutResource(R.layout.pref_widget_switch);
            } else if (preference instanceof TwoStatePreference) {
                preference.setLayoutResource(R.layout.pref_row);
            } else if (preference instanceof DialogPreference) {
                preference.setLayoutResource(R.layout.pref_row_value);
            } else if (preference.isSelectable()) {
                preference.setLayoutResource(R.layout.pref_row_nav);
            } else {
                preference.setLayoutResource(R.layout.pref_row_info);
            }
        }
    }

    static void styleList(PreferenceFragmentCompat fragment, int horizontalDp, int verticalDp) {
        fragment.setDivider(null);
        RecyclerView list = fragment.getListView();
        if (list == null) {
            return;
        }
        float density = Resources.getSystem().getDisplayMetrics().density;
        int horizontal = Math.round(horizontalDp * density);
        int vertical = Math.round(verticalDp * density);
        list.setPadding(horizontal, vertical, horizontal, vertical);
        list.setClipToPadding(false);
    }

    static void animateChanges(PreferenceFragmentCompat fragment) {
        RecyclerView list = fragment.getListView();
        if (list == null || fragment.getContext() == null) {
            return;
        }
        if (!com.kooo.evcam.ui.MotionPolicy.decorative(fragment.getContext())) {
            list.setItemAnimator(null);
            return;
        }
        androidx.recyclerview.widget.DefaultItemAnimator animator = new androidx.recyclerview.widget.DefaultItemAnimator();
        animator.setSupportsChangeAnimations(false);
        animator.setRemoveDuration(com.kooo.evcam.ui.Motion.LEAVE);
        animator.setMoveDuration(com.kooo.evcam.ui.Motion.FAST);
        animator.setAddDuration(com.kooo.evcam.ui.Motion.FAST);
        list.setItemAnimator(animator);
    }
}
