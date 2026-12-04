/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewOutlineProvider;

import com.kooo.evcam.R;
import com.kooo.evcam.telemetry.InfoBarLayout;
import com.kooo.evcam.telemetry.InfoBarRenderer;
import com.kooo.evcam.telemetry.Telemetry;

public class InfoBarCellView extends View {

    private final InfoBarLayout.Arrangement arrangement;
    private InfoBarRenderer renderer;

    public InfoBarCellView(Context context, InfoBarLayout.Cell cell) {
        super(context);
        arrangement = InfoBarLayout.single(cell);
        setContentDescription(context.getString(cell.labelRes));
        final float radius = context.getResources().getDimension(R.dimen.info_cell_icon_radius);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int height = getResources().getDimensionPixelSize(R.dimen.info_cell_icon_height);
        int width = Math.round(height * (float) arrangement.width / arrangement.height);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        release();
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        if (renderer == null) {
            renderer = new InfoBarRenderer(getContext(), arrangement, getWidth() / (float) arrangement.width);
        }
        renderer.renderIfDue(Telemetry.get().latest());
        canvas.drawBitmap(renderer.bitmap(), 0, 0, null);
    }

    private void release() {
        if (renderer != null) {
            renderer.recycle();
            renderer = null;
        }
    }
}
