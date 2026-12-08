/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;


import com.kooo.evcam.AppLog;
import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.TextureView;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.CanvasSlot;
import com.kooo.evcam.camera.ChannelRules;
import com.kooo.evcam.camera.ImageAdjustManager;
import com.kooo.evcam.camera.MultiCameraManager;
import com.kooo.evcam.camera.PreviewSlots;
import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileStore;
import com.kooo.evcam.overlay.OverlayCoordinator;
import com.kooo.evcam.ui.NavDrawer;
import com.kooo.evcam.camera.SingleCamera;
import com.kooo.evcam.StorageHelper;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements com.kooo.evcam.setup.SetupFragment.Host {

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        com.kooo.evcam.screen.ScreenState.touched(event, "main");
        if (returnNotice != null && returnNotice.takes(event)) {
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        com.kooo.evcam.screen.ScreenState.keyed(event, "main");
        return super.dispatchKeyEvent(event);
    }

    public static final String EXTRA_NAV_ITEM = "nav_item";

    private String compositeProbeInfo;

    private android.util.Size compositeProbeSize;

    private static final String TAG = "MainActivity";
    private static final int REQUEST_PERMISSIONS = 100;
    private static final int REQUEST_MICROPHONE = 101;
    
    private static MainActivity instance;

    private String[] getRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return new String[]{
                    Manifest.permission.CAMERA
            };
        } else {
            return new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
            };
        }
    }

    private AutoFitTextureView textureFront, textureBack, textureLeft;
    private com.kooo.evcam.zeekr.FourLaneContainer compositeContainer;
    private com.kooo.evcam.ui.PreviewStageLayout previewPanes;
    private boolean threeByTwo;
    private TextView tvCompositeInfo;

    private TextView tvDebugOverlay;
    private boolean debugOverlayVisible = false;
    private final android.os.Handler debugUpdateHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable debugUpdateRunnable;
    private int debugTapCount = 0;
    private long debugLastTapTime = 0;
    private static final int DEBUG_TAP_COUNT = 5;
    private static final long DEBUG_TAP_INTERVAL_MS = 800;

    private View btnStartRecord;
    private Button btnMinimize, btnTakePhoto;

    private View expandedPreview;
    private String expandedCameraKey;
    private final java.util.List<View> hiddenForExpand = new java.util.ArrayList<>();
    private int expandedTopMargin = -1;
    private float[] expandedFrom;
    private boolean collapsing;
    private MultiCameraManager cabinPanesAfterCollapse;
    private final com.kooo.evcam.ui.PreviewExpandAnimator expandAnimator =
            new com.kooo.evcam.ui.PreviewExpandAnimator();
    private com.kooo.evcam.ui.RecordButtonUi recordButtonUi;
    private MultiCameraManager cameraManager;
    private String lastRefusalShown;
    private CameraKeeper keeper;
    private final java.util.Map<String, CanvasSlot> previewSlots = new java.util.HashMap<>();

    private ImageAdjustManager imageAdjustManager;
    private ImageAdjustFloatingWindow imageAdjustFloatingWindow;
    private int textureReadyCount = 0;
    private boolean isInBackground = false;
    
    private long lastRecordButtonClickTime = 0;
    private static final long RECORD_BUTTON_CLICK_INTERVAL = 1000;
    
    private long lastRecordingErrorToastTime = 0;
    private static final long RECORDING_ERROR_TOAST_INTERVAL = 20000;
    private com.kooo.evcam.ui.ReturnNotice returnNotice;
    private static final String STATE_RETURN_NOTICE = "return_notice_seconds";

    private boolean pausedByScreenOff;

    private final com.kooo.evcam.screen.ScreenState.Listener screenListener =
            new com.kooo.evcam.screen.ScreenState.Listener() {
                @Override
                public void onScreenOff() {
                    if ((!isInBackground || pausedByScreenOff) && !(returnNotice != null && returnNotice.visiting())) {
                        appConfig.setUiLeftForScreenOff(true);
                    }
                }

                @Override
                public void onScreenOn() {
                    pausedByScreenOff = false;
                }
            };


    private AppConfig appConfig;
    private java.util.Set<String> enabledLanes = new java.util.LinkedHashSet<>();
    private String laidOutConfig;
    private final com.kooo.evcam.zeekr.PreviewStall previewStall = new com.kooo.evcam.zeekr.PreviewStall();
    private TextView tvRecordingStats;
    private android.os.Handler recordingTimerHandler;

    private Runnable recordingTimerRunnable;
    private String[] shownFallback;
    private String[] toldFallback;
    private long recordingStartTime = 0;
    private int currentSegmentCount = 1;
    private long segmentStartTime = 0;
    private CameraKeeper.View renderedRecordView;
    private long segmentLengthMs = com.kooo.evcam.profile.RecordSpecs.segmentMs(com.kooo.evcam.profile.RecordSpecs.DEFAULT_SEGMENT_MINUTES);
    private boolean isRecordingStatsEnabled;
    private long lastStatsClickTime = 0;
    private static final long DOUBLE_CLICK_INTERVAL = 500;

    private NavDrawer drawer;
    private View recordingLayout;
    private View fragmentContainer;


    private final android.os.Handler preparingHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private String compositeInfoText = "";
    private final com.kooo.evcam.storage.StorageState.Listener storageListener = snapshot -> {
        refreshRecordAvailability();
        updateStatusLine();
    };


    private StorageCleanupManager storageCleanupManager;


    private boolean isRecording() {
        return keeper != null && keeper.isRecording();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        com.kooo.evcam.blackbox.BlackBox.attach(this, "Activity:MainActivity");
        com.kooo.evcam.blackbox.BlackBox.note("主界面 onCreate savedState=" + (savedInstanceState != null));
        UserExit.clear(this, "manual open");
        if (savedInstanceState == null
                && !getIntent().getBooleanExtra(com.kooo.evcam.recovery.Recovery.EXTRA_SILENT, false)
                && !getIntent().getBooleanExtra("restored_by_app", false)) {
            CameraKeeper.get(this).newTrip("manual open");
            com.kooo.evcam.screen.ScreenState.userActed("launch");
        }
        instance = this;
        AppLog.init(this);
        AppLog.i(TAG, "onCreate " + instanceTag() + " restored=" + (savedInstanceState != null)
                + " cameraManagerInHolder="
                + (com.kooo.evcam.camera.CameraManagerHolder.getInstance().getCameraManager() != null));

        appConfig = new AppConfig(this);

        keeper = CameraKeeper.get(this);
        keeper.addListener(recordingListener);
        for (String key : PreviewSlots.KEYS) {
            previewSlots.put(key, keeper.canvas(ChannelRules.Kind.PREVIEW, key, PREVIEW_CANVAS));
        }

        setupLayoutByCarModel();

        setupStatusBar();

        initViews();
        setupNavigationDrawer();

        checkFirstLaunch();

        if (!checkPermissions()) {
            requestPermissions();
        } else {
            requestMicrophoneIfWanted();
        }


        KeepAliveManager.startKeepAliveWork(this);
        AppLog.d(TAG, "定时保活任务已启动");
        
        storageCleanupManager = new StorageCleanupManager(this);
        storageCleanupManager.start();

        returnNotice = new com.kooo.evcam.ui.ReturnNotice(this::leaveAfterReturnNotice);
        boolean brought = takeReturnsExtra(getIntent()) && savedInstanceState == null;
        int owed = brought ? com.kooo.evcam.ui.ReturnNotice.SECONDS
                : savedInstanceState != null ? savedInstanceState.getInt(STATE_RETURN_NOTICE, 0) : 0;
        if (owed > 0) {
            showReturnNotice(owed);
        }

        OverlayCoordinator.restoreOnLaunch(this);
        
        com.kooo.evcam.screen.ScreenState.addListener(screenListener);
        com.kooo.evcam.camera.CameraManagerHolder.getInstance().addReplacedListener(pipelineReplaced);
        com.kooo.evcam.camera.CameraManagerHolder.getInstance().addLanesListener(lanesChanged);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        AppLog.d(TAG, "onNewIntent called");
        navigateIfAsked(intent);

        if (takeReturnsExtra(intent)) {
            showReturnNotice(com.kooo.evcam.ui.ReturnNotice.SECONDS);
        } else {
            returnNotice.stay("opened");
        }
    }

    private static boolean takeReturnsExtra(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(com.kooo.evcam.recovery.Recovery.EXTRA_RETURNS, false)) {
            return false;
        }
        intent.removeExtra(com.kooo.evcam.recovery.Recovery.EXTRA_RETURNS);
        return true;
    }

    private void showReturnNotice(int seconds) {
        View stage = recordingLayout.getVisibility() == View.VISIBLE
                ? findViewById(R.id.preview_stage) : fragmentContainer;
        if (!(stage instanceof android.view.ViewGroup)) {
            return;
        }
        returnNotice.show((android.view.ViewGroup) stage, seconds);
        if (hasWindowFocus()) {
            returnNotice.start();
        }
    }

    private boolean leaveAfterReturnNotice() {
        if (isFinishing() || isDestroyed()) {
            return false;
        }
        return moveTaskToBack(true);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (returnNotice != null && returnNotice.secondsLeft() > 0) {
            outState.putInt(STATE_RETURN_NOTICE, returnNotice.secondsLeft());
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && returnNotice != null) {
            returnNotice.start();
        }
        if (hasFocus) {
            maybeShowSpeedLimitNotice();
        }
    }
    
    private void setupLayoutByCarModel() {
        int layoutId;

        activeProfile = new ProfileStore(this).current();
        enabledLanes = com.kooo.evcam.profile.RecordSpecs.enabledCameraKeys(activeProfile);
        laidOutConfig = com.kooo.evcam.camera.CameraManagerHolder.configKeyOf(this, activeProfile);
        if (PreviewSlots.singleLayout(enabledLanes)) {
            layoutId = R.layout.activity_main_zeekr_7x;
            AppLog.d(TAG, "单路布局：环视合成流 + 四宫格拆分");
        } else {
            layoutId = R.layout.activity_main_zeekr_7x_multi;
            AppLog.d(TAG, "多路布局：启用了 " + enabledLanes);
        }

        setContentView(layoutId);
    }

    private void setupStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(ContextCompat.getColor(this, R.color.bg));

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                int nightModeFlags = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
                if (nightModeFlags == android.content.res.Configuration.UI_MODE_NIGHT_YES) {
                    getWindow().getDecorView().setSystemUiVisibility(0);
                } else {
                    getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    );
                }
            }
        }
    }

    private void initViews() {
        recordingLayout = findViewById(R.id.main);
        fragmentContainer = findViewById(R.id.fragment_container);

        if (getSupportFragmentManager().findFragmentById(R.id.fragment_container) != null) {
            recordingLayout.setVisibility(View.GONE);
            fragmentContainer.setVisibility(View.VISIBLE);
        } else {
            keeper.commitConfigForMainScreen(laidOutConfig);
        }

        textureFront = findViewById(R.id.texture_front);
        textureBack = findViewById(R.id.texture_back);
        textureLeft = findViewById(R.id.texture_left);
        attachPreviewStall();

        previewPanes = findViewById(R.id.preview_panes);
        if (previewPanes == null) {
            threeByTwo = false;
        }
        compositeContainer = findViewById(R.id.composite_container);
        if (compositeContainer != null) {
            tvCompositeInfo = recordingLayout.findViewById(R.id.tv_composite_info);
            setupCompositeControls();
            applyProfileCells();
        }
        
        btnStartRecord = findViewById(R.id.btn_start_record);
        btnMinimize = findViewById(R.id.btn_minimize);
        btnTakePhoto = findViewById(R.id.btn_take_photo);
        
        tvRecordingStats = findViewById(R.id.tv_recording_stats);
        initRecordingStatsDisplay();

        tvDebugOverlay = findViewById(R.id.tv_debug_overlay);
        initDebugOverlayTapDetection();
        
        updateCameraLabels();

        View btnMenu = findViewById(R.id.btn_menu);
        if (btnMenu != null) {
            btnMenu.setOnClickListener(v -> drawer.toggle());
        }
        
        View btnVideoPlayback = findViewById(R.id.btn_video_playback);
        if (btnVideoPlayback != null) {
            btnVideoPlayback.setOnClickListener(v -> showPlaybackInterface());
        }
        
        View btnPhotoPlayback = findViewById(R.id.btn_photo_playback);
        if (btnPhotoPlayback != null) {
            btnPhotoPlayback.setOnClickListener(v -> showPhotoPlaybackInterface());
        }
        
        View btnSettings = findViewById(R.id.btn_settings);
        if (btnSettings != null) {
            btnSettings.setOnClickListener(v -> showSettingsInterface());
        }
        
        bindRecordButtonUi();
        applyActionRailSide();
        updateStatusLine();

        btnStartRecord.setOnClickListener(v -> {
            if (!openStorageIfNoDrive()) {
                toggleRecording();
            }
        });

        if (btnMinimize != null) {
            btnMinimize.setOnClickListener(v -> {
                com.kooo.evcam.blackbox.BlackBox.note("用户点了最小化");
                moveTaskToBack(true);
            });
            btnMinimize.setOnLongClickListener(v -> {
                exitApp();
                return true;
            });
            androidx.core.view.ViewCompat.replaceAccessibilityAction(btnMinimize,
                    androidx.core.view.accessibility.AccessibilityNodeInfoCompat
                            .AccessibilityActionCompat.ACTION_LONG_CLICK,
                    getString(R.string.nav_exit), null);
        }

        btnTakePhoto.setOnClickListener(v -> {
            if (!openStorageIfNoDrive()) {
                takePicture();
            }
        });

        for (String key : PreviewSlots.KEYS) {
            AutoFitTextureView canvas = canvasFor(key);
            if (canvas != null) {
                canvas.setSurfaceTextureListener(buildSurfaceListener(key));
            }
        }
        showLanePanes(enabledLanes);
        reattachKeptCanvases();
        if (PreviewSlots.canStartCamera(textureReadyCount, enabledLanes)) {
            getWindow().getDecorView().post(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    startPreviewIfReady();
                }
            });
        }
    }

    private void navigateIfAsked(Intent intent) {
        int itemId = intent != null ? intent.getIntExtra(EXTRA_NAV_ITEM, 0) : 0;
        if (itemId == 0) {
            return;
        }
        intent.removeExtra(EXTRA_NAV_ITEM);
        getWindow().getDecorView().post(() -> {
            if (!isFinishing() && !isDestroyed()) {
                navigate(itemId);
            }
        });
    }

    public void openDrawer() {
        drawer.open();
    }

    private void claimPreviewIfReady() {
        if (cameraManager != null && PreviewSlots.canStartCamera(textureReadyCount, enabledLanes)) {
            keeper.need(CameraKeeper.Use.PREVIEW);
            if (!isInBackground) {
                keeper.mainScreenShown();
            }
        }
    }

    private void onPreviewCanvasReady(String cameraKey) {
        textureReadyCount++;
        AppLog.d(TAG, "TextureView " + cameraKey + " ready: " + textureReadyCount
                + "/" + enabledLanes.size());
        startPreviewIfReady();
    }

    private void startPreviewIfReady() {
        if (!PreviewSlots.canStartCamera(textureReadyCount, enabledLanes) || !checkPermissions()) {
            return;
        }
        if (cameraManager == null) {
            initCamera();
        } else {
            offerPreviews();
        }
        claimPreviewIfReady();
    }

    private void offerPreviews() {
        for (String key : PreviewSlots.KEYS) {
            AutoFitTextureView view = canvasFor(key);
            android.graphics.SurfaceTexture texture = view != null ? view.getSurfaceTexture() : null;
            if (texture != null) {
                previewSlots.get(key).offer(texture, view);
            }
        }
    }

    private static final CanvasSlot.Listener PREVIEW_CANVAS = new CanvasSlot.Listener() {
        @Override
        public void onBound(SingleCamera camera) {
        }

        @Override
        public void onRefused() {
        }

        @Override
        public void onRebuilt() {
        }
    };

    private void attachPreviewStall() {
        previewStall.detachAll();
        String hint = getString(R.string.preview_paused);
        float maxTextPx = getResources().getDimension(R.dimen.text_title);
        for (String key : PreviewSlots.KEYS) {
            previewStall.attach(key, canvasFor(key), hint, maxTextPx);
        }
        if (!isInBackground) {
            previewStall.start();
        }
    }

    private AutoFitTextureView canvasFor(String cameraKey) {
        if (!enabledLanes.contains(cameraKey)) {
            return null;
        }
        switch (cameraKey) {
            case "front":
                return textureFront;
            case "back":
                return textureBack;
            case "left":
                return textureLeft;
            default:
                return null;
        }
    }

    private void reattachKeptCanvases() {
        List<String> back = new ArrayList<>();
        for (String key : PreviewSlots.KEYS) {
            AutoFitTextureView view = canvasFor(key);
            if (view == null || view.isAvailable()) {
                continue;
            }
            CanvasSlot slot = previewSlots.get(key);
            android.graphics.SurfaceTexture kept = slot.takeKept();
            if (kept == null) {
                continue;
            }
            try {
                view.setSurfaceTexture(kept);
            } catch (RuntimeException e) {
                AppLog.w(TAG, "接回留着的预览画布失败 " + key + ": " + e);
                if (!slot.keep(kept)) {
                    kept.release();
                }
                continue;
            }
            slot.offer(kept, view);
            textureReadyCount++;
            back.add(MultiCameraManager.roleName(key));
        }
        if (back.isEmpty()) {
            return;
        }
        com.kooo.evcam.blackbox.BlackBox.note("主界面重建：接回留着的预览画布 " + String.join("、", back)
                + "（同一块画布，通道不动）");
    }

    private TextureView.SurfaceTextureListener buildSurfaceListener(String cameraKey) {
        return new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(@NonNull android.graphics.SurfaceTexture surface, int width, int height) {
                previewStall.canvasReplaced(cameraKey);
                onPreviewCanvasReady(cameraKey);
            }

            @Override
            public void onSurfaceTextureSizeChanged(@NonNull android.graphics.SurfaceTexture surface, int width, int height) {
                AppLog.d(TAG, "TextureView " + cameraKey + " size changed: " + width + "x" + height);
            }

            @Override
            public boolean onSurfaceTextureDestroyed(@NonNull android.graphics.SurfaceTexture surface) {
                textureReadyCount--;
                boolean kept = previewSlots.get(cameraKey).keep(surface);
                AppLog.d(TAG, "TextureView " + cameraKey + " destroyed, remaining: " + textureReadyCount
                        + (kept ? ", canvas kept by the pipeline" : ""));
                return !kept;
            }

            @Override
            public void onSurfaceTextureUpdated(@NonNull android.graphics.SurfaceTexture surface) {
                com.kooo.evcam.camera.PreviewFrameRates.onFrame(cameraKey);
                previewStall.noteFrame(cameraKey);
            }
        };
    }
    
    private void updateCameraLabels() {
        TextView labelFront = findViewById(R.id.label_front);
        TextView labelBack = findViewById(R.id.label_back);
        TextView labelLeft = findViewById(R.id.label_left);
        
        if (findViewById(R.id.cabin_column) == null) {
            return;
        }
        if (labelFront != null && enabledLanes.contains("front")) {
            updateCameraLabel(labelFront, appConfig.getCameraName(this, "front"));
        }
        if (labelBack != null && enabledLanes.contains("back")) {
            updateCameraLabel(labelBack, appConfig.getCameraName(this, "back"));
        }
        if (labelLeft != null && enabledLanes.contains("left")) {
            updateCameraLabel(labelLeft, appConfig.getCameraName(this, "left"));
        }
    }
    
    private void updateCameraLabel(TextView label, String name) {
        if (name == null || name.trim().isEmpty()) {
            label.setVisibility(View.GONE);
        } else {
            label.setText(name);
            label.setVisibility(View.VISIBLE);
        }
    }

        
    private void initRecordingStatsDisplay() {
        if (tvRecordingStats == null) {
            return;
        }
        
        applyRecordingStatsSetting();
        
        recordingTimerHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        
        tvRecordingStats.setClickable(true);
        tvRecordingStats.setFocusable(true);
        
        tvRecordingStats.setOnClickListener(v -> {
            long currentTime = System.currentTimeMillis();
            if (currentTime - lastStatsClickTime < DOUBLE_CLICK_INTERVAL) {
                toggleRecordingStatsDisplay();
                lastStatsClickTime = 0;
            } else {
                lastStatsClickTime = currentTime;
            }
            AppLog.d(TAG, "录制状态显示被点击, isRecording=" + isRecording() + ", enabled=" + isRecordingStatsEnabled);
        });
    }
    
    private void toggleRecordingStatsDisplay() {
        isRecordingStatsEnabled = !isRecordingStatsEnabled;
        appConfig.setRecordingStatsEnabled(isRecordingStatsEnabled);
        
        if (tvRecordingStats != null && isRecording()) {
            if (isRecordingStatsEnabled) {
                tvRecordingStats.setAlpha(1.0f);
                Toast.makeText(this, R.string.msg_stats_on, Toast.LENGTH_SHORT).show();
            } else {
                tvRecordingStats.setAlpha(0.0f);
                Toast.makeText(this, R.string.msg_stats_off, Toast.LENGTH_SHORT).show();
            }
        }
        
        AppLog.d(TAG, "录制状态显示切换: " + (isRecordingStatsEnabled ? "开启" : "关闭"));
    }

    private void applyRecordingStatsSetting() {
        isRecordingStatsEnabled = appConfig.isRecordingStatsEnabled();
        if (tvRecordingStats != null) {
            tvRecordingStats.setAlpha(isRecordingStatsEnabled ? 1.0f : 0.0f);
        }
    }
    
    private void startRecordingTimer() {
        startRecordingTimer(0, 1);
    }
    
    private void startRecordingTimer(long savedStartTime, int savedSegment) {
        if (savedStartTime > 0) {
            recordingStartTime = savedStartTime;
            currentSegmentCount = savedSegment;
            AppLog.d(TAG, "恢复录制计时器 - startTime=" + savedStartTime + ", segment=" + savedSegment);
        } else {
            recordingStartTime = System.currentTimeMillis();
            currentSegmentCount = 1;
        }
        
        segmentLengthMs = com.kooo.evcam.profile.RecordSpecs.segmentMs(
                com.kooo.evcam.profile.RecordSpecs.forCameraKey(this, com.kooo.evcam.profile.RecordSpecs.shownCameraKey(this)).segmentMinutes);
        segmentStartTime = recordingStartTime + (currentSegmentCount - 1) * segmentLengthMs;
        updateStatusLine();

        if (tvRecordingStats != null) {
            tvRecordingStats.setAlpha(isRecordingStatsEnabled ? 1.0f : 0.0f);
            updateRecordingStatsDisplay();
        }
        
        recordingTimerRunnable = new Runnable() {
            @Override
            public void run() {
                if (isRecording()) {
                    updateRecordingStatsDisplay();
                    noticeRecordingFallback();
                    recordingTimerHandler.postDelayed(this, 1000);
                }
            }
        };
        
        recordingTimerHandler.post(recordingTimerRunnable);
    }
    
    private void stopRecordingTimer() {
        if (recordingTimerHandler != null && recordingTimerRunnable != null) {
            recordingTimerHandler.removeCallbacks(recordingTimerRunnable);
        }
        recordingStartTime = 0;
        currentSegmentCount = 1;
        segmentStartTime = 0;
    }
    
    private void updateRecordingStatsDisplay() {
        updateSegmentProgress();
        long elapsedMs = System.currentTimeMillis() - recordingStartTime;
        if (recordButtonUi != null) {
            recordButtonUi.setRecordedTime(elapsedMs);
        }
        if (tvRecordingStats == null) {
            return;
        }
        
        long totalSeconds = elapsedMs / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        
        String elapsed = String.format(java.util.Locale.US, "%02d:%02d:%02d",
                minutes / 60, minutes % 60, seconds);
        tvRecordingStats.setText(getString(R.string.recording_chip, elapsed, currentSegmentCount));
    }
    
    public void onSegmentSwitch(int newSegmentIndex) {
        currentSegmentCount = newSegmentIndex + 1;
        segmentStartTime = System.currentTimeMillis();
        AppLog.d(TAG, "分段切换: 第 " + currentSegmentCount + " 段");
        
        runOnUiThread(() -> {
            updateRecordingStatsDisplay();
            if (recordButtonUi != null) {
                recordButtonUi.flashSegment();
            }
            updateStatusLine();
        });
    }
    
    private void updateSegmentProgress() {
        if (!isRecording() || segmentStartTime <= 0 || segmentLengthMs <= 0) {
            return;
        }
        long elapsed = System.currentTimeMillis() - segmentStartTime;
        if (recordButtonUi != null) {
            recordButtonUi.setSegmentProgress(elapsed, segmentLengthMs);
        }
    }

    private void refreshRecordAvailability() {
        if (recordButtonUi == null || keeper.view() != CameraKeeper.View.IDLE) {
            return;
        }
        com.kooo.evcam.storage.StorageState.Snapshot storage = com.kooo.evcam.storage.StorageState.current();
        recordButtonUi.setState(!storage.known || storage.available
                ? com.kooo.evcam.ui.RecordButtonUi.State.IDLE
                : com.kooo.evcam.ui.RecordButtonUi.State.UNAVAILABLE);
    }

    private void updateStatusLine() {
        shownFallback = StorageHelper.recordingFallback();
        com.kooo.evcam.ui.StatusLine.overlay(recordingLayout);
        com.kooo.evcam.ui.StatusLine.fill(recordingLayout);
        com.kooo.evcam.ui.StatusLine.link(recordingLayout, this::openSettingsRow);
    }

    private boolean noticeRecordingFallback() {
        String[] now = StorageHelper.recordingFallback();
        if (now != shownFallback) {
            updateStatusLine();
        }
        if (now == null) {
            toldFallback = null;
            return false;
        }
        if (java.util.Arrays.equals(now, toldFallback)) {
            return false;
        }
        toldFallback = now;
        Toast.makeText(this, com.kooo.evcam.ui.StatusLine.fallbackText(this, now), Toast.LENGTH_LONG).show();
        return true;
    }

    private void bindRecordButtonUi() {
        recordButtonUi = btnStartRecord != null ? new com.kooo.evcam.ui.RecordButtonUi(btnStartRecord) : null;
        if (recordButtonUi == null) {
            return;
        }
        recordButtonUi.setSegmentMinutes(
                com.kooo.evcam.profile.RecordSpecs.forCameraKey(this, com.kooo.evcam.profile.RecordSpecs.shownCameraKey(this)).segmentMinutes);
        renderRecordState();
    }


    private void setupNavigationDrawer() {
        drawer = NavDrawer.attach(this, R.id.nav_recording, this::navigate);
        navigateIfAsked(getIntent());
    }

    private void navigate(int itemId) {
        if (itemId == R.id.nav_exit) {
            exitApp();
        } else if (itemId == R.id.nav_recording) {
            showRecordingInterface();
            drawer.select(itemId);
        } else if (itemId == R.id.nav_settings) {
            showSettingsInterface();
            drawer.select(itemId);
        } else if (itemId == R.id.nav_playback) {
            showPlaybackInterface();
        } else if (itemId == R.id.nav_photo_playback) {
            showPhotoPlaybackInterface();
        } else if (itemId == R.id.nav_about) {
            startActivity(new Intent(this, com.kooo.evcam.zeekr.AboutActivity.class));
        }
    }

    private void checkFirstLaunch() {
        if (appConfig == null) {
            return;
        }
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        if (appConfig.needsSetup()) {
            main.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && appConfig.needsSetup() && !(getSupportFragmentManager()
                        .findFragmentById(R.id.fragment_container) instanceof com.kooo.evcam.setup.SetupFragment)) {
                    showSetup();
                }
            }, 300);
        }
    }

    private androidx.appcompat.app.AlertDialog speedLimitNotice;

    private void maybeShowSpeedLimitNotice() {
        if (appConfig == null || !com.kooo.evcam.ui.SpeedLimitNotice.due(this, appConfig)) {
            return;
        }
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (isFinishing() || isDestroyed() || !hasWindowFocus()
                    || (speedLimitNotice != null && speedLimitNotice.isShowing())
                    || (returnNotice != null && returnNotice.visiting())
                    || fragmentContainer == null || fragmentContainer.getVisibility() == View.VISIBLE
                    || !com.kooo.evcam.ui.SpeedLimitNotice.due(this, appConfig)) {
                return;
            }
            speedLimitNotice = com.kooo.evcam.ui.SpeedLimitNotice.show(this, () -> openSettingsRow(
                    "screen_floating", "pref_speed_limit_on_button", "pref_recording_floating"));
        }, SPEED_LIMIT_NOTICE_DELAY_MS);
    }

    private static final long SPEED_LIMIT_NOTICE_DELAY_MS = 800L;

    public void showSetup() {
        AppLog.d(TAG, "进入初始设置");
        showFragment(new com.kooo.evcam.setup.SetupFragment());
    }

    @Override
    public void onSetupFinished() {
        goToRecordingInterface();
    }

    @Override
    public void onSetupShowing(boolean showing) {
        if (drawer != null) {
            drawer.setLocked(showing);
        }
    }

    public void showRecordingInterface() {
        FragmentManager fragmentManager = getSupportFragmentManager();

        fragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);

        FragmentTransaction transaction = fragmentManager.beginTransaction();
        for (Fragment fragment : fragmentManager.getFragments()) {
            transaction.remove(fragment);
        }
        transaction.commit();

        applyActionRailSide();
        applyRecordingStatsSetting();
        updateStatusLine();
        recordingLayout.setVisibility(View.VISIBLE);
        settleFragmentContainer();
        fragmentContainer.setVisibility(View.GONE);
        reportMainScreenInFront();
        relayoutIfConfigChanged("settings");
    }

    private void showFragment(Fragment fragment) {
        recordingLayout.setVisibility(View.GONE);
        fragmentContainer.setVisibility(View.VISIBLE);
        reportMainScreenInFront();
        settleFragmentContainer();
        if (com.kooo.evcam.ui.MotionPolicy.decorative(this)) {
            fragmentContainer.setAlpha(0f);
            fragmentContainer.setScaleX(com.kooo.evcam.ui.Motion.ARRIVE_SCALE);
            fragmentContainer.setScaleY(com.kooo.evcam.ui.Motion.ARRIVE_SCALE);
            fragmentContainer.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(com.kooo.evcam.ui.Motion.SLOW)
                    .setInterpolator(com.kooo.evcam.ui.Motion.enter()).start();
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .setPrimaryNavigationFragment(fragment)
                .commit();
    }

    private void reportMainScreenInFront() {
        boolean inFront = !isInBackground && fragmentContainer != null
                && fragmentContainer.getVisibility() != View.VISIBLE;
        OverlayCoordinator.onMainScreenInFront(this, inFront);
    }

    private void settleFragmentContainer() {
        fragmentContainer.animate().cancel();
        fragmentContainer.setAlpha(1f);
        fragmentContainer.setScaleX(1f);
        fragmentContainer.setScaleY(1f);
    }

    private void applyActionRailSide() {
        View rail = findViewById(R.id.action_rail);
        if (rail == null || !(rail.getParent() instanceof android.widget.LinearLayout)
                || !(rail.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams)) {
            return;
        }
        android.widget.LinearLayout row = (android.widget.LinearLayout) rail.getParent();
        boolean left = "left".equals(appConfig.getActionRailSide());
        int target = left ? 0 : row.getChildCount() - 1;
        if (row.indexOfChild(rail) != target) {
            if (row.isLaidOut() && com.kooo.evcam.ui.MotionPolicy.decorative(this)) {
                android.transition.TransitionManager.beginDelayedTransition(row,
                        new android.transition.ChangeBounds().setDuration(com.kooo.evcam.ui.Motion.MEDIUM));
            }
            row.removeView(rail);
            row.addView(rail, left ? 0 : row.getChildCount());
        }
        android.widget.LinearLayout.LayoutParams params =
                (android.widget.LinearLayout.LayoutParams) rail.getLayoutParams();
        int gutter = getResources().getDimensionPixelSize(R.dimen.gutter);
        params.setMarginStart(left ? 0 : gutter);
        params.setMarginEnd(left ? gutter : 0);
        rail.setLayoutParams(params);
    }

    public void goToRecordingInterface() {
        drawer.closeIfOpen();
        showRecordingInterface();
        drawer.select(R.id.nav_recording);
        maybeShowSpeedLimitNotice();
    }

    private void showPlaybackInterface() {
        startActivity(new Intent(this, com.kooo.evcam.zeekr.TimelinePlayerActivity.class));
    }

    private void showPhotoPlaybackInterface() {
        startActivity(new Intent(this, com.kooo.evcam.playback.PhotoPlaybackActivity.class));
    }


    private void showSettingsInterface() {
        showFragment(new com.kooo.evcam.settings.SettingsShellFragment());
    }

    public void openSettingsRow(String section, String key, @androidx.annotation.Nullable String fallbackKey) {
        Fragment shown = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (shown instanceof com.kooo.evcam.settings.SettingsShellFragment
                && fragmentContainer.getVisibility() == View.VISIBLE) {
            ((com.kooo.evcam.settings.SettingsShellFragment) shown).showRow(section, key, fallbackKey);
            return;
        }
        showFragment(com.kooo.evcam.settings.SettingsShellFragment.at(section, key, fallbackKey));
        if (drawer != null) {
            drawer.select(R.id.nav_settings);
        }
    }

    private boolean openStorageIfNoDrive() {
        com.kooo.evcam.storage.StorageState.Snapshot storage = com.kooo.evcam.storage.StorageState.current();
        if (!storage.known || storage.available || keeper.view() != CameraKeeper.View.IDLE) {
            return false;
        }
        openSettingsRow("screen_storage", "pref_storage_location", null);
        return true;
    }


    private boolean checkPermissions() {
        for (String permission : getRequiredPermissions()) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                AppLog.d(TAG, "Missing permission: " + permission);
                return false;
            }
        }
        return true;
    }

    private void requestPermissions() {
        AppLog.d(TAG, "Requesting permissions...");
        ActivityCompat.requestPermissions(this, getRequiredPermissions(), REQUEST_PERMISSIONS);
    }

    private void requestMicrophoneIfWanted() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !appConfig.isFootageAudioEnabled()
                || ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MICROPHONE);
    }

    private void onMicrophoneResult() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("录制声音：录音权限已给");
            keeper.refreshForegroundService("microphone-granted");
            return;
        }
        appConfig.setFootageAudioEnabled(false);
        com.kooo.evcam.blackbox.BlackBox.noteImportant("录制声音：没给录音权限，关掉（开关变更: pref_footage_audio → 关）");
        Toast.makeText(this, R.string.msg_footage_audio_no_permission, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS) {
            if (checkPermissions()) {
                if (PreviewSlots.canStartCamera(textureReadyCount, enabledLanes)) {
                    initCamera();
                }
                requestMicrophoneIfWanted();
            } else {
                Toast.makeText(this, R.string.msg_need_camera_storage, Toast.LENGTH_SHORT).show();
                finish();
            }
        } else if (requestCode == REQUEST_MICROPHONE) {
            onMicrophoneResult();
        }
    }

    private void initCamera() {
        if (!PreviewSlots.canStartCamera(textureReadyCount, enabledLanes)) {
            AppLog.w(TAG, "画面还没全部就绪: " + textureReadyCount + "/" + enabledLanes.size());
            return;
        }

        if (cameraManager != null) {
            AppLog.d(TAG, "Camera already initialized, skipping");
            return;
        }

        com.kooo.evcam.camera.CameraManagerHolder holder = com.kooo.evcam.camera.CameraManagerHolder.getInstance();
        final MultiCameraManager pipeline = keeper.pipeline();
        cameraManager = pipeline;
        wireCameraCallbacks();
        imageAdjustManager = new ImageAdjustManager(this);
        holder.whenBuilt(pipeline, built -> onPipelineBuilt(pipeline, built));
    }

    private final Runnable pipelineReplaced = () -> {
        if (!isInBackground && !isFinishing() && !isDestroyed()) {
            reattachPipelineIfReplaced("replaced");
        }
    };

    private final Runnable lanesChanged = () -> {
        if (!isInBackground && !isFinishing() && !isDestroyed()) {
            relayoutIfConfigChanged("front-cabin");
        }
    };

    private boolean relayoutIfConfigChanged(String when) {
        if (laidOutConfig == null || recordingLayout == null || recordingLayout.getVisibility() != View.VISIBLE) {
            return false;
        }
        Profile stored = new ProfileStore(this).current();
        String effective = com.kooo.evcam.camera.CameraManagerHolder.getInstance().effectiveConfigKey();
        boolean storedSame = com.kooo.evcam.camera.CameraManagerHolder.configKeyOf(this, stored).equals(laidOutConfig);
        if (storedSame && (effective == null || effective.equals(laidOutConfig))) {
            return false;
        }
        java.util.Set<String> lanes = com.kooo.evcam.profile.RecordSpecs.enabledCameraKeys(stored);
        com.kooo.evcam.blackbox.BlackBox.noteImportant("主界面照存下的配置重新摆（" + when + "）："
                + (storedSame ? "摆的这一份还没生效"
                : lanes.equals(enabledLanes) ? "启用的几路没变 " + enabledLanes + "，别的配置变了"
                : "启用的几路 " + enabledLanes + " → " + lanes));
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            if (!isFinishing() && !isDestroyed()) {
                recreate();
            }
        });
        return true;
    }

    private void reattachPipelineIfReplaced(String when) {
        if (cameraManager == null || com.kooo.evcam.camera.CameraManagerHolder.getInstance().isCurrent(cameraManager)) {
            return;
        }
        AppLog.i(TAG, "相机管线换过了（" + when + "）：摘掉旧的回调，接上进程里现在那一份 " + instanceTag());
        cameraManager.detachUiCallbacks(this);
        cameraManager = null;
        startPreviewIfReady();
    }

    private void onPipelineBuilt(MultiCameraManager pipeline, com.kooo.evcam.camera.CameraManagerHolder.Built built) {
        if (pipeline != cameraManager || isFinishing() || isDestroyed()) {
            return;
        }
        showBuilt(built);
        showBuiltCabins(pipeline);
        offerPreviews();
        pipeline.firePreviewSizeCallbacks();
        registerCamerasToImageAdjustManager();
        AppLog.d(TAG, "Camera initialized with " + pipeline.getCameraCount() + " cameras (canvases "
                + enabledLanes + ")");
        syncRecordingStateFromManager();
        keeper.mainScreenOpened();
    }

    private void showBuilt(com.kooo.evcam.camera.CameraManagerHolder.Built built) {
        if (built.failed || built.plan == null) {
            Toast.makeText(this, R.string.msg_camera_access_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        com.kooo.evcam.zeekr.ZeekrMultiPlan plan = built.plan;
        if (plan.compositeIsReal && built.compositeSize != null && compositeContainer != null) {
            compositeContainer.setSourceSize(built.compositeUse != null ? built.compositeUse : built.compositeSize);
        }
        if (!PreviewSlots.singleLayout(enabledLanes)) {
            if (plan.assignedCount() == 0) {
                AppLog.w(TAG, "没有任何可用相机，三路模式无法显示");
                Toast.makeText(this, R.string.msg_no_camera_available, Toast.LENGTH_LONG).show();
            }
            updateCompositeInfoOverlay(describeMultiSlots(plan));
            return;
        }
        if (!plan.compositeIsReal) {
            Toast.makeText(this, R.string.zeekr_composite_not_found, Toast.LENGTH_LONG).show();
        }
        compositeProbeInfo = built.diagnostics;
        compositeProbeSize = built.compositeSize;
        updateCompositeInfoOverlay(compositeSummary(plan.compositeId, built.compositeSize));
    }

    private Profile activeProfile;

    private void applyProfileCells() {
        if (compositeContainer == null) {
            return;
        }
        if (activeProfile == null) {
            activeProfile = new ProfileStore(this).current();
        }
        CameraProfile composite = activeProfile.camera(CameraProfile.ROLE_COMPOSITE);
        if (composite == null || composite.lanes.isEmpty()) {
            compositeContainer.setCells(null);
            return;
        }
        com.kooo.evcam.zeekr.FourLaneContainer.Cell[] cells =
                new com.kooo.evcam.zeekr.FourLaneContainer.Cell[composite.lanes.size()];
        for (int i = 0; i < cells.length; i++) {
            com.kooo.evcam.profile.LaneLayout lane = composite.lanes.get(i);
            com.kooo.evcam.zeekr.FourLaneContainer.Cell cell =
                    new com.kooo.evcam.zeekr.FourLaneContainer.Cell();
            cell.laneIndex = lane.laneIndex;
            cell.x = lane.x;
            cell.y = lane.y;
            cell.width = lane.width;
            cell.height = lane.height;
            cell.rotation = lane.rotation;
            cell.mirrored = lane.mirrored;
            cell.cropTop = lane.cropTop;
            cell.cropBottom = lane.cropBottom;
            cell.cropLeft = lane.cropLeft;
            cell.cropRight = lane.cropRight;
            cell.scaleX = lane.scaleX;
            cell.scaleY = lane.scaleY;
            cell.translateX = lane.translateX;
            cell.translateY = lane.translateY;
            cell.fit = scaleModeOf(lane.fit);
            cell.fitCorrected = scaleModeOf(lane.fitCorrected);
            if (threeByTwo) {
                com.kooo.evcam.ui.PreviewStageLayout.placeThreeByTwo(cell);
            }
            cells[i] = cell;
        }
        compositeContainer.setCells(cells);
        positionLaneLabels(cells);
        AppLog.i(TAG, "四宫格摆位按配置生效，共 " + cells.length + " 格");
    }


    private void showLanePanes(java.util.Set<String> shown) {
        boolean surround = shown.contains("front");
        boolean cabinFront = shown.contains("back");
        showPane(R.id.composite_wrapper, surround);
        showPane(R.id.pane_cabin_front, cabinFront);
        showPane(R.id.pane_cabin_rear, shown.contains("left"));
        int gutter = getResources().getDimensionPixelSize(R.dimen.gutter);
        View rear = findViewById(R.id.pane_cabin_rear);
        if (rear != null && rear.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
            android.view.ViewGroup.MarginLayoutParams params =
                    (android.view.ViewGroup.MarginLayoutParams) rear.getLayoutParams();
            params.topMargin = cabinFront ? gutter : 0;
            rear.setLayoutParams(params);
        }
        applyStageArrangement();
    }

    private void applyStageArrangement() {
        if (expandedPreview != null) {
            return;
        }
        boolean wide = previewPanes != null && previewPanes.arrangement()
                == com.kooo.evcam.ui.PreviewStageLayout.Arrangement.THREE_BY_TWO;
        boolean changed = wide != threeByTwo;
        threeByTwo = wide;
        if (changed) {
            AppLog.i(TAG, "画面区摆法：" + (wide ? "三列两行（环视 + 一路座舱）" : "不是三列两行了"));
            applyProfileCells();
            updateCompositeLabels();
        }
        if (wide || changed) {
            for (String key : new String[]{"back", "left"}) {
                if (enabledLanes.contains(key)) {
                    setCabinFill(key, wide);
                }
            }
        }
    }

    private void showBuiltCabins(MultiCameraManager pipeline) {
        if (expandedPreview != null) {
            cabinPanesAfterCollapse = pipeline;
            return;
        }
        cabinPanesAfterCollapse = null;
        showBuiltCabin(pipeline, "back", R.id.pane_cabin_front);
        showBuiltCabin(pipeline, "left", R.id.pane_cabin_rear);
        applyStageArrangement();
    }

    private void showBuiltCabin(MultiCameraManager pipeline, String key, int paneId) {
        if (enabledLanes.contains(key)) {
            showPane(paneId, pipeline.getCamera(key) != null);
        }
    }

    private void showPane(int id, boolean show) {
        View pane = findViewById(id);
        if (pane != null) {
            pane.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    private static com.kooo.evcam.zeekr.FourLaneContainer.ScaleMode scaleModeOf(String fit) {
        if (com.kooo.evcam.profile.LaneLayout.FILL.equals(fit)) {
            return com.kooo.evcam.zeekr.FourLaneContainer.ScaleMode.FILL;
        }
        return com.kooo.evcam.zeekr.FourLaneContainer.ScaleMode.FIT;
    }

    private void positionLaneLabels(com.kooo.evcam.zeekr.FourLaneContainer.Cell[] cells) {
        TextView[] labels = {
                findViewById(R.id.label_front),
                findViewById(R.id.label_back),
                findViewById(R.id.label_left),
                findViewById(R.id.label_right),
        };
        compositeContainer.post(() -> {
            int width = compositeContainer.getWidth();
            int height = compositeContainer.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            int inset = (int) (8 * getResources().getDisplayMetrics().density);
            boolean paneLabel = findViewById(R.id.cabin_column) != null;
            int menuRight = 0;
            int menuBottom = 0;
            View menu = findViewById(R.id.btn_menu);
            if (menu != null && menu.getVisibility() == View.VISIBLE) {
                int[] menuAt = new int[2];
                int[] containerAt = new int[2];
                menu.getLocationOnScreen(menuAt);
                compositeContainer.getLocationOnScreen(containerAt);
                menuRight = menuAt[0] - containerAt[0] + menu.getWidth();
                menuBottom = menuAt[1] - containerAt[1] + menu.getHeight();
            }
            for (com.kooo.evcam.zeekr.FourLaneContainer.Cell cell : cells) {
                if (cell == null || cell.laneIndex < 0 || cell.laneIndex >= labels.length) {
                    continue;
                }
                TextView label = labels[cell.laneIndex];
                if (label == null || label.getParent() != compositeContainer.getParent()
                        || !(label.getLayoutParams()
                        instanceof android.widget.FrameLayout.LayoutParams)) {
                    continue;
                }
                if (paneLabel && cell.laneIndex == 0) {
                    continue;
                }
                int start = (int) (cell.x * width) + inset;
                int top = (int) (cell.y * height) + inset;
                if (top < menuBottom && start < menuRight + inset) {
                    start = menuRight + inset;
                }
                android.widget.FrameLayout.LayoutParams params =
                        (android.widget.FrameLayout.LayoutParams) label.getLayoutParams();
                params.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
                params.setMarginStart(start);
                params.topMargin = top;
                params.setMarginEnd(0);
                params.bottomMargin = 0;
                label.setLayoutParams(params);
            }
        });
    }

    private void wireCameraCallbacks() {
        cameraManager.claimUiCallbacks(this);
        cameraManager.setStatusCallback((cameraId, status) -> {
            AppLog.d(TAG, "摄像头 " + cameraId + ": " + status);

            if (MultiCameraManager.STATUS_PREVIEW_STARTED.equals(status)) {
                refreshCompositeSizeOverlay();
            }
        });

        cameraManager.setSegmentSwitchCallback(newSegmentIndex -> {
            onSegmentSwitch(newSegmentIndex);
        });

        cameraManager.setCorruptedFilesCallback(deletedFiles -> {
            showCorruptedFilesDeletedDialog(deletedFiles);
        });

        cameraManager.setFirstDataWrittenCallback(() -> {
            AppLog.d(TAG, "收到首次数据写入回调，录制已真正开始");
            runOnUiThread(() -> {
                if (isRecording()) {
                    startRecordingTimer();
                    AppLog.d(TAG, "录制计时器已启动（首次写入后）");
                }
                renderRecordState();
            });
        });

        cameraManager.setPreviewSizeCallback((cameraKey, cameraId, previewSize) -> {
            AppLog.d(TAG, "摄像头 " + cameraId + " 预览尺寸: " + previewSize.getWidth() + "x" + previewSize.getHeight());
            runOnUiThread(() -> {
                final AutoFitTextureView textureView = canvasFor(cameraKey);
                if (textureView != null) {
                    applyPreviewSizeTransform(cameraKey, textureView, previewSize);
                }
            });
        });
    }

    private void refreshCompositeSizeOverlay() {
        if (cameraManager == null || compositeProbeInfo == null) {
            return;
        }
        com.kooo.evcam.camera.SingleCamera cam = cameraManager.getCamera("front");
        if (cam == null || cam.getPreviewSize() == null) {
            return;
        }
        android.util.Size actual = cam.getPreviewSize();
        String summary = compositeSummary(cam.getCameraId(), actual);
        if (compositeProbeSize != null && !actual.equals(compositeProbeSize)) {
            summary += " · " + getString(R.string.composite_probed,
                    compositeProbeSize.getWidth(), compositeProbeSize.getHeight());
        }
        final String line = summary;
        runOnUiThread(() -> {
            updateCompositeInfoOverlay(line);
            if (compositeContainer != null) {
                compositeContainer.setSourceSize(actual);
            }
        });
    }

    private String describeMultiSlots(com.kooo.evcam.zeekr.ZeekrMultiPlan plan) {
        return getString(R.string.slot_surround) + " " + plan.compositeId
                + " (" + getString(plan.compositeIsReal
                        ? R.string.composite_kind_real : R.string.composite_kind_plain) + ")"
                + " · " + getString(R.string.slot_cabin_front) + " " + plan.cabin1Id
                + " · " + getString(R.string.slot_cabin_rear) + " " + plan.cabin2Id;
    }

    private String compositeSummary(String cameraId, android.util.Size size) {
        if (size == null) {
            return "";
        }
        boolean split = com.kooo.evcam.zeekr.CompositeStreamGeometry.looksLikeComposite(
                cameraId, size.getWidth(), size.getHeight());
        return getString(R.string.composite_summary, size.getWidth(), size.getHeight(),
                getString(split ? R.string.composite_split : R.string.composite_whole));
    }


    private com.kooo.evcam.profile.LaneLayout laneFor(String cameraKey) {
        String role = com.kooo.evcam.profile.ProfileSizes.roleForCameraKey(cameraKey);
        if (role == null) {
            return null;
        }
        if (activeProfile == null) {
            activeProfile = new ProfileStore(this).current();
        }
        CameraProfile camera = activeProfile.camera(role);
        if (camera == null || !camera.enabled || camera.lanes.isEmpty()) {
            return null;
        }
        return camera.lanes.get(0);
    }

    private void applyPreviewSizeTransform(String cameraKey, AutoFitTextureView textureView, android.util.Size previewSize) {
        String carModel = appConfig.getCarModel();

        if (compositeContainer != null && textureView == textureFront) {
            compositeContainer.setSourceSize(previewSize);
            AppLog.d(TAG, "合成流预览尺寸: " + previewSize
                    + " -> " + compositeContainer.describePlan());
            updateCompositeInfoOverlay(compositeSummary(
                    com.kooo.evcam.zeekr.StreamLayoutTable.compositeCameraId(), previewSize));
            return;
        }

        com.kooo.evcam.profile.LaneLayout ownLane = laneFor(cameraKey);
        if (ownLane != null) {
            boolean fill = cameraKey.equals(expandedCameraKey) || threeByTwo
                    || com.kooo.evcam.profile.LaneLayout.FILL.equals(
                    com.kooo.evcam.profile.LaneLayout.normaliseFit(ownLane.fit));
            if (fill) {
                textureView.setAspectRatio(0, 0);
            } else {
                textureView.setAspectRatioWithRotation(
                        previewSize.getWidth(), previewSize.getHeight(),
                        com.kooo.evcam.camera.LaneOrientation.normalise(ownLane.rotation));
            }
            textureView.setFillContainer(false);
            AppLog.d(TAG, "设置 " + cameraKey + (fill ? " 铺满整格" : " 宽高比 "
                    + previewSize.getWidth() + ":" + previewSize.getHeight())
                    + "，摆位交给配置（SingleCamera）");
            return;
        }

        boolean needRotation = "left".equals(cameraKey) || "right".equals(cameraKey);
        if (needRotation) {
            textureView.setAspectRatio(previewSize.getHeight(), previewSize.getWidth());
            AppLog.d(TAG, "设置 " + cameraKey + " 宽高比(E5旋转后): " + previewSize.getHeight() + ":" + previewSize.getWidth());
            int rotation = "left".equals(cameraKey) ? 270 : 90;
            applyRotationTransform(textureView, previewSize, rotation, cameraKey);
        } else {
            textureView.setAspectRatio(previewSize.getWidth(), previewSize.getHeight());
            textureView.setFillContainer(false);
            AppLog.d(TAG, "设置 " + cameraKey + " 宽高比: " + previewSize.getWidth() + ":" + previewSize.getHeight() + ", 适应模式");
            textureView.setTransform(new android.graphics.Matrix());
        }
    }

    private void applyRotationTransform(AutoFitTextureView textureView, android.util.Size previewSize,
                                        int rotation, String cameraKey) {
        textureView.post(() -> {
            int viewWidth = textureView.getWidth();
            int viewHeight = textureView.getHeight();

            if (viewWidth == 0 || viewHeight == 0) {
                AppLog.d(TAG, cameraKey + " TextureView 尺寸为0，延迟应用旋转");
                textureView.postDelayed(() -> applyRotationTransform(textureView, previewSize, rotation, cameraKey), 100);
                return;
            }

            android.graphics.Matrix matrix = new android.graphics.Matrix();
            android.graphics.RectF viewRect = new android.graphics.RectF(0, 0, viewWidth, viewHeight);
            
            android.graphics.RectF bufferRect = new android.graphics.RectF(0, 0, previewSize.getWidth(), previewSize.getHeight());

            float centerX = viewRect.centerX();
            float centerY = viewRect.centerY();

            if (rotation == 90 || rotation == 270) {
                bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY());
                
                matrix.setRectToRect(viewRect, bufferRect, android.graphics.Matrix.ScaleToFit.FILL);
                
                float scale = Math.max(
                        (float) viewHeight / previewSize.getWidth(),
                        (float) viewWidth / previewSize.getHeight());
                
                matrix.postScale(scale, scale, centerX, centerY);
                
                matrix.postRotate(rotation, centerX, centerY);
            } else if (android.view.Surface.ROTATION_180 == rotation) {
                matrix.postRotate(180, centerX, centerY);
            }

            textureView.setTransform(matrix);
            AppLog.d(TAG, cameraKey + " 应用修正旋转: " + rotation + "度");
        });
    }


    private void initDebugOverlayTapDetection() {
        if (recordingLayout == null) return;
        recordingLayout.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                long now = System.currentTimeMillis();
                if (now - debugLastTapTime > DEBUG_TAP_INTERVAL_MS) {
                    debugTapCount = 0;
                }
                debugTapCount++;
                debugLastTapTime = now;
                if (debugTapCount >= DEBUG_TAP_COUNT) {
                    debugTapCount = 0;
                    toggleDebugOverlay();
                }
            }
            return false;
        });
    }

    private void toggleDebugOverlay() {
        if (tvDebugOverlay == null) {
            AppLog.w(TAG, "当前布局不含 tv_debug_overlay，跳过调试信息切换");
            return;
        }
        debugOverlayVisible = !debugOverlayVisible;
        if (debugOverlayVisible) {
            tvDebugOverlay.setVisibility(View.VISIBLE);
            startDebugUpdates();
            android.widget.Toast.makeText(this, R.string.debug_on, android.widget.Toast.LENGTH_SHORT).show();
        } else {
            tvDebugOverlay.setVisibility(View.GONE);
            stopDebugUpdates();
            android.widget.Toast.makeText(this, R.string.debug_off, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void startDebugUpdates() {
        stopDebugUpdates();
        debugUpdateRunnable = new Runnable() {
            @Override
            public void run() {
                if (!debugOverlayVisible) return;
                updateDebugInfo();
                debugUpdateHandler.postDelayed(this, 1000);
            }
        };
        debugUpdateHandler.post(debugUpdateRunnable);
    }

    private void stopDebugUpdates() {
        if (debugUpdateRunnable != null) {
            debugUpdateHandler.removeCallbacks(debugUpdateRunnable);
            debugUpdateRunnable = null;
        }
    }

    private void updateDebugInfo() {
        if (tvDebugOverlay == null) return;

        StringBuilder sb = new StringBuilder();
        sb.append("── Debug ──\n");

        if (cameraManager != null) {
            sb.append(cameraManager.getDebugStats());
        } else {
            sb.append("Camera: not initialized");
        }

        sb.append("\n\n");
        sb.append(getString(R.string.debug_recording,
                getString(isRecording() ? R.string.debug_rec : R.string.debug_stopped)));
        if (isRecording() && cameraManager != null) {
            sb.append("  ").append(getString(R.string.debug_mode,
                    cameraManager.isCodecRecordingMode() ? "MediaCodec" : "MediaRecorder",
                    appConfig.getRecordingMode()));
        }

        Runtime rt = Runtime.getRuntime();
        long usedMB = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long totalMB = rt.maxMemory() / (1024 * 1024);
        sb.append("\n").append(getString(R.string.debug_memory, usedMB, totalMB));

        sb.append("\n").append(getString(R.string.debug_model,
                appConfig.getCarModel(), enabledLanes.size()));

        try {
            String versionName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            sb.append("\n").append(getString(R.string.debug_version, versionName));
        } catch (Exception ignored) {}

        tvDebugOverlay.setText(sb.toString());
    }

    public static boolean toggleRecordingIfOpen() {
        MainActivity activity = instance;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        AppLog.d(TAG, "录制切换（悬浮按钮 / 灵动贴，主界面在前）");
        activity.runOnUiThread(activity::toggleRecording);
        return true;
    }
    
    
    private void confirmInternalStorageThen(Runnable onProceed) {
        if (!StorageHelper.willRecordToInternal(this)) {
            onProceed.run();
            return;
        }
        if (!StorageHelper.isInternalStorageAllowed()) {
            com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                    .setTitle(R.string.dlg_no_external_title)
                    .setMessage(R.string.dlg_no_external_msg)
                    .setPositiveButton(R.string.action_got_it, null));
            return;
        }
        boolean chosen = !new AppConfig(this).isUsingExternalSdCard();
        String why = getString(chosen
                ? R.string.dlg_internal_reason_chosen
                : R.string.dlg_internal_reason_fallback);
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.dlg_will_use_internal_title)
                .setMessage(getString(R.string.dlg_internal_warn, why))
                .setPositiveButton(R.string.action_record_anyway, (dialog, which) -> onProceed.run())
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void toggleRecording() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastRecordButtonClickTime < RECORD_BUTTON_CLICK_INTERVAL) {
            AppLog.d(TAG, "录制按钮点击过快，忽略（间隔: " + (currentTime - lastRecordButtonClickTime) + "ms）");
            return;
        }
        lastRecordButtonClickTime = currentTime;
        
        if (isRecording()) {
            keeper.stopByUser(CameraKeeper.Why.USER);
        } else {
            confirmInternalStorageThen(() -> keeper.startByUser(CameraKeeper.Why.USER));
        }
    }

    private final CameraKeeper.Listener recordingListener =
            new CameraKeeper.Listener() {
        @Override
        public void onRecordingStarted() {
            lastRefusalShown = null;
            renderRecordState();
        }

        @Override
        public void onStartSettled(java.util.Collection<String> liveKeys, java.util.Collection<String> planned) {
            if (noticeRecordingFallback()) {
                return;
            }
            if (liveKeys.isEmpty()) {
                Toast.makeText(MainActivity.this,
                        R.string.msg_recording_waiting_cameras, Toast.LENGTH_LONG).show();
            } else {
                int count = liveKeys.size();
                Toast.makeText(MainActivity.this,
                        count == planned.size()
                                ? getString(R.string.msg_recording_started_all)
                                : getString(R.string.msg_recording_started_n, count),
                        Toast.LENGTH_SHORT).show();
            }
        }

        @Override
        public void onRecordingViewChanged() {
            renderRecordState();
        }

        @Override
        public void onRecordingStopped(ChannelRules.RecordStop reason, long lastedMs, boolean willResume) {
            lastRefusalShown = null;
            stopRecordingTimer();
            renderRecordState();
            updateStatusLine();

            String text;
            int length = Toast.LENGTH_LONG;
            switch (reason) {
                case USER:
                    text = getString(R.string.msg_recording_stopped);
                    length = Toast.LENGTH_SHORT;
                    break;
                case STORAGE_FULL:
                    text = getString(R.string.msg_storage_full_stopped);
                    break;
                case STORAGE_CANNOT_FREE:
                    text = getString(R.string.msg_storage_cannot_free);
                    break;
                case STORAGE_LOCKED:
                    text = getString(R.string.msg_storage_locked_stopped);
                    break;
                case SCREEN_OFF:
                    return;
                case NO_DATA:
                case START_FAILED:
                    text = getString(willResume
                            ? R.string.msg_record_start_retrying : R.string.msg_record_start_gave_up);
                    break;
                default: {
                    String why = getString(reason == ChannelRules.RecordStop.WRITE_STALLED
                            ? R.string.rec_reason_write_stalled : R.string.rec_reason_unknown);
                    text = getString(willResume
                            ? R.string.msg_recording_interrupted_resuming
                            : R.string.msg_recording_interrupted, why);
                    break;
                }
            }
            Toast.makeText(MainActivity.this, text, length).show();
        }

        @Override
        public void onRecordingRefused(String reason) {
            if (reason != null && reason.equals(lastRefusalShown)) {
                return;
            }
            lastRefusalShown = reason;
            Toast.makeText(MainActivity.this, reason, Toast.LENGTH_LONG).show();
        }

        @Override
        public void onWriteSlow() {
            Toast.makeText(MainActivity.this, R.string.msg_storage_too_slow, Toast.LENGTH_LONG).show();
        }
    };

    public void exitApp() {
        AppLog.d(TAG, "用户请求退出应用，停止所有服务...");
        CameraKeeper.Exit exit = keeper.beginExit();
        appConfig.setUiLeftForScreenOff(false);
        OverlayCoordinator.onActivityDestroyed(this);
        AppLog.saveToPersistentLog(this);
        finishAffinity();
        exit.uiDone();
    }

    private void renderRecordState() {
        CameraKeeper.View view = keeper.view();
        long liveSince = keeper.liveSinceElapsedMs();
        if (renderedRecordView == CameraKeeper.View.WAITING && view == CameraKeeper.View.RECORDING
                && segmentStartTime > 0 && liveSince > 0) {
            segmentStartTime = System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - liveSince);
            updateSegmentProgress();
        }
        renderedRecordView = view;
        com.kooo.evcam.ui.MotionPolicy.setRecording(view != CameraKeeper.View.IDLE);
        if (recordButtonUi != null) {
            switch (view) {
                case PREPARING:
                    recordButtonUi.setState(com.kooo.evcam.ui.RecordButtonUi.State.PREPARING);
                    break;
                case RECORDING:
                    recordButtonUi.setState(com.kooo.evcam.ui.RecordButtonUi.State.RECORDING);
                    break;
                case WAITING:
                    recordButtonUi.setState(com.kooo.evcam.ui.RecordButtonUi.State.WAITING);
                    break;
                default:
                    refreshRecordAvailability();
                    break;
            }
        }
        if (tvRecordingStats != null) {
            tvRecordingStats.setVisibility(view == CameraKeeper.View.RECORDING && recordingStartTime > 0
                    ? View.VISIBLE : View.GONE);
        }
        renderCompositeInfoCell();
    }

    private void syncRecordingStateFromManager() {
        if (cameraManager != null && keeper.isRecording()) {
            if (cameraManager.hasWrittenFirstData()) {
                startRecordingTimer(cameraManager.getFirstDataWrittenAtMs(),
                        cameraManager.getCurrentSegmentIndex() + 1);
            }
            AppLog.i(TAG, "接上了还在进行的录制 " + instanceTag() + " view=" + keeper.view()
                    + " firstData=" + cameraManager.hasWrittenFirstData()
                    + " segment=" + (cameraManager.getCurrentSegmentIndex() + 1));
        }
        renderRecordState();
    }

    private void takePicture() {
        keeper.takePhoto(new com.kooo.evcam.ui.PhotoFeedback(this));
    }



    @Override
    protected void onPause() {
        super.onPause();
        isInBackground = true;
        returnNotice.paused(isChangingConfigurations());
        android.os.PowerManager power = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
        pausedByScreenOff = !isFinishing() && !isChangingConfigurations() && power != null && !power.isInteractive();
        keeper.mainScreenForeground(false);
        if (!isChangingConfigurations()) {
            reportMainScreenInFront();
        }
        previewStall.stop();
        AppLog.d(TAG, "onPause called, isRecording=" + isRecording());

        if (isChangingConfigurations()) {
            AppLog.d(TAG, "onPause during a configuration change: PREVIEW stays claimed for the new instance");
            return;
        }
        keeper.release(CameraKeeper.Use.PREVIEW);
    }

    @Override
    protected void onStart() {
        super.onStart();
        com.kooo.evcam.storage.StorageState.addListener(this, storageListener);
        AppLog.i(TAG, "onStart " + instanceTag() + " surround: " + describeComposite());
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        AppLog.i(TAG, "onRestart " + instanceTag());
    }

    private String instanceTag() {
        return "MainActivity@" + Integer.toHexString(System.identityHashCode(this));
    }

    private String describeComposite() {
        return compositeContainer == null ? "no surround container in this layout"
                : compositeContainer.describeState();
    }

    @Override
    protected void onStop() {
        super.onStop();
        returnNotice.paused(isChangingConfigurations());
        com.kooo.evcam.storage.StorageState.removeListener(storageListener);
        com.kooo.evcam.blackbox.BlackBox.note("主界面 onStop finishing=" + isFinishing()
                + " changingConfigurations=" + isChangingConfigurations()
                + " recording=" + isRecording());
        AppLog.d(TAG, "onStop called, isRecording=" + isRecording());
        AppLog.i(TAG, "onStop " + instanceTag() + " surround: " + describeComposite());
        
        if (isRecording() && isFinishing()) {
            AppLog.i(TAG, "主界面关闭，录制继续在后台进行 " + instanceTag());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean wasInBackground = isInBackground;
        isInBackground = false;
        pausedByScreenOff = false;
        returnNotice.resumed();
        keeper.mainScreenForeground(true);
        reportMainScreenInFront();
        previewStall.start();
        AppLog.i(TAG, "onResume " + instanceTag() + " surround: " + describeComposite());
        
        AppLog.d(TAG, "onResume called, wasInBackground=" + wasInBackground + ", isRecording=" + isRecording());
        
        com.kooo.evcam.screen.ScreenState.refresh();

        appConfig.setUiLeftForScreenOff(false);

        reattachPipelineIfReplaced("resume");
        if (relayoutIfConfigChanged("resume")) {
            return;
        }

        claimPreviewIfReady();

        keeper.refreshForegroundService("main-resume");

        renderRecordState();
        updateStatusLine();
        com.kooo.evcam.storage.StorageState.refresh(this, "resume");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        com.kooo.evcam.blackbox.BlackBox.noteImportant("主界面 onDestroy finishing=" + isFinishing()
                + " changingConfigurations=" + isChangingConfigurations());
        AppLog.i(TAG, "onDestroy " + instanceTag() + " finishing=" + isFinishing()
                + " changingConfigurations=" + isChangingConfigurations());
        previewStall.detachAll();
        if (returnNotice != null) {
            returnNotice.drop();
        }
        if (speedLimitNotice != null && speedLimitNotice.isShowing()) {
            speedLimitNotice.dismiss();
        }

        if (cameraManager != null && !cameraManager.isReleased()) {
            com.kooo.evcam.blackbox.BlackBox.note("主界面销毁：预览画布交给管线，管线留给应用");
        }
        AppLog.i(TAG, "onDestroy " + instanceTag() + " recording=" + keeper.isRecording()
                + " changingConfigurations=" + isChangingConfigurations() + " needs=" + keeper.describeNeeds());

        stopDebugUpdates();

        if (instance == this) {
            instance = null;
        }
        
        AppLog.saveToPersistentLog(this);

        preparingHandler.removeCallbacksAndMessages(null);

        keeper.removeListener(recordingListener);
        for (CanvasSlot slot : previewSlots.values()) {
            slot.close();
        }

        com.kooo.evcam.screen.ScreenState.removeListener(screenListener);
        com.kooo.evcam.camera.CameraManagerHolder.getInstance().removeReplacedListener(pipelineReplaced);
        com.kooo.evcam.camera.CameraManagerHolder.getInstance().removeLanesListener(lanesChanged);

        keeper.mainScreenGone(isChangingConfigurations());

        if (storageCleanupManager != null) {
            storageCleanupManager.stop();
        }

        if (cameraManager != null) {
            cameraManager.detachUiCallbacks(this);
        }
    }
    
    private void showCorruptedFilesDeletedDialog(List<String> deletedFiles) {
        if (deletedFiles == null || deletedFiles.isEmpty()) {
            return;
        }

        AppLog.w(TAG, "Recording error, deleted " + deletedFiles.size() + " corrupted files: " + deletedFiles);

        if (keeper.lastStopReason() == ChannelRules.RecordStop.NO_DATA
                || keeper.lastStopReason() == ChannelRules.RecordStop.START_FAILED) {
            AppLog.d(TAG, "准备中超时、开录失败的清理，不弹录制异常");
            return;
        }

        long currentTime = System.currentTimeMillis();
        if (currentTime - lastRecordingErrorToastTime < RECORDING_ERROR_TOAST_INTERVAL) {
            AppLog.d(TAG, "Recording error toast suppressed (rate limited)");
            return;
        }
        lastRecordingErrorToastTime = currentTime;

        runOnUiThread(() -> {
            android.widget.Toast.makeText(this, R.string.msg_record_error, android.widget.Toast.LENGTH_LONG).show();
        });
    }

    @Override
    public void onBackPressed() {
        if (drawer.closeIfOpen()) {
            return;
        }

        FragmentManager fragmentManager = getSupportFragmentManager();

        Fragment setup = fragmentManager.findFragmentById(R.id.fragment_container);
        if (setup instanceof com.kooo.evcam.setup.SetupFragment && setup.isAdded()) {
            if (!((com.kooo.evcam.setup.SetupFragment) setup).back()) {
                if (appConfig.needsSetup()) {
                    moveTaskToBack(true);
                } else {
                    goToRecordingInterface();
                }
            }
            return;
        }

        Fragment current = fragmentManager.getPrimaryNavigationFragment();
        if (current != null && current.isAdded()
                && current.getChildFragmentManager().popBackStackImmediate()) {
            AppLog.d(TAG, "返回键：退回上一级设置界面");
            return;
        }

        if (fragmentManager.getBackStackEntryCount() > 0) {
            fragmentManager.popBackStack();
            AppLog.d(TAG, "返回键：弹出返回栈");
        } else if (fragmentContainer != null && fragmentContainer.getVisibility() == View.VISIBLE) {
            goToRecordingInterface();
            AppLog.d(TAG, "返回键：回到录制界面");
        } else {
            moveTaskToBack(true);
            AppLog.d(TAG, "返回键：退到后台");
        }
    }
    
    public ImageAdjustManager getImageAdjustManager() {
        return imageAdjustManager;
    }
    
    private void registerCamerasToImageAdjustManager() {
        if (imageAdjustManager == null || cameraManager == null) {
            return;
        }
        
        imageAdjustManager.clearCameras();
        
        String[] positions = PreviewSlots.KEYS;
        for (String position : positions) {
            SingleCamera camera = cameraManager.getCamera(position);
            if (camera != null) {
                imageAdjustManager.registerCamera(camera);
            }
        }
        
        boolean enabled = appConfig.isImageAdjustEnabled();
        if (enabled) {
            setImageAdjustEnabled(true);
        }
        
        AppLog.d(TAG, "Registered cameras to ImageAdjustManager, adjust enabled: " + enabled);
    }
    
    public void setImageAdjustEnabled(boolean enabled) {
        if (cameraManager == null) {
            return;
        }
        
        String[] positions = PreviewSlots.KEYS;
        for (String position : positions) {
            SingleCamera camera = cameraManager.getCamera(position);
            if (camera != null) {
                camera.setImageAdjustEnabled(enabled);
            }
        }
        
        if (enabled && imageAdjustManager != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                imageAdjustManager.updateAllCameras();
            }, 500);
        }
        
        AppLog.d(TAG, "Image adjust enabled: " + enabled);
    }
    
    public void showImageAdjustFloatingWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.msg_need_overlay_adjust, Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQUEST_OVERLAY_PERMISSION);
            return;
        }
        
        if (imageAdjustManager == null) {
            Toast.makeText(this, R.string.msg_camera_not_ready_adjust, Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (imageAdjustFloatingWindow != null && imageAdjustFloatingWindow.isShowing()) {
            imageAdjustFloatingWindow.dismiss();
        }
        
        imageAdjustFloatingWindow = new ImageAdjustFloatingWindow(this, imageAdjustManager);
        imageAdjustFloatingWindow.setOnDismissListener(() -> {
            AppLog.d(TAG, "Image adjust floating window dismissed");
        });
        imageAdjustFloatingWindow.show();
        if (imageAdjustFloatingWindow.isShowing()) {
            Toast.makeText(this, R.string.msg_adjust_opened, Toast.LENGTH_SHORT).show();
        }

        AppLog.d(TAG, "Image adjust floating window shown");
    }
    
    private static final int REQUEST_OVERLAY_PERMISSION = 1001;
    
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_OVERLAY_PERMISSION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && android.provider.Settings.canDrawOverlays(this)) {
                showImageAdjustFloatingWindow();
            } else {
                Toast.makeText(this, R.string.msg_overlay_denied, Toast.LENGTH_SHORT).show();
            }
        }
    }
    
    public static MainActivity getInstance() {
        return instance;
    }
    

    private void setupCompositeControls() {
        if (compositeContainer == null) {
            return;
        }
        expandAnimator.finishNow();
        collapsing = false;
        expandedFrom = null;
        hiddenForExpand.clear();
        if (expandedCameraKey != null && cameraManager != null) {
            com.kooo.evcam.camera.SingleCamera camera = cameraManager.getCamera(expandedCameraKey);
            if (camera != null) {
                camera.setFitOverride(null);
            }
        }
        expandedPreview = null;
        expandedCameraKey = null;
        expandedTopMargin = -1;

        compositeContainer.setOnClickListener(v -> {
            if (expandedPreview != null) {
                collapsePreview();
                return;
            }
            int lane = compositeContainer.laneAtLastTouch();
            if (lane >= 0) {
                expandCompositeLane(lane);
            }
        });
        View cabinFront = findViewById(R.id.pane_cabin_front);
        if (cabinFront != null) {
            cabinFront.setOnClickListener(v -> toggleCabinExpanded(v, "back"));
        }
        View cabinRear = findViewById(R.id.pane_cabin_rear);
        if (cabinRear != null) {
            cabinRear.setOnClickListener(v -> toggleCabinExpanded(v, "left"));
        }
        updateCompositeLabels();
    }

    private void expandCompositeLane(int lane) {
        View cabinColumn = findViewById(R.id.cabin_column);
        View wrapper = findViewById(R.id.composite_wrapper);
        View target = wrapper != null ? wrapper : compositeContainer;
        boolean paneGrows = cabinColumn != null && cabinColumn.getVisibility() == View.VISIBLE;
        float[] from = paneGrows ? laneRectOnScreen(lane) : null;
        hideForExpand(cabinColumn);
        expandedPreview = target;
        expandedCameraKey = null;
        expandedFrom = from;
        compositeContainer.focusLane(lane, !paneGrows);
        if (paneGrows) {
            expandAnimator.grow(target, from);
        }
        updateCompositeLabels();
    }

    private float[] laneRectOnScreen(int lane) {
        android.graphics.RectF bounds = new android.graphics.RectF();
        if (!compositeContainer.laneBounds(lane, bounds)) {
            return null;
        }
        float[] container = com.kooo.evcam.ui.PreviewExpandAnimator.screenRect(compositeContainer);
        return new float[]{container[0] + bounds.left, container[1] + bounds.top,
                bounds.width(), bounds.height()};
    }

    private void toggleCabinExpanded(View pane, String cameraKey) {
        if (expandedPreview != null) {
            collapsePreview();
            return;
        }
        float[] from = com.kooo.evcam.ui.PreviewExpandAnimator.screenRect(pane);
        hideForExpand(findViewById(R.id.composite_wrapper));
        hideForExpand(findViewById(pane.getId() == R.id.pane_cabin_front
                ? R.id.pane_cabin_rear : R.id.pane_cabin_front));
        if (pane.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
            android.view.ViewGroup.MarginLayoutParams params =
                    (android.view.ViewGroup.MarginLayoutParams) pane.getLayoutParams();
            expandedTopMargin = params.topMargin;
            params.topMargin = 0;
            pane.setLayoutParams(params);
        }
        expandedPreview = pane;
        expandedCameraKey = cameraKey;
        expandedFrom = from;
        setCabinFill(cameraKey, true);
        expandAnimator.grow(pane, from);
    }

    private void hideForExpand(View view) {
        if (view != null && view.getVisibility() == View.VISIBLE) {
            view.setVisibility(View.GONE);
            hiddenForExpand.add(view);
        }
    }

    private void collapsePreview() {
        View expanded = expandedPreview;
        if (expanded == null) {
            return;
        }
        if (collapsing) {
            expandAnimator.finishNow();
            return;
        }
        boolean paneShrinks = expandedCameraKey != null || !hiddenForExpand.isEmpty();
        float[] to = expandedFrom;
        if (!paneShrinks || to == null) {
            finishCollapse(!paneShrinks);
            return;
        }
        collapsing = true;
        expandAnimator.shrink(expanded, to, () -> finishCollapse(false));
    }

    private void finishCollapse(boolean gridAnimates) {
        View expanded = expandedPreview;
        String cameraKey = expandedCameraKey;
        collapsing = false;
        if (expanded == null) {
            return;
        }
        expandedPreview = null;
        expandedCameraKey = null;
        expandedFrom = null;
        for (View view : hiddenForExpand) {
            view.setVisibility(View.VISIBLE);
        }
        hiddenForExpand.clear();
        if (cameraKey != null) {
            if (expandedTopMargin >= 0 && expanded != null && expanded.getLayoutParams()
                    instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams params =
                        (android.view.ViewGroup.MarginLayoutParams) expanded.getLayoutParams();
                params.topMargin = expandedTopMargin;
                expanded.setLayoutParams(params);
            }
            setCabinFill(cameraKey, threeByTwo);
        } else if (compositeContainer != null) {
            compositeContainer.showGrid(gridAnimates);
            updateCompositeLabels();
        }
        expandedTopMargin = -1;
        MultiCameraManager pending = cabinPanesAfterCollapse;
        if (pending != null && pending == cameraManager) {
            showBuiltCabins(pending);
        }
        cabinPanesAfterCollapse = null;
    }

    private void setCabinFill(String cameraKey, boolean fill) {
        com.kooo.evcam.camera.SingleCamera camera =
                cameraManager == null ? null : cameraManager.getCamera(cameraKey);
        if (camera != null) {
            camera.setFitOverride(fill ? com.kooo.evcam.profile.LaneLayout.FILL : null);
        }
        AutoFitTextureView view = "back".equals(cameraKey) ? textureBack : textureLeft;
        if (view == null) {
            return;
        }
        if (fill) {
            view.setAspectRatio(0, 0);
        } else if (camera != null && camera.getPreviewSize() != null) {
            applyPreviewSizeTransform(cameraKey, view, camera.getPreviewSize());
        }
    }

    private void updateCompositeLabels() {
        if (compositeContainer == null) {
            return;
        }
        boolean grid = compositeContainer.getDisplayMode()
                == com.kooo.evcam.zeekr.FourLaneContainer.DisplayMode.GRID;
        TextView[] labels = {
                findViewById(R.id.label_front),
                findViewById(R.id.label_back),
                findViewById(R.id.label_left),
                findViewById(R.id.label_right),
        };
        int[] order = compositeContainer.getLaneOrder();
        int focused = compositeContainer.getFocusedLane();
        for (int cell = 0; cell < labels.length; cell++) {
            if (labels[cell] == null
                    || labels[cell].getParent() != compositeContainer.getParent()) {
                continue;
            }
            boolean visible = !threeByTwo && (grid
                    || (order[cell] == focused && findViewById(R.id.cabin_column) == null));
            labels[cell].setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private void updateCompositeInfoOverlay(String text) {
        if (text == null) {
            return;
        }
        compositeInfoText = text.trim().replace('\n', ' ');
        runOnUiThread(this::renderCompositeInfoCell);
    }

    private void renderCompositeInfoCell() {
        if (tvCompositeInfo == null) {
            return;
        }
        String hint = cameraHint();
        String line = hint != null ? hint : compositeInfoText;
        tvCompositeInfo.setText(line);
        tvCompositeInfo.setVisibility(line.isEmpty() ? View.INVISIBLE : View.VISIBLE);
    }

    private String cameraHint() {
        if (keeper == null || keeper.view() != CameraKeeper.View.RECORDING) {
            return null;
        }
        com.kooo.evcam.camera.RecordingLanes.Summary summary = keeper.summary();
        if (summary == null) {
            return null;
        }
        com.kooo.evcam.camera.RecordingLanes.Hint hint = summary.hint;
        switch (hint.kind) {
            case LANE_TAKEN:
                return getString(R.string.status_camera_lane_taken,
                        com.kooo.evcam.camera.CameraNames.ofSlot(this, hint.key));
            case LANES_TAKEN:
                return getString(R.string.status_cameras_taken);
            case LANE_UNAVAILABLE:
                return getString(R.string.status_camera_lane_unavailable,
                        com.kooo.evcam.camera.CameraNames.ofSlot(this, hint.key));
            default:
                return null;
        }
    }

}
