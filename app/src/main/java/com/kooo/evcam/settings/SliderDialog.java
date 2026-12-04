/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.kooo.evcam.R;
import com.kooo.evcam.ui.CamDialogs;

import java.util.List;

final class SliderDialog {

    private static final float DISABLED_ALPHA = 0.38f;

    interface Apply {
        void set(int value);
    }

    static final class Slider {
        final CharSequence label;
        final int min;
        final int max;
        final int start;
        final String unit;
        final CharSequence note;
        final boolean enabled;
        final boolean continuous;
        final Apply apply;
        private Apply watch;
        private SeekBar bar;

        Slider(CharSequence label, int min, int max, int start, String unit, CharSequence note,
               boolean enabled, boolean continuous, Apply apply) {
            this.label = label;
            this.min = min;
            this.max = Math.max(min, max);
            this.start = Math.max(min, Math.min(this.max, start));
            this.unit = unit;
            this.note = note;
            this.enabled = enabled;
            this.continuous = continuous;
            this.apply = apply;
        }

        int value() {
            return bar != null ? min + bar.getProgress() : start;
        }

        Slider watch(Apply onMove) {
            watch = onMove;
            return this;
        }
    }

    private SliderDialog() {
    }

    static void show(Context context, CharSequence title, List<Slider> sliders, Runnable onSaved) {
        show(context, title, null, null, sliders, onSaved);
    }

    static void show(Context context, CharSequence title, @androidx.annotation.Nullable CharSequence note,
                     @androidx.annotation.Nullable View sketch, List<Slider> sliders, Runnable onSaved) {
        int pad = dp(context, 24);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        if (note != null) {
            box.addView(CamDialogs.note(context, note));
        }
        if (sketch == null) {
            for (Slider slider : sliders) {
                box.addView(block(context, slider));
            }
        } else {
            LinearLayout.LayoutParams above = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            above.topMargin = dp(context, 12);
            above.bottomMargin = dp(context, 8);
            box.addView(sketch, above);
            LinearLayout row = null;
            for (int i = 0; i < sliders.size(); i++) {
                if (i % 2 == 0) {
                    row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setBaselineAligned(false);
                    box.addView(row);
                }
                LinearLayout.LayoutParams cell =
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i % 2 == 1) {
                    cell.setMarginStart(pad);
                }
                row.addView(block(context, sliders.get(i)), cell);
            }
            if (row != null && sliders.size() % 2 == 1) {
                LinearLayout.LayoutParams blank = new LinearLayout.LayoutParams(0, 0, 1f);
                blank.setMarginStart(pad);
                row.addView(new View(context), blank);
            }
        }
        View content = box;
        if (sketch != null) {
            android.widget.ScrollView scroll = new android.widget.ScrollView(context);
            scroll.addView(box);
            content = scroll;
        }
        final boolean[] saved = {false};
        androidx.appcompat.app.AlertDialog shown = CamDialogs.show(
                new MaterialAlertDialogBuilder(context, R.style.Theme_Cam_MaterialAlertDialog)
                .setTitle(title)
                .setView(content)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    saved[0] = true;
                    for (Slider slider : sliders) {
                        if (slider.enabled) {
                            slider.apply.set(slider.value());
                        }
                    }
                    if (onSaved != null) {
                        onSaved.run();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .setOnDismissListener(dialog -> {
                    if (saved[0]) {
                        return;
                    }
                    for (Slider slider : sliders) {
                        if (slider.enabled && slider.value() != slider.start) {
                            slider.apply.set(slider.start);
                        }
                    }
                }));
        if (sketch != null && shown != null && shown.getWindow() != null) {
            int screen = context.getResources().getDisplayMetrics().widthPixels;
            shown.getWindow().setLayout(Math.min(dp(context, 1120), screen - dp(context, 96)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    static View block(Context context, Slider slider) {
        LinearLayout block = new LinearLayout(context);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(context, 8), 0, dp(context, 8));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(context);
        label.setTextAppearance(R.style.TextAppearance_Cam_Body);
        label.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        if (slider.label != null) {
            label.setText(slider.label);
        }
        header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = new TextView(context);
        value.setTextAppearance(R.style.TextAppearance_Cam_Body);
        value.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        value.setText(slider.start + slider.unit);
        header.addView(value);
        block.addView(header);

        SeekBar bar = new SeekBar(context);
        bar.setMax(slider.max - slider.min);
        bar.setProgress(slider.start - slider.min);
        bar.setPadding(0, dp(context, 14), 0, dp(context, 14));
        bar.setEnabled(slider.enabled);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText((slider.min + progress) + slider.unit);
                if (slider.watch != null) {
                    slider.watch.set(slider.min + progress);
                }
                if (fromUser && slider.continuous) {
                    slider.apply.set(slider.min + progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (!slider.continuous) {
                    slider.apply.set(slider.min + seekBar.getProgress());
                }
            }
        });
        slider.bar = bar;
        block.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (slider.note != null) {
            block.addView(CamDialogs.note(context, slider.note));
        }
        if (!slider.enabled) {
            block.setAlpha(DISABLED_ALPHA);
        }
        return block;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
