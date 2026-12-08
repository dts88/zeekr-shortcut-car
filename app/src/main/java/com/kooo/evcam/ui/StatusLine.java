/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.RecordSpecs;
import com.kooo.evcam.profile.StreamSpec;


public final class StatusLine {

    private StatusLine() {
    }

    public static void overlay(View root) {
        if (root == null) {
            return;
        }
        View bar = root.findViewById(R.id.status_bar);
        if (bar == null) {
            return;
        }
        bar.setBackgroundResource(R.drawable.bg_status_scrim);
        Context context = bar.getContext();
        int bright = ContextCompat.getColor(context, R.color.status_overlay_text);
        int dim = ContextCompat.getColor(context, R.color.status_overlay_text_dim);
        tint(root, R.id.tv_status_stream, bright);
        tint(root, R.id.tv_status_storage, bright);
        tint(root, R.id.tv_composite_info, dim);
    }

    private static void tint(View root, int id, int colour) {
        TextView view = root.findViewById(id);
        if (view != null) {
            view.setTextColor(colour);
        }
    }

    private static String volumeLabel(Context context, String volume) {
        if (volume == null || volume.isEmpty()) {
            return "?";
        }
        if ("emulated".equals(volume)) {
            return context.getString(R.string.status_internal_storage);
        }
        int dash = volume.indexOf('-');
        return dash > 0 ? volume.substring(0, dash) : volume;
    }

    public static String fallbackText(Context context, String[] fallback) {
        if (fallback[1] == null) {
            return context.getString(R.string.msg_sd_fallback);
        }
        return context.getString(R.string.status_recording_fallback,
                volumeLabel(context, fallback[0]), volumeLabel(context, fallback[1]));
    }

    private static String profileName(Context context) {
        try {
            Profile profile = com.kooo.evcam.profile.RecordSpecs.effectiveProfile(context);
            String id = profile.id;
            if (Profile.PRESET_COMPOSITE.equals(id)) {
                return context.getString(R.string.status_profile_composite);
            }
            if (Profile.PRESET_COMPOSITE_MULTI.equals(id)) {
                return context.getString(R.string.status_profile_composite_multi);
            }
            String name = profile.name;
            return name == null ? "" : name.trim();
        } catch (Exception e) {
            return "";
        }
    }

    public static void fill(View root) {
        if (root == null) {
            return;
        }
        Context context = root.getContext();
        TextView stream = root.findViewById(R.id.tv_status_stream);
        if (stream != null) {
            StreamSpec spec = RecordSpecs.forCameraKey(context, RecordSpecs.shownCameraKey(context));
            String fps = spec.fps == null || spec.fps.isEmpty()
                    || StreamSpec.FPS_UNLIMITED.equals(spec.fps)
                    ? context.getString(R.string.opt_fps_auto_unknown)
                    : context.getString(R.string.status_fps, spec.fps);
            int level = RecordSpecs.qualityLevel(spec.bitrate);
            int bitrate = level == 0 ? R.string.status_bitrate_very_low
                    : level == 1 ? R.string.status_bitrate_low
                    : level == 3 ? R.string.status_bitrate_high
                    : R.string.status_bitrate_medium;
            String profile = profileName(context);
            NumberRoll.set(stream, (profile.isEmpty() ? "" : profile + " · ")
                    + fps + " · " + context.getString(bitrate));
            stream.setVisibility(View.VISIBLE);
        }
        TextView storage = root.findViewById(R.id.tv_status_storage);
        String[] fallback = StorageHelper.recordingFallback();
        if (storage != null && fallback != null) {
            NumberRoll.set(storage, fallbackText(context, fallback));
            storage.setVisibility(View.VISIBLE);
        } else if (storage != null) {
            com.kooo.evcam.storage.StorageState.Snapshot state = com.kooo.evcam.storage.StorageState.current();
            if (state.known) {
                long free = state.root != null ? state.freeBytes : -1;
                NumberRoll.set(storage, free >= 0
                        ? context.getString(R.string.status_storage_free, StorageHelper.formatSize(free))
                        : context.getString(R.string.status_storage_none));
                storage.setVisibility(View.VISIBLE);
            }
        }
    }

    public interface RowLink {
        void open(String section, String key, String fallbackKey);
    }

    public static void link(View root, RowLink link) {
        if (root == null || link == null) {
            return;
        }
        View stream = root.findViewById(R.id.tv_status_stream);
        if (stream != null) {
            stream.setOnClickListener(v -> link.open("screen_recording", "pref_record_quality", null));
        }
        View storage = root.findViewById(R.id.tv_status_storage);
        if (storage != null) {
            storage.setOnClickListener(v -> link.open("screen_storage", "pref_storage_location", null));
        }
    }
}
