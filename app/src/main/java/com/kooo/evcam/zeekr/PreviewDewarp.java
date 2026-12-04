/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.SurfaceTexture;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;

import java.lang.ref.WeakReference;

public final class PreviewDewarp {

    private static final String TAG = "PreviewDewarp";

    private static final Object LOCK = new Object();
    private static volatile FisheyeGlPipe pipe;
    private static volatile WeakReference<TextureView> pipeView = new WeakReference<>(null);
    private static volatile AppConfig config;
    private static SharedPreferences.OnSharedPreferenceChangeListener listener;

    private PreviewDewarp() {
    }

    public static Surface surfaceFor(String cameraId, TextureView view, SurfaceTexture texture,
                                     Size bufferSize) {
        Surface routed = routed(cameraId, view, texture, bufferSize);
        return routed != null ? routed : new Surface(texture);
    }

    public static boolean isActive(TextureView view) {
        FisheyeGlPipe current = pipe;
        return view != null && current != null && current.isAlive()
                && (pipeView.get() == view || current.output() == view.getSurfaceTexture());
    }

    private static Surface routed(String cameraId, TextureView view, SurfaceTexture texture,
                                  Size bufferSize) {
        if (view == null || texture == null || cameraId == null
                || !cameraId.equals(StreamLayoutTable.compositeCameraId())) {
            return null;
        }
        Context context = view.getContext().getApplicationContext();
        AppConfig appConfig = new AppConfig(context);
        if (!appConfig.isGpuFisheyePreview()) {
            return null;
        }
        if (bufferSize == null) {
            AppLog.w(TAG, "预览尺寸还不知道，这一次照旧直连");
            return null;
        }
        CompositeStreamGeometry.Plan plan = CompositeStreamGeometry.analyse(
                cameraId, bufferSize.getWidth(), bufferSize.getHeight());
        if (plan == null || !plan.isComposite()) {
            AppLog.w(TAG, "预览缓冲 " + bufferSize + " 认不出是合成流，照旧直连");
            return null;
        }

        synchronized (LOCK) {
            if (pipe != null && pipe.isAlive() && pipe.output() == texture) {
                Surface again = pipe.newInputSurface();
                if (again != null) {
                    AppLog.i(TAG, "相机 " + cameraId + " 重建预览 Surface，接回同一条管线");
                    return again;
                }
            }
            releaseLocked();

            float[] lanes = new float[plan.laneCount() * 4];
            for (int i = 0; i < plan.laneCount(); i++) {
                CompositeStreamGeometry.Lane lane = plan.lane(i);
                lanes[i * 4] = lane.u0;
                lanes[i * 4 + 1] = lane.v0;
                lanes[i * 4 + 2] = lane.u1 - lane.u0;
                lanes[i * 4 + 3] = lane.v1 - lane.v0;
            }
            FisheyeGlPipe started = FisheyeGlPipe.start("preview-" + cameraId, texture,
                    bufferSize.getWidth(), bufferSize.getHeight(), lanes);
            if (started == null) {
                return null;
            }
            Surface surface = started.newInputSurface();
            if (surface == null) {
                started.release();
                return null;
            }
            pipe = started;
            pipeView = new WeakReference<>(view);
            config = appConfig;
            push();
            if (listener == null) {
                listener = appConfig.onFisheyeChanged(PreviewDewarp::push);
            }
            WeakReference<TextureView> viewRef = new WeakReference<>(view);
            started.setOnReleased(() -> {
                TextureView gone = viewRef.get();
                if (gone == null) {
                    return;
                }
                gone.post(() -> {
                    if (pipe == started) {
                        pipe = null;
                    }
                    redraw(gone);
                });
            });
            AppLog.i(TAG, "相机 " + cameraId + " 的预览改走 GPU 逐像素校正，" + plan.laneCount()
                    + " 路，缓冲 " + bufferSize);
            redraw(view);
            return surface;
        }
    }

    private static void push() {
        FisheyeGlPipe current = pipe;
        AppConfig appConfig = config;
        if (current == null || appConfig == null) {
            return;
        }
        current.setCorrection(appConfig.isFisheyeCorrection(), appConfig.getFisheyeFov(),
                appConfig.getFisheyeProjection());
    }

    private static void releaseLocked() {
        if (pipe != null) {
            pipe.release();
            pipe = null;
        }
    }

    private static void redraw(TextureView view) {
        view.post(() -> {
            View parent = view.getParent() instanceof View ? (View) view.getParent() : null;
            if (parent != null) {
                parent.invalidate();
            }
        });
    }
}
