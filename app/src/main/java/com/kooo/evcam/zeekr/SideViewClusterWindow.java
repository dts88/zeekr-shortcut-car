/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

import com.kooo.evcam.AppConfig;

public class SideViewClusterWindow extends SideViewHudWindow {

    public SideViewClusterWindow(Context context, AppConfig appConfig, Display display) {
        super(context, appConfig, display);
    }

    @Override
    protected boolean cluster() {
        return true;
    }

    @Override
    protected HudPicture.Rect pictureRect(int width, int height, int side) {
        return ClusterScreen.sideViewRect(width, height);
    }

    @Override
    protected int contrast(boolean night) {
        return 100;
    }

    @Override
    protected boolean mirror() {
        return false;
    }

    @Override
    protected int edgeFade() {
        return 0;
    }

    @Override
    protected float opacity(boolean night) {
        return 1f;
    }

    @Override
    protected void placeWindow(Window window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    @Override
    protected int presentationTheme() {
        return android.R.style.Theme_Translucent_NoTitleBar;
    }

    @Override
    public void attachHidden(int side) {
        super.attachHidden(side);
        report();
    }

    @Override
    public void show(int side) {
        super.show(side);
        report();
    }

    @Override
    public void conceal(int side) {
        super.conceal(side);
        report();
    }

    @Override
    public void detach() {
        super.detach();
        report();
    }

    private void report() {
        ClusterScreen.setSideViewShowing(isShowing());
    }
}
