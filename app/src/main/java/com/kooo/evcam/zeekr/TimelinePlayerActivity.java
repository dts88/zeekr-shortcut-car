/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Matrix;
import android.graphics.RectF;
import android.net.Uri;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.view.TextureView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.kooo.evcam.playback.FisheyeVideoFrame;
import com.kooo.evcam.playback.PlaybackViewport;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.StorageHelper;
import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.playback.ManagedVideoPlayer;
import com.kooo.evcam.profile.RecordSpecs;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TimelinePlayerActivity extends AppCompatActivity {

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

    private static final String TAG = "TimelinePlayer";
    private static final long TICK_MS = 500L;
    private static final int MAX_CONSECUTIVE_ERRORS = 3;
    private static final long SHOW_VIDEO_TIMEOUT_MS = 1500L;
    private static final long DRIFT_MS = 600L;
    private static final long SETTLE_MS = 2000L;
    private static final long MAX_SEEK_LEAD_MS = 2000L;
    private static final long GAP_GRACE_MS = 2000L;
    private static final String COMPOSITE_SLOT = CameraSlots.SURROUND;

    private SeekBar seekBar;
    private TextView positionText;
    private TextView infoText;
    private Button playPauseButton;
    private Button speedButton;
    private Button viewModeButton;
    private Button prevSessionButton;
    private Button nextSessionButton;
    private Button lockButton;
    private com.kooo.evcam.ui.LockedRangeStrip lockedStrip;
    private boolean lockEnabled;
    private final java.util.Set<String> lockedVideos = new java.util.HashSet<>();
    private RecyclerView sessionListView;
    private TextView listSummaryText;
    private TimelineSessionAdapter sessionAdapter;
    private View actionGroup;
    private View selectionGroup;
    private TextView selectedCountText;
    private long pendingSessionStart = -1;
    private volatile int scanRound;
    private boolean scanning;
    private boolean scanShown;
    private static final long SCAN_REACH_MS = 11 * 60_000L;
    private static final long SCAN_BATCH_MS = 500L;
    private static final long GUESS_LIMIT_MS = 15 * 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<RecordingTimeline.Session> sessions = new ArrayList<>();
    private int sessionIndex = 0;
    private final Map<String, List<RecordingTimeline.Source>> laneSources = new HashMap<>();
    private final Map<String, List<LaneTrack>> laneOwned = new HashMap<>();
    private long[] sessionBytes = new long[0];

    private Lane[] lanes;
    private Lane surround;
    private FisheyeVideoFrame surroundFrame;
    private View cabinColumn;
    private Lane expanded;
    private int zoomedCell = PlaybackViewport.NO_CELL;
    private float lastTouchX;
    private float lastTouchY;

    private long targetEpochMs;
    private boolean playWhenReady = true;
    private com.kooo.evcam.playback.PlaybackAudioFocus soundFocus;
    private com.kooo.evcam.ui.NavDrawer drawer;
    private boolean resumeOnFocusGain;
    private int consecutiveErrors = 0;
    private long switchStartedAtMs = 0L;
    private long epochToRestore = -1L;
    private boolean userSeeking = false;

    private static final float[] SPEED_OPTIONS = {0.5f, 1.0f, 1.5f, 2.0f};
    private int speedIndex = 1;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.postDelayed(this, TICK_MS);
        }
    };

    private final class Lane {
        final String slot;
        final View frame;
        final TextureView view;
        final TextView cover;
        final ManagedVideoPlayer player;
        LaneTrack track = LaneTrack.EMPTY;
        LaneTrack owned = LaneTrack.EMPTY;
        int openIndex = -1;
        long openOffsetMs;
        long wantOffsetMs;
        boolean ready;
        int completedIndex = -1;
        int failedIndex = -1;
        long settleUntilMs;
        boolean justCorrected;
        long seekLeadMs;
        final Runnable uncoverFallback = () -> uncover(this);

        Lane(String slot, int frameId, int videoId, int coverId, int labelId) {
            this.slot = slot;
            frame = findViewById(frameId);
            view = findViewById(videoId);
            cover = findViewById(coverId);
            view.setOpaque(false);
            player = new ManagedVideoPlayer(view);
            boolean audible = CameraSlots.KEY_SURROUND.equals(CameraSlots.keyForSuffix(slot));
            player.setAudible(audible);
            if (audible) {
                player.setSoundFocus(soundFocus);
            }
            TextView label = findViewById(labelId);
            label.setText(new AppConfig(TimelinePlayerActivity.this).getCameraName(
                    TimelinePlayerActivity.this, CameraSlots.keyForSuffix(slot)));
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timeline_player);
        if (savedInstanceState != null) {
            pendingSessionStart = savedInstanceState.getLong(STATE_SESSION_START, -1);
        }

        seekBar = findViewById(R.id.timeline_seek);
        positionText = findViewById(R.id.timeline_position);
        infoText = findViewById(R.id.timeline_info);
        playPauseButton = findViewById(R.id.timeline_play_pause);
        prevSessionButton = findViewById(R.id.timeline_prev_session);
        nextSessionButton = findViewById(R.id.timeline_next_session);
        lockButton = findViewById(R.id.timeline_lock);
        lockedStrip = findViewById(R.id.timeline_locked_strip);
        if (lockedStrip != null) {
            lockedStrip.alignTo(seekBar);
        }
        sessionListView = findViewById(R.id.timeline_session_list);
        listSummaryText = findViewById(R.id.timeline_list_summary);
        actionGroup = findViewById(R.id.pb_actions);
        cabinColumn = findViewById(R.id.cabin_column);

        soundFocus = new com.kooo.evcam.playback.PlaybackAudioFocus(this,
                new com.kooo.evcam.playback.PlaybackAudioFocus.Listener() {
                    @Override
                    public void onFocusLost(boolean transientLoss) {
                        resumeOnFocusGain = transientLoss && playWhenReady;
                        if (playWhenReady) {
                            setPlaying(false);
                        }
                    }

                    @Override
                    public void onFocusRegained() {
                        if (resumeOnFocusGain) {
                            resumeOnFocusGain = false;
                            setPlaying(true);
                        }
                    }
                });

        lanes = new Lane[]{
                new Lane(COMPOSITE_SLOT, R.id.frame_surround, R.id.video_surround,
                        R.id.cover_surround, R.id.label_surround),
                new Lane(CameraSlots.CABIN_FRONT, R.id.frame_cabin_front, R.id.video_cabin_front,
                        R.id.cover_cabin_front, R.id.label_cabin_front),
                new Lane(CameraSlots.CABIN_REAR, R.id.frame_cabin_rear, R.id.video_cabin_rear,
                        R.id.cover_cabin_rear, R.id.label_cabin_rear),
                new Lane(CameraSlots.KEY_FOURTH, R.id.frame_fourth, R.id.video_fourth,
                        R.id.cover_fourth, R.id.label_fourth),
        };
        surround = lanes[0];
        surroundFrame = findViewById(R.id.video_surround_frame);
        if (surroundFrame != null) {
            surround.player.setSurfaceRoute(surroundFrame.gpuRoute());
        }
        for (Lane lane : lanes) {
            wire(lane);
        }

        sessionAdapter = new TimelineSessionAdapter(this::switchSession);
        sessionAdapter.setOnSessionLongClickListener(this::showSessionActions);
        if (sessionListView != null) {
            sessionListView.setLayoutManager(new LinearLayoutManager(this));
            sessionListView.setAdapter(sessionAdapter);
        }

        selectionGroup = findViewById(R.id.pb_selection);
        View share = findViewById(R.id.pb_share);
        if (share != null) {
            share.setVisibility(View.GONE);
        }
        selectedCountText = findViewById(R.id.pb_selected_count);
        sessionAdapter.setOnSelectionChangedListener(this::updateSelectedCount);

        drawer = com.kooo.evcam.ui.NavDrawer.attachToPlayback(this, R.id.nav_playback);
        View menu = findViewById(R.id.timeline_menu);
        if (menu != null) {
            menu.setOnClickListener(v -> drawer.toggle());
        }
        View home = findViewById(R.id.pb_home);
        if (home != null) {
            home.setOnClickListener(v -> finish());
        }
        View refresh = findViewById(R.id.pb_refresh);
        if (refresh != null) {
            refresh.setOnClickListener(v -> loadTimelines());
        }
        View multiSelect = findViewById(R.id.pb_multi_select);
        if (multiSelect != null) {
            multiSelect.setOnClickListener(v -> {
                if (!busyScanning()) {
                    setSelecting(true);
                }
            });
        }
        View selectAll = findViewById(R.id.pb_select_all);
        if (selectAll != null) {
            selectAll.setOnClickListener(v -> sessionAdapter.chooseAll());
        }
        View deleteSelected = findViewById(R.id.pb_delete);
        if (deleteSelected != null) {
            deleteSelected.setOnClickListener(v -> confirmDeleteChosen());
        }
        View cancelSelect = findViewById(R.id.pb_cancel);
        if (cancelSelect != null) {
            cancelSelect.setOnClickListener(v -> setSelecting(false));
        }
        if (playPauseButton != null) {
            playPauseButton.setOnClickListener(v -> togglePlayPause());
        }
        if (prevSessionButton != null) {
            prevSessionButton.setOnClickListener(v -> switchSession(sessionIndex - 1));
        }
        if (nextSessionButton != null) {
            nextSessionButton.setOnClickListener(v -> switchSession(sessionIndex + 1));
        }
        if (lockButton != null) {
            lockButton.setOnClickListener(v -> toggleLockHere());
        }
        View sendButton = findViewById(R.id.timeline_send);
        if (sendButton != null) {
            sendButton.setOnClickListener(v -> sendCurrentSegment());
        }
        viewModeButton = findViewById(R.id.timeline_view_mode);
        if (viewModeButton != null) {
            viewModeButton.setOnClickListener(v -> cycleViewMode());
        }

        speedButton = findViewById(R.id.timeline_speed);
        if (speedButton != null) {
            speedButton.setOnClickListener(v -> cycleSpeed());
        }

        setupSeekBar();
        loadTimelines();
    }

    private void wire(Lane lane) {
        lane.player.setListener(new ManagedVideoPlayer.SimpleListener() {
            @Override
            public void onPrepared(ManagedVideoPlayer p, int durationMs) {
                lanePrepared(lane);
            }

            @Override
            public void onFirstFrame(ManagedVideoPlayer p) {
                if (lane == leader() && switchStartedAtMs > 0) {
                    AppLog.i(TAG, "切换耗时 · 出现第一帧: "
                            + (SystemClock.elapsedRealtime() - switchStartedAtMs) + "ms");
                    switchStartedAtMs = 0L;
                }
                uncover(lane);
            }

            @Override
            public void onCompletion(ManagedVideoPlayer p) {
                laneCompleted(lane);
            }

            @Override
            public void onError(ManagedVideoPlayer p, int what, int extra) {
                laneFailed(lane);
            }
        });

        lane.frame.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                lastTouchX = event.getX();
                lastTouchY = event.getY();
            }
            return false;
        });
        lane.frame.setOnClickListener(v -> tapped(lane));

        lane.view.addOnLayoutChangeListener((v, l, top, r, b, ol, ot, orr, ob) -> {
            if (l != ol || top != ot || r != orr || b != ob) {
                applyViewport(lane);
            }
        });
    }

    private void setupSeekBar() {
        if (seekBar == null) {
            return;
        }
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    showPosition(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                userSeeking = false;
                seekTimelineTo(bar.getProgress());
            }
        });
    }

    private void loadTimelines() {
        final int round = ++scanRound;
        scanning = true;
        scanShown = false;
        infoText.setText(R.string.msg_scanning);
        if (listSummaryText != null) {
            listSummaryText.setText(R.string.msg_scanning_short);
        }
        final boolean readEvery = new AppConfig(this).isPlaybackReadDurations();
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            final long began = SystemClock.elapsedRealtime();
            final List<TimelineScan.Named> composite = new ArrayList<>();
            final Map<String, List<TimelineScan.Named>> others = new HashMap<>();
            final ScanCheck check = new ScanCheck();
            final Map<String, List<ClipSpans.Timed>> timed = new HashMap<>();
            try {
                File dir = StorageHelper.getVideoDir(getApplicationContext());
                File[] files = dir != null ? dir.listFiles() : null;
                if (files != null) {
                    for (File f : files) {
                        if (!f.isFile() || !f.getName().toLowerCase(Locale.US).endsWith(".mp4")) {
                            continue;
                        }
                        String slot = RecordingTimeline.parseCameraSlot(f.getName());
                        long start = RecordingTimeline.parseStartEpochMs(f.getName());
                        if (slot == null || start < 0) {
                            continue;
                        }
                        TimelineScan.Named named = new TimelineScan.Named(f.getAbsolutePath(), start, f.length());
                        long modified = f.lastModified();
                        check.listed(named.path, start, modified);
                        String laneKey = slot.toLowerCase(Locale.US);
                        List<ClipSpans.Timed> laneFiles = timed.get(laneKey);
                        if (laneFiles == null) {
                            laneFiles = new ArrayList<>();
                            timed.put(laneKey, laneFiles);
                        }
                        laneFiles.add(new ClipSpans.Timed(named.path, start, modified));
                        if (RecordingTimeline.isSlot(f.getName(), COMPOSITE_SLOT)) {
                            composite.add(named);
                        } else {
                            String key = CameraSlots.canonical(slot.toLowerCase(Locale.US));
                            List<TimelineScan.Named> list = others.get(key);
                            if (list == null) {
                                list = new ArrayList<>();
                                others.put(key, list);
                            }
                            list.add(named);
                        }
                    }
                }
            } catch (Exception e) {
                AppLog.e(TAG, "扫描录像失败", e);
            }
            final Map<String, Long> known = new HashMap<>();
            if (!readEvery) {
                for (List<ClipSpans.Timed> laneFiles : timed.values()) {
                    known.putAll(ClipSpans.known(laneFiles));
                }
            }
            final long listedMs = SystemClock.elapsedRealtime() - began;
            final boolean locksOn = com.kooo.evcam.storage.FootageLocks.enabled(getApplicationContext());
            final java.util.Set<String> locked = com.kooo.evcam.storage.FootageLocks.shown(
                    getApplicationContext(), StorageHelper.getVideoDir(getApplicationContext()));
            final long[] firstAt = {-1L};
            final int[] recordings = {0};
            try {
                TimelineScan.run(composite, others, RecordingTimeline.DEFAULT_MAX_GAP_MS, SCAN_REACH_MS, SCAN_BATCH_MS,
                        p -> {
                            Long span = known.get(p);
                            return span != null ? check.worked(span) : check.measured(p, ClipDurations.of(new File(p)));
                        }, SystemClock::elapsedRealtime,
                        () -> round != scanRound || isDestroyed(),
                        batch -> {
                            final List<RecordingTimeline.Session> built = RecordingTimeline.build(batch.composite);
                            final Map<String, List<LaneTrack>> owned = new HashMap<>();
                            for (Map.Entry<String, List<RecordingTimeline.Source>> entry : batch.others.entrySet()) {
                                owned.put(entry.getKey(), LaneTrack.of(entry.getValue())
                                        .byRecording(built, segmentMsOf(entry.getKey())));
                            }
                            if (firstAt[0] < 0 && !built.isEmpty()) {
                                firstAt[0] = SystemClock.elapsedRealtime() - began;
                            }
                            recordings[0] = built.size();
                            runOnUiThread(() -> showScan(round, built, batch.others, owned, locksOn, locked, batch.done));
                        });
            } catch (Exception e) {
                AppLog.e(TAG, "扫描录像失败", e);
                runOnUiThread(() -> showScan(round, new ArrayList<>(), new HashMap<>(), new HashMap<>(),
                        locksOn, locked, true));
            }
            if (round == scanRound) {
                long[] off = check.numbers();
                com.kooo.evcam.blackbox.BlackBox.note("回放扫描（"
                        + (readEvery ? "开发者选项：逐个读取片段时长" : "照文件名和文件时间") + "）：环视 "
                        + composite.size() + " 个文件、别的几路 "
                        + count(others) + " 个，" + recordings[0] + " 条录制；列目录 " + listedMs + " ms，最新一条 "
                        + firstAt[0] + " ms 出来，全部 "
                        + (SystemClock.elapsedRealtime() - began) + " ms；时长照文件名和修改时间算出来的 " + off[5]
                        + " 个、打开读的 " + off[6] + " 个；读的那些里拿修改时间估的和读出来的差：中位 "
                        + off[0] + " ms、最大 " + off[1] + " ms，差 3 秒以上 " + off[2] + " 个 / 比了 " + off[3]
                        + " 个，估不出 " + off[4] + " 个");
            }
        }).start();
    }

    private static int count(Map<String, List<TimelineScan.Named>> lists) {
        int total = 0;
        for (List<TimelineScan.Named> list : lists.values()) {
            total += list.size();
        }
        return total;
    }

    private void showScan(int round, List<RecordingTimeline.Session> built,
                          Map<String, List<RecordingTimeline.Source>> others, Map<String, List<LaneTrack>> owned,
                          boolean locksOn, java.util.Set<String> locked, boolean done) {
        if (round != scanRound || isDestroyed()) {
            return;
        }
        int added = scanShown ? built.size() - sessions.size() : 0;
        sessions = built;
        laneSources.clear();
        laneSources.putAll(others);
        laneOwned.clear();
        laneOwned.putAll(owned);
        lockEnabled = locksOn;
        lockedVideos.clear();
        lockedVideos.addAll(locked);
        sessionBytes = new long[sessions.size()];
        for (int i = 0; i < sessions.size(); i++) {
            sessionBytes[i] = bytesOf(filesOf(i));
        }
        scanning = !done;
        sessionAdapter.setLocked(lockedFlags());
        sessionAdapter.setSessions(sessions, sessionBytes);
        updateListSummary();
        if (scanShown) {
            sessionIndex = Math.max(0, Math.min(sessionIndex + added, sessions.size() - 1));
            for (Lane lane : lanes) {
                if (lane != surround) {
                    lane.owned = ownedBy(lane.slot, sessionIndex);
                }
            }
            sessionAdapter.setSelectedIndex(sessionIndex);
            prevSessionButton.setEnabled(sessionIndex > 0);
            nextSessionButton.setEnabled(sessionIndex < sessions.size() - 1);
            refreshLockViews();
            int back = indexOfStart(pendingSessionStart);
            if (back >= 0) {
                pendingSessionStart = -1;
                if (back != sessionIndex) {
                    switchSession(back);
                }
            } else if (done) {
                pendingSessionStart = -1;
            }
            return;
        }
        refreshLockViews();
        if (sessions.isEmpty()) {
            if (!done) {
                return;
            }
            for (Lane lane : lanes) {
                resetLane(lane);
                lane.track = LaneTrack.EMPTY;
                lane.owned = LaneTrack.EMPTY;
            }
            expanded = null;
            zoomedCell = PlaybackViewport.NO_CELL;
            applyViewMode(0L);
            positionText.setText("");
            infoText.setText(R.string.msg_no_surround_clips);
            Toast.makeText(this, R.string.msg_no_surround_clips_long,
                    Toast.LENGTH_LONG).show();
            return;
        }
        int target = sessions.size() - 1;
        if (pendingSessionStart >= 0) {
            int back = indexOfStart(pendingSessionStart);
            if (back >= 0) {
                target = back;
            } else if (!done) {
                return;
            }
            pendingSessionStart = -1;
        }
        switchSession(target);
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private int indexOfStart(long startEpochMs) {
        if (startEpochMs >= 0) {
            for (int i = 0; i < sessions.size(); i++) {
                if (sessions.get(i).startEpochMs == startEpochMs) {
                    return i;
                }
            }
        }
        return -1;
    }

    private boolean busyScanning() {
        if (scanning) {
            Toast.makeText(this, R.string.msg_scanning, Toast.LENGTH_SHORT).show();
        }
        return scanning;
    }

    private static final class ScanCheck {
        private final Map<String, long[]> listed = new HashMap<>();
        private final List<Long> off = new ArrayList<>();
        private int unusable;
        private int worked;
        private int read;

        synchronized long worked(long durationMs) {
            worked++;
            return durationMs;
        }

        void listed(String path, long startEpochMs, long modifiedMs) {
            listed.put(path, new long[] {startEpochMs, modifiedMs});
        }

        synchronized long measured(String path, long durationMs) {
            read++;
            long[] times = listed.get(path);
            if (durationMs > 0 && times != null) {
                long guessed = times[1] - times[0];
                if (times[1] <= 0 || guessed <= 0 || guessed > GUESS_LIMIT_MS) {
                    unusable++;
                } else {
                    off.add(Math.abs(guessed - durationMs));
                }
            }
            return durationMs;
        }

        synchronized long[] numbers() {
            if (off.isEmpty()) {
                return new long[] {-1, -1, 0, 0, unusable, worked, read};
            }
            List<Long> sorted = new ArrayList<>(off);
            java.util.Collections.sort(sorted);
            int far = 0;
            for (long d : sorted) {
                if (d > 3_000L) {
                    far++;
                }
            }
            return new long[] {sorted.get(sorted.size() / 2), sorted.get(sorted.size() - 1), far, sorted.size(),
                    unusable, worked, read};
        }
    }

    private void switchSession(int index) {
        if (sessions.isEmpty()) {
            return;
        }
        scanShown = true;
        sessionIndex = Math.max(0, Math.min(index, sessions.size() - 1));
        RecordingTimeline.Session session = sessions.get(sessionIndex);
        consecutiveErrors = 0;
        playWhenReady = true;

        surround.track = LaneTrack.of(session);
        for (Lane lane : lanes) {
            if (lane != surround) {
                List<RecordingTimeline.Source> sources = laneSources.get(lane.slot);
                lane.track = sources == null ? LaneTrack.EMPTY
                        : LaneTrack.of(sources).shownIn(session);
                lane.owned = ownedBy(lane.slot, sessionIndex);
            }
            resetLane(lane);
        }
        if (expanded != null && !leadsAt(expanded, session.startEpochMs)) {
            expanded = null;
        }
        zoomedCell = PlaybackViewport.NO_CELL;

        seekBar.setMax((int) Math.max(1L, session.totalDurationMs));
        seekBar.setProgress(0);
        updateSessionInfo(session);
        showPosition(0);
        applyViewMode(session.startEpochMs);
        refreshLockViews();

        prevSessionButton.setEnabled(sessionIndex > 0);
        nextSessionButton.setEnabled(sessionIndex < sessions.size() - 1);

        if (sessionAdapter != null) {
            sessionAdapter.setSelectedIndex(sessionIndex);
        }
        if (sessionListView != null) {
            int row = sessionAdapter.rowOf(sessionIndex);
            if (row >= 0) {
                sessionListView.scrollToPosition(row);
            }
        }
    }

    private void resetLane(Lane lane) {
        lane.player.stop();
        handler.removeCallbacks(lane.uncoverFallback);
        lane.openIndex = -1;
        lane.ready = false;
        lane.completedIndex = -1;
        lane.failedIndex = -1;
        lane.settleUntilMs = 0L;
        lane.justCorrected = false;
        lane.seekLeadMs = 0L;
    }

    private void updateListSummary() {
        if (listSummaryText == null) {
            return;
        }
        if (sessions.isEmpty()) {
            listSummaryText.setText(scanning ? R.string.msg_scanning_short : R.string.msg_no_clips);
            return;
        }
        long totalMs = 0L;
        long totalBytes = 0L;
        for (int i = 0; i < sessions.size(); i++) {
            totalMs += sessions.get(i).totalDurationMs;
            totalBytes += sessionBytes[i];
        }
        String summary = getResources().getQuantityString(R.plurals.info_clip_count,
                sessions.size(), sessions.size(),
                TimelineFormat.duration(totalMs) + "　·　"
                        + TimelineFormat.size(totalBytes));
        listSummaryText.setText(scanning ? summary + "　·　" + getString(R.string.msg_scanning_short) : summary);
    }

    private void tapped(Lane lane) {
        if (sessions.isEmpty() || lane.track.isEmpty()) {
            return;
        }
        if (expanded == null) {
            long epoch = nowInSession();
            if (!leadsAt(lane, epoch)) {
                return;
            }
            expanded = lane;
            zoomedCell = gridColumns(lane) >= 2 ? cellUnderTouch(lane) : PlaybackViewport.NO_CELL;
            applyViewMode(epoch);
            return;
        }
        if (gridColumns(lane) < 2) {
            collapse();
            return;
        }
        int cell = cellUnderTouch(lane);
        if (zoomedCell != PlaybackViewport.NO_CELL || cell == PlaybackViewport.NO_CELL) {
            collapse();
            return;
        }
        zoomedCell = cell;
        applyViewport(lane);
    }

    private int cellUnderTouch(Lane lane) {
        int videoWidth = lane.player.getVideoWidth();
        int videoHeight = lane.player.getVideoHeight();
        return PlaybackViewport.cellAtInPicture(lastTouchX, lastTouchY, videoWidth, videoHeight,
                PlaybackViewport.infoBarInset(videoWidth, videoHeight, gridColumns(lane) >= 2),
                lane.view.getWidth(), lane.view.getHeight());
    }

    private void collapse() {
        collapseAt(nowInSession());
    }

    private void collapseAt(long epochMs) {
        expanded = null;
        zoomedCell = PlaybackViewport.NO_CELL;
        applyViewMode(epochMs);
    }

    private void cycleViewMode() {
        if (sessions.isEmpty()) {
            return;
        }
        long epoch = nowInSession();
        List<Lane> order = new ArrayList<>();
        order.add(null);
        for (Lane lane : lanes) {
            if (leadsAt(lane, epoch)) {
                order.add(lane);
            }
        }
        int at = order.indexOf(expanded);
        expanded = order.get((Math.max(at, 0) + 1) % order.size());
        zoomedCell = PlaybackViewport.NO_CELL;
        applyViewMode(epoch);
    }

    private void applyViewMode(long epochMs) {
        boolean grid = expanded == null;
        boolean[] wasShown = new boolean[lanes.length];
        boolean anyCabin = false;
        for (int i = 0; i < lanes.length; i++) {
            Lane lane = lanes[i];
            wasShown[i] = isShown(lane);
            boolean show = !lane.track.isEmpty() && (grid || lane == expanded);
            lane.frame.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show && lane != surround) {
                anyCabin = true;
            }
            if (!show) {
                lane.player.pause();
            }
        }
        if (cabinColumn != null) {
            cabinColumn.setVisibility(anyCabin ? View.VISIBLE : View.GONE);
        }
        targetEpochMs = epochMs;
        for (int i = 0; i < lanes.length; i++) {
            if (isShown(lanes[i])) {
                place(lanes[i], epochMs, !wasShown[i], true);
            }
        }
        for (Lane lane : lanes) {
            applyViewport(lane);
        }
        if (viewModeButton != null) {
            viewModeButton.setText(grid
                    ? getString(R.string.photo_mode_multi)
                    : getString(R.string.photo_mode_single, cameraName(expanded)));
        }
        updatePlayPauseLabel();
    }

    private boolean isShown(Lane lane) {
        return lane.frame.getVisibility() == View.VISIBLE;
    }

    private String cameraName(Lane lane) {
        return new AppConfig(this).getCameraName(this, CameraSlots.keyForSuffix(lane.slot));
    }

    private int gridColumns(Lane lane) {
        try {
            return RecordSpecs.storedAsGrid(this, CameraSlots.keyForSuffix(lane.slot)) ? 2 : 1;
        } catch (Exception e) {
            AppLog.w(TAG, "读不到 " + lane.slot + " 的排列，按不拆处理: " + e);
            return 1;
        }
    }

    private void applyViewport(Lane lane) {
        int cell = lane == expanded ? zoomedCell : PlaybackViewport.NO_CELL;
        if (lane == surround && surroundFrame != null) {
            surroundFrame.show(cell, lane.player.getVideoWidth(), lane.player.getVideoHeight(),
                    gridColumns(lane) >= 2);
            return;
        }
        int videoWidth = lane.player.getVideoWidth();
        int videoHeight = lane.player.getVideoHeight();
        float[] r = PlaybackViewport.transformRects(cell, videoWidth, videoHeight,
                PlaybackViewport.infoBarInset(videoWidth, videoHeight, gridColumns(lane) >= 2),
                lane.view.getWidth(), lane.view.getHeight());
        if (r == null) {
            return;
        }
        Matrix matrix = new Matrix();
        matrix.setRectToRect(new RectF(r[0], r[1], r[2], r[3]),
                new RectF(r[4], r[5], r[6], r[7]), Matrix.ScaleToFit.FILL);
        lane.view.setTransform(matrix);
        lane.view.invalidate();
    }

    private Lane leader() {
        return expanded == null || expanded == surround ? surround : expanded;
    }

    private boolean leadsAt(Lane lane, long epochMs) {
        if (lane == surround) {
            return !lane.track.isEmpty();
        }
        return PlaybackLead.cabinLeads(lane.track, sessions.get(sessionIndex), epochMs);
    }

    private long nowInSession() {
        return PlaybackLead.clamp(sessions.get(sessionIndex), clockEpoch());
    }

    private long clockEpoch() {
        Lane lead = leader();
        if (lead.ready && lead.openIndex >= 0 && lead.openIndex < lead.track.size()) {
            return lead.track.clip(lead.openIndex).startEpochMs
                    + Math.max(0, lead.player.getCurrentPosition());
        }
        return targetEpochMs;
    }

    private long timelinePosition() {
        RecordingTimeline.Session session = sessions.get(sessionIndex);
        if (leader() == surround && surround.ready && surround.openIndex >= 0
                && surround.openIndex < session.segmentCount()) {
            return session.segments.get(surround.openIndex).timelineOffsetMs
                    + Math.max(0, surround.player.getCurrentPosition());
        }
        return session.positionAt(clockEpoch());
    }

    private void place(Lane lane, long epochMs, boolean hard, boolean exact) {
        boolean leads = lane == leader();
        LaneTrack.Hit hit = leads ? lane.track.atOrAfter(epochMs) : lane.track.at(epochMs);
        if (hit == null && !leads) {
            LaneTrack.Hit next = lane.track.atOrAfter(epochMs);
            if (next != null && next.clip.startEpochMs - epochMs <= GAP_GRACE_MS) {
                hit = next;
            }
        }
        if (hit == null) {
            if (lane.openIndex >= 0) {
                resetLane(lane);
            }
            cover(lane, R.string.player_lane_no_footage);
            return;
        }
        if (!hard && !leads && lane.openIndex >= 0 && hit.index < lane.openIndex) {
            matchPlayState(lane);
            return;
        }
        if (hit.index == lane.failedIndex) {
            if (!hard) {
                return;
            }
            lane.failedIndex = -1;
            open(lane, hit.index, hit.offsetMs);
            return;
        }
        if (!hard && hit.index == lane.completedIndex) {
            int next = hit.index + 1;
            if (next < lane.track.size() && lane.track.clip(next).startEpochMs
                    <= lane.track.clip(hit.index).endEpochMs() + GAP_GRACE_MS) {
                open(lane, next, Math.max(0L, epochMs - lane.track.clip(next).startEpochMs));
            }
            return;
        }
        if (hit.index != lane.openIndex) {
            open(lane, hit.index, hit.offsetMs);
            return;
        }
        if (!lane.ready) {
            lane.wantOffsetMs = hit.offsetMs;
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long lag = hit.offsetMs - lane.player.getCurrentPosition();
        if (hard || (now >= lane.settleUntilMs && Math.abs(lag) > DRIFT_MS)) {
            if (!hard && lane.justCorrected) {
                lane.seekLeadMs = Math.max(0L, Math.min(MAX_SEEK_LEAD_MS, lane.seekLeadMs + lag));
            }
            boolean running = playWhenReady && lane.player.isPlaying();
            long target = hit.offsetMs + (running && !hard ? lane.seekLeadMs : 0L);
            if (leads && !exact) {
                lane.player.seekTo(target);
            } else {
                lane.player.seekToExact(target);
            }
            lane.completedIndex = -1;
            lane.settleUntilMs = now + SETTLE_MS;
            lane.justCorrected = !hard;
        } else if (now >= lane.settleUntilMs) {
            lane.justCorrected = false;
        }
        matchPlayState(lane);
    }

    private void open(Lane lane, int index, long offsetMs) {
        lane.openIndex = index;
        lane.openOffsetMs = offsetMs;
        lane.wantOffsetMs = offsetMs;
        lane.ready = false;
        lane.completedIndex = -1;
        lane.settleUntilMs = 0L;
        lane.justCorrected = false;
        boolean leads = lane == leader();
        if (leads) {
            switchStartedAtMs = SystemClock.elapsedRealtime();
        }
        cover(lane, 0);
        handler.removeCallbacks(lane.uncoverFallback);
        handler.postDelayed(lane.uncoverFallback, SHOW_VIDEO_TIMEOUT_MS);
        lane.player.open(lane.track.clip(index).path, offsetMs,
                playWhenReady && isShown(lane), !leads);
    }

    private void lanePrepared(Lane lane) {
        lane.ready = true;
        lane.player.setSpeed(SPEED_OPTIONS[speedIndex]);
        applyViewport(lane);
        if (lane == leader()) {
            consecutiveErrors = 0;
            if (switchStartedAtMs > 0) {
                AppLog.d(TAG, "切换耗时 · 准备完成: "
                        + (SystemClock.elapsedRealtime() - switchStartedAtMs) + "ms");
            }
            if (lane.wantOffsetMs != lane.openOffsetMs) {
                lane.player.seekTo(lane.wantOffsetMs);
            }
            long epoch = clockEpoch();
            for (Lane other : lanes) {
                if (other != lane && isShown(other)) {
                    place(other, epoch, false, true);
                }
            }
        } else {
            place(lane, clockEpoch(), false, true);
        }
        matchPlayState(lane);
        updatePlayPauseLabel();
    }

    private void laneCompleted(Lane lane) {
        if (lane == leader()) {
            RecordingTimeline.Session session = sessions.get(sessionIndex);
            PlaybackLead.AfterClip after = PlaybackLead.afterClip(lane == surround, lane.track,
                    lane.openIndex, session);
            if (after == PlaybackLead.AfterClip.END) {
                endOfSession(lane);
                return;
            }
            if (after == PlaybackLead.AfterClip.SURROUND) {
                long epoch = PlaybackLead.clamp(session,
                        lane.track.clip(lane.openIndex).endEpochMs());
                AppLog.i(TAG, "放大的 " + lane.slot + " 第 " + (lane.openIndex + 1)
                        + " 段之后此时没有录像：收回网格，环视从时间轴 "
                        + TimelineFormat.duration(session.positionAt(epoch)) + " 接着放");
                collapseAt(epoch);
                return;
            }
            int next = lane.openIndex + 1;
            targetEpochMs = lane.track.clip(next).startEpochMs;
            open(lane, next, 0L);
            return;
        }
        lane.completedIndex = lane.openIndex;
        place(lane, clockEpoch(), false, true);
    }

    private void endOfSession(Lane lead) {
        lead.completedIndex = lead.openIndex;
        playWhenReady = false;
        for (Lane other : lanes) {
            other.player.pause();
        }
        updatePlayPauseLabel();
    }

    private void laneFailed(Lane lane) {
        lane.ready = false;
        if (lane == leader() && lane != surround) {
            lane.failedIndex = lane.openIndex;
            cover(lane, R.string.player_lane_unplayable);
            collapse();
            return;
        }
        if (lane == leader()) {
            uncover(lane);
            if (++consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) {
                AppLog.e(TAG, "连续 " + consecutiveErrors + " 次播放出错，停止自动续播");
                Toast.makeText(TimelinePlayerActivity.this,
                        R.string.msg_segment_unplayable, Toast.LENGTH_LONG).show();
                consecutiveErrors = 0;
                return;
            }
            laneCompleted(lane);
            return;
        }
        lane.failedIndex = lane.openIndex;
        cover(lane, R.string.player_lane_unplayable);
    }

    private void matchPlayState(Lane lane) {
        boolean run = playWhenReady && isShown(lane)
                && lane.openIndex >= 0 && lane.openIndex != lane.completedIndex;
        if (run) {
            lane.player.play();
        } else {
            lane.player.pause();
        }
    }

    private void tick() {
        if (sessions.isEmpty()) {
            return;
        }
        updateLockButton();
        Lane lead = leader();
        if (!lead.ready || !lead.player.isPlaying()) {
            return;
        }
        targetEpochMs = clockEpoch();
        if (!userSeeking) {
            long position = timelinePosition();
            seekBar.setProgress((int) position);
            showPosition(position);
        }
        if (lead != surround && targetEpochMs >= sessions.get(sessionIndex).endEpochMs()) {
            AppLog.i(TAG, "放大的 " + lead.slot + " 放到了环视的末尾：这一条录制放完");
            endOfSession(lead);
            return;
        }
        for (Lane lane : lanes) {
            if (lane != lead && isShown(lane)) {
                place(lane, targetEpochMs, false, true);
            }
        }
    }

    private void cover(Lane lane, int text) {
        lane.cover.setText(text == 0 ? "" : getString(text));
        lane.cover.setVisibility(View.VISIBLE);
    }

    private void uncover(Lane lane) {
        handler.removeCallbacks(lane.uncoverFallback);
        if (lane.openIndex >= 0 && lane.openIndex != lane.failedIndex) {
            lane.cover.setVisibility(View.GONE);
        }
    }

    private void sendCurrentSegment() {
        Lane lane = expanded != null ? expanded : surround;
        if (sessions.isEmpty() || lane.openIndex < 0 || lane.openIndex >= lane.track.size()) {
            Toast.makeText(this, R.string.share_phone_no_file, Toast.LENGTH_SHORT).show();
            return;
        }
        int minutes = RecordSpecs.forCameraKey(this, CameraSlots.keyForSuffix(lane.slot)).segmentMinutes;
        String note = getString(R.string.share_video_segment_note,
                getString(R.string.share_minutes, minutes));
        com.kooo.evcam.share.PhoneShare.show(this,
                new File(lane.track.clip(lane.openIndex).path), note);
    }

    private void cycleSpeed() {
        speedIndex = (speedIndex + 1) % SPEED_OPTIONS.length;
        float speed = SPEED_OPTIONS[speedIndex];
        for (Lane lane : lanes) {
            lane.player.setSpeed(speed);
        }
        if (speedButton != null) {
            speedButton.setText(String.format(Locale.getDefault(), "%.1fx", speed));
        }
    }

    private void seekTimelineTo(long positionMs) {
        if (sessions.isEmpty()) {
            return;
        }
        long epoch = sessions.get(sessionIndex).epochAt(positionMs);
        seekEpoch(epoch, false);
        showPosition(positionMs);
    }

    private void seekEpoch(long epochMs, boolean exact) {
        long epoch = PlaybackLead.clamp(sessions.get(sessionIndex), epochMs);
        if (expanded != null && !leadsAt(expanded, epoch)) {
            collapseAt(epoch);
            return;
        }
        targetEpochMs = epoch;
        for (Lane lane : lanes) {
            if (isShown(lane)) {
                place(lane, epoch, true, exact || lane != leader());
            }
        }
    }

    private void togglePlayPause() {
        Lane lead = leader();
        playWhenReady = !lead.player.isPlaying();
        if (playWhenReady && lead.openIndex >= 0 && lead.openIndex == lead.completedIndex
                && !sessions.isEmpty()) {
            seekTimelineTo(0);
            updatePlayPauseLabel();
            return;
        }
        for (Lane lane : lanes) {
            matchPlayState(lane);
        }
        updatePlayPauseLabel();
    }

    private void setPlaying(boolean play) {
        playWhenReady = play;
        for (Lane lane : lanes) {
            matchPlayState(lane);
        }
        updatePlayPauseLabel();
    }

    private void updatePlayPauseLabel() {
        if (playPauseButton != null) {
            playPauseButton.setText(leader().player.isPlaying()
                    ? R.string.action_pause : R.string.action_play);
        }
    }

    private void showSessionActions(int index) {
        if (index < 0 || index >= sessions.size() || busyScanning()) {
            return;
        }
        RecordingTimeline.Session session = sessions.get(index);
        final List<LaneTrack.Clip> files = filesOf(index);
        String title = getResources().getQuantityString(R.plurals.player_session_title,
                session.segmentCount(),
                new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                        .format(new Date(session.startEpochMs)),
                session.segmentCount(),
                TimelineFormat.size(bytesOf(files)));
        com.kooo.evcam.ui.CamDialogs.show(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(title)
                .setItems(new CharSequence[]{getString(R.string.action_share_clip),
                        getString(R.string.action_delete_clip)}, (dialog, which) -> {
                    if (which == 0) {
                        shareFiles(files);
                    } else {
                        confirmDeleteSession(index, files);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null));
    }

    private List<LaneTrack.Clip> filesOf(int index) {
        List<LaneTrack.Clip> files = new ArrayList<>(LaneTrack.of(sessions.get(index)).clips());
        for (Lane lane : lanes) {
            if (lane != surround) {
                files.addAll(ownedBy(lane.slot, index).clips());
            }
        }
        return files;
    }

    private LaneTrack ownedBy(String slot, int index) {
        List<LaneTrack> owned = laneOwned.get(slot);
        return owned == null || index < 0 || index >= owned.size() ? LaneTrack.EMPTY : owned.get(index);
    }

    private long segmentMsOf(String slot) {
        return RecordSpecs.segmentMs(RecordSpecs.forCameraKey(getApplicationContext(),
                CameraSlots.keyForSuffix(slot)).segmentMinutes);
    }

    private static long bytesOf(List<LaneTrack.Clip> files) {
        long bytes = 0L;
        for (LaneTrack.Clip clip : files) {
            bytes += clip.sizeBytes;
        }
        return bytes;
    }

    private void shareFiles(List<LaneTrack.Clip> files) {
        ArrayList<Uri> uris = new ArrayList<>();
        for (LaneTrack.Clip clip : files) {
            File file = new File(clip.path);
            if (!file.exists()) {
                continue;
            }
            try {
                uris.add(FileProvider.getUriForFile(this,
                        getPackageName() + ".fileprovider", file));
            } catch (Exception e) {
                AppLog.w(TAG, "无法分享 " + clip.path + ": " + e);
            }
        }
        if (uris.isEmpty()) {
            Toast.makeText(this, R.string.msg_nothing_to_share, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(uris.size() > 1
                ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND);
        intent.setType("video/*");
        if (uris.size() > 1) {
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        } else {
            intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, getString(R.string.player_share_chooser)));
    }

    private void setSelecting(boolean on) {
        sessionAdapter.setSelectionMode(on);
        if (actionGroup != null) {
            actionGroup.setVisibility(on ? View.GONE : View.VISIBLE);
        }
        if (selectionGroup != null) {
            selectionGroup.setVisibility(on ? View.VISIBLE : View.GONE);
        }
        updateSelectedCount();
    }

    private void updateSelectedCount() {
        if (selectedCountText != null) {
            selectedCountText.setText(getString(R.string.msg_selected_n, sessionAdapter.chosenCount()));
        }
    }

    private void confirmDeleteChosen() {
        if (busyScanning()) {
            return;
        }
        List<Integer> indexes = sessionAdapter.chosenIndexes();
        if (indexes.isEmpty()) {
            Toast.makeText(this, R.string.msg_selected_none, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<LaneTrack.Clip> files = new ArrayList<>();
        for (int index : indexes) {
            if (index >= 0 && index < sessions.size()) {
                files.addAll(filesOf(index));
            }
        }
        com.kooo.evcam.ui.CamDialogs.showDestructive(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.player_delete_title)
                .setMessage(getResources().getQuantityString(R.plurals.player_delete_msg,
                        files.size(), files.size(), TimelineFormat.size(bytesOf(files))))
                .setPositiveButton(R.string.action_delete, (dialog, which) -> deleteChosen(files))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void deleteChosen(List<LaneTrack.Clip> files) {
        deleteClips(files, -1, () -> setSelecting(false));
    }

    private void confirmDeleteSession(int index, List<LaneTrack.Clip> files) {
        if (busyScanning()) {
            return;
        }
        com.kooo.evcam.ui.CamDialogs.showDestructive(new MaterialAlertDialogBuilder(this, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(R.string.player_delete_title)
                .setMessage(getResources().getQuantityString(R.plurals.player_delete_msg,
                        files.size(), files.size(), TimelineFormat.size(bytesOf(files))))
                .setPositiveButton(R.string.action_delete, (dialog, which) -> deleteSession(index, files))
                .setNegativeButton(R.string.action_cancel, null));
    }

    private void deleteSession(int index, List<LaneTrack.Clip> files) {
        deleteClips(files, index, null);
    }

    private void deleteClips(List<LaneTrack.Clip> clips, int session, Runnable after) {
        for (Lane lane : lanes) {
            resetLane(lane);
        }
        final List<File> files = new ArrayList<>();
        for (LaneTrack.Clip clip : clips) {
            files.add(new File(clip.path));
        }
        com.kooo.evcam.storage.FootageLocks.deleteUnlocked(this, StorageHelper.getVideoDir(getApplicationContext()),
                lockEnabled ? lockedVideos : java.util.Collections.<String>emptySet(), keep -> {
                    int deleted = 0;
                    int kept = 0;
                    for (File file : files) {
                        if (keep.contains(file.getName())) {
                            kept++;
                        } else if (file.exists() && file.delete()) {
                            deleted++;
                        }
                    }
                    return new int[] {deleted, kept};
                }, counts -> {
                    AppLog.i(TAG, (session < 0 ? "多选删除" : "删除时间轴 " + session) + "：" + counts[0] + "/" + files.size() + " 个文件，锁定的留下 " + counts[1] + " 个");
                    if (isDestroyed()) {
                        return;
                    }
                    Toast.makeText(this, deletedText(counts[0], counts[1]), Toast.LENGTH_SHORT).show();
                    if (after != null) {
                        after.run();
                    }
                    loadTimelines();
                });
    }

    private String deletedText(int deleted, int kept) {
        return getResources().getQuantityString(R.plurals.player_deleted, deleted, deleted)
                + (kept > 0 ? getResources().getQuantityString(R.plurals.msg_kept_locked, kept, kept) : "");
    }

    private List<File> filesHere() {
        List<File> files = new ArrayList<>();
        if (sessions.isEmpty()) {
            return files;
        }
        long epoch = clockEpoch();
        int segment = -1;
        for (Lane lane : lanes) {
            if (lane.track.isEmpty()) {
                continue;
            }
            LaneTrack.Hit hit = lane.track.at(epoch);
            if (hit == null) {
                LaneTrack.Hit next = lane.track.atOrAfter(epoch);
                if (next != null && next.clip.startEpochMs - epoch <= GAP_GRACE_MS) {
                    hit = next;
                }
            }
            if (hit != null) {
                files.add(new File(hit.clip.path));
                if (lane == surround) {
                    segment = hit.index;
                }
            }
        }
        if (segment < 0 || sessionIndex >= sessions.size()) {
            return files;
        }
        RecordingTimeline.Session session = sessions.get(sessionIndex);
        for (Lane lane : lanes) {
            if (lane == surround) {
                continue;
            }
            for (LaneTrack.Clip clip : lane.owned.attachedTo(session, segment).clips()) {
                File file = new File(clip.path);
                if (!files.contains(file)) {
                    files.add(file);
                }
            }
        }
        return files;
    }

    private static List<String> namesOf(List<File> files) {
        List<String> names = new ArrayList<>();
        for (File file : files) {
            names.add(file.getName());
        }
        return names;
    }

    private void toggleLockHere() {
        List<File> files = filesHere();
        if (files.isEmpty()) {
            Toast.makeText(this, R.string.msg_footage_nothing_here, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> names = namesOf(files);
        final boolean unlock = lockedVideos.containsAll(names);
        lockButton.setEnabled(false);
        com.kooo.evcam.storage.FootageLocks.set(files.get(0).getParentFile(), names, !unlock, ok -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            lockButton.setEnabled(true);
            if (!ok) {
                Toast.makeText(this, R.string.msg_footage_lock_failed, Toast.LENGTH_LONG).show();
                return;
            }
            if (unlock) {
                lockedVideos.removeAll(names);
            } else {
                lockedVideos.addAll(names);
            }
            AppLog.i(TAG, (unlock ? "解锁此刻：" : "锁定此刻：") + names.size() + " 个文件 " + names);
            Toast.makeText(this, getResources().getQuantityString(
                    unlock ? R.plurals.msg_footage_unlocked : R.plurals.msg_footage_locked,
                    names.size(), names.size()), Toast.LENGTH_SHORT).show();
            sessionAdapter.setLocked(lockedFlags());
            refreshLockViews();
        });
    }

    private void refreshLockViews() {
        updateLockedStrip();
        updateLockButton();
    }

    private void updateLockedStrip() {
        if (lockedStrip == null) {
            return;
        }
        if (!lockEnabled || sessions.isEmpty() || sessionIndex >= sessions.size()) {
            lockedStrip.setVisibility(View.GONE);
            return;
        }
        RecordingTimeline.Session session = sessions.get(sessionIndex);
        List<LaneTrack.Clip> clips = filesOf(sessionIndex);
        for (Lane lane : lanes) {
            clips.addAll(lane.track.clips());
        }
        java.util.Set<String> drawn = new java.util.HashSet<>();
        List<Long> ends = new ArrayList<>();
        for (LaneTrack.Clip clip : clips) {
            if (drawn.add(clip.path) && lockedVideos.contains(new File(clip.path).getName())) {
                long from = session.positionAt(clip.startEpochMs);
                long to = session.positionAt(clip.startEpochMs + clip.durationMs);
                ends.add(from);
                ends.add(Math.max(from, to));
            }
        }
        long[] ranges = new long[ends.size()];
        for (int i = 0; i < ranges.length; i++) {
            ranges[i] = ends.get(i);
        }
        lockedStrip.setRanges(ranges, session.totalDurationMs);
        lockedStrip.setVisibility(ranges.length > 0 ? View.VISIBLE : View.INVISIBLE);
    }

    private void updateLockButton() {
        if (lockButton == null) {
            return;
        }
        lockButton.setVisibility(lockEnabled && !sessions.isEmpty() ? View.VISIBLE : View.GONE);
        if (!lockEnabled || sessions.isEmpty()) {
            return;
        }
        List<File> files = filesHere();
        boolean locked = !files.isEmpty() && lockedVideos.containsAll(namesOf(files));
        lockButton.setText(locked ? R.string.action_unlock_footage : R.string.action_lock_footage);
    }

    private boolean[] lockedFlags() {
        boolean[] flags = new boolean[sessions.size()];
        if (!lockEnabled || lockedVideos.isEmpty()) {
            return flags;
        }
        for (int i = 0; i < flags.length; i++) {
            for (LaneTrack.Clip clip : filesOf(i)) {
                if (lockedVideos.contains(new File(clip.path).getName())) {
                    flags[i] = true;
                    break;
                }
            }
        }
        return flags;
    }

    private static final String STATE_SESSION_START = "sessionStart";

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_SESSION_START, sessions.isEmpty() ? pendingSessionStart
                : sessions.get(Math.max(0, Math.min(sessionIndex, sessions.size() - 1))).startEpochMs);
    }

    @Override
    public void onBackPressed() {
        if (drawer.closeIfOpen()) {
            return;
        }
        if (sessionAdapter != null && sessionAdapter.isSelectionMode()) {
            setSelecting(false);
            return;
        }
        if (expanded != null || zoomedCell != PlaybackViewport.NO_CELL) {
            collapse();
            return;
        }
        super.onBackPressed();
    }

    private void updateSessionInfo(RecordingTimeline.Session session) {
        String started = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date(session.startEpochMs));
        infoText.setText(getResources().getQuantityString(R.plurals.player_info,
                session.segmentCount(),
                sessionIndex + 1, sessions.size(), started,
                session.segmentCount(), TimelineFormat.duration(session.totalDurationMs)));
    }

    private void showPosition(long positionMs) {
        if (sessions.isEmpty()) {
            return;
        }
        RecordingTimeline.Session session = sessions.get(sessionIndex);
        positionText.setText(TimelineFormat.duration(positionMs) + " / "
                + TimelineFormat.duration(session.totalDurationMs));
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        for (Lane lane : lanes) {
            lane.player.pause();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!sessions.isEmpty()) {
            epochToRestore = clockEpoch();
        }
        for (Lane lane : lanes) {
            resetLane(lane);
        }
        resumeOnFocusGain = false;
        soundFocus.abandon();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (epochToRestore >= 0 && !sessions.isEmpty()) {
            long restore = epochToRestore;
            epochToRestore = -1L;
            playWhenReady = false;
            seekEpoch(restore, true);
            updatePlayPauseLabel();
        }
        if (!sessions.isEmpty()) {
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }
        if (!sessions.isEmpty() && com.kooo.evcam.storage.FootageLocks.enabled(this) != lockEnabled) {
            pendingSessionStart = sessions.get(sessionIndex).startEpochMs;
            loadTimelines();
        }
    }

    @Override
    protected void onDestroy() {
        scanRound++;
        handler.removeCallbacksAndMessages(null);
        if (lanes != null) {
            for (Lane lane : lanes) {
                lane.player.release();
            }
        }
        if (soundFocus != null) {
            soundFocus.abandon();
        }
        super.onDestroy();
    }
}
