/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Canvas;
import android.graphics.Paint;

final class SideViewEdge {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int left = SideViewAlert.NONE;
    private int right = SideViewAlert.NONE;
    private boolean bright = true;

    SideViewEdge() {
        paint.setStyle(Paint.Style.STROKE);
    }

    boolean set(int side, int level) {
        int before = level(side);
        if (before == level) {
            return false;
        }
        if (side == LaneCycle.LEFT) {
            left = level;
        } else {
            right = level;
        }
        if (SideViewAlert.blinks(level) && !SideViewAlert.blinks(before)) {
            bright = true;
        }
        return true;
    }

    int level(int side) {
        return side == LaneCycle.LEFT ? left : right;
    }

    boolean tick(boolean leftShown, boolean rightShown) {
        boolean blinking = leftShown && SideViewAlert.blinks(left)
                || rightShown && SideViewAlert.blinks(right);
        if (!blinking) {
            bright = true;
            return false;
        }
        bright = !bright;
        return true;
    }

    void draw(Canvas canvas, int side, float width, float height, float strokePx) {
        int color = SideViewAlert.color(level(side), bright);
        if (color == 0 || width <= strokePx || height <= strokePx) {
            return;
        }
        paint.setColor(color);
        paint.setStrokeWidth(strokePx);
        float half = strokePx / 2f;
        canvas.drawRect(half, half, width - half, height - half, paint);
    }

    String describe(int side) {
        int level = level(side);
        if (level == SideViewAlert.NONE) {
            return "none";
        }
        return (level == SideViewAlert.WARNING ? "red" : "yellow") + (SideViewAlert.blinks(level) ? "+blink" : "");
    }
}
