/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.content.Context;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.blackbox.BlackBox;
import com.kooo.evcam.profile.CameraProfile;
import com.kooo.evcam.profile.Profile;
import com.kooo.evcam.profile.ProfileSizes;
import com.kooo.evcam.profile.ProfileStore;

public final class FrontCabinOneShot {

    public static final boolean ACTIVE = true;

    public static final String ROLE = ProfileSizes.roleForCameraKey(CameraSlots.KEY_CABIN_FRONT);

    private FrontCabinOneShot() {
    }

    static boolean frontCabinOff(Profile profile) {
        CameraProfile front = profile.camera(ROLE);
        if (front == null || !front.enabled) {
            return false;
        }
        front.enabled = false;
        return true;
    }

    public static void settleAtStart(Context app) {
        if (!ACTIVE) {
            return;
        }
        AppConfig config = new AppConfig(app);
        String id = config.getFrontCabinInUse();
        if (id == null) {
            return;
        }
        if (switchOff(app, id)) {
            BlackBox.noteImportant("前座舱只用一次：上一次运行带着前座舱、没等到离车就结束了，配置「" + id
                    + "」里的前座舱开关已关掉，这次启动不带前座舱");
        }
        config.setFrontCabinInUse(null);
    }

    static void built(Context app, Profile profile, boolean withFrontCabin) {
        if (!ACTIVE || profile == null) {
            return;
        }
        AppConfig config = new AppConfig(app);
        String marked = config.getFrontCabinInUse();
        if (marked != null && !marked.equals(profile.id) && switchOff(app, marked)) {
            BlackBox.noteImportant("前座舱只用一次：换成配置「" + profile.id + "」，配置「" + marked
                    + "」里的前座舱这一次用完了，开关已关掉");
        }
        config.setFrontCabinInUse(withFrontCabin ? profile.id : null);
    }

    static Profile retire(Context app, Profile running) {
        AppConfig config = new AppConfig(app);
        String id = running != null ? running.id : config.getFrontCabinInUse();
        if (id != null) {
            switchOff(app, id);
        }
        config.setFrontCabinInUse(null);
        if (running == null) {
            return null;
        }
        Profile off = Profile.fromMap(running.toMap());
        frontCabinOff(off);
        return off;
    }

    private static boolean switchOff(Context app, String id) {
        ProfileStore store = new ProfileStore(app);
        Profile profile = store.load(id);
        if (profile.cameras.isEmpty() || !frontCabinOff(profile)) {
            return false;
        }
        store.saveNow(profile);
        return true;
    }
}
