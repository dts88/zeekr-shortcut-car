/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;

public final class RearViewGuide {

    private static final float ASPECT = 16f / 9f;

    private static final int[] PAGES = {
            R.drawable.rearview_guide_1,
            R.drawable.rearview_guide_2,
            R.drawable.rearview_guide_3,
            R.drawable.rearview_guide_4,
            R.drawable.rearview_guide_5,
    };

    private RearViewGuide() {
    }

    public static void showOnce(Activity activity) {
        if (activity == null) {
            return;
        }
        AppConfig config = new AppConfig(activity);
        if (config.isRearViewGuideSeen()) {
            return;
        }
        config.setRearViewGuideSeen();
        show(activity);
    }

    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_rearview_guide);
        dialog.setCancelable(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.72f);
        }

        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int pageWidth = Math.round(Math.min(metrics.widthPixels * 0.8f,
                metrics.heightPixels * 0.72f * ASPECT));
        int pageHeight = Math.round(pageWidth / ASPECT);

        RecyclerView pages = dialog.findViewById(R.id.guide_pages);
        LinearLayout dots = dialog.findViewById(R.id.guide_dots);
        TextView hint = dialog.findViewById(R.id.guide_hint);
        View done = dialog.findViewById(R.id.guide_done);

        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(pageWidth, pageHeight);
        pages.setLayoutParams(size);
        LinearLayoutManager manager =
                new LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false);
        pages.setLayoutManager(manager);
        pages.setAdapter(new PageAdapter(pageWidth, pageHeight));
        new PagerSnapHelper().attachToRecyclerView(pages);

        buildDots(dots);
        showPage(0, dots, hint, done);
        pages.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView view, int state) {
                if (state != RecyclerView.SCROLL_STATE_IDLE) {
                    return;
                }
                int position = manager.findFirstCompletelyVisibleItemPosition();
                if (position != RecyclerView.NO_POSITION) {
                    showPage(position, dots, hint, done);
                }
            }
        });

        dialog.findViewById(R.id.guide_root).setOnClickListener(v -> dialog.dismiss());
        done.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private static void buildDots(LinearLayout dots) {
        Context context = dots.getContext();
        int dot = dp(context, 10);
        int gap = dp(context, 10);
        for (int i = 0; i < PAGES.length; i++) {
            View view = new View(context);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dot, dot);
            if (i > 0) {
                params.setMarginStart(gap);
            }
            view.setLayoutParams(params);
            dots.addView(view);
        }
    }

    private static void showPage(int position, LinearLayout dots, TextView hint, View done) {
        Context context = dots.getContext();
        int active = ContextCompat.getColor(context, R.color.energy);
        int idle = ContextCompat.getColor(context, R.color.status_overlay_text_dim);
        for (int i = 0; i < dots.getChildCount(); i++) {
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(i == position ? active : idle);
            dots.getChildAt(i).setBackground(shape);
        }
        boolean last = position == PAGES.length - 1;
        hint.setVisibility(last ? View.INVISIBLE : View.VISIBLE);
        done.setVisibility(last ? View.VISIBLE : View.GONE);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class PageAdapter extends RecyclerView.Adapter<PageAdapter.Holder> {

        private final int width;
        private final int height;

        PageAdapter(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView image = new ImageView(parent.getContext());
            image.setLayoutParams(new RecyclerView.LayoutParams(width, height));
            image.setScaleType(ImageView.ScaleType.FIT_XY);
            final float radius = 16 * parent.getContext().getResources().getDisplayMetrics().density;
            image.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            image.setClipToOutline(true);
            return new Holder(image);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ImageView image = (ImageView) holder.itemView;
            image.setContentDescription(image.getContext().getString(
                    R.string.rearview_guide_page, position + 1, PAGES.length));
            Glide.with(image).load(PAGES[position]).override(width, height).into(image);
        }

        @Override
        public int getItemCount() {
            return PAGES.length;
        }

        static final class Holder extends RecyclerView.ViewHolder {
            Holder(View view) {
                super(view);
            }
        }
    }
}
