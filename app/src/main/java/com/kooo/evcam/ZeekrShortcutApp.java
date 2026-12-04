/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam;

import android.app.Application;
import android.content.res.Configuration;

import androidx.annotation.NonNull;

import com.kooo.evcam.camera.StallWatch;
import com.kooo.evcam.settings.Languages;

public class ZeekrShortcutApp extends Application {

    private Configuration lastConfig;

    @Override
    public void onCreate() {
        super.onCreate();
        com.kooo.evcam.settings.DeveloperMode.init(this);
        lastConfig = new Configuration(getResources().getConfiguration());
        com.kooo.evcam.blackbox.BlackBox.attach(this, "Application");
        AppLog.installCrashHandler(this);
        com.kooo.evcam.recovery.CrashHold.atProcessStart(this);
        com.kooo.evcam.camera.FrontCabinOneShot.settleAtStart(this);
        com.kooo.evcam.blackbox.VolumeEvents.register(this);
        com.kooo.evcam.screen.ScreenState.install(this);
        com.kooo.evcam.screen.OpenScreens.install(this);
        com.kooo.evcam.screen.Parked.install(this);
        com.kooo.evcam.camera.ChannelFacts.install(this);
        com.kooo.evcam.sound.DriveSound.install(this);
        com.kooo.evcam.button.SmartButtons.install(this);
        com.kooo.evcam.alarm.SentryAlerts.install(this);
        com.kooo.evcam.automation.Automations.install(this);
        com.kooo.evcam.camera.CameraKeeper keeper = com.kooo.evcam.camera.CameraKeeper.get(this);
        if (com.kooo.evcam.blackbox.BlackBox.rebootedSinceLastRun()) {
            keeper.newTrip("reboot");
            com.kooo.evcam.blackbox.BlackBox.noteImportant("车机重启过：这一趟的录像选择清零（规格 §2.5）");
        }
        com.kooo.evcam.camera.StepLog.loadHistory(this);
        AppConfig config = new AppConfig(this);
        config.forgetRetiredKeys();
        Languages.apply(config.getLanguageMode());
        StallWatch.start(this);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Configuration old = lastConfig;
        lastConfig = new Configuration(newConfig);
        if (old != null) {
            com.kooo.evcam.blackbox.BlackBox.noteImportant("配置变化：" + describeChange(old, newConfig));
        }
        if (old == null || !old.getLocales().equals(newConfig.getLocales())) {
            Languages.apply(new AppConfig(this).getLanguageMode());
        }
    }

    static String describeChange(Configuration a, Configuration b) {
        StringBuilder sb = new StringBuilder();
        int nightA = a.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        int nightB = b.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (nightA != nightB) {
            sb.append(" night ").append(nightA == Configuration.UI_MODE_NIGHT_YES ? "on" : "off")
                    .append("->").append(nightB == Configuration.UI_MODE_NIGHT_YES ? "on" : "off");
        }
        if (a.screenWidthDp != b.screenWidthDp || a.screenHeightDp != b.screenHeightDp) {
            sb.append(" screen ").append(a.screenWidthDp).append('x').append(a.screenHeightDp)
                    .append("dp->").append(b.screenWidthDp).append('x').append(b.screenHeightDp).append("dp");
        }
        if (a.densityDpi != b.densityDpi) {
            sb.append(" density ").append(a.densityDpi).append("->").append(b.densityDpi);
        }
        if (a.orientation != b.orientation) {
            sb.append(" orientation ").append(a.orientation).append("->").append(b.orientation);
        }
        if (a.fontScale != b.fontScale) {
            sb.append(" fontScale ").append(a.fontScale).append("->").append(b.fontScale);
        }
        if (!a.getLocales().equals(b.getLocales())) {
            sb.append(" locale ").append(a.getLocales().toLanguageTags())
                    .append("->").append(b.getLocales().toLanguageTags());
        }
        sb.append(" (diff=0x").append(Integer.toHexString(a.diff(b))).append(')');
        return sb.toString().trim();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        AppLog.w("App", "onTrimMemory level " + level);
        com.kooo.evcam.screen.Parked.memoryTight(level);
    }
}
