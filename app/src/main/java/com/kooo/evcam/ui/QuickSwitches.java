/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;
import com.kooo.evcam.WakeUpHelper;
import com.kooo.evcam.overlay.OverlayCoordinator;
import com.kooo.evcam.settings.SettingsRegistry;

public class QuickSwitches extends LinearLayout {

    private static final int MIRROR = 0;
    private static final int SIDE_VIEW = 1;
    private static final int DRIVE_SOUND = 2;
    private static final int FISHEYE = 3;

    private static final int[] NAMES = {R.string.set_section_rearview, R.string.set_side_view_title,
            R.string.dev_drive_sound_title, R.string.set_rearview_fisheye_title};

    private final AppConfig config;
    private final TextView[] states = new TextView[NAMES.length];
    private final View[] leds = new View[NAMES.length];
    private final View[] tiles = new View[NAMES.length];
    private SharedPreferences.OnSharedPreferenceChangeListener listener;

    public QuickSwitches(Context context) {
        this(context, null);
    }

    public QuickSwitches(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        config = new AppConfig(context);
        LayoutInflater inflater = LayoutInflater.from(context);
        int gap = Math.round(8 * getResources().getDisplayMetrics().density);
        LinearLayout row = null;
        for (int i = 0; i < NAMES.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(context);
                row.setOrientation(HORIZONTAL);
                row.setBaselineAligned(false);
                LayoutParams rowParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
                rowParams.topMargin = i == 0 ? 0 : gap;
                addView(row, rowParams);
            }
            View tile = inflater.inflate(R.layout.item_quick_switch, row, false);
            LayoutParams params = new LayoutParams(0, tile.getLayoutParams().height, 1f);
            if (i % 2 == 1) {
                params.setMarginStart(gap);
            }
            ((TextView) tile.findViewById(R.id.quick_name)).setText(NAMES[i]);
            states[i] = tile.findViewById(R.id.quick_state);
            leds[i] = tile.findViewById(R.id.quick_led);
            tiles[i] = tile;
            final int which = i;
            tile.setOnClickListener(v -> toggle(which));
            row.addView(tile, params);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refresh();
        listener = config.onQuickSwitchesChanged(this::refresh);
    }

    @Override
    protected void onDetachedFromWindow() {
        config.removeChangeListener(listener);
        listener = null;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && states[0] != null) {
            refresh();
        }
    }

    private void toggle(int which) {
        Context context = getContext();
        boolean on;
        switch (which) {
            case MIRROR:
                on = !config.isRearViewEnabled();
                if (!overlay(OverlayCoordinator.setRearViewEnabled(context, on))) {
                    return;
                }
                if (on) {
                    Toast.makeText(context, R.string.msg_rearview_on, Toast.LENGTH_SHORT).show();
                    RearViewGuide.showOnce(activity());
                }
                break;
            case SIDE_VIEW:
                on = !config.isSideViewEnabled();
                if (!overlay(OverlayCoordinator.setSideViewEnabled(context, on))) {
                    return;
                }
                break;
            case DRIVE_SOUND:
                on = !config.isDriveSoundEnabled();
                config.setDriveSoundEnabled(on);
                com.kooo.evcam.sound.DriveSound.refresh(context);
                break;
            default:
                on = !config.isFisheyeCorrection();
                config.setFisheyeCorrection(on);
        }
        com.kooo.evcam.blackbox.BlackBox.noteImportant(
                "开关变更: 主界面 → " + context.getString(NAMES[which]) + (on ? " 开" : " 关"));
        refresh();
    }

    private boolean overlay(boolean applied) {
        if (!applied) {
            Toast.makeText(getContext(), R.string.msg_need_overlay, Toast.LENGTH_SHORT).show();
            WakeUpHelper.requestOverlayPermission(getContext());
        }
        return applied;
    }

    private void refresh() {
        boolean mirror = config.isRearViewEnabled();
        show(MIRROR, mirror, mirror ? SettingsRegistry.REARVIEW_VIEWS.label(getContext(), config.getRearViewViews().key)
                : getContext().getString(R.string.opt_off));
        boolean side = config.isSideViewEnabled();
        show(SIDE_VIEW, side, side ? SettingsRegistry.SIDE_VIEW_MODE.label(getContext(), config.getSideViewMode())
                : getContext().getString(R.string.opt_off));
        show(DRIVE_SOUND, config.isDriveSoundEnabled(), null);
        show(FISHEYE, config.isFisheyeCorrection(), null);
    }

    private void show(int which, boolean on, CharSequence text) {
        states[which].setText(text != null ? text : getContext().getString(on ? R.string.quick_on : R.string.quick_off));
        leds[which].setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(getContext(), on ? R.color.energy : R.color.text_tertiary)));
        tiles[which].setSelected(on);
    }

    private Activity activity() {
        Context context = getContext();
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
