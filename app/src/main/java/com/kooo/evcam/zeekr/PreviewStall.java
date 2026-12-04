/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.TextureView;
import android.view.View;

import com.kooo.evcam.AppLog;

import java.util.LinkedHashMap;
import java.util.Map;

public final class PreviewStall {

    private static final String TAG = "PreviewStall";

    private static final long TICK_MS = 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Cover> covers = new LinkedHashMap<>();
    private boolean running;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            for (Cover cover : covers.values()) {
                if (!cover.textureView.isShown()) {
                    cover.lastFrameAt = now;
                    continue;
                }
                if (cover.lastTimestamp != 0 && now - cover.lastFrameAt > StalledPicture.AFTER_MS
                        && cover.setStalled(true)) {
                    AppLog.i(TAG, "主界面 " + cover.key + " 画面停了，压暗");
                }
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    public void attach(String key, TextureView textureView, String hint, float maxTextPx) {
        if (key == null || textureView == null || !(textureView.getParent() instanceof View)) {
            return;
        }
        detach(key);
        Cover cover = new Cover(key, textureView, hint, maxTextPx);
        covers.put(key, cover);
        cover.bind();
    }

    public void detachAll() {
        stop();
        for (String key : covers.keySet().toArray(new String[0])) {
            detach(key);
        }
    }

    private void detach(String key) {
        Cover cover = covers.remove(key);
        if (cover != null) {
            handler.removeCallbacks(cover.check);
            cover.unbind();
        }
    }

    public void noteFrame(String key) {
        Cover cover = covers.get(key);
        if (cover == null || cover.checkPending) {
            return;
        }
        cover.checkPending = true;
        handler.post(cover.check);
    }

    public void canvasReplaced(String key) {
        Cover cover = covers.get(key);
        if (cover == null) {
            return;
        }
        cover.lastTimestamp = 0;
        cover.setStalled(false);
    }

    public void start() {
        long now = SystemClock.uptimeMillis();
        for (Cover cover : covers.values()) {
            cover.lastFrameAt = now;
        }
        if (!running) {
            running = true;
            handler.postDelayed(tick, TICK_MS);
        }
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(tick);
    }

    private static final class Cover extends Drawable {
        final String key;
        final TextureView textureView;
        private final View pane;
        private final String hint;
        private final float maxTextPx;
        private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final Outline outline = new Outline();
        private final Rect frame = new Rect();
        private final View.OnLayoutChangeListener sizer =
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        setBounds(0, 0, right - left, bottom - top);
        final Runnable check = this::checkFrame;
        boolean checkPending;
        long lastTimestamp;
        long lastFrameAt;
        private boolean stalled;

        Cover(String key, TextureView textureView, String hint, float maxTextPx) {
            this.key = key;
            this.textureView = textureView;
            this.pane = (View) textureView.getParent();
            this.hint = hint;
            this.maxTextPx = maxTextPx;
        }

        void bind() {
            setBounds(0, 0, pane.getWidth(), pane.getHeight());
            pane.addOnLayoutChangeListener(sizer);
            pane.getOverlay().add(this);
        }

        void unbind() {
            pane.removeOnLayoutChangeListener(sizer);
            pane.getOverlay().remove(this);
        }

        private void checkFrame() {
            checkPending = false;
            SurfaceTexture surface = textureView.getSurfaceTexture();
            if (surface == null || surface.isReleased()) {
                return;
            }
            long timestamp = surface.getTimestamp();
            if (timestamp == 0 || timestamp == lastTimestamp) {
                return;
            }
            lastTimestamp = timestamp;
            lastFrameAt = SystemClock.uptimeMillis();
            if (setStalled(false)) {
                AppLog.i(TAG, "主界面 " + key + " 画面回来了");
            }
        }

        boolean setStalled(boolean value) {
            if (stalled == value) {
                return false;
            }
            stalled = value;
            invalidateSelf();
            return true;
        }

        @Override
        public void draw(Canvas canvas) {
            if (!stalled) {
                return;
            }
            Rect b = getBounds();
            float radius = 0f;
            Drawable background = pane.getBackground();
            if (background != null) {
                outline.setEmpty();
                background.getOutline(outline);
                if (outline.getRect(frame)) {
                    radius = outline.getRadius();
                }
            }
            shape.rewind();
            shape.addRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, Path.Direction.CW);
            shape.addRect(textureView.getLeft(), textureView.getTop(),
                    textureView.getRight(), textureView.getBottom(), Path.Direction.CW);
            canvas.save();
            canvas.clipPath(shape);
            StalledPicture.draw(canvas, scrim, text, b.left, b.top, b.width(), b.height(), hint, maxTextPx);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
