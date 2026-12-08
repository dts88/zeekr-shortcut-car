/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.kooo.evcam.R;
import com.kooo.evcam.profile.LaneLayout;

import java.util.List;

final class LanePickerPreference extends Preference implements PreferenceRows.OwnLayout {

    private final List<LaneLayout> lanes;
    private final int selected;
    private final LaneMapView.OnLaneTap onTap;
    private final LaneMapView.OnLaneMoved onMoved;

    LanePickerPreference(Context context, List<LaneLayout> lanes, int selected,
                         LaneMapView.OnLaneTap onTap,
                         @NonNull LaneMapView.OnLaneMoved onMoved) {
        super(context);
        this.lanes = lanes;
        this.selected = selected;
        this.onTap = onTap;
        this.onMoved = onMoved;
        setLayoutResource(R.layout.pref_lane_picker);
        setTitle(R.string.editor_stage);
        setSelectable(false);
        setPersistent(false);
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        View map = holder.findViewById(R.id.lane_map);
        if (map instanceof LaneMapView) {
            ((LaneMapView) map).bind(lanes, selected, onTap);
            ((LaneMapView) map).setEditable(true, onMoved);
        }
    }
}
