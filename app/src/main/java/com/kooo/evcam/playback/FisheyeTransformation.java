/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import android.graphics.Bitmap;

import androidx.annotation.NonNull;

import com.bumptech.glide.load.Key;
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool;
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation;
import com.kooo.evcam.zeekr.FisheyeCorrector;
import com.kooo.evcam.zeekr.FisheyeProjection;

import java.nio.ByteBuffer;
import java.security.MessageDigest;

public class FisheyeTransformation extends BitmapTransformation {

    private static final String ID = "com.kooo.evcam.playback.FisheyeTransformation.6";
    private static final byte[] ID_BYTES = ID.getBytes(Key.CHARSET);

    private final int columns;
    private final int rows;
    private final float fovDegrees;
    private final String projection;

    public FisheyeTransformation(int columns, int rows) {
        this(columns, rows, FisheyeProjection.PHOTO_FOV_DEGREES,
                FisheyeProjection.PROJECTION_RECTILINEAR);
    }

    public FisheyeTransformation(int columns, int rows, float fovDegrees, String projection) {
        this.columns = columns;
        this.rows = rows;
        this.projection = FisheyeProjection.PROJECTION_CYLINDRICAL.equals(projection)
                || FisheyeProjection.PROJECTION_STEREOGRAPHIC.equals(projection)
                ? projection : FisheyeProjection.PROJECTION_RECTILINEAR;
        this.fovDegrees = FisheyeProjection.clampFov(fovDegrees, this.projection);
    }

    @Override
    protected Bitmap transform(@NonNull BitmapPool pool, @NonNull Bitmap toTransform,
                               int outWidth, int outHeight) {
        return FisheyeCorrector.correctGrid(toTransform, columns, rows, fovDegrees, projection);
    }

    @Override
    public void updateDiskCacheKey(@NonNull MessageDigest messageDigest) {
        messageDigest.update(ID_BYTES);
        messageDigest.update(ByteBuffer.allocate(12)
                .putInt(columns).putInt(rows).putFloat(fovDegrees).array());
        messageDigest.update(projection.getBytes(Key.CHARSET));
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof FisheyeTransformation)) {
            return false;
        }
        FisheyeTransformation that = (FisheyeTransformation) other;
        return columns == that.columns && rows == that.rows
                && Float.compare(fovDegrees, that.fovDegrees) == 0
                && projection.equals(that.projection);
    }

    @Override
    public int hashCode() {
        return (((ID.hashCode() * 31 + columns) * 31 + rows) * 31
                + Float.floatToIntBits(fovDegrees)) * 31 + projection.hashCode();
    }
}
