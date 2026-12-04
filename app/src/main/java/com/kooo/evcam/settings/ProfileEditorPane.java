/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;
import androidx.preference.SwitchPreferenceCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.kooo.evcam.R;
import com.kooo.evcam.camera.CameraNames;
import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.LaneLayout;
import com.kooo.evcam.ui.CamDialogs;

import java.util.ArrayList;
import java.util.Locale;

public class ProfileEditorPane extends PreferenceFragmentCompat {

    private static final String ARG_PANE = "pane";
    private static final String PANE_LANES = "lanes";

    static ProfileEditorPane lanes() {
        return of(PANE_LANES);
    }

    private static ProfileEditorPane of(String pane) {
        ProfileEditorPane fragment = new ProfileEditorPane();
        Bundle args = new Bundle();
        args.putString(ARG_PANE, pane);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(requireContext()));
        render();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        PreferenceRows.styleList(this, 20, 16);
    }

    void render() {
        PreferenceScreen screen = getPreferenceScreen();
        if (screen == null || getContext() == null) {
            return;
        }
        ProfileEditorFragment editor = editor();
        screen.removeAll();
        if (editor == null) {
            info(screen, requireContext(), getString(R.string.editor_lanes_lost), null);
        } else {
            renderLanes(screen, editor);
        }
        PreferenceRows.apply(screen);
    }

    @Nullable
    private ProfileEditorFragment editor() {
        if (getParentFragment() instanceof ProfileEditorFragment) {
            return (ProfileEditorFragment) getParentFragment();
        }
        Fragment found = getParentFragmentManager()
                .findFragmentByTag(ProfileEditorFragment.class.getName());
        return found instanceof ProfileEditorFragment ? (ProfileEditorFragment) found : null;
    }

    private void renderLanes(PreferenceScreen screen, ProfileEditorFragment editor) {
        Context context = requireContext();
        CameraProfile camera = editor.selectedCamera();
        int index = editor.selectedLaneIndex(camera);
        if (camera == null || index < 0) {
            info(screen, context, getString(R.string.editor_no_camera), null);
            return;
        }
        boolean splits = editor.splitsFor(camera.role);
        LaneLayout lane = camera.lanes.get(index);

        if (editor.profile.cameras.size() > 1) {
            for (CameraProfile option : editor.profile.cameras) {
                ChoiceRow pick = new ChoiceRow(context, option.role.equals(camera.role));
                pick.setTitle(editor.roleName(option.role));
                pick.setSummary(editor.splitsFor(option.role)
                        ? getString(R.string.editor_splits)
                        : getString(R.string.editor_whole_frame));
                pick.setOnPreferenceClickListener(p -> {
                    editor.selectCamera(option.role);
                    render();
                    return true;
                });
                screen.addPreference(pick);
            }
        }

        if (splits) {
            screen.addPreference(new LanePickerPreference(context, camera.lanes, index,
                    this::pickLane, moved -> changed()));
        }

        String laneName = splits && lane.laneIndex >= 0
                ? CameraNames.ofLane(context, lane.laneIndex)
                : getString(R.string.editor_whole_frame);
        PreferenceCategory group = category(screen, context,
                getString(R.string.editor_lane_group, editor.roleName(camera.role), laneName));

        if (!splits) {
            info(group, context, getString(R.string.editor_cabin_note_title),
                    getString(R.string.editor_cabin_note_summary));
        }

        if (splits) {
            row(group, context, R.string.editor_position,
                    getString(R.string.editor_position_value, ProfileEditorFragment.num(lane.x),
                            ProfileEditorFragment.num(lane.y), ProfileEditorFragment.num(lane.width),
                            ProfileEditorFragment.num(lane.height)), false,
                    () -> editNumbers(getString(R.string.editor_position_dialog),
                            new String[]{getString(R.string.editor_x), getString(R.string.editor_y),
                                    getString(R.string.editor_w), getString(R.string.editor_h)},
                            new float[]{lane.x, lane.y, lane.width, lane.height},
                            values -> {
                                lane.x = values[0];
                                lane.y = values[1];
                                lane.width = values[2];
                                lane.height = values[3];
                            }));
        }
        row(group, context, R.string.editor_rotation, lane.rotation + "°", true, () -> {
            lane.rotation = (lane.rotation + 90) % 360;
            changed();
        });

        SwitchPreferenceCompat mirror = new SwitchPreferenceCompat(context);
        mirror.setPersistent(false);
        mirror.setTitle(R.string.editor_mirror);
        mirror.setSummary(R.string.editor_mirror_summary);
        mirror.setChecked(lane.mirrored);
        mirror.setOnPreferenceChangeListener((p, value) -> {
            lane.mirrored = Boolean.TRUE.equals(value);
            changed();
            return false;
        });
        group.addPreference(mirror);

        row(group, context, splits ? R.string.editor_fit_surround : R.string.editor_fit,
                fitName(context, lane.fit), true, () -> {
            lane.fit = nextFit(lane.fit);
            changed();
        });

        boolean cropOn = com.kooo.evcam.camera.LaneOrientation.CROP_SUPPORTED;
        Preference cropRow = row(group, context, R.string.editor_crop,
                cropOn ? getString(R.string.editor_crop_value,
                        ProfileEditorFragment.num(lane.cropTop),
                        ProfileEditorFragment.num(lane.cropBottom),
                        ProfileEditorFragment.num(lane.cropLeft),
                        ProfileEditorFragment.num(lane.cropRight))
                        : getString(R.string.editor_crop_off), cropOn,
                () -> editNumbers(getString(R.string.editor_crop_dialog),
                        new String[]{getString(R.string.editor_top), getString(R.string.editor_bottom),
                                getString(R.string.editor_left), getString(R.string.editor_right)},
                        new float[]{lane.cropTop, lane.cropBottom, lane.cropLeft, lane.cropRight},
                        values -> {
                            lane.cropTop = values[0];
                            lane.cropBottom = values[1];
                            lane.cropLeft = values[2];
                            lane.cropRight = values[3];
                        }));
        cropRow.setEnabled(cropOn);
        row(group, context, R.string.editor_scale,
                getString(R.string.editor_scale_value, ProfileEditorFragment.num(lane.scaleX),
                        ProfileEditorFragment.num(lane.scaleY),
                        ProfileEditorFragment.num(lane.translateX),
                        ProfileEditorFragment.num(lane.translateY)), false,
                () -> editNumbers(getString(R.string.editor_scale_dialog),
                        new String[]{getString(R.string.editor_scale_x),
                                getString(R.string.editor_scale_y),
                                getString(R.string.editor_pan_x), getString(R.string.editor_pan_y)},
                        new float[]{lane.scaleX, lane.scaleY, lane.translateX, lane.translateY},
                        values -> {
                            lane.scaleX = values[0];
                            lane.scaleY = values[1];
                            lane.translateX = values[2];
                            lane.translateY = values[3];
                        }));
    }

    private interface Numbers {
        void set(float[] values);
    }

    private void editNumbers(String title, String[] labels, float[] current, Numbers onOk) {
        Context context = requireContext();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, 0);

        EditText[] inputs = new EditText[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView label = new TextView(context);
            label.setText(labels[i]);
            box.addView(label);

            EditText input = new EditText(context);
            input.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
            input.setText(String.format(Locale.US, "%.4f", current[i]));
            input.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(input);
            inputs[i] = input;
        }

        CamDialogs.show(new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    float[] values = new float[inputs.length];
                    for (int i = 0; i < inputs.length; i++) {
                        values[i] = parseFloat(inputs[i].getText().toString(), current[i]);
                    }
                    onOk.set(values);
                    changed();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private static float parseFloat(String text, float fallback) {
        try {
            return Float.parseFloat(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void pickLane(int index) {
        ProfileEditorFragment editor = editor();
        if (editor != null) {
            editor.selectLane(index);
        }
        render();
    }

    private void changed() {
        ProfileEditorFragment editor = editor();
        if (editor != null) {
            editor.commit();
        }
        render();
    }

    private static PreferenceCategory category(PreferenceScreen screen, Context context, String title) {
        PreferenceCategory category = new PreferenceCategory(context);
        category.setTitle(title);
        screen.addPreference(category);
        return category;
    }

    private static void info(androidx.preference.PreferenceGroup parent, Context context,
                             String title, @Nullable String summary) {
        Preference preference = new Preference(context);
        preference.setPersistent(false);
        preference.setSelectable(false);
        preference.setTitle(title);
        if (summary != null) {
            preference.setSummary(summary);
        }
        parent.addPreference(preference);
    }

    private static String nextFit(String fit) {
        return com.kooo.evcam.profile.LaneLayout.FILL.equals(
                com.kooo.evcam.profile.LaneLayout.normaliseFit(fit))
                ? com.kooo.evcam.profile.LaneLayout.FIT
                : com.kooo.evcam.profile.LaneLayout.FILL;
    }

    private static String fitName(Context context, String fit) {
        String value = com.kooo.evcam.profile.LaneLayout.normaliseFit(fit);
        if (com.kooo.evcam.profile.LaneLayout.FILL.equals(value)) {
            return context.getString(R.string.editor_fit_fill);
        }
        return context.getString(R.string.editor_fit_fit);
    }

    private static Preference row(PreferenceCategory parent, Context context, int title,
                                  @Nullable String summary, boolean value, Runnable action) {
        Preference preference = new Preference(context);
        preference.setPersistent(false);
        preference.setTitle(title);
        if (summary != null) {
            preference.setSummary(summary);
        }
        if (value) {
            PreferenceRows.markValue(preference);
        }
        preference.setOnPreferenceClickListener(p -> {
            action.run();
            return true;
        });
        parent.addPreference(preference);
        return preference;
    }

    static final class ChoiceRow extends Preference implements PreferenceRows.OwnLayout {

        private final boolean chosen;

        ChoiceRow(Context context, boolean chosen) {
            super(context);
            this.chosen = chosen;
            setLayoutResource(R.layout.pref_row_choice);
            setPersistent(false);
        }

        @Override
        public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
            super.onBindViewHolder(holder);
            holder.itemView.setActivated(chosen);
        }
    }
}
