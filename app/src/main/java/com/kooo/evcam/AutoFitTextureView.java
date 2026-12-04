/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.kooo.evcam;

import android.content.Context;
import android.util.AttributeSet;
import android.view.TextureView;

public class AutoFitTextureView extends TextureView {

    private int ratioWidth = 0;
    private int ratioHeight = 0;
    private boolean fillContainer = false;

    public AutoFitTextureView(Context context) {
        this(context, null);
    }

    public AutoFitTextureView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public AutoFitTextureView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    public void setAspectRatio(int width, int height) {
        if (width < 0 || height < 0) {
            throw new IllegalArgumentException("Size cannot be negative.");
        }
        ratioWidth = width;
        ratioHeight = height;
        requestLayout();
    }

    public void setFillContainer(boolean fill) {
        this.fillContainer = fill;
        requestLayout();
    }


    public void setAspectRatioWithRotation(int width, int height, int rotation) {
        if (rotation == 90 || rotation == 270) {
            setAspectRatio(height, width);
        } else {
            setAspectRatio(width, height);
        }
    }

    public float getAspectRatio() {
        if (ratioWidth == 0 || ratioHeight == 0) {
            return 0f;
        }
        return (float) ratioWidth / ratioHeight;
    }

    public int getRatioWidth() {
        return ratioWidth;
    }

    public int getRatioHeight() {
        return ratioHeight;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);

        if (ratioWidth == 0 || ratioHeight == 0) {
            setMeasuredDimension(width, height);
        } else {
            int newWidth, newHeight;

            newWidth = width;
            newHeight = width * ratioHeight / ratioWidth;

            if (fillContainer) {
                if (newHeight < height) {
                    newHeight = height;
                    newWidth = height * ratioWidth / ratioHeight;
                }
            } else {
                if (newHeight > height) {
                    newHeight = height;
                    newWidth = height * ratioWidth / ratioHeight;
                }
            }

            setMeasuredDimension(newWidth, newHeight);
        }
    }
}
