/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.kooo.evcam.R;

public final class CamDialogs {

    private static final int BUTTON_HEIGHT_DP = 52;
    private static final int BUTTON_MIN_WIDTH_DP = 120;
    private static final int BUTTON_PADDING_DP = 24;
    private static final int BUTTON_GAP_DP = 12;
    private static final int BUTTON_BAR_PADDING_DP = 12;
    private static final int INPUT_HEIGHT_DP = 56;
    private static final int INPUT_PADDING_H_DP = 16;
    private static final int INPUT_PADDING_V_DP = 14;
    private static final int CORNER_DP = 10;

    private CamDialogs() {
    }

    public static EditText input(Context context) {
        EditText input = new EditText(context);
        float density = context.getResources().getDisplayMetrics().density;
        input.setBackgroundResource(R.drawable.bg_dialog_input);
        input.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        input.setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimension(R.dimen.text_row));
        int horizontal = Math.round(INPUT_PADDING_H_DP * density);
        int vertical = Math.round(INPUT_PADDING_V_DP * density);
        input.setPadding(horizontal, vertical, horizontal, vertical);
        input.setMinHeight(Math.round(INPUT_HEIGHT_DP * density));
        return input;
    }

    public static TextView note(Context context, CharSequence text) {
        TextView note = new TextView(context);
        note.setTextAppearance(R.style.TextAppearance_Cam_Caption);
        note.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        note.setText(text);
        return note;
    }

    public static androidx.appcompat.app.AlertDialog show(
            androidx.appcompat.app.AlertDialog.Builder builder) {
        return showNow(style(builder.create(), false));
    }

    public static androidx.appcompat.app.AlertDialog showDestructive(
            androidx.appcompat.app.AlertDialog.Builder builder) {
        return showNow(style(builder.create(), true));
    }

    public static <T extends Dialog> T style(T dialog) {
        return style(dialog, false);
    }

    public static <T extends Dialog> T styleDestructive(T dialog) {
        return style(dialog, true);
    }

    private static <T extends Dialog> T style(T dialog, boolean destructive) {
        if (dialog != null) {
            dialog.setOnShowListener(d -> paintButtons(dialog, destructive));
            android.view.Window window = dialog.getWindow();
            if (window != null && !MotionPolicy.decorative(dialog.getContext())) {
                window.setWindowAnimations(R.style.Animation_Cam_None);
            }
        }
        return dialog;
    }

    private static <T extends Dialog> T showNow(T dialog) {
        dialog.show();
        return dialog;
    }

    public static void paintNow(Dialog dialog) {
        paintButtons(dialog, false);
    }

    public static void paintButton(Button button, boolean primary) {
        paint(button, primary ? R.color.energy : R.color.sunken,
                primary ? R.color.on_energy : R.color.text_primary, primary);
    }

    private static void paintButtons(Dialog dialog, boolean destructive) {
        paint(button(dialog, DialogInterface.BUTTON_POSITIVE),
                destructive ? R.color.recording : R.color.energy, R.color.on_energy, true);
        paint(button(dialog, DialogInterface.BUTTON_NEGATIVE),
                R.color.sunken, R.color.text_primary, false);
        paint(button(dialog, DialogInterface.BUTTON_NEUTRAL),
                R.color.sunken, R.color.text_primary, false);
        makeRoomForButtons(dialog);
    }

    private static void makeRoomForButtons(Dialog dialog) {
        Button any = button(dialog, DialogInterface.BUTTON_POSITIVE);
        if (any == null) {
            any = button(dialog, DialogInterface.BUTTON_NEGATIVE);
        }
        if (any == null || !(any.getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup bar = (ViewGroup) any.getParent();
        float density = bar.getResources().getDisplayMetrics().density;
        int vertical = Math.round(BUTTON_BAR_PADDING_DP * density);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        bar.setPadding(bar.getPaddingLeft(), vertical, bar.getPaddingRight(), vertical);
        bar.setMinimumHeight(Math.round(
                (BUTTON_HEIGHT_DP + 2 * BUTTON_BAR_PADDING_DP) * density));
        ViewGroup.LayoutParams params = bar.getLayoutParams();
        if (params != null && params.height >= 0) {
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            bar.setLayoutParams(params);
        }
        bar.requestLayout();
    }

    public static void enable(androidx.appcompat.app.AlertDialog dialog, int which, boolean enabled) {
        Button b = dialog == null ? null : dialog.getButton(which);
        if (b != null) {
            b.setEnabled(enabled);
            b.setAlpha(enabled ? 1f : 0.38f);
        }
    }

    private static Button button(Dialog dialog, int which) {
        if (dialog instanceof androidx.appcompat.app.AlertDialog) {
            return ((androidx.appcompat.app.AlertDialog) dialog).getButton(which);
        }
        return null;
    }

    private static void paint(Button button, int backgroundRes, int textRes, boolean primary) {
        if (button == null || button.getVisibility() != View.VISIBLE) {
            return;
        }
        Context context = button.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int background = ContextCompat.getColor(context, backgroundRes);
        int ripple = ContextCompat.getColor(context, R.color.nav_ripple_color);

        button.setTextColor(ContextCompat.getColor(context, textRes));
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimension(R.dimen.text_row));
        button.setTypeface(Typeface.create(button.getTypeface(),
                primary ? Typeface.BOLD : Typeface.NORMAL));
        button.setSingleLine(false);
        button.setMaxLines(1);
        button.setHorizontallyScrolling(false);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setGravity(android.view.Gravity.CENTER);
        button.setMaxWidth(Integer.MAX_VALUE);

        if (button instanceof MaterialButton) {
            MaterialButton material = (MaterialButton) button;
            material.setBackgroundTintList(ColorStateList.valueOf(background));
            material.setRippleColor(ColorStateList.valueOf(ripple));
            material.setCornerRadius(Math.round(CORNER_DP * density));
            material.setInsetTop(0);
            material.setInsetBottom(0);
        } else {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(background);
            shape.setCornerRadius(CORNER_DP * density);
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
        }

        int height = Math.round(BUTTON_HEIGHT_DP * density);
        int minWidth = Math.round(BUTTON_MIN_WIDTH_DP * density);
        int padding = Math.round(BUTTON_PADDING_DP * density);
        button.setMinHeight(height);
        button.setMinimumHeight(height);
        button.setMinWidth(minWidth);
        button.setMinimumWidth(minWidth);
        button.setPadding(padding, 0, padding, 0);

        ViewGroup.LayoutParams params = button.getLayoutParams();
        if (params instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
            margins.setMarginStart(Math.round(BUTTON_GAP_DP * density));
            margins.topMargin = Math.round(8 * density);
            margins.bottomMargin = Math.round(8 * density);
            button.setLayoutParams(margins);
        }
    }
}
