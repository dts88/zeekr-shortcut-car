/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;


import com.kooo.evcam.AppLog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

public class CameraForegroundService extends Service {
    private static final String TAG = "CameraForegroundService";
    private static final String CHANNEL_ID = "camera_service_channel";
    private static final int NOTIFICATION_ID = 1001;
    

    private static volatile boolean isForegroundReady = false;
    private static volatile boolean startedWhileVisible = false;

    @Override
    public void onCreate() {
        super.onCreate();
        com.kooo.evcam.blackbox.BlackBox.attach(this, "Service:CameraForegroundService");
        com.kooo.evcam.blackbox.BlackBox.noteImportant("前台服务 CameraForegroundService onCreate");
        if (UserExit.blocks(this, "CameraForegroundService.onCreate")) {
            exitedIdle = true;
            return;
        }
        AppLog.d(TAG, "Service created");
        createNotificationChannel();
        
                
        startBlackBoxHeartbeat();
    }

    public static boolean isRunning() {
        return isForegroundReady;
    }

    public static boolean startedWhileVisible() {
        return isForegroundReady && startedWhileVisible;
    }

    private boolean exitedIdle;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (exitedIdle || UserExit.isExited(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (flags != 0 || intent == null) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant(
                    "CameraForegroundService onStartCommand flags=" + flags
                            + (intent == null ? " intent=null(sticky重启)" : "")
                            + " startId=" + startId);
        }
        AppLog.d(TAG, "Service started");
        
                
        com.kooo.evcam.camera.CameraKeeper keeper = com.kooo.evcam.camera.CameraKeeper.get(this);
        Notification notification = buildNotification(this,
                keeper.notificationTitle(), keeper.notificationContent());

        if (!startForegroundWithSound(notification)) {
            if (!isForegroundReady) {
                stopSelf();
            }
            return START_NOT_STICKY;
        }
        if (!keeper.foregroundServiceNeeded()) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("前台服务起来时已经不该在了（起的那一下之后停车了、停录了）：停掉");
            stop(this);
            return START_NOT_STICKY;
        }

        if (com.kooo.evcam.camera.StallWatch.isForeground()) {
            startedWhileVisible = true;
        }
        isForegroundReady = true;
        com.kooo.evcam.camera.CameraKeeper.factsChanged();
        if (com.kooo.evcam.screen.Parked.overlaysOwed() && !com.kooo.evcam.screen.ScreenState.dark()) {
            com.kooo.evcam.overlay.OverlayCoordinator.restoreAfterParking(this);
        }

