/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.view.Display;

import java.util.ArrayList;
import java.util.List;

public final class ClusterScreen {

    public static final int NONE = -1;

    static final int WIDTH = 2560;
    static final int HEIGHT = 536;

    public static final int MAP_LEFT = 1750;
    public static final int MAP_TOP = 116;
    public static final int MAP_WIDTH = 500;
    public static final int MAP_HEIGHT = 340;
    static final int OVERSCAN = 24;

    public interface Listener {
        void onSideViewShowing(boolean showing);
    }

    private static final List<Listener> LISTENERS = new ArrayList<>();
    private static boolean sideViewShowing;

    private ClusterScreen() {
    }

    public static int find(List<HudScreen.Candidate> displays) {
        for (HudScreen.Candidate c : displays) {
            if (c.on && c.id != HudScreen.DEFAULT_DISPLAY_ID && c.width == WIDTH && c.height == HEIGHT) {
                return c.id;
            }
        }
        return NONE;
    }

    public static Display find(Context context) {
        Display[] displays = HudScreen.displays(context);
        int id = find(HudScreen.candidates(displays));
        if (id == NONE) {
            return null;
        }
        for (Display d : displays) {
            if (d.getDisplayId() == id) {
                return d;
            }
        }
        return null;
    }

    static HudPicture.Rect sideViewRect(int width, int height) {
        int left = Math.max(0, MAP_LEFT - OVERSCAN);
        int top = Math.max(0, MAP_TOP - OVERSCAN);
        int right = MAP_LEFT + MAP_WIDTH + OVERSCAN;
        int bottom = MAP_TOP + MAP_HEIGHT + OVERSCAN;
        if (width > 0) {
            right = Math.min(width, right);
        }
        if (height > 0) {
            bottom = Math.min(height, bottom);
        }
        return new HudPicture.Rect(left, top, right - left, bottom - top);
    }

    public static boolean sideViewShowing() {
        return sideViewShowing;
    }

    public static void setSideViewShowing(boolean showing) {
        if (sideViewShowing == showing) {
            return;
        }
        sideViewShowing = showing;
        for (Listener listener : new ArrayList<>(LISTENERS)) {
            listener.onSideViewShowing(showing);
        }
    }

    public static void addListener(Listener listener) {
        if (!LISTENERS.contains(listener)) {
            LISTENERS.add(listener);
        }
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }
}
