/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.bumptech.glide.Glide;
import com.kooo.evcam.R;

final class UpdateInstallGuide {

    private static final float ASPECT = 16f / 9f;

    private UpdateInstallGuide() {
    }

    static void show(Activity activity, Runnable onProceed) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_update_guide);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(false);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.72f);
        }

        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int width = Math.round(Math.min(metrics.widthPixels * 0.8f,
                metrics.heightPixels * 0.72f * ASPECT));
        int height = Math.round(width / ASPECT);

        ImageView image = dialog.findViewById(R.id.guide_image);
        image.setLayoutParams(new LinearLayout.LayoutParams(width, height));
        final float radius = 16 * metrics.density;
        image.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        image.setClipToOutline(true);
        Glide.with(image).load(R.drawable.update_install_guide).override(width, height).into(image);

        dialog.findViewById(R.id.guide_done).setOnClickListener(v -> {
            dialog.dismiss();
            onProceed.run();
        });
        dialog.show();
    }
}
