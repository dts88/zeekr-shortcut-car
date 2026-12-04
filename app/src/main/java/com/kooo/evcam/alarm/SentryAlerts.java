/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 Fab (Fabbbrrr) - https://github.com/Fabbbrrr
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.alarm;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.R;
import com.kooo.evcam.UserExit;
import com.kooo.evcam.alarm.media.AlertPicture;
import com.kooo.evcam.alarm.media.PictureBudget;
import com.kooo.evcam.alarm.policy.AlertPolicy;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.camera.CameraKeeper;
import com.kooo.evcam.camera.CameraSlots;
import com.kooo.evcam.camera.MultiCameraManager;
import com.kooo.evcam.settings.Languages;
import com.kooo.evcam.telemetry.Readings;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.Telemetry;

import java.io.File;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SentryAlerts implements Telemetry.Listener {

    private static final String TAG = "SentryAlerts";

    static final long CONFIRM_MS = 2_000L;

    static final long PHOTO_WAIT_MS = 20_000L;

    private static final int MAX_SIDE_PX = 1280;

    private static final SentryAlerts INSTANCE = new SentryAlerts();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService sender = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "SentryAlerts");
        thread.setDaemon(true);
        return thread;
    });

    private final SentryWatch watch = new SentryWatch();
    private final AlertPolicy policy = new AlertPolicy(false);
    private Context app;
    private boolean watching;

    private SentryAlerts() {
    }

    public static void install(Context context) {
        settingsChanged(context);
    }

    public static void settingsChanged(Context context) {
        Context appContext = context.getApplicationContext();
        INSTANCE.main.post(() -> {
            INSTANCE.app = appContext;
            INSTANCE.update();
        });
    }

    private void update() {
        AlertStore store = AlertStore.of(app);
        boolean want = store.ready() && !UserExit.isExited(app);
        policy.setEnabled(want);
        policy.setConfigured(want);
        if (want == watching) {
            return;
        }
        watching = want;
        Telemetry telemetry = Telemetry.get();
        if (want) {
            watch.reset();
            telemetry.addListener(this);
            BlackBox.note("哨兵提醒：开始看哨兵（" + store.service() + (store.picture() ? "，附带画面" : "")
                    + "；只在熄屏持续录制正在录时发）");
            onReadingsChanged(telemetry.readings());
        } else {
            telemetry.removeListener(this);
            BlackBox.note("哨兵提醒：不再看（" + (UserExit.isExited(app) ? "用户退出了" : "关了") + "）");
        }
    }

    @Override
    public void onReadingsChanged(Readings readings) {
        if (!watching) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        Integer before = watch.reading();
        SentryWatch.Trigger trigger = watch.update(
                com.kooo.evcam.telemetry.Sentry.forDecisions(readings.code(Signal.SENTRY_MODE)));
        Integer after = watch.reading();
        if (after != null && !after.equals(before)) {
            BlackBox.note("哨兵提醒：哨兵读数 " + (before == null ? "?" : before) + " → " + after);
        }
        if (trigger == null) {
            return;
        }
        boolean alarm = trigger == SentryWatch.Trigger.ALARM;
        if (!recordingInDark()) {
            BlackBox.note("哨兵提醒：" + (alarm ? "哨兵报警" : "哨兵警戒") + "，熄屏持续录制没在录，不发");
            return;
        }
        policy.setParked(true);
        policy.setArmed(true);
        AlertPolicy.Decision decision = policy.decide(now);
        if (decision != AlertPolicy.Decision.ALLOW) {
            BlackBox.note("哨兵提醒：" + (alarm ? "哨兵报警" : "哨兵警戒") + "，不发（" + decision + "）");
            return;
        }
        new Firing(trigger, System.currentTimeMillis()).start();
    }

    private boolean recordingInDark() {
        try {
            return new AppConfig(app).isScreenOffKeepRecording() && CameraKeeper.get(app).isRecording();
        } catch (RuntimeException e) {
            AppLog.w(TAG, "recording state unavailable: " + e);
            return false;
        }
    }


    private final class Firing implements MultiCameraManager.PhotoCallback {
        private final SentryWatch.Trigger trigger;
        private final long atMs;
        private boolean photoDone;
        private File surround;
        private final Runnable photoTimeout = () -> {
            if (!photoDone) {
                BlackBox.note("哨兵提醒：拍照 " + PHOTO_WAIT_MS / 1000 + " 秒没回话，只发文字");
                photoDone = true;
                send();
            }
        };

        Firing(SentryWatch.Trigger trigger, long atMs) {
            this.trigger = trigger;
            this.atMs = atMs;
        }

        void start() {
            BlackBox.noteImportant("哨兵提醒：" + (trigger == SentryWatch.Trigger.ALARM ? "哨兵报警" : "哨兵警戒") + "，"
                    + CONFIRM_MS / 1000 + " 秒后再看一眼还布防不布防");
            main.postDelayed(this::confirmed, CONFIRM_MS);
        }

        private void confirmed() {
            if (!watching) {
                BlackBox.note("哨兵提醒：发之前提醒关了，不发");
                return;
            }
            if (!watch.armed()) {
                BlackBox.note("哨兵提醒：哨兵已不在布防（车解锁了），不发");
                return;
            }
            if (!recordingInDark()) {
                BlackBox.note("哨兵提醒：熄屏持续录制已不在录，不发");
                return;
            }
            AlertPolicy.Decision decision = policy.reserve(SystemClock.elapsedRealtime());
            if (decision != AlertPolicy.Decision.ALLOW) {
                BlackBox.note("哨兵提醒：不发（" + decision + "）");
                return;
            }
            if (!AlertStore.of(app).picture()) {
                photoDone = true;
                send();
                return;
            }
            boolean taken;
            try {
                taken = CameraKeeper.get(app).takePhoto(this);
            } catch (RuntimeException e) {
                AppLog.w(TAG, "photo request failed: " + e);
                taken = false;
            }
            if (taken) {
                if (!photoDone) {
                    main.postDelayed(photoTimeout, PHOTO_WAIT_MS);
                }
            } else if (!photoDone) {
                BlackBox.note("哨兵提醒：拍照没接（上一张还在拍），只发文字");
                photoDone = true;
                send();
            }
        }

        @Override
        public void onPhotoFiles(Map<String, File> files) {
            surround = files.get(CameraSlots.KEY_SURROUND);
        }

        @Override
        public void onPhotoResult(int saved, int pressed, int expected) {
            if (surround == null) {
                BlackBox.note("哨兵提醒：没拍到环视那一张（存下 " + saved + "/" + expected + " 路），只发文字");
            }
            photoFinished();
        }

        @Override
        public void onNoStorage() {
            BlackBox.note("哨兵提醒：没有 U 盘，拍不了照，只发文字");
            photoFinished();
        }

        private void photoFinished() {
            if (photoDone) {
                return;
            }
            photoDone = true;
            main.removeCallbacks(photoTimeout);
            send();
        }

        private void send() {
            AlertStore store = AlertStore.of(app);
            AlertChannel channel = store.channel();
            Context text = Languages.localized(app);
            String title = text.getString(R.string.sentry_alert_title);
            String body = text.getString(trigger == SentryWatch.Trigger.ALARM
                    ? R.string.sentry_alert_alarm : R.string.sentry_alert_alert, moment(atMs));
            File photo = surround;
            AppConfig config = new AppConfig(app);
            boolean straighten = config.isFisheyeCorrection();
            float fov = config.getFisheyeFov();
            String projection = config.getFisheyeProjection();
            sender.execute(() -> {
                AlertChannel.Result result;
                int pictureBytes = 0;
                try {
                    byte[] jpeg = photo == null ? null : picture(photo, straighten, fov, projection);
                    if (jpeg == null) {
                        result = channel.sendText(title, body);
                    } else {
                        result = channel.sendPhoto(title, body, jpeg);
                        if (result.ok) {
                            pictureBytes = jpeg.length;
                        } else if (result.kind != AlertChannel.Kind.NETWORK
                                && result.kind != AlertChannel.Kind.TIMEOUT) {
                            BlackBox.note("哨兵提醒：服务器不收图（" + result.kind + " " + result.httpCode
                                    + "），改发文字");
                            result = channel.sendText(title, body);
                        }
                    }
                } catch (RuntimeException e) {
                    result = AlertChannel.Result.fail(AlertChannel.Kind.NETWORK, 0, e.getClass().getSimpleName());
                }
                AlertChannel.Result outcome = result;
                int sentBytes = pictureBytes;
                main.post(() -> sent(outcome, sentBytes));
            });
        }

        private void sent(AlertChannel.Result result, int pictureBytes) {
            AlertStore.of(app).noteResult(System.currentTimeMillis(), result);
            if (result.ok) {
                BlackBox.noteImportant("哨兵提醒：已发送" + (pictureBytes > 0
                        ? "（附图 " + PictureBudget.size(pictureBytes) + "）" : "（文字）"));
            } else {
                policy.noteFailure(SystemClock.elapsedRealtime());
                BlackBox.noteImportant("哨兵提醒：发送失败 " + result.kind + " " + result.httpCode + " " + result.detail);
            }
        }
    }

    public interface TestReply {
        void done(AlertChannel.Result result);
    }

    public static void sendTest(Context context, TestReply reply) {
        Context appContext = context.getApplicationContext();
        AlertChannel channel = AlertStore.of(appContext).channel();
        Context text = Languages.localized(appContext);
        String title = text.getString(R.string.sentry_alert_title);
        String body = text.getString(R.string.sentry_alert_test, moment(System.currentTimeMillis()));
        INSTANCE.sender.execute(() -> {
            AlertChannel.Result result;
            try {
                result = channel.sendText(title, body);
            } catch (RuntimeException e) {
                result = AlertChannel.Result.fail(AlertChannel.Kind.NETWORK, 0, e.getClass().getSimpleName());
            }
            AlertChannel.Result outcome = result;
            BlackBox.note("哨兵提醒：发送测试" + (outcome.ok ? "，已发送"
                    : "，失败 " + outcome.kind + " " + outcome.httpCode + " " + outcome.detail));
            INSTANCE.main.post(() -> reply.done(outcome));
        });
    }

    public static String reason(Context context, AlertChannel.Kind kind, int httpCode) {
        if (kind == AlertChannel.Kind.TIMEOUT) {
            return context.getString(R.string.sentry_alerts_reason_timeout);
        }
        if (httpCode > 0) {
            return context.getString(R.string.sentry_alerts_reason_refused, httpCode);
        }
        return context.getString(R.string.sentry_alerts_reason_unreachable);
    }

    public static String moment(long atMs) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(new Date(atMs));
    }

    static byte[] picture(File file, boolean straighten, float fov, String projection) {
        Bitmap decoded = null;
        Bitmap straight = null;
        Bitmap stamped = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                BlackBox.note("哨兵提醒：照片读不出来（文件不在了，或者不是 JPEG），只发文字");
                return null;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, MAX_SIDE_PX);
            decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (decoded == null) {
                BlackBox.note("哨兵提醒：照片解不开，只发文字");
                return null;
            }
            straight = AlertPicture.straighten(decoded, straighten, fov, projection);
            stamped = AlertPicture.stamped(straight, shotAt(file));
            byte[] jpeg = AlertPicture.jpegUnder(stamped != null ? stamped : straight, PictureBudget.ALERT_BYTES);
            if (jpeg == null) {
                BlackBox.note("哨兵提醒：环视那一张压不进 " + PictureBudget.size(PictureBudget.ALERT_BYTES) + "，只发文字");
            }
            return jpeg;
        } catch (RuntimeException | OutOfMemoryError e) {
            AppLog.w(TAG, "could not make the alert picture: " + e);
            BlackBox.note("哨兵提醒：做图出错（" + e.getClass().getSimpleName() + "），只发文字");
            return null;
        } finally {
            if (stamped != null && stamped != straight) {
                stamped.recycle();
            }
            if (straight != null && straight != decoded) {
                straight.recycle();
            }
            if (decoded != null) {
                decoded.recycle();
            }
        }
    }

    static int sampleFor(int width, int height, int maxSide) {
        int sample = 1;
        while (Math.max(width, height) / sample > maxSide) {
            sample *= 2;
        }
        return sample;
    }

    static String shotAt(File file) {
        SimpleDateFormat out = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        String name = file.getName();
        if (name.length() >= 15) {
            try {
                SimpleDateFormat in = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT);
                in.setLenient(false);
                Date shot = in.parse(name.substring(0, 15));
                if (shot != null) {
                    return out.format(shot);
                }
            } catch (ParseException ignored) {
            }
        }
        return out.format(new Date(file.lastModified()));
    }
}
