/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Bundle;
import android.util.Size;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.camera.EncodeSize;
import com.kooo.evcam.camera.StorageBudget;
import com.kooo.evcam.camera.TargetBitrate;
import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.LaneLayout;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileResolution;
import com.kooo.evcam.profile.ProfileSizes;
import com.kooo.evcam.profile.ProfileStore;
import com.kooo.evcam.profile.ProfileValidation;
import com.kooo.evcam.profile.QualityPreset;
import com.kooo.evcam.profile.StreamSpec;
import com.kooo.evcam.ui.CamDialogs;
import com.kooo.evcam.ui.SegmentedBar;
import com.kooo.evcam.zeekr.StreamLayoutTable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class ProfileEditorFragment extends Fragment {

    private static final String TAG = "ProfileEditor";
    private static final String STATE_ROLE = "role";
    private static final String STATE_LANE = "lane";

    private static final String[] ROLES = {CameraProfile.ROLE_COMPOSITE,
            CameraProfile.ROLE_CABIN_1, CameraProfile.ROLE_CABIN_2};

    private static final int PHOTO_QUALITY = 95;

    private ProfileStore store;
    Profile profile;
    private java.util.Map<String, String> base;
    private CameraManager cameraManager;
    private LinearLayout presetRow;
    private LinearLayout cameraRow;
    private LinearLayout detailBox;
    private TextView budgetLine;
    private TextView issueLine;
    private TextView camerasTitle;
    private String selectedRole;
    private int selectedLane;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Context context = requireContext();
        store = new ProfileStore(context);
        profile = store.current();
        base = profile.toMap();
        normaliseProfile();
        cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (savedInstanceState != null) {
            selectedRole = savedInstanceState.getString(STATE_ROLE);
            selectedLane = savedInstanceState.getInt(STATE_LANE);
        }
    }

    private void normaliseProfile() {
        for (String role : ROLES) {
            if (profile.camera(role) == null) {
                CameraProfile camera = newCamera(role);
                camera.enabled = false;
                profile.cameras.add(camera);
            }
        }
        for (CameraProfile camera : profile.cameras) {
            camera.photo.jpegQuality = PHOTO_QUALITY;
            camera.photo.resolution = StreamSpec.RESOLUTION_MAX;
            camera.preview.resolution = camera.record.resolution;
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile_editor, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        presetRow = view.findViewById(R.id.editor_presets);
        cameraRow = view.findViewById(R.id.editor_cameras);
        detailBox = view.findViewById(R.id.editor_detail);
        budgetLine = view.findViewById(R.id.editor_budget);
        issueLine = view.findViewById(R.id.editor_issues);
        camerasTitle = view.findViewById(R.id.editor_cameras_title);
        view.findViewById(R.id.editor_open_lanes).setOnClickListener(v -> openLanes());
        view.findViewById(R.id.editor_reset).setOnClickListener(v -> confirmReset());
        refresh();
    }

    private void openLanes() {
        ProfileEditorPane lanes = ProfileEditorPane.lanes();
        String title = getString(R.string.editor_open_lanes);
        if (getParentFragment() instanceof SettingsShellFragment) {
            ((SettingsShellFragment) getParentFragment()).openDetail(lanes, title);
            return;
        }
        if (getActivity() == null) {
            return;
        }
        getActivity().getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, lanes, lanes.getClass().getName())
                .addToBackStack(title)
                .commit();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_ROLE, selectedRole);
        outState.putInt(STATE_LANE, selectedLane);
    }

    void commit() {
        java.util.Map<String, String> stored = store.load(profile.id).toMap();
        if (base != null && !stored.equals(base)) {
            profile = Profile.fromMap(rebase(stored, base, profile.toMap()));
        }
        store.save(profile);
        base = profile.toMap();
        refresh();
    }

    static java.util.Map<String, String> rebase(java.util.Map<String, String> stored, java.util.Map<String, String> base,
                                                java.util.Map<String, String> mine) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>(stored);
        java.util.Set<String> keys = new java.util.LinkedHashSet<>(base.keySet());
        keys.addAll(mine.keySet());
        for (String key : keys) {
            String now = mine.get(key);
            if (!java.util.Objects.equals(now, base.get(key))) {
                if (now == null) {
                    out.remove(key);
                } else {
                    out.put(key, now);
                }
            }
        }
        return out;
    }

    void refresh() {
        if (presetRow == null || getContext() == null) {
            return;
        }
        renderPresets();
        renderCameras();
        renderBudget();
        renderDetail();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        presetRow = null;
        cameraRow = null;
        detailBox = null;
        budgetLine = null;
        issueLine = null;
        camerasTitle = null;
    }

    private void renderPresets() {
        Context context = requireContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        QualityPreset current = profile.quality;
        long free = freeBytes();
        presetRow.removeAllViews();
        for (QualityPreset preset : QualityPreset.values()) {
            View card = inflater.inflate(R.layout.item_quality_preset, presetRow, false);
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (presetRow.getChildCount() > 0) {
                params.setMarginStart(dp(12));
            }
            card.setLayoutParams(params);
            card.setBackgroundResource(preset == current
                    ? R.drawable.bg_editor_card_on : R.drawable.bg_editor_card);
            ((TextView) card.findViewById(R.id.preset_name)).setText(presetName(preset));
            ((TextView) card.findViewById(R.id.preset_note)).setText(presetNote(preset));
            card.findViewById(R.id.preset_current)
                    .setVisibility(preset == current ? View.VISIBLE : View.GONE);

            long perHour = bytesPerHourFor(preset);
            ((TextView) card.findViewById(R.id.preset_gb)).setText(String.format(Locale.US,
                    "%.1f", StorageBudget.gigabytesPerHour(perHour)));
            TextView hours = card.findViewById(R.id.preset_hours);
            TextView hoursUnit = card.findViewById(R.id.preset_hours_unit);
            float canRecord = StorageBudget.hours(free, perHour);
            if (canRecord > 0f) {
                hours.setText(String.format(Locale.US, "%.0f", canRecord));
                hoursUnit.setText(R.string.editor_quality_hours_unit);
                hours.setVisibility(View.VISIBLE);
                hoursUnit.setVisibility(View.VISIBLE);
            } else {
                hours.setVisibility(View.GONE);
                hoursUnit.setVisibility(View.GONE);
            }
            card.setOnClickListener(v -> {
                preset.applyTo(profile);
                commit();
            });
            presetRow.addView(card);
        }
    }

    private String presetName(QualityPreset preset) {
        switch (preset) {
            case SAVE_SPACE: return getString(R.string.editor_quality_space);
            case SHARPEST: return getString(R.string.editor_quality_sharp);
            default: return getString(R.string.editor_quality_balanced);
        }
    }

    private String presetNote(QualityPreset preset) {
        switch (preset) {
            case SAVE_SPACE: return getString(R.string.editor_quality_space_note);
            case SHARPEST: return getString(R.string.editor_quality_sharp_note);
            default: return getString(R.string.editor_quality_balanced_note);
        }
    }

    private void renderCameras() {
        Context context = requireContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        int on = 0;
        for (CameraProfile camera : profile.cameras) {
            if (camera.enabled) {
                on++;
            }
        }
        camerasTitle.setText(getString(R.string.editor_cameras_title, on));
        cameraRow.removeAllViews();
        CameraProfile selected = selectedCamera();
        for (String role : ROLES) {
            CameraProfile camera = profile.camera(role);
            if (camera == null) {
                continue;
            }
            View card = inflater.inflate(R.layout.item_camera_card, cameraRow, false);
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (cameraRow.getChildCount() > 0) {
                params.setMarginStart(dp(12));
            }
            card.setLayoutParams(params);
            card.setBackgroundResource(camera == selected
                    ? R.drawable.bg_editor_card_on : R.drawable.bg_editor_card);
            ((TextView) card.findViewById(R.id.camera_name)).setText(roleName(camera.role));
            ((TextView) card.findViewById(R.id.camera_summary)).setText(recordSummary(camera));
            float dim = camera.enabled ? 1f : 0.45f;
            card.findViewById(R.id.camera_name).setAlpha(dim);
            card.findViewById(R.id.camera_summary).setAlpha(dim);
            card.findViewById(R.id.camera_note).setVisibility(com.kooo.evcam.camera.FrontCabinOneShot.ACTIVE
                    && com.kooo.evcam.camera.FrontCabinOneShot.ROLE.equals(camera.role) ? View.VISIBLE : View.GONE);
            boolean tuned = !profile.quality.matches(camera.record);
            card.findViewById(R.id.camera_tuned)
                    .setVisibility(tuned ? View.VISIBLE : View.GONE);
            android.widget.CompoundButton toggle = card.findViewById(R.id.camera_enabled);
            toggle.setChecked(camera.enabled);
            toggle.setOnClickListener(v -> {
                camera.enabled = toggle.isChecked();
                if (camera.enabled) {
                    selectedRole = camera.role;
                    selectedLane = 0;
                }
                commit();
            });
            card.setOnClickListener(v -> selectCamera(camera.role));
            cameraRow.addView(card);
        }
    }

    private String recordSummary(CameraProfile camera) {
        int bitrate = estimatedBitrate(camera, camera.record.fps, camera.record.bitrate);
        int[] size = resolvedSource(camera.role, camera.record);
        String landing = size == null ? getString(R.string.editor_resolved_by_camera)
                : landingSize(camera, size);
        return landing + " · " + fpsLabel(camera.record.fps)
                + " · " + TargetBitrate.format(bitrate);
    }

    static String sizeText(int width, int height) {
        return "\u200E" + width + "×" + height;
    }

    private String landingSize(CameraProfile camera, int[] source) {
        EncodeSize landing = landingFor(camera, source);
        return sizeText(landing.width, landing.height);
    }

    private EncodeSize landingFor(CameraProfile camera, int[] source) {
        return budget().landingFor(camera, source);
    }

    private void renderDetail() {
        Context context = requireContext();
        detailBox.removeAllViews();
        CameraProfile camera = selectedCamera();
        if (camera == null) {
            detailBox.setVisibility(View.GONE);
            return;
        }
        detailBox.setVisibility(View.VISIBLE);
        StreamSpec record = camera.record;

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(context);
        title.setText(getString(R.string.editor_detail_title, roleName(camera.role)));
        title.setTextAppearance(R.style.TextAppearance_Cam_Row);
        title.setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.energy_text));
        header.addView(title);
        TextView which = new TextView(context);
        which.setText("  " + cameraSummary(camera.role));
        which.setTextAppearance(R.style.TextAppearance_Cam_Caption);
        which.setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.text_secondary));
        LinearLayout.LayoutParams grow =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        which.setLayoutParams(grow);
        header.addView(which);
        detailBox.addView(header);

        knob(context, R.string.editor_knob_fps,
                new String[]{getString(R.string.editor_fps_unlimited), "30", "24", "20", "15", "10"},
                new String[]{StreamSpec.FPS_UNLIMITED, "30", "24", "20", "15", "10"},
                record.fps, value -> { record.fps = value; commit(); });

        knob(context, R.string.editor_knob_bitrate,
                new String[]{getString(R.string.editor_very_low), getString(R.string.editor_low),
                        getString(R.string.editor_medium), getString(R.string.editor_high)},
                new String[]{StreamSpec.BITRATE_VERY_LOW, StreamSpec.BITRATE_LOW,
                        StreamSpec.BITRATE_MEDIUM, StreamSpec.BITRATE_HIGH},
                record.bitrate, value -> { record.bitrate = value; commit(); });

        knob(context, R.string.editor_knob_segment,
                new String[]{"1", "3", "5", "10"}, new String[]{"1", "3", "5", "10"},
                String.valueOf(record.segmentMinutes),
                value -> { record.segmentMinutes = Integer.parseInt(value); commit(); });

        knob(context, R.string.editor_knob_codec,
                new String[]{getString(R.string.editor_codec_auto), "H.264"},
                new String[]{"auto", "h264"},
                record.codec, value -> { record.codec = value; commit(); });

        pick(context, R.string.editor_knob_resolution, R.string.editor_knob_resolution_note,
                describeStream(camera), () -> pickResolution(camera));
        pick(context, R.string.editor_knob_photo_size, R.string.editor_knob_photo_size_note,
                photoSize(camera), null);
    }

    private void pick(Context context, int labelRes, int noteRes, String value,
                      @Nullable Runnable onPick) {
        View row = LayoutInflater.from(context).inflate(R.layout.item_pick_row, detailBox, false);
        ((TextView) row.findViewById(R.id.pick_label)).setText(labelRes);
        ((TextView) row.findViewById(R.id.pick_note)).setText(noteRes);
        TextView current = row.findViewById(R.id.pick_value);
        current.setText(value);
        if (onPick == null) {
            current.setCompoundDrawables(null, null, null, null);
            current.setBackground(null);
            current.setTextColor(androidx.core.content.ContextCompat.getColor(
                    context, R.color.text_secondary));
            current.setPadding(0, dp(13), 0, dp(13));
        }
        current.setOnClickListener(onPick == null ? null : v -> onPick.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(14);
        row.setLayoutParams(params);
        detailBox.addView(row);
    }

    private void knob(Context context, int labelRes, String[] labels, String[] values,
                      String current, SegmentedBar.OnPick onPick) {
        View row = LayoutInflater.from(context).inflate(R.layout.item_knob_row, detailBox, false);
        ((TextView) row.findViewById(R.id.knob_label)).setText(labelRes);
        ((SegmentedBar) row.findViewById(R.id.knob_bar)).bind(labels, values, current, onPick);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(14);
        row.setLayoutParams(params);
        detailBox.addView(row);
    }

    private RecordingBudget budget() {
        return new RecordingBudget(requireContext(), cameraManager, profile);
    }

    private void renderBudget() {
        int[] rates = enabledRates(null);
        if (rates.length == 0) {
            budgetLine.setText(R.string.editor_budget_none);
            renderIssues();
            return;
        }
        int total = 0;
        for (int rate : rates) {
            total += rate;
        }
        long perHour = StorageBudget.bytesPerHour(rates);
        long free = freeBytes();
        float hours = StorageBudget.hours(free, perHour);
        String lanes = String.valueOf(rates.length);
        String sum = TargetBitrate.format(total);
        String size = String.format(Locale.US, "%.1f", StorageBudget.gigabytesPerHour(perHour));
        int wholeHours = Math.round(hours);
        budgetLine.setText(hours > 0f
                ? getResources().getQuantityString(R.plurals.editor_budget_with_space, wholeHours,
                        lanes, sum, size, String.valueOf(wholeHours))
                : getString(R.string.editor_budget, lanes, sum, size));
        renderIssues();
    }

    private void renderIssues() {
        StringBuilder sb = new StringBuilder();
        for (ProfileValidation.Issue issue : ProfileValidation.check(profile, capabilities())) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(describe(issue));
        }
        issueLine.setText(sb);
        issueLine.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private int[] enabledRates(@Nullable QualityPreset preset) {
        return budget().enabledRates(preset);
    }

    private long bytesPerHourFor(@Nullable QualityPreset preset) {
        return budget().bytesPerHourFor(preset);
    }

    private int estimatedBitrate(CameraProfile camera, String fps, String bitrate) {
        return budget().estimatedBitrate(camera, fps, bitrate);
    }

    private long freeBytes() {
        return budget().freeBytes();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    String profileName() {
        if (Profile.PRESET_COMPOSITE.equals(profile.id)) {
            return getString(R.string.opt_model_zeekr);
        }
        if (Profile.PRESET_COMPOSITE_MULTI.equals(profile.id)) {
            return getString(R.string.opt_model_zeekr_multi);
        }
        return profile.name.isEmpty() ? profile.id : profile.name;
    }

    @Nullable
    CameraProfile selectedCamera() {
        if (profile.cameras.isEmpty()) {
            return null;
        }
        CameraProfile camera = selectedRole == null ? null : profile.camera(selectedRole);
        if (camera == null) {
            camera = profile.cameras.get(0);
            selectedRole = camera.role;
            selectedLane = 0;
        }
        return camera;
    }

    int selectedLaneIndex(@Nullable CameraProfile camera) {
        if (camera == null || camera.lanes.isEmpty()) {
            return -1;
        }
        if (selectedLane < 0 || selectedLane >= camera.lanes.size()) {
            selectedLane = 0;
        }
        return selectedLane;
    }

    void selectCamera(String role) {
        if (!role.equals(selectedRole)) {
            selectedRole = role;
            selectedLane = 0;
            refresh();
        }
    }

    void selectLane(int index) {
        if (index != selectedLane) {
            selectedLane = index;
            refresh();
        }
    }

    String describeStream(CameraProfile camera) {
        StreamSpec spec = camera.record;
        StringBuilder sb = new StringBuilder(resolutionLabel(camera.role, spec));
        int[] source = resolvedSource(camera.role, spec);
        if (source == null || !splitsFor(camera.role)) {
            return sb.toString();
        }
        sb.append(" · ").append(getString(R.string.editor_per_cell,
                sizeText(source[0], source[1] / 4)));
        if (StreamLayoutTable.compositeCameraId() != null) {
            EncodeSize landing = landingFor(camera, source);
            sb.append(" · ").append(getString(R.string.editor_landing,
                    sizeText(landing.width, landing.height)));
        }
        return sb.toString();
    }

    private String photoSize(CameraProfile camera) {
        StreamSpec used = new AppConfig(requireContext()).isPhotoViaJpegEnabled()
                ? camera.photo : camera.preview;
        int[] size = resolvedSource(camera.role, used);
        return size == null ? getString(R.string.editor_resolved_by_camera)
                : sizeText(size[0], size[1]);
    }

    private String resolutionLabel(String role, StreamSpec spec) {
        if (ProfileResolution.parse(spec.resolution) != null) {
            return spec.resolution;
        }
        String word = getString(StreamSpec.RESOLUTION_MAX.equals(spec.resolution)
                ? R.string.editor_max : R.string.editor_auto);
        return getString(R.string.editor_resolved, word, resolvedText(role, spec.resolution));
    }

    private String resolvedText(String role, String intent) {
        StreamSpec probe = new StreamSpec();
        probe.resolution = intent;
        int[] resolved = resolvedSource(role, probe);
        if (resolved == null) {
            return getString(R.string.editor_resolved_by_camera);
        }
        return resolved[0] + "x" + resolved[1];
    }

    private int[] resolvedSource(String role, StreamSpec spec) {
        return budget().resolvedSource(role, spec);
    }

    private List<int[]> declaredPreviewSizes(String role) {
        return budget().declaredPreviewSizes(role);
    }

    String fpsLabel(String fps) {
        return StreamSpec.FPS_UNLIMITED.equals(fps)
                ? getString(R.string.editor_fps_unlimited)
                : getString(R.string.editor_fps_cap, fps);
    }

    static String num(float value) {
        return String.format(Locale.US, "%.2f", value);
    }

    void pickResolution(CameraProfile camera) {
        List<String> values = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        values.add(StreamSpec.RESOLUTION_AUTO);
        labels.add(getString(R.string.editor_resolved, getString(R.string.editor_auto),
                resolvedText(camera.role, StreamSpec.RESOLUTION_AUTO)));
        values.add(StreamSpec.RESOLUTION_MAX);
        labels.add(getString(R.string.editor_resolved, getString(R.string.editor_max),
                resolvedText(camera.role, StreamSpec.RESOLUTION_MAX)));

        boolean grid = camera.record != null && camera.record.grid;
        String compositeId = StreamLayoutTable.compositeCameraId();
        for (int[] size : offeredSizes(camera.role)) {
            values.add(size[0] + "x" + size[1]);
            if (!splitsFor(camera.role)) {
                labels.add(size[0] + "x" + size[1]);
                continue;
            }
            String text = size[0] + "x" + size[1] + "   "
                    + getString(R.string.editor_per_cell, sizeText(size[0], size[1] / 4));
            if (compositeId != null) {
                EncodeSize landing = EncodeSize.forSource(compositeId, size[0], size[1], grid);
                text += " · " + getString(R.string.editor_landing,
                        sizeText(landing.width, landing.height));
            }
            labels.add(text);
        }
        pickOne(getString(R.string.editor_lane_group, roleName(camera.role),
                        getString(R.string.editor_resolution)),
                labels.toArray(new String[0]), values.toArray(new String[0]),
                value -> {
                    camera.preview.resolution = value;
                    camera.record.resolution = value;
                });
    }

    private List<int[]> offeredSizes(String role) {
        List<int[]> jpeg = declaredSizes(role);
        List<int[]> both = new ArrayList<>();
        for (int[] size : jpeg) {
            for (int[] other : declaredPreviewSizes(role)) {
                if (other[0] == size[0] && other[1] == size[1]) {
                    both.add(size);
                    break;
                }
            }
        }
        if (both.isEmpty()) {
            AppLog.w(TAG, role + " 的预览和拍照尺寸没有交集，列表退回 JPEG 那份");
            return jpeg;
        }
        return both;
    }

    private interface Chosen {
        void set(String value);
    }

    private void pickOne(String title, String[] labels, String[] values, Chosen chosen) {
        CamDialogs.show(new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(title)
                .setItems(labels, (d, which) -> {
                    chosen.set(values[which]);
                    commit();
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private CameraProfile newCamera(String role) {
        CameraProfile camera = new CameraProfile(role);
        camera.preview = StreamSpec.preview(StreamSpec.RESOLUTION_AUTO);
        camera.record = StreamSpec.record(StreamSpec.RESOLUTION_AUTO,
                profile.quality.fps, profile.quality.bitrate, "auto", 1);
        camera.photo = StreamSpec.photo(StreamSpec.RESOLUTION_MAX, 95);
        if (splitsFor(role)) {
            for (int lane = 0; lane < 4; lane++) {
                camera.lanes.add(LaneLayout.cell(lane,
                        (lane % 2) * 0.5f, (lane / 2) * 0.5f, 0.5f, 0.5f));
            }
        } else {
            LaneLayout lane = LaneLayout.cell(-1, 0f, 0f, 1f, 1f);
            lane.mirrored = CameraProfile.CABIN_MIRRORED_BY_DEFAULT;
            camera.lanes.add(lane);
        }
        return camera;
    }

    void confirmReset() {
        CamDialogs.showDestructive(new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.editor_reset)
                .setMessage(R.string.editor_reset_msg)
                .setPositiveButton(R.string.editor_reset_ok, (d, w) -> {
                    profile = store.reset(profile.id);
                    base = profile.toMap();
                    normaliseProfile();
                    commit();
                    toast(getString(R.string.editor_reset_done));
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private String describe(ProfileValidation.Issue issue) {
        String text;
        switch (issue.kind) {
            case UNDECLARED_SIZE:
                text = getString(R.string.editor_issue_undeclared_size, roleName(issue.role),
                        streamName(issue.stream), issue.width, issue.height);
                break;
            default:
                text = getString(R.string.editor_issue_none_enabled);
                break;
        }
        return "✗ " + text;
    }

    private String streamName(ProfileValidation.Issue.Stream stream) {
        return getString(stream == ProfileValidation.Issue.Stream.RECORD
                ? R.string.editor_stream_record : R.string.editor_stream_preview);
    }

    private ProfileValidation.Capabilities capabilities() {
        return role -> {
            List<int[]> sizes = declaredSizes(role);
            return sizes.isEmpty() ? null : sizes.toArray(new int[0][]);
        };
    }

    boolean splitsFor(String role) {
        return budget().splitsFor(role);
    }

    private List<int[]> declaredSizes(String role) {
        List<int[]> out = new ArrayList<>();
        String cameraId = cameraIdFor(role);
        if (cameraId == null || cameraManager == null) {
            return out;
        }
        try {
            StreamConfigurationMap map = cameraManager.getCameraCharacteristics(cameraId)
                    .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                return out;
            }
            Size[] sizes = map.getOutputSizes(ImageFormat.JPEG);
            if (sizes == null) {
                return out;
            }
            for (Size size : sizes) {
                out.add(new int[]{size.getWidth(), size.getHeight()});
            }
            Collections.sort(out, (a, b) -> Long.compare(
                    (long) b[0] * b[1], (long) a[0] * a[1]));
        } catch (Exception e) {
            AppLog.w(TAG, "读不到 " + role + " 的尺寸列表: " + e);
        }
        return out;
    }

    private String cameraIdFor(String role) {
        return budget().cameraIdFor(role);
    }

    String cameraSummary(String role) {
        String cameraId = cameraIdFor(role);
        if (cameraId == null) {
            return getString(R.string.editor_camera_missing);
        }
        return getString(R.string.editor_camera_summary, cameraId)
                + (splitsFor(role) ? " · " + getString(R.string.editor_splits) : "");
    }

    String roleName(String role) {
        if (CameraProfile.ROLE_COMPOSITE.equals(role)) {
            return getString(R.string.slot_surround);
        }
        if (CameraProfile.ROLE_CABIN_1.equals(role)) {
            return getString(R.string.slot_cabin_front);
        }
        return getString(R.string.slot_cabin_rear);
    }

    private void toast(String text) {
        if (getContext() != null) {
            Toast.makeText(getContext(), text, Toast.LENGTH_SHORT).show();
        }
    }
}
