/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.navigation.NavigationView;
import com.kooo.evcam.AppConfig;
import com.kooo.evcam.MainActivity;
import com.kooo.evcam.R;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.overlay.OverlayCoordinator;

public final class NavDrawer {

    public interface Host {
        void onNavigate(int itemId);
    }

    private final Activity activity;
    private final DrawerLayout layout;
    private final NavigationView menu;

    private NavDrawer(Activity activity) {
        this.activity = activity;
        layout = activity.findViewById(R.id.drawer_layout);
        menu = activity.findViewById(R.id.nav_view);
    }

    public static NavDrawer attach(Activity activity, int current, Host host) {
        NavDrawer drawer = new NavDrawer(activity);
        drawer.wire(host);
        drawer.select(current);
        return drawer;
    }

    public static NavDrawer attachToPlayback(Activity activity, int current) {
        return attach(activity, current, itemId -> {
            if (itemId == current) {
                return;
            }
            if (itemId == R.id.nav_about) {
                activity.startActivity(new Intent(activity, com.kooo.evcam.zeekr.AboutActivity.class));
            } else if (itemId == R.id.nav_playback || itemId == R.id.nav_photo_playback) {
                activity.startActivity(new Intent(activity, itemId == R.id.nav_playback
                        ? com.kooo.evcam.zeekr.TimelinePlayerActivity.class
                        : com.kooo.evcam.playback.PhotoPlaybackActivity.class));
                activity.finish();
            } else {
                activity.startActivity(new Intent(activity, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(MainActivity.EXTRA_NAV_ITEM, itemId));
                activity.finish();
            }
        });
    }

    private void wire(Host host) {
        showVersion();
        menu.setNavigationItemSelectedListener(item -> {
            int itemId = item.getItemId();
            host.onNavigate(itemId);
            layout.closeDrawer(Gravity.LEFT);
            return false;
        });
    }

    public void toggle() {
        if (layout.isDrawerOpen(Gravity.LEFT)) {
            layout.closeDrawer(Gravity.LEFT);
        } else {
            layout.openDrawer(Gravity.LEFT);
        }
    }

    public void open() {
        layout.openDrawer(Gravity.LEFT);
    }

    public void setLocked(boolean locked) {
        layout.setDrawerLockMode(locked ? DrawerLayout.LOCK_MODE_LOCKED_CLOSED : DrawerLayout.LOCK_MODE_UNLOCKED);
    }

    public boolean closeIfOpen() {
        if (!layout.isDrawerOpen(Gravity.LEFT)) {
            return false;
        }
        layout.closeDrawer(Gravity.LEFT);
        return true;
    }

    public void select(int itemId) {
        Menu items = menu.getMenu();
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.getItem(i);
            item.setChecked(false);
            if (item.hasSubMenu()) {
                SubMenu subMenu = item.getSubMenu();
                for (int j = 0; j < subMenu.size(); j++) {
                    subMenu.getItem(j).setChecked(false);
                }
            }
        }
        menu.setCheckedItem(itemId);
    }

    private void showVersion() {
        View header = menu.getHeaderView(0);
        TextView version = header != null ? header.findViewById(R.id.nav_header_version) : null;
        if (version == null) {
            return;
        }
        try {
            String name = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
            version.setText(activity.getString(R.string.nav_header_version, name));
        } catch (Exception e) {
        }
    }

}
