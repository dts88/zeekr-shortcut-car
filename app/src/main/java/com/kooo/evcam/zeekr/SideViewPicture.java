/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.Canvas;
import android.util.Size;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;

final class SideViewPicture {

    private static final String TAG = "SideViewPicture";

    static final long STALE_MS = 500L;

    private final AppConfig appConfig;
    private final FisheyeMesh mesh = new FisheyeMesh();
    private final SideViewFraming framing = new SideViewFraming();
    private final FisheyeMesh.SourceMap turnedMap = framing::sourcePoint;
    private CompositeStreamGeometry.Plan plan;
    private int framesSinceShown;
    private long lastFrameUptimeMs;
    private boolean stale;

    SideViewPicture(AppConfig appConfig) {
        this.appConfig = appConfig;
    }

    boolean setSourceSize(Size size) {
        if (size == null || size.getWidth() <= 0 || size.getHeight() <= 0) {
            return false;
        }
        String id = StreamLayoutTable.compositeCameraId();
        if (!CompositeStreamGeometry.looksLikeComposite(id, size.getWidth(), size.getHeight())) {
            AppLog.d(TAG, "忽略非合成流尺寸 " + size);
            return false;
        }
        plan = CompositeStreamGeometry.analyse(id, size.getWidth(), size.getHeight());
        return true;
    }

    boolean hasGeometry() {
        return plan != null && plan.isComposite();
    }

    void beginShowing(long nowUptimeMs) {
        framesSinceShown = 0;
        stale = false;
        lastFrameUptimeMs = nowUptimeMs;
    }

    boolean noteFrame(long nowUptimeMs, boolean shown) {
        lastFrameUptimeMs = nowUptimeMs;
        if (!shown) {
            return false;
        }
        boolean wasCovered = covered();
        framesSinceShown++;
        stale = false;
        return wasCovered != covered();
    }

    boolean checkStale(long nowUptimeMs) {
        boolean nowStale = nowUptimeMs - lastFrameUptimeMs > STALE_MS;
        if (nowStale == stale) {
            return false;
        }
        stale = nowStale;
        return true;
    }

    boolean isStale() {
        return stale;
    }

    boolean covered() {
        return framesSinceShown < 2 || stale;
    }

    boolean live() {
        return !covered() && hasGeometry();
    }

    void draw(Canvas canvas, int width, int height, int lane, FisheyeMesh.Painter painter) {
        if (!live()) {
            painter.paint(canvas);
            canvas.drawColor(0xFF000000);
            return;
        }
        framing.configure(appConfig.getSideViewFov(), appConfig.getSideViewBack(), appConfig.getSideViewUp(),
                lane, width / (float) height);
        RearViewGeometry.ShaderRects r = RearViewGeometry.toShaderRects(plan, lane, RearViewGeometry.Viewport.full());
        mesh.prepare(FisheyeProjection.MESH_DIVISIONS,
                r.laneOffsetX * width, r.laneOffsetY * height,
                r.laneScaleX * width, r.laneScaleY * height, turnedMap);
        mesh.draw(canvas, 0f, 0f, width, height, painter);
    }

    float effectiveFovDegrees() {
        return framing.effectiveFovDegrees();
    }
}
