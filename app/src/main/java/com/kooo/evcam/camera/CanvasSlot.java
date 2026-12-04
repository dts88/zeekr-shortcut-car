/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.graphics.SurfaceTexture;
import android.view.TextureView;

import com.kooo.evcam.AppLog;

public final class CanvasSlot {

    private static final String TAG = "CanvasSlot";

    public enum Offer {
        NO_CAMERA,
        REFUSED,
        DECLARED,
        UNCHANGED
    }

    public interface Listener {
        void onBound(SingleCamera camera);

        void onRefused();

        void onRebuilt();
    }

    final ChannelRules.Kind kind;
    final String lane;
    private final CameraKeeper keeper;
    private final Listener listener;
    private SurfaceTexture offered;
    private TextureView offeredView;
    private SurfaceTexture declared;
    private SingleCamera camera;
    private MultiCameraManager manager;
    private boolean refused;
    private boolean closed;

    CanvasSlot(CameraKeeper keeper, ChannelRules.Kind kind, String lane, Listener listener) {
        this.keeper = keeper;
        this.kind = kind;
        this.lane = lane;
        this.listener = listener;
    }

    public Offer offer(SurfaceTexture texture, TextureView view) {
        if (texture == null || texture.isReleased()) {
            return Offer.NO_CAMERA;
        }
        offered = texture;
        offeredView = view;
        CameraManagerHolder holder = CameraManagerHolder.getInstance();
        MultiCameraManager current = holder.getCameraManager();
        if (current == null) {
            current = holder.getOrInit(keeper.appContext());
        }
        SingleCamera to = current != null ? current.getCamera(lane) : null;
        if (to == null) {
            return Offer.NO_CAMERA;
        }
        if (refused) {
            return Offer.REFUSED;
        }
        return declareOn(to, current, texture, view) ? Offer.DECLARED : Offer.UNCHANGED;
    }

    public void withdraw() {
        offered = null;
        offeredView = null;
        withdrawDeclared();
    }

    public boolean keep(SurfaceTexture texture) {
        if (texture == null) {
            return false;
        }
        MultiCameraManager current = manager;
        if (texture == offered) {
            offered = null;
            offeredView = null;
        }
        if (texture == declared) {
            withdrawDeclared();
        }
        if (current == null || current.isReleased()) {
            current = CameraManagerHolder.getInstance().getCameraManager();
        }
        return MultiCameraManager.keep(current, kind, lane, texture);
    }

    public SurfaceTexture takeKept() {
        MultiCameraManager pipeline = CameraManagerHolder.getInstance().getCameraManager();
        if (pipeline == null || pipeline.isReleased()) {
            return null;
        }
        return pipeline.takeKeptCanvas(kind, lane);
    }

    public void retry() {
        refused = false;
    }

    public void refuse() {
        refused = true;
    }

    public boolean refused() {
        return refused;
    }

    public void close() {
        closed = true;
        keeper.closed(this);
    }

    public SingleCamera camera() {
        return camera;
    }

    public MultiCameraManager manager() {
        return manager;
    }

    public SurfaceTexture texture() {
        return declared;
    }

    public boolean inSession() {
        SingleCamera bound = camera;
        SurfaceTexture texture = declared;
        return bound != null && texture != null
                && bound.sessionOutputs().carries(new ChannelRules.Out(kind, texture));
    }

    void onNewPipeline(MultiCameraManager pipeline) {
        if (closed) {
            return;
        }
        if (refused) {
            if (!ChannelRules.retryOnNewPipeline(kind)) {
                return;
            }
            refused = false;
        }
        SurfaceTexture texture = offered;
        if (texture == null || texture.isReleased() || pipeline == null || pipeline.isReleased()) {
            return;
        }
        SingleCamera to = pipeline.getCamera(lane);
        if (to != null) {
            declareOn(to, pipeline, texture, offeredView);
        }
    }

    void rebuilt() {
        if (!closed) {
            listener.onRebuilt();
        }
    }

    private boolean declareOn(SingleCamera to, MultiCameraManager pipeline, SurfaceTexture texture, TextureView view) {
        if (to != camera || texture != declared) {
            withdrawDeclared();
            camera = to;
            manager = pipeline;
            declared = texture;
            listener.onBound(to);
        }
        if (kind == ChannelRules.Kind.PREVIEW) {
            return pipeline.declarePreview(lane, view);
        }
        SingleCamera.RecordDropped dropped = why -> onDropped(to, texture, why);
        boolean changed = kind == ChannelRules.Kind.MIRROR ? to.declareMirror(texture, dropped)
                : to.declareSide(kind, texture, dropped);
        if (changed) {
            pipeline.channelScheduler().wake();
        }
        return changed;
    }

    private void onDropped(SingleCamera from, SurfaceTexture texture, SingleCamera.Drop why) {
        if (closed || from != camera || texture != declared) {
            return;
        }
        if (why != SingleCamera.Drop.CONFIG_FAILED) {
            AppLog.w(TAG, kind + " canvas on " + lane + " left the session (" + why + ")");
            return;
        }
        refused = true;
        listener.onRefused();
        withdrawDeclared();
    }

    private void withdrawDeclared() {
        SingleCamera from = camera;
        MultiCameraManager owner = manager;
        SurfaceTexture texture = declared;
        camera = null;
        manager = null;
        declared = null;
        if (from == null || texture == null || !MultiCameraManager.withdrawCanvas(from, kind, texture)) {
            return;
        }
        AppLog.i(TAG, kind + " canvas on " + lane + " withdrawn from camera " + from.getCameraId()
                + ": the scheduler takes it out of the session if it is still there");
        if (owner != null) {
            owner.channelScheduler().wake();
        }
    }
}
