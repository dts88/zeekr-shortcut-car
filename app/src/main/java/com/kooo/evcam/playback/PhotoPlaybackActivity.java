/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.content.res.Configuration;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.signature.ObjectKey;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.profile.RecordSpecs;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class PhotoPlaybackActivity extends AppCompatActivity {

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        com.kooo.evcam.screen.ScreenState.touched(event, "ui");
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        com.kooo.evcam.screen.ScreenState.keyed(event, "ui");
        return super.dispatchKeyEvent(event);
    }

    private RecyclerView photoList;
    private TextView emptyText;
    private TextView currentDatetime;
    private View noSelectionHint;
    private Button btnMenu, btnRefresh, btnMultiSelect, btnHome;
    private Button btnSelectAll, btnDeleteSelected, btnCancelSelect, btnShareSelected;
    private TextView selectedCount;
    private static final String TAG = "PhotoPlaybackActivity";
    private View toolbar, actionGroup, selectionGroup;
    private com.kooo.evcam.ui.NavDrawer drawer;

    private View multiViewLayout;
    private ImageView imageFront, imageBack, imageLeft, imageRight;
    private FrameLayout frameFront, frameBack, frameLeft, frameRight;
    private View cabinColumn;
    private TextView labelFront, labelBack, labelLeft, labelRight;
    private TextView placeholderFront;
    private Button btnViewMode;
    private Button btnSendToPhone;
    private Button btnLock;
    private boolean lockEnabled;
    private Set<String> lockedPhotos = new HashSet<>();
    private View controlsLayout;

    private List<DateSection<PhotoGroup>> dateSections = new ArrayList<>();
    private ExpandablePhotoGroupAdapter adapter;
    private PhotoGroup currentGroup;

    private boolean isMultiSelectMode = false;
    private String expandedPosition;
    private int zoomedCell = PlaybackViewport.NO_CELL;
    private float lastTouchX, lastTouchY;
    private static final String[] POSITIONS = {
            PhotoGroup.POSITION_FRONT, PhotoGroup.POSITION_BACK,
            PhotoGroup.POSITION_LEFT, PhotoGroup.POSITION_RIGHT,
    };
    private boolean fisheyeOn;
    private SharedPreferences.OnSharedPreferenceChangeListener fisheyeListener;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_photo_playback);

        initViews();
        setupListeners();
        setupTapToExpand();
        updatePhotoList();
        applyStatusBarInsets();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (com.kooo.evcam.storage.FootageLocks.enabled(this) != lockEnabled) {
            updatePhotoList();
        }
    }

    @Override
    protected void onDestroy() {
        new AppConfig(PhotoPlaybackActivity.this).removeFisheyeListener(fisheyeListener);
        fisheyeListener = null;
        super.onDestroy();
    }

    private void initViews() {
        toolbar = findViewById(R.id.toolbar);
        actionGroup = findViewById(R.id.pb_actions);
        selectionGroup = findViewById(R.id.pb_selection);
        btnMenu = findViewById(R.id.btn_menu);
        btnRefresh = findViewById(R.id.pb_refresh);
        btnMultiSelect = findViewById(R.id.pb_multi_select);
        btnHome = findViewById(R.id.pb_home);
        fisheyeOn = new AppConfig(PhotoPlaybackActivity.this).isFisheyeCorrection();
        currentDatetime = findViewById(R.id.current_datetime);

        btnSelectAll = findViewById(R.id.pb_select_all);
        btnDeleteSelected = findViewById(R.id.pb_delete);
        btnCancelSelect = findViewById(R.id.pb_cancel);
        btnShareSelected = findViewById(R.id.pb_share);
        selectedCount = findViewById(R.id.pb_selected_count);

        photoList = findViewById(R.id.photo_list);
        emptyText = findViewById(R.id.empty_text);
        noSelectionHint = findViewById(R.id.no_selection_hint);

        multiViewLayout = findViewById(R.id.multi_view_layout);

        imageFront = findViewById(R.id.image_front);
        imageBack = findViewById(R.id.image_back);
        imageLeft = findViewById(R.id.image_left);
        imageRight = findViewById(R.id.image_right);

        imageFront.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, orr, ob) -> {
            if (l != ol || top != ot || r != orr || b != ob) {
                applyCellZoom();
            }
        });

        frameFront = findViewById(R.id.frame_front);
        frameBack = findViewById(R.id.frame_back);
        frameLeft = findViewById(R.id.frame_left);
        frameRight = findViewById(R.id.frame_right);
        cabinColumn = findViewById(R.id.cabin_column);

        labelFront = findViewById(R.id.label_front);
        labelBack = findViewById(R.id.label_back);
        labelLeft = findViewById(R.id.label_left);
        labelRight = findViewById(R.id.label_right);

        nameLane(labelFront, "front");
        nameLane(labelBack, "back");
        nameLane(labelLeft, "left");
        nameLane(labelRight, "right");

        placeholderFront = findViewById(R.id.placeholder_front);

        btnViewMode = findViewById(R.id.btn_view_mode);
        btnSendToPhone = findViewById(R.id.btn_send_to_phone);
        btnLock = findViewById(R.id.btn_lock);
        controlsLayout = findViewById(R.id.controls_layout);

        adapter = new ExpandablePhotoGroupAdapter(PhotoPlaybackActivity.this, dateSections);
        int orientation = getResources().getConfiguration().orientation;
        if (orientation == Configuration.ORIENTATION_PORTRAIT) {
            GridLayoutManager gridLayoutManager = new GridLayoutManager(PhotoPlaybackActivity.this, 2);
            gridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                @Override
                public int getSpanSize(int position) {
                    return adapter.getItemViewType(position) == 0 ? 2 : 1;
                }
            });
            photoList.setLayoutManager(gridLayoutManager);
        } else {
            photoList.setLayoutManager(new LinearLayoutManager(PhotoPlaybackActivity.this));
        }
        photoList.setAdapter(adapter);

        multiViewLayout.setVisibility(View.GONE);
        noSelectionHint.setVisibility(View.VISIBLE);
    }

    private void setupListeners() {
        fisheyeListener = new AppConfig(PhotoPlaybackActivity.this).onFisheyeChanged(() -> {
            fisheyeOn = new AppConfig(PhotoPlaybackActivity.this).isFisheyeCorrection();
            if (currentGroup != null) {
                loadPhotoGroup(currentGroup);
            }
        });

        drawer = com.kooo.evcam.ui.NavDrawer.attachToPlayback(this, R.id.nav_photo_playback);
        btnMenu.setOnClickListener(v -> drawer.toggle());

        btnHome.setOnClickListener(v -> finish());

        btnRefresh.setOnClickListener(v -> updatePhotoList());

        btnMultiSelect.setOnClickListener(v -> toggleMultiSelectMode());
        btnSelectAll.setOnClickListener(v -> selectAll());
        btnCancelSelect.setOnClickListener(v -> exitMultiSelectMode());
        btnDeleteSelected.setOnClickListener(v -> deleteSelected());
        btnShareSelected.setOnClickListener(v -> shareSelected());

        adapter.setOnItemClickListener((group, position) -> {
            loadPhotoGroup(group);
        });

        adapter.setOnItemSelectedListener(group -> {
            updateSelectedCount();
        });

        adapter.setOnItemLongClickListener((group, position) -> {
            if (adapter.isMultiSelectMode()) {
                shareSelected();
            } else {
                showPhotoShareDialog(group);
            }
        });

        btnViewMode.setOnClickListener(v -> cycleViewMode());

        if (btnSendToPhone != null) {
            btnSendToPhone.setOnClickListener(v -> sendCurrentPhotoToPhone());
        }
        if (btnLock != null) {
            btnLock.setOnClickListener(v -> toggleLockGroup());
        }
    }

    private void setupTapToExpand() {
        tapExpands(frameFront, PhotoGroup.POSITION_FRONT);
        tapExpands(frameBack, PhotoGroup.POSITION_BACK);
        tapExpands(frameLeft, PhotoGroup.POSITION_LEFT);
        tapExpands(frameRight, PhotoGroup.POSITION_RIGHT);
    }

    private void tapExpands(View frame, String position) {
        if (frame == null) {
            return;
        }
        frame.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                lastTouchX = event.getX();
                lastTouchY = event.getY();
            }
            return false;
        });
        frame.setOnClickListener(v -> tapped(position));
    }

    private void tapped(String position) {
        if (currentGroup == null || !currentGroup.hasPhoto(position)) {
            return;
        }
        if (expandedPosition == null) {
            expandedPosition = position;
            zoomedCell = gridColumns(position) >= 2 ? cellUnderTouch() : PlaybackViewport.NO_CELL;
            applyViewMode();
            return;
        }
        if (gridColumns(position) < 2) {
            collapse();
            return;
        }
        int cell = cellUnderTouch();
        if (zoomedCell != PlaybackViewport.NO_CELL || cell == PlaybackViewport.NO_CELL) {
            collapse();
            return;
        }
        zoomedCell = cell;
        applyCellZoom();
    }

    private int cellUnderTouch() {
        Drawable drawable = imageFront == null ? null : imageFront.getDrawable();
        if (drawable == null) {
            return PlaybackViewport.NO_CELL;
        }
        return PlaybackViewport.cellAtInPicture(lastTouchX, lastTouchY,
                drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(),
                imageFront.getWidth(), imageFront.getHeight());
    }

    private void sendCurrentPhotoToPhone() {
        String position = currentGroup == null ? null
                : expandedPosition != null ? expandedPosition : firstPhotoPosition();
        if (position == null) {
            Toast.makeText(PhotoPlaybackActivity.this, R.string.share_phone_no_file,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        com.kooo.evcam.share.PhoneShare.show(PhotoPlaybackActivity.this,
                currentGroup.getPhotoFile(position));
    }

    private String firstPhotoPosition() {
        for (String position : POSITIONS) {
            if (currentGroup.hasPhoto(position)) {
                return position;
            }
        }
        return null;
    }

    private void nameLane(TextView label, String position) {
        if (label == null) {
            return;
        }
        label.setText(new com.kooo.evcam.AppConfig(PhotoPlaybackActivity.this)
                .getCameraName(PhotoPlaybackActivity.this,
                        com.kooo.evcam.camera.CameraSlots.keyForSuffix(position)));
    }

    private void applyViewMode() {
        boolean grid = expandedPosition == null;
        frameFront.setVisibility(grid || PhotoGroup.POSITION_FRONT.equals(expandedPosition)
                ? View.VISIBLE : View.GONE);
        boolean back = laneVisible(frameBack, PhotoGroup.POSITION_BACK);
        boolean left = laneVisible(frameLeft, PhotoGroup.POSITION_LEFT);
        boolean right = laneVisible(frameRight, PhotoGroup.POSITION_RIGHT);
        if (cabinColumn != null) {
            cabinColumn.setVisibility(back || left || right ? View.VISIBLE : View.GONE);
        }
        applyCellZoom();
        btnViewMode.setText(grid
                ? getString(R.string.photo_mode_multi)
                : getString(R.string.photo_mode_single, getPositionLabel(expandedPosition)));
    }

    private boolean laneVisible(View frame, String position) {
        boolean show = currentGroup != null && currentGroup.hasPhoto(position)
                && (expandedPosition == null || position.equals(expandedPosition));
        if (frame != null) {
            frame.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        return show;
    }

    private void collapse() {
        expandedPosition = null;
        zoomedCell = PlaybackViewport.NO_CELL;
        applyViewMode();
    }

    private void cycleViewMode() {
        if (currentGroup == null) {
            return;
        }
        List<String> order = new ArrayList<>();
        order.add(null);
        for (String position : POSITIONS) {
            if (currentGroup.hasPhoto(position)) {
                order.add(position);
            }
        }
        int at = order.indexOf(expandedPosition);
        expandedPosition = order.get((Math.max(at, 0) + 1) % order.size());
        zoomedCell = PlaybackViewport.NO_CELL;
        applyViewMode();
    }

    private String getPositionLabel(String position) {
        return new AppConfig(this).getCameraName(this,
                com.kooo.evcam.camera.CameraSlots.keyForSuffix(position));
    }

    private void loadPhotoGroup(PhotoGroup group) {
        this.currentGroup = group;
        noSelectionHint.setVisibility(View.GONE);
        multiViewLayout.setVisibility(View.VISIBLE);
        controlsLayout.setVisibility(View.VISIBLE);

        if (expandedPosition != null && !group.hasPhoto(expandedPosition)) {
            expandedPosition = null;
        }
        zoomedCell = PlaybackViewport.NO_CELL;

        currentDatetime.setText(group.getFormattedDateTime());
        updatePhotoDisplay(group);
        updateLockButton();
    }

    private void updateLockButton() {
        if (btnLock == null) {
            return;
        }
        btnLock.setVisibility(lockEnabled && currentGroup != null ? View.VISIBLE : View.GONE);
        if (lockEnabled && currentGroup != null) {
            boolean locked = lockedPhotos.containsAll(currentGroup.fileNames());
            btnLock.setText(locked ? R.string.action_unlock_footage : R.string.action_lock_footage);
        }
    }

    private void toggleLockGroup() {
        if (currentGroup == null || currentGroup.getPhotoCount() == 0) {
            return;
        }
        final List<String> names = currentGroup.fileNames();
        final boolean unlock = lockedPhotos.containsAll(names);
        btnLock.setEnabled(false);
        com.kooo.evcam.storage.FootageLocks.set(StorageHelper.getPhotoDir(this), names, !unlock, ok -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            btnLock.setEnabled(true);
            if (!ok) {
                Toast.makeText(this, R.string.msg_footage_lock_failed, Toast.LENGTH_LONG).show();
                return;
            }
            if (unlock) {
                lockedPhotos.removeAll(names);
            } else {
                lockedPhotos.addAll(names);
            }
            Toast.makeText(this, getResources().getQuantityString(
                    unlock ? R.plurals.msg_footage_unlocked : R.plurals.msg_footage_locked,
                    names.size(), names.size()), Toast.LENGTH_SHORT).show();
            adapter.setLockedNames(lockedPhotos);
            updateLockButton();
        });
    }

    private void updatePhotoDisplay(PhotoGroup group) {
        for (String position : POSITIONS) {
            loadLane(imageFor(position), group, position);
        }
        placeholderFront.setVisibility(
                group.hasPhoto(PhotoGroup.POSITION_FRONT) ? View.GONE : View.VISIBLE);
        applyViewMode();
    }

    private void loadLane(ImageView image, PhotoGroup group, String position) {
        if (image == null) {
            return;
        }
        if (group.hasPhoto(position)) {
            loadImage(group.getPhotoFile(position), image, position);
        } else {
            Glide.with(PhotoPlaybackActivity.this).clear(image);
            image.setImageDrawable(null);
        }
    }

    private ImageView imageFor(String position) {
        switch (position) {
            case PhotoGroup.POSITION_BACK: return imageBack;
            case PhotoGroup.POSITION_LEFT: return imageLeft;
            case PhotoGroup.POSITION_RIGHT: return imageRight;
            default: return imageFront;
        }
    }

    private void loadImage(File photoFile, ImageView imageView, String position) {
        if (photoFile == null || !photoFile.exists()) {
            return;
        }

        RequestOptions options = new RequestOptions()
                .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                .signature(new ObjectKey(photoFile.lastModified()))
                .error(android.R.color.black);

        int lanes = fisheyeOn ? gridColumns(position) : 1;
        if (lanes > 1) {
            AppConfig config = new AppConfig(PhotoPlaybackActivity.this);
            options = options.transform(new FisheyeTransformation(lanes, lanes,
                    config.getFisheyeFov(), config.getFisheyeProjection()));
        }
        options = options.placeholder(keepShowing(imageView));

        Glide.with(PhotoPlaybackActivity.this)
                .load(photoFile)
                .apply(options)
                .into(imageView);
    }

    private Drawable keepShowing(ImageView imageView) {
        Drawable current = imageView.getDrawable();
        if (!(current instanceof BitmapDrawable)) {
            return null;
        }
        Bitmap shown = ((BitmapDrawable) current).getBitmap();
        if (shown == null || shown.isRecycled()) {
            return null;
        }
        try {
            Bitmap copy = shown.copy(Bitmap.Config.ARGB_8888, false);
            return copy == null ? null : new BitmapDrawable(getResources(), copy);
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "占位图拷贝不出来，换图时会闪一下: " + e);
            return null;
        }
    }

    private void applyCellZoom() {
        if (imageFront == null) {
            return;
        }
        Drawable drawable = imageFront.getDrawable();
        float[] r = zoomedCell == PlaybackViewport.NO_CELL || drawable == null ? null
                : PlaybackViewport.imageRects(zoomedCell,
                        drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(),
                        imageFront.getWidth(), imageFront.getHeight());
        if (r == null) {
            imageFront.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageFront.setImageMatrix(new android.graphics.Matrix());
            return;
        }
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setRectToRect(
                new android.graphics.RectF(r[0], r[1], r[2], r[3]),
                new android.graphics.RectF(r[4], r[5], r[6], r[7]),
                android.graphics.Matrix.ScaleToFit.FILL);
        imageFront.setScaleType(ImageView.ScaleType.MATRIX);
        imageFront.setImageMatrix(matrix);
    }

    private int gridColumns(String position) {
        try {
            return RecordSpecs.storedAsGrid(PhotoPlaybackActivity.this,
                    com.kooo.evcam.camera.CameraSlots.keyForSuffix(position)) ? 2 : 1;
        } catch (Exception e) {
            Log.w(TAG, "读不到 " + position + " 的排列，按不拆处理: " + e);
            return 1;
        }
    }

    private void updatePhotoList() {
        String shown = currentGroup != null ? currentGroup.getTimestampPrefix() : null;
        dateSections.clear();

        File saveDir = StorageHelper.getPhotoDir(PhotoPlaybackActivity.this);
        lockEnabled = com.kooo.evcam.storage.FootageLocks.enabled(PhotoPlaybackActivity.this);
        lockedPhotos = com.kooo.evcam.storage.FootageLocks.shown(PhotoPlaybackActivity.this, saveDir);
        adapter.setLockedNames(lockedPhotos);
        updateLockButton();
        if (saveDir == null || !saveDir.exists() || !saveDir.isDirectory()) {
            showEmptyState();
            showNoSelection();
            return;
        }

        File[] files = saveDir.listFiles((dir, name) -> {
            String lower = name.toLowerCase();
            return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png");
        });

        if (files == null || files.length == 0) {
            showEmptyState();
            showNoSelection();
            return;
        }

        Map<String, PhotoGroup> groupMap = new HashMap<>();
        for (File file : files) {
            String timestamp = PhotoGroup.extractTimestampPrefix(file.getName());
            PhotoGroup group = groupMap.get(timestamp);
            if (group == null) {
                group = new PhotoGroup(timestamp);
                groupMap.put(timestamp, group);
            }
            group.addFile(file);
        }

        List<PhotoGroup> allGroups = new ArrayList<>(groupMap.values());
        Collections.sort(allGroups, (g1, g2) -> g2.getCaptureTime().compareTo(g1.getCaptureTime()));

        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Map<String, DateSection<PhotoGroup>> dateSectionMap = new LinkedHashMap<>();
        
        for (PhotoGroup group : allGroups) {
            String dateString = dateFormat.format(group.getCaptureTime());
            DateSection<PhotoGroup> section = dateSectionMap.get(dateString);
            if (section == null) {
                section = new DateSection<>(dateString, group.getCaptureTime());
                dateSectionMap.put(dateString, section);
            }
            section.addItem(group);
        }

        dateSections.addAll(dateSectionMap.values());

        if (dateSections.isEmpty()) {
            showEmptyState();
        } else {
            photoList.setVisibility(View.VISIBLE);
            emptyText.setVisibility(View.GONE);
        }

        adapter.buildFlattenedList();
        adapter.notifyDataSetChanged();
        reloadShownGroup(shown);
    }

    private void reloadShownGroup(String timestampPrefix) {
        if (timestampPrefix == null) {
            return;
        }
        for (DateSection<PhotoGroup> section : dateSections) {
            for (PhotoGroup group : section.getItems()) {
                if (timestampPrefix.equals(group.getTimestampPrefix())) {
                    adapter.setSelectedGroup(group);
                    adapter.notifyDataSetChanged();
                    loadPhotoGroup(group);
                    return;
                }
            }
        }
        showNoSelection();
    }

    private void showNoSelection() {
        currentGroup = null;
        adapter.setSelectedGroup(null);
        adapter.notifyDataSetChanged();
        expandedPosition = null;
        zoomedCell = PlaybackViewport.NO_CELL;
        multiViewLayout.setVisibility(View.GONE);
        controlsLayout.setVisibility(View.GONE);
        noSelectionHint.setVisibility(View.VISIBLE);
        currentDatetime.setText("");
    }

    private void showEmptyState() {
        photoList.setVisibility(View.GONE);
        emptyText.setVisibility(View.VISIBLE);
    }

    private void toggleMultiSelectMode() {
        isMultiSelectMode = !isMultiSelectMode;
        adapter.clearSelection();
        adapter.setMultiSelectMode(isMultiSelectMode);
        adapter.notifyDataSetChanged();

        if (isMultiSelectMode) {
            actionGroup.setVisibility(View.GONE);
            selectionGroup.setVisibility(View.VISIBLE);
            updateSelectedCount();
        } else {
            actionGroup.setVisibility(View.VISIBLE);
            selectionGroup.setVisibility(View.GONE);
        }
    }

    private void exitMultiSelectMode() {
        isMultiSelectMode = false;
        adapter.clearSelection();
        adapter.setMultiSelectMode(false);
        adapter.notifyDataSetChanged();
        actionGroup.setVisibility(View.VISIBLE);
        selectionGroup.setVisibility(View.GONE);
    }

    private void selectAll() {
        adapter.selectAll();
        adapter.notifyDataSetChanged();
        updateSelectedCount();
    }

    private void updateSelectedCount() {
        selectedCount.setText(getString(R.string.msg_selected_n, adapter.getSelectedCount()));
    }

    private void deleteSelected() {
        Set<PhotoGroup> selectedGroups = adapter.getSelectedGroups();
        if (selectedGroups.isEmpty()) {
            return;
        }

        com.kooo.evcam.ui.CamDialogs.showDestructive(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_delete_photos_title)
                .setMessage(getResources().getQuantityString(R.plurals.dlg_delete_photos_msg,
                        selectedGroups.size(), selectedGroups.size()))
                .setPositiveButton(R.string.action_delete, (dialog, which) -> {
                    final Set<PhotoGroup> chosen = new HashSet<>(selectedGroups);
                    final List<File> files = new ArrayList<>();
                    for (PhotoGroup group : chosen) {
                        files.addAll(group.files());
                    }
                    com.kooo.evcam.storage.FootageLocks.deleteUnlocked(this, StorageHelper.getPhotoDir(this),
                            lockEnabled ? lockedPhotos : new HashSet<String>(), keep -> {
                                Set<String> gone = new HashSet<>();
                                for (File file : files) {
                                    if (!keep.contains(file.getName()) && file.delete()) {
                                        gone.add(file.getName());
                                    }
                                }
                                return gone;
                            }, gone -> {
                                if (!isDestroyed()) {
                                    showDeleted(chosen, gone);
                                }
                            });
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void showDeleted(Set<PhotoGroup> chosen, Set<String> gone) {
        int keptCount = 0;
        Set<PhotoGroup> emptied = new HashSet<>();
        for (PhotoGroup group : chosen) {
            group.dropDeleted(gone);
            if (group.getPhotoCount() > 0) {
                keptCount += group.getPhotoCount();
            } else {
                emptied.add(group);
            }
        }

        for (DateSection<PhotoGroup> section : dateSections) {
            section.getItems().removeAll(emptied);
        }

        dateSections.removeIf(section -> section.getItemCount() == 0);

        lockedPhotos = com.kooo.evcam.storage.FootageLocks.shown(this, StorageHelper.getPhotoDir(this));
        adapter.setLockedNames(lockedPhotos);
        updateLockButton();

        adapter.clearSelection();
        adapter.buildFlattenedList();
        if (currentGroup != null && emptied.contains(currentGroup)) {
            showNoSelection();
        } else {
            adapter.setSelectedGroup(currentGroup);
        }
        adapter.notifyDataSetChanged();
        updateSelectedCount();

        android.widget.Toast.makeText(this,
                getResources().getQuantityString(R.plurals.msg_photos_deleted, gone.size(), gone.size())
                        + (keptCount > 0 ? getResources().getQuantityString(
                                R.plurals.msg_kept_locked, keptCount, keptCount) : ""),
                android.widget.Toast.LENGTH_SHORT).show();

        if (dateSections.isEmpty()) {
            exitMultiSelectMode();
            showEmptyState();
        }
    }

    @Override
    public void onBackPressed() {
        if (drawer.closeIfOpen()) {
            return;
        }
        if (isMultiSelectMode) {
            exitMultiSelectMode();
            return;
        }
        if (zoomedCell != PlaybackViewport.NO_CELL || expandedPosition != null) {
            collapse();
            return;
        }
        super.onBackPressed();
    }

    private void applyStatusBarInsets() {
        View toolbarView = findViewById(R.id.toolbar);
        if (toolbarView != null) {
            final int originalPaddingTop = toolbarView.getPaddingTop();
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(toolbarView, (v, insets) -> {
                int statusBarHeight = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars()).top;
                v.setPadding(v.getPaddingLeft(), statusBarHeight + originalPaddingTop, v.getPaddingRight(), v.getPaddingBottom());
                return insets;
            });
            androidx.core.view.ViewCompat.requestApplyInsets(toolbarView);
        }
    }

    private void shareSelected() {
        Set<PhotoGroup> selectedGroups = adapter.getSelectedGroups();
        if (selectedGroups.isEmpty()) {
            Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_select_photos_first), Toast.LENGTH_SHORT).show();
            return;
        }

        List<File> allPhotoFiles = new ArrayList<>();
        for (PhotoGroup group : selectedGroups) {
            for (String position : POSITIONS) {
                File photoFile = group.getPhotoFile(position);
                if (photoFile != null && photoFile.exists() && photoFile.length() > 0) {
                    allPhotoFiles.add(photoFile);
                }
            }
        }

        if (allPhotoFiles.isEmpty()) {
            Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_no_photos_to_share), Toast.LENGTH_SHORT).show();
            return;
        }

        showPhotoShareOptionsDialog(getString(R.string.action_share_photos),
            getResources().getQuantityString(R.plurals.photo_share_count,
                    selectedGroups.size(), selectedGroups.size(), allPhotoFiles.size()),
            allPhotoFiles);
    }

    private void showPhotoShareDialog(PhotoGroup group) {
        List<File> photoFiles = new ArrayList<>();
        for (String position : POSITIONS) {
            File photoFile = group.getPhotoFile(position);
            if (photoFile != null && photoFile.exists() && photoFile.length() > 0) {
                photoFiles.add(photoFile);
            }
        }

        if (photoFiles.isEmpty()) {
            Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_no_photos_to_share), Toast.LENGTH_SHORT).show();
            return;
        }

        showPhotoShareOptionsDialog(getString(R.string.action_share_photos),
            getResources().getQuantityString(R.plurals.photo_share_total,
                    photoFiles.size(), photoFiles.size()),
            photoFiles);
    }

    private void showPhotoShareOptionsDialog(String title, String message, List<File> photoFiles) {
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(
                this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.action_share, (dialog, which) -> {
                    Log.d(TAG, "用户选择系统分享图片");
                    sharePhotos(photoFiles);
                })
                .setNegativeButton(R.string.action_close, null)
                .setCancelable(true));
        Log.d(TAG, "图片分享选项对话框已显示");
    }


    private void sharePhotos(List<File> photoFiles) {
        if (photoFiles.isEmpty()) {
            return;
        }

        try {
            String authority = getPackageName() + ".fileprovider";

            if (photoFiles.size() == 1) {
                File photoFile = photoFiles.get(0);

                if (!photoFile.exists() || !photoFile.canRead()) {
                    Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_file_unreadable), Toast.LENGTH_SHORT).show();
                    return;
                }

                Uri photoUri = FileProvider.getUriForFile(PhotoPlaybackActivity.this, authority, photoFile);

                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/jpeg");
                shareIntent.putExtra(Intent.EXTRA_STREAM, photoUri);
                shareIntent.putExtra(Intent.EXTRA_SUBJECT,
                    getString(R.string.action_share_photos));
                shareIntent.putExtra(Intent.EXTRA_TEXT, getString(R.string.msg_share_photo_subject));
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

                Intent chooser = Intent.createChooser(shareIntent, getString(R.string.action_share_photos));
                if (chooser.resolveActivity(PhotoPlaybackActivity.this.getPackageManager()) != null) {
                    startActivity(chooser);
                } else {
                    Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_no_share_target), Toast.LENGTH_SHORT).show();
                }
            } else {
                ArrayList<Uri> photoUris = new ArrayList<>();
                for (File photoFile : photoFiles) {
                    if (!photoFile.exists() || !photoFile.canRead()) {
                        continue;
                    }
                    Uri photoUri = FileProvider.getUriForFile(PhotoPlaybackActivity.this, authority, photoFile);
                    photoUris.add(photoUri);
                }

                if (photoUris.isEmpty()) {
                    Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_nothing_to_share), Toast.LENGTH_SHORT).show();
                    return;
                }

                Intent shareIntent = new Intent(Intent.ACTION_SEND_MULTIPLE);
                shareIntent.setType("image/jpeg");
                shareIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, photoUris);
                shareIntent.putExtra(Intent.EXTRA_SUBJECT,
                    getString(R.string.action_share_photos));
                shareIntent.putExtra(Intent.EXTRA_TEXT, getString(R.string.msg_share_photo_subject));
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

                Intent chooser = Intent.createChooser(shareIntent, getString(R.string.action_share_photos));
                if (chooser.resolveActivity(PhotoPlaybackActivity.this.getPackageManager()) != null) {
                    startActivity(chooser);
                } else {
                    Toast.makeText(PhotoPlaybackActivity.this, getString(R.string.msg_no_share_target), Toast.LENGTH_SHORT).show();
                }
            }
        } catch (IllegalArgumentException e) {
            AppLog.e(TAG, "分享图片失败: FileProvider 无法处理该文件路径", e);
            Toast.makeText(PhotoPlaybackActivity.this, R.string.msg_share_path_unsupported,
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            AppLog.e(TAG, "分享图片失败", e);
            Toast.makeText(PhotoPlaybackActivity.this, R.string.msg_share_failed,
                    Toast.LENGTH_SHORT).show();
        }
    }
}
