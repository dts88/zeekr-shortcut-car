/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.view.Display;

import java.util.ArrayList;
import java.util.List;

public final class HudScreen {

    public static final int NONE = -1;

    static final int DEFAULT_DISPLAY_ID = 0;
    static final int WIDTH = 1440;
    static final int HEIGHT = 480;
    static final int FALLBACK_ID = 3;
    static final int CLUSTER_WIDTH = ClusterScreen.WIDTH;
    static final int CLUSTER_HEIGHT = ClusterScreen.HEIGHT;

    private HudScreen() {
    }

    public static final class Candidate {
        final int id;
        final int width;
        final int height;
        final boolean on;

        public Candidate(int id, int width, int height, boolean on) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.on = on;
        }
    }

    public static int find(List<Candidate> displays) {
        int bySize = findBySize(displays);
        if (bySize != NONE) {
            return bySize;
        }
        for (Candidate c : displays) {
            if (c.on && c.id == FALLBACK_ID && !(c.width == CLUSTER_WIDTH && c.height == CLUSTER_HEIGHT)) {
                return c.id;
            }
        }
        return NONE;
    }

    public static int findBySize(List<Candidate> displays) {
        for (Candidate c : displays) {
            if (c.on && c.id != DEFAULT_DISPLAY_ID && c.width == WIDTH && c.height == HEIGHT) {
                return c.id;
            }
        }
        return NONE;
    }

    public static Display find(Context context) {
        Display[] displays = displays(context);
        int id = find(candidates(displays));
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

    public static List<Candidate> candidatesNow(Context context) {
        return candidates(displays(context));
    }

    static Display[] displays(Context context) {
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) {
            return new Display[0];
        }
        try {
            return dm.getDisplays();
        } catch (RuntimeException e) {
            return new Display[0];
        }
    }

    static List<Candidate> candidates(Display[] displays) {
        List<Candidate> list = new ArrayList<>();
        for (Display d : displays) {
            Point size = new Point();
            try {
                d.getRealSize(size);
            } catch (RuntimeException ignored) {
            }
            list.add(new Candidate(d.getDisplayId(), size.x, size.y, d.getState() == Display.STATE_ON));
        }
        return list;
    }
}