        return START_NOT_STICKY;
    }

    private static volatile String foregroundTypes = "-";
    private static volatile boolean microphoneRefusedNoted;

    public static String foregroundTypes() {
        return foregroundTypes;
    }

    private boolean startForegroundWithSound(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && com.kooo.evcam.camera.FootageAudio.sourceFor(this, new AppConfig(this)) != null) {
            try {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                foregroundTypes = "camera|microphone";
                return true;
            } catch (RuntimeException e) {
                foregroundTypes = "manifest (microphone refused: " + e.getClass().getSimpleName() + ")";
                if (!microphoneRefusedNoted) {
                    microphoneRefusedNoted = true;
                    com.kooo.evcam.blackbox.BlackBox.noteImportant("前台服务带不上麦克风类型（" + e
                            + "）：照旧起，熄屏、后台时可能录不到声音");
                }
            }
        } else {
            foregroundTypes = "manifest";
        }
        try {
            startForeground(NOTIFICATION_ID, notification);
            return true;
        } catch (RuntimeException e) {
            foregroundTypes = "refused (" + e.getClass().getSimpleName() + ")";
            com.kooo.evcam.blackbox.BlackBox.noteImportant("前台服务进不了前台（" + e + "）：这一次不起，主界面到前台时再起");
            return false;
        }
    }

    private static final long BLACK_BOX_TICK_MS = 60_000L;
    private static final long BLACK_BOX_QUIET_MS = 10 * 60_000L;

    private boolean lastBeatRecording;
    private boolean lastBeatScreenOn;
    private boolean lastBeatAndroidOn;
    private long lastBeatAtMs;

    private final android.os.Handler blackBoxHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable blackBoxTick = new Runnable() {
        @Override
        public void run() {
            boolean recording = isRecordingNow();
            boolean screenOn = !com.kooo.evcam.screen.ScreenState.dark();
            boolean androidOn = com.kooo.evcam.screen.DisplayWatch.interactiveNow();
            long now = android.os.SystemClock.elapsedRealtime();
            if (lastBeatAtMs == 0 || recording != lastBeatRecording || screenOn != lastBeatScreenOn
                    || androidOn != lastBeatAndroidOn || now - lastBeatAtMs >= BLACK_BOX_QUIET_MS) {
                com.kooo.evcam.blackbox.BlackBox.note("心跳 recording=" + recording + " view="
                        + com.kooo.evcam.camera.CameraKeeper.get(CameraForegroundService.this).view()
                        + " screenOn=" + screenOn + " android=" + (androidOn ? "on" : "off"));
                lastBeatRecording = recording;
                lastBeatScreenOn = screenOn;
                lastBeatAndroidOn = androidOn;
                lastBeatAtMs = now;
            }
            com.kooo.evcam.blackbox.BlackBox.flushCountsIfDue();
            blackBoxHandler.postDelayed(this, BLACK_BOX_TICK_MS);
        }
    };

    private void startBlackBoxHeartbeat() {
        blackBoxHandler.removeCallbacks(blackBoxTick);
        blackBoxHandler.postDelayed(blackBoxTick, BLACK_BOX_TICK_MS);
    }

    private boolean isRecordingNow() {
        return com.kooo.evcam.camera.CameraKeeper.get(this).isRecording();
    }

    @Override
    public void onDestroy() {
        com.kooo.evcam.blackbox.BlackBox.noteImportant("CameraForegroundService onDestroy");
        blackBoxHandler.removeCallbacks(blackBoxTick);
        AppLog.d(TAG, "Service destroyed");
        isForegroundReady = false;
        startedWhileVisible = false;
        com.kooo.evcam.camera.CameraKeeper.factsChanged();

        super.onDestroy();
    }


    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        channel(this);
    }

    public static String channel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(context.getString(R.string.notif_channel_desc));
            channel.setShowBadge(false);

            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
        return CHANNEL_ID;
    }

    private static Notification buildNotification(Context context, String title, String content) {
        Intent notificationIntent = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                notificationIntent,
                PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(content)
                .setSmallIcon(R.drawable.ic_stat_app)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    public static void showText(Context context, String title, String content) {
        if (!isForegroundReady) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(context, title, content));
        }
    }

    public static void start(Context context) {
        if (UserExit.blocks(context, "CameraForegroundService.start")) {
            return;
        }
        Intent intent = new Intent(context, CameraForegroundService.class);
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.startForegroundService(intent);
                AppLog.d(TAG, "Starting foreground service");
            } catch (Exception e) {
                com.kooo.evcam.blackbox.BlackBox.noteImportant("startForegroundService 被拒: " + e.getClass().getSimpleName()
                        + " " + e.getMessage());
                AppLog.e(TAG, "启动前台服务失败: " + e.getMessage(), e);
                try {
                    context.startService(intent);
                    AppLog.d(TAG, "尝试普通服务启动");
                } catch (Exception e2) {
                    AppLog.e(TAG, "普通启动也失败: " + e2.getMessage(), e2);
                }
            }
        } else {
            context.startService(intent);
            AppLog.d(TAG, "Starting service");
        }
    }

    public static void stop(Context context) {
        isForegroundReady = false;
        startedWhileVisible = false;
        Intent intent = new Intent(context, CameraForegroundService.class);
        context.stopService(intent);
        AppLog.d(TAG, "Stopping foreground service");
    }
}
