/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.view.Surface;

import com.kooo.evcam.AppLog;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class EglSurfaceEncoder {
    private static final String TAG = "EglSurfaceEncoder";

    private static final String VERTEX_SHADER =
            "uniform mat4 uMVPMatrix;\n" +
            "uniform mat4 uTexMatrix;\n" +
            "attribute vec4 aPosition;\n" +
            "attribute vec4 aTextureCoord;\n" +
            "varying vec2 vTextureCoord;\n" +
            "void main() {\n" +
            "    gl_Position = uMVPMatrix * aPosition;\n" +
            "    vTextureCoord = (uTexMatrix * aTextureCoord).xy;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTextureCoord;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "void main() {\n" +
            "    gl_FragColor = texture2D(sTexture, vTextureCoord);\n" +
            "}\n";

    private static final String FRAGMENT_SHADER_WITH_WATERMARK =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTextureCoord;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "uniform sampler2D sWatermarkTexture;\n" +
            "uniform vec4 uWatermarkRect;\n" +
            "void main() {\n" +
            "    vec4 videoColor = texture2D(sTexture, vTextureCoord);\n" +
            "    // 检查是否在水印区域内\n" +
            "    if (vTextureCoord.x >= uWatermarkRect.x && vTextureCoord.x <= uWatermarkRect.x + uWatermarkRect.z &&\n" +
            "        vTextureCoord.y >= uWatermarkRect.y && vTextureCoord.y <= uWatermarkRect.y + uWatermarkRect.w) {\n" +
            "        // 计算水印纹理坐标\n" +
            "        vec2 watermarkCoord = vec2(\n" +
            "            (vTextureCoord.x - uWatermarkRect.x) / uWatermarkRect.z,\n" +
            "            (vTextureCoord.y - uWatermarkRect.y) / uWatermarkRect.w\n" +
            "        );\n" +
            "        vec4 watermarkColor = texture2D(sWatermarkTexture, watermarkCoord);\n" +
            "        // Alpha 混合\n" +
            "        gl_FragColor = mix(videoColor, watermarkColor, watermarkColor.a);\n" +
            "    } else {\n" +
            "        gl_FragColor = videoColor;\n" +
            "    }\n" +
            "}\n";

    private static final String WATERMARK_OVERLAY_VERTEX_SHADER =
            "attribute vec4 aPosition;\n" +
            "attribute vec2 aTexCoord;\n" +
            "varying vec2 vTexCoord;\n" +
            "void main() {\n" +
            "    gl_Position = aPosition;\n" +
            "    vTexCoord = aTexCoord;\n" +
            "}\n";

    private static final String WATERMARK_OVERLAY_FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "varying vec2 vTexCoord;\n" +
            "uniform sampler2D sWatermark;\n" +
            "void main() {\n" +
            "    gl_FragColor = texture2D(sWatermark, vTexCoord);\n" +
            "}\n";

    private static final float[] VERTICES = {
            -1.0f, -1.0f,
             1.0f, -1.0f,
            -1.0f,  1.0f,
             1.0f,  1.0f,
    };

    private static final float[] TEXTURE_COORDS = {
            0.0f, 0.0f,
            1.0f, 0.0f,
            0.0f, 1.0f,
            1.0f, 1.0f,
    };

    private final String cameraId;
    private final int width;
    private final int height;

    private volatile com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan fourLanePlan;
    private volatile int[] fourLaneOrder = {0, 1, 2, 3};
    private java.nio.FloatBuffer laneVertexBuffer;
    private java.nio.FloatBuffer laneTexCoordBuffer;
    private final float[] laneVertexScratch = new float[8];
    private final float[] laneTexScratch = new float[8];
    private int watermarkOverlayProgram;
    private int overlayPositionHandle;
    private int overlayTexCoordHandle;
    private int overlayTextureHandle;

    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
    private EGLConfig eglConfig;

    private int program;
    private int textureId;
    private FloatBuffer vertexBuffer;
    private FloatBuffer texCoordBuffer;

    private int positionHandle;
    private int texCoordHandle;
    private int mvpMatrixHandle;
    private int texMatrixHandle;
    private int textureHandle;

    private final float[] mvpMatrix = new float[16];
    private final float[] texMatrix = new float[16];

    private static final float[] FLIP_X = {
            -1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            1f, 0f, 0f, 1f,
    };
    private final float[] unmirroredMatrix = new float[16];
    private Boolean inputMirrored;

    private com.kooo.evcam.telemetry.InfoBarRenderer infoBar;
    private int barHeight;
    private int contentHeight;
    private int infoBarTextureId;

    private SurfaceTexture inputSurfaceTexture;

    private boolean isInitialized = false;
    private boolean isReleased = false;

    private boolean watermarkEnabled = false;
    private int watermarkProgram;
    private int watermarkTextureId;
    private int watermarkTextureHandle;
    private int watermarkRectHandle;
    private int watermarkPositionHandle;
    private int watermarkTexCoordHandle;
    private int watermarkMvpMatrixHandle;
    private int watermarkTexMatrixHandle;
    private int watermarkOesTextureHandle;
    private Bitmap watermarkBitmap;
    private int brandTextureId;
    private String brandLine = "";
    private String lastWatermarkTime = "";
    private volatile String watermarkInfoLine = "";
    private static final int WATERMARK_WIDTH = 560;
    private static final int WATERMARK_HEIGHT = 80;
    private static final int WATERMARK_LINE_HEIGHT = 34;
    private static final int BRAND_HEIGHT = 40;

    private static final float BRAND_TEXT_SIZE = 26f;

    private int brandWidthPx;
    private final SimpleDateFormat watermarkDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
    
    private long lastWatermarkUpdateMs = 0;
    private static final long WATERMARK_UPDATE_INTERVAL_MS = 1000;
    
    private final Object frameLock = new Object();
    private volatile long lastFrameTimeNs = 0;
    private static final long DEFAULT_MIN_FRAME_INTERVAL_NS = 33_000_000L;
    private volatile long minFrameIntervalNs = DEFAULT_MIN_FRAME_INTERVAL_NS;

    private final FrameThrottle throttle = new FrameThrottle(DEFAULT_MIN_FRAME_INTERVAL_NS);

    private long deliveredFrames;
    private long renderedFrames;
    private long throttledFrames;
    private long rateWindowStartNs;

    private static final long RATE_WINDOW_NS = 5_000_000_000L;

    private static final int QUIET_WINDOWS = 12;
    private int windowsSinceLog;

    private void reportFrameRates(long nowNs) {
        if (rateWindowStartNs == 0) {
            rateWindowStartNs = nowNs;
            return;
        }
        long elapsed = nowNs - rateWindowStartNs;
        if (elapsed < RATE_WINDOW_NS) {
            return;
        }
        float seconds = elapsed / 1_000_000_000f;
        float delivered = deliveredFrames / seconds;
        float rendered = renderedFrames / seconds;
        boolean behind = delivered - throttledFrames / seconds - rendered > 1f;
        if (behind || ++windowsSinceLog >= QUIET_WINDOWS) {
            windowsSinceLog = 0;
            AppLog.i(TAG, String.format(java.util.Locale.US,
                    "Camera %s 帧率：相机送来 %.1f fps，实际渲染 %.1f fps（上限 %.0f fps，0=不限制）%s",
                    cameraId, delivered, rendered,
                    minFrameIntervalNs > 0 ? 1_000_000_000f / minFrameIntervalNs : 0f,
                    behind ? "  << 渲染跟不上" : ""));
        }
        lastDeliveredFps = delivered;
        lastRenderedFps = rendered;
        deliveredFrames = 0;
        renderedFrames = 0;
        throttledFrames = 0;
        rateWindowStartNs = nowNs;
    }

    private volatile float lastDeliveredFps;
    private volatile float lastRenderedFps;

    public float getDeliveredFps() {
        return lastDeliveredFps;
    }

    public float getRenderedFps() {
        return lastRenderedFps;
    }
    
    private final float[] tempMatrix = new float[16];

    private boolean needsClear = true;

    public EglSurfaceEncoder(String cameraId, int width, int height) {
        this.cameraId = cameraId;
        this.width = width;
        this.height = height;
        this.contentHeight = height;

        Matrix.setIdentityM(mvpMatrix, 0);
    }

    public void setInfoBar(com.kooo.evcam.telemetry.InfoBarRenderer bar) {
        this.infoBar = bar;
        this.barHeight = bar == null ? 0
                : Math.min(com.kooo.evcam.telemetry.InfoBar.HEIGHT, Math.max(0, height - 2));
        this.contentHeight = height - barHeight;
    }

    public int initialize(Surface outputSurface) {
        if (isInitialized) {
            AppLog.w(TAG, "Camera " + cameraId + " EglSurfaceEncoder already initialized");
            return textureId;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Initializing EglSurfaceEncoder " + width + "x" + height);

        try {
            initEgl(outputSurface);

            initGl();

            isInitialized = true;
            AppLog.d(TAG, "Camera " + cameraId + " EglSurfaceEncoder initialized, textureId=" + textureId);

            return textureId;

        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to initialize EglSurfaceEncoder", e);
            release();
            throw new RuntimeException("Failed to initialize EglSurfaceEncoder", e);
        }
    }

    public void setInputSurfaceTexture(SurfaceTexture surfaceTexture) {
        this.inputSurfaceTexture = surfaceTexture;
        AppLog.d(TAG, "Camera " + cameraId + " Input SurfaceTexture set");
    }

    public void setBrandLine(String line) {
        this.brandLine = line == null ? "" : line;
    }

    public void setWatermarkInfoLine(String line) {
        this.watermarkInfoLine = line == null ? "" : line;
        this.lastWatermarkTime = "";
    }

    public void setWatermarkEnabled(boolean enabled) {
        this.watermarkEnabled = enabled;
        AppLog.d(TAG, "Camera " + cameraId + " Watermark " + (enabled ? "enabled" : "disabled"));
        
        if (isInitialized && enabled && watermarkProgram == 0) {
            initWatermarkGl();
        }
    }

    public void setFrameRate(int fps) {
        if (fps <= 0) {
            minFrameIntervalNs = 0;
            throttle.setMinIntervalNs(0);
            AppLog.i(TAG, "Camera " + cameraId + " 渲染帧率不限制，跟随视频流");
            return;
        }
        int clamped = Math.max(1, Math.min(60, fps));
        minFrameIntervalNs = 1_000_000_000L / clamped;
        throttle.setMinIntervalNs(minFrameIntervalNs);
        AppLog.i(TAG, "Camera " + cameraId + " 渲染帧率目标 " + clamped
                + " fps（间隔 " + (minFrameIntervalNs / 1_000_000L) + "ms，"
                + "允许提前 " + Math.round((1 - FrameThrottle.EARLY_TOLERANCE) * 100) + "%）");
    }

    public void drawFrame(long presentationTimeNs) {
        if (!isInitialized || isReleased) {
            return;
        }

        if (inputSurfaceTexture == null) {
            AppLog.w(TAG, "Camera " + cameraId + " No input SurfaceTexture set");
            return;
        }

        deliveredFrames++;

        long currentTimeNs = System.nanoTime();
        reportFrameRates(currentTimeNs);
        if (!throttle.shouldRender(currentTimeNs)) {
            throttledFrames++;
            try {
                makeCurrent();
                inputSurfaceTexture.updateTexImage();
            } catch (Exception e) {
            }
            return;
        }

        try {
            makeCurrent();

            inputSurfaceTexture.updateTexImage();
            inputSurfaceTexture.getTransformMatrix(texMatrix);
            toNormalView(texMatrix);
            lastFrameTimeNs = currentTimeNs;
            renderedFrames++;

            GLES20.glViewport(0, barHeight, width, contentHeight);

            if (needsClear) {
                GLES20.glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                needsClear = false;
            }

            com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan plan = fourLanePlan;
            if (plan != null) {
                drawFourLanes(plan);
                if (watermarkEnabled) {
                    drawWatermarkOverlay();
                }
            } else if (watermarkEnabled && watermarkProgram != 0) {
                drawFrameWithWatermark();
            } else {
                drawFrameWithoutWatermark();
            }
            drawBrandOverlay();
            drawInfoBar();

            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs);
            EGL14.eglSwapBuffers(eglDisplay, eglSurface);

        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Error drawing frame", e);
        }
    }

    public void setFourLanePlan(com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan plan, int[] order) {
        this.fourLanePlan = (plan != null && plan.isComposite()) ? plan : null;
        if (order != null && order.length == 4) {
            this.fourLaneOrder = order.clone();
        }
        AppLog.i(TAG, "Camera " + cameraId + " 四宫格录制: "
                + (this.fourLanePlan != null ? "启用 (" + this.fourLanePlan + ")" : "关闭"));
    }

    public boolean isFourLaneEnabled() {
        return fourLanePlan != null;
    }

    private void drawFourLanes(com.kooo.evcam.zeekr.CompositeStreamGeometry.Plan plan) {
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0);
        GLES20.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0);
        GLES20.glUniform1i(textureHandle, 0);

        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glEnableVertexAttribArray(texCoordHandle);

        int[] order = fourLaneOrder;
        for (int cell = 0; cell < 4; cell++) {
            int laneIndex = order[cell];
            if (laneIndex >= plan.laneCount()) {
                continue;
            }
            com.kooo.evcam.zeekr.CompositeStreamGeometry.Lane lane = plan.lane(laneIndex);

            float left = -1.0f + (cell % 2);
            float right = left + 1.0f;
            float top = 1.0f - (cell / 2);
            float bottom = top - 1.0f;

            float u0 = lane.u0;
            float u1 = lane.u1;
            float v0 = 1.0f - lane.v1;
            float v1 = 1.0f - lane.v0;

            laneVertexScratch[0] = left;  laneVertexScratch[1] = bottom;
            laneVertexScratch[2] = right; laneVertexScratch[3] = bottom;
            laneVertexScratch[4] = left;  laneVertexScratch[5] = top;
            laneVertexScratch[6] = right; laneVertexScratch[7] = top;

            laneTexScratch[0] = u0; laneTexScratch[1] = v0;
            laneTexScratch[2] = u1; laneTexScratch[3] = v0;
            laneTexScratch[4] = u0; laneTexScratch[5] = v1;
            laneTexScratch[6] = u1; laneTexScratch[7] = v1;

            laneVertexBuffer.clear();
            laneVertexBuffer.put(laneVertexScratch);
            laneVertexBuffer.position(0);
            laneTexCoordBuffer.clear();
            laneTexCoordBuffer.put(laneTexScratch);
            laneTexCoordBuffer.position(0);

            GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, laneVertexBuffer);
            GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, laneTexCoordBuffer);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        GLES20.glDisableVertexAttribArray(positionHandle);
        GLES20.glDisableVertexAttribArray(texCoordHandle);
    }

    private void toNormalView(float[] m) {
        boolean mirrored = m[0] * m[5] - m[4] * m[1] > 0f;
        if (inputMirrored == null || inputMirrored != mirrored) {
            inputMirrored = mirrored;
            AppLog.i(TAG, "Camera " + cameraId + (mirrored
                    ? " 录像输入带左右镜像（系统对前置相机的默认翻转），翻回正常视角再编码"
                    : " 录像输入不带镜像"));
        }
        if (mirrored) {
            android.opengl.Matrix.multiplyMM(unmirroredMatrix, 0, m, 0, FLIP_X, 0);
            System.arraycopy(unmirroredMatrix, 0, m, 0, 16);
        }
    }

    private void drawWatermarkOverlay() {
        if (watermarkOverlayProgram == 0 || watermarkTextureId == 0) {
            return;
        }
        long currentTimeMs = System.currentTimeMillis();
        if (currentTimeMs - lastWatermarkUpdateMs >= WATERMARK_UPDATE_INTERVAL_MS) {
            updateWatermarkBitmap();
            lastWatermarkUpdateMs = currentTimeMs;
        }

        GLES20.glUseProgram(watermarkOverlayProgram);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);

        drawOverlayQuad(watermarkTextureId, WATERMARK_WIDTH, WATERMARK_HEIGHT, true,
                timeBlockDropPx());

        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawBrandOverlay() {
        if (watermarkOverlayProgram == 0 || brandTextureId == 0) {
            return;
        }
        GLES20.glUseProgram(watermarkOverlayProgram);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);

        drawOverlayQuad(brandTextureId, brandWidthPx, BRAND_HEIGHT, false, 0);

        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private int timeBlockDropPx() {
        if (brandTextureId == 0) {
            return 0;
        }
        return brandWidthPx + WATERMARK_WIDTH + 0.03f * width > width ? BRAND_HEIGHT : 0;
    }

    private void drawFrameWithoutWatermark() {
        GLES20.glUseProgram(program);
        checkGlError("glUseProgram");

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);

        GLES20.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0);
        GLES20.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0);
        GLES20.glUniform1i(textureHandle, 0);

        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);

        GLES20.glEnableVertexAttribArray(texCoordHandle);
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        checkGlError("glDrawArrays");

        GLES20.glDisableVertexAttribArray(positionHandle);
        GLES20.glDisableVertexAttribArray(texCoordHandle);
    }

    private float watermarkX, watermarkY, watermarkW, watermarkH;
    private boolean watermarkPositionCached = false;
    
    private void drawFrameWithWatermark() {
        long currentTimeMs = System.currentTimeMillis();
        if (currentTimeMs - lastWatermarkUpdateMs >= WATERMARK_UPDATE_INTERVAL_MS) {
            updateWatermarkBitmap();
            lastWatermarkUpdateMs = currentTimeMs;
        }

        GLES20.glUseProgram(watermarkProgram);
        checkGlError("glUseProgram watermark");

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniform1i(watermarkOesTextureHandle, 0);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId);
        GLES20.glUniform1i(watermarkTextureHandle, 1);

        GLES20.glUniformMatrix4fv(watermarkMvpMatrixHandle, 1, false, mvpMatrix, 0);
        GLES20.glUniformMatrix4fv(watermarkTexMatrixHandle, 1, false, texMatrix, 0);

        if (!watermarkPositionCached) {
            watermarkW = (float) WATERMARK_WIDTH / width;
            watermarkH = (float) WATERMARK_HEIGHT / contentHeight;
            watermarkX = 1.0f - watermarkW - 0.01f;
            watermarkY = 0.01f + (float) timeBlockDropPx() / contentHeight;
            watermarkPositionCached = true;
        }
        GLES20.glUniform4f(watermarkRectHandle, watermarkX, watermarkY, watermarkW, watermarkH);

        GLES20.glEnableVertexAttribArray(watermarkPositionHandle);
        GLES20.glVertexAttribPointer(watermarkPositionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);

        GLES20.glEnableVertexAttribArray(watermarkTexCoordHandle);
        GLES20.glVertexAttribPointer(watermarkTexCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        checkGlError("glDrawArrays watermark");

        GLES20.glDisableVertexAttribArray(watermarkPositionHandle);
        GLES20.glDisableVertexAttribArray(watermarkTexCoordHandle);
    }

    public void updateOutputSurface(Surface newOutputSurface) {
        if (!isInitialized || isReleased) {
            AppLog.w(TAG, "Camera " + cameraId + " Cannot update output surface: not initialized or released");
            return;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Updating output surface");

        try {
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                EGL14.eglDestroySurface(eglDisplay, eglSurface);
                eglSurface = EGL14.EGL_NO_SURFACE;
            }

            int[] surfaceAttribList = {
                    EGL14.EGL_NONE
            };
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, newOutputSurface, surfaceAttribList, 0);
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                throw new RuntimeException("Unable to create new EGL window surface");
            }

            makeCurrent();

            needsClear = true;

            AppLog.d(TAG, "Camera " + cameraId + " Output surface updated successfully");

        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to update output surface", e);
            throw new RuntimeException("Failed to update output surface", e);
        }
    }

    public void consumeFrame() {
        if (!isInitialized || isReleased) {
            return;
        }

        if (inputSurfaceTexture == null) {
            return;
        }

        try {
            makeCurrent();
            inputSurfaceTexture.updateTexImage();
        } catch (Exception e) {
        }
    }

    public void release() {
        if (isReleased) {
            return;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Releasing EglSurfaceEncoder");

        isReleased = true;
        isInitialized = false;

        try {
            if (program != 0) {
                try {
                    GLES20.glDeleteProgram(program);
                } catch (Exception e) {
                    AppLog.w(TAG, "Camera " + cameraId + " Error deleting program: " + e.getMessage());
                }
                program = 0;
            }

            if (textureId != 0) {
                try {
                    int[] textures = {textureId};
                    GLES20.glDeleteTextures(1, textures, 0);
                } catch (Exception e) {
                    AppLog.w(TAG, "Camera " + cameraId + " Error deleting texture: " + e.getMessage());
                }
                textureId = 0;
            }

            if (watermarkProgram != 0) {
                try {
                    GLES20.glDeleteProgram(watermarkProgram);
                } catch (Exception e) {
                    AppLog.w(TAG, "Camera " + cameraId + " Error deleting watermark program: " + e.getMessage());
                }
                watermarkProgram = 0;
            }

            if (watermarkTextureId != 0) {
                try {
                    int[] textures = {watermarkTextureId};
                    GLES20.glDeleteTextures(1, textures, 0);
                } catch (Exception e) {
                    AppLog.w(TAG, "Camera " + cameraId + " Error deleting watermark texture: " + e.getMessage());
                }
                watermarkTextureId = 0;
            }

            if (brandTextureId != 0) {
                GLES20.glDeleteTextures(1, new int[]{brandTextureId}, 0);
                brandTextureId = 0;
            }
            if (infoBarTextureId != 0) {
                GLES20.glDeleteTextures(1, new int[]{infoBarTextureId}, 0);
                infoBarTextureId = 0;
            }
            if (watermarkBitmap != null) {
                watermarkBitmap.recycle();
                watermarkBitmap = null;
            }

            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                try {
                    EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                } catch (Exception e) {
                    AppLog.w(TAG, "Camera " + cameraId + " Error making EGL no current: " + e.getMessage());
                }

                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    try {
                        EGL14.eglDestroySurface(eglDisplay, eglSurface);
                    } catch (Exception e) {
                        AppLog.w(TAG, "Camera " + cameraId + " Error destroying EGL surface: " + e.getMessage());
                    }
                    eglSurface = EGL14.EGL_NO_SURFACE;
                }

                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    try {
                        EGL14.eglDestroyContext(eglDisplay, eglContext);
                    } catch (Exception e) {
                        AppLog.w(TAG, "Camera " + cameraId + " Error destroying EGL context: " + e.getMessage());
                    }
                    eglContext = EGL14.EGL_NO_CONTEXT;
                }

                try {
                    EGL14.eglTerminate(eglDisplay);
                } catch (Exception e) {
                    AppLog.w(TAG, "Camera " + cameraId + " Error terminating EGL: " + e.getMessage());
                }
                eglDisplay = EGL14.EGL_NO_DISPLAY;
            }
        } catch (Exception e) {
            AppLog.e(TAG, "Camera " + cameraId + " Error during release", e);
        }

        inputSurfaceTexture = null;

        AppLog.d(TAG, "Camera " + cameraId + " EglSurfaceEncoder released");
    }

    public boolean isInitialized() {
        return isInitialized && !isReleased;
    }

    private void initEgl(Surface outputSurface) {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            throw new RuntimeException("Unable to get EGL14 display");
        }

        int[] version = new int[2];
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw new RuntimeException("Unable to initialize EGL14");
        }
        AppLog.d(TAG, "Camera " + cameraId + " EGL initialized: " + version[0] + "." + version[1]);

        int[] attribList = {
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT | EGL14.EGL_WINDOW_BIT,
                EGLExt.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
        };

        EGLConfig[] configs = new EGLConfig[1];
        int[] numConfigs = new int[1];
        if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)) {
            throw new RuntimeException("Unable to find suitable EGL config");
        }
        eglConfig = configs[0];

        int[] contextAttribList = {
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
        };
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribList, 0);
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            throw new RuntimeException("Unable to create EGL context");
        }

        int[] surfaceAttribList = {
                EGL14.EGL_NONE
        };
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, outputSurface, surfaceAttribList, 0);
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            throw new RuntimeException("Unable to create EGL window surface");
        }

        makeCurrent();

        AppLog.d(TAG, "Camera " + cameraId + " EGL setup complete");
    }

    private void initGl() {
        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (program == 0) {
            throw new RuntimeException("Unable to create shader program");
        }

        positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTextureCoord");
        mvpMatrixHandle = GLES20.glGetUniformLocation(program, "uMVPMatrix");
        texMatrixHandle = GLES20.glGetUniformLocation(program, "uTexMatrix");
        textureHandle = GLES20.glGetUniformLocation(program, "sTexture");

        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        textureId = textures[0];

        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        vertexBuffer = createFloatBuffer(VERTICES);
        texCoordBuffer = createFloatBuffer(TEXTURE_COORDS);

        laneVertexBuffer = createFloatBuffer(new float[8]);
        laneTexCoordBuffer = createFloatBuffer(new float[8]);

        watermarkOverlayProgram = createProgram(
                WATERMARK_OVERLAY_VERTEX_SHADER, WATERMARK_OVERLAY_FRAGMENT_SHADER);
        if (watermarkOverlayProgram != 0) {
            overlayPositionHandle = GLES20.glGetAttribLocation(watermarkOverlayProgram, "aPosition");
            overlayTexCoordHandle = GLES20.glGetAttribLocation(watermarkOverlayProgram, "aTexCoord");
            overlayTextureHandle = GLES20.glGetUniformLocation(watermarkOverlayProgram, "sWatermark");
            createBrandTexture();
        } else {
            AppLog.w(TAG, "Camera " + cameraId + " 叠加着色器创建失败：左上角应用名、四宫格的时间水印和信息条都画不了");
        }

        if (infoBar != null) {
            if (watermarkOverlayProgram == 0) {
                AppLog.w(TAG, "Camera " + cameraId + " 叠加着色器没建起来，信息条画不了，画面按整幅录");
                infoBar = null;
                barHeight = 0;
                contentHeight = height;
            } else {
                int[] barTextures = new int[1];
                GLES20.glGenTextures(1, barTextures, 0);
                infoBarTextureId = barTextures[0];
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, infoBarTextureId);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
                AppLog.i(TAG, "Camera " + cameraId + " 行驶信息条 " + width + "x" + barHeight
                        + "，" + infoBar.cellCount() + " 格；画面区 " + width + "x" + contentHeight);
            }
        }

        AppLog.d(TAG, "Camera " + cameraId + " OpenGL setup complete, textureId=" + textureId);
    }

    private void drawInfoBar() {
        com.kooo.evcam.telemetry.InfoBarRenderer bar = infoBar;
        if (bar == null || infoBarTextureId == 0 || watermarkOverlayProgram == 0) {
            return;
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, infoBarTextureId);
        if (bar.renderIfDue(com.kooo.evcam.telemetry.Telemetry.get().latest())) {
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bar.bitmap(), 0);
        }
        GLES20.glViewport(0, 0, width, barHeight);
        GLES20.glUseProgram(watermarkOverlayProgram);

        laneVertexScratch[0] = -1f; laneVertexScratch[1] = -1f;
        laneVertexScratch[2] = 1f;  laneVertexScratch[3] = -1f;
        laneVertexScratch[4] = -1f; laneVertexScratch[5] = 1f;
        laneVertexScratch[6] = 1f;  laneVertexScratch[7] = 1f;
        laneTexScratch[0] = 0f; laneTexScratch[1] = 1f;
        laneTexScratch[2] = 1f; laneTexScratch[3] = 1f;
        laneTexScratch[4] = 0f; laneTexScratch[5] = 0f;
        laneTexScratch[6] = 1f; laneTexScratch[7] = 0f;
        laneVertexBuffer.clear();
        laneVertexBuffer.put(laneVertexScratch);
        laneVertexBuffer.position(0);
        laneTexCoordBuffer.clear();
        laneTexCoordBuffer.put(laneTexScratch);
        laneTexCoordBuffer.position(0);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, infoBarTextureId);
        GLES20.glUniform1i(overlayTextureHandle, 0);
        GLES20.glEnableVertexAttribArray(overlayPositionHandle);
        GLES20.glVertexAttribPointer(overlayPositionHandle, 2, GLES20.GL_FLOAT, false, 0, laneVertexBuffer);
        GLES20.glEnableVertexAttribArray(overlayTexCoordHandle);
        GLES20.glVertexAttribPointer(overlayTexCoordHandle, 2, GLES20.GL_FLOAT, false, 0, laneTexCoordBuffer);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(overlayPositionHandle);
        GLES20.glDisableVertexAttribArray(overlayTexCoordHandle);
    }

    private void initWatermarkGl() {
        if (watermarkProgram != 0) {
            return;
        }

        AppLog.d(TAG, "Camera " + cameraId + " Initializing watermark OpenGL resources");

        watermarkProgram = createProgram(VERTEX_SHADER, FRAGMENT_SHADER_WITH_WATERMARK);
        if (watermarkProgram == 0) {
            AppLog.e(TAG, "Camera " + cameraId + " Failed to create watermark shader program");
            return;
        }

        watermarkPositionHandle = GLES20.glGetAttribLocation(watermarkProgram, "aPosition");
        watermarkTexCoordHandle = GLES20.glGetAttribLocation(watermarkProgram, "aTextureCoord");
        watermarkMvpMatrixHandle = GLES20.glGetUniformLocation(watermarkProgram, "uMVPMatrix");
        watermarkTexMatrixHandle = GLES20.glGetUniformLocation(watermarkProgram, "uTexMatrix");
        watermarkOesTextureHandle = GLES20.glGetUniformLocation(watermarkProgram, "sTexture");
        watermarkTextureHandle = GLES20.glGetUniformLocation(watermarkProgram, "sWatermarkTexture");
        watermarkRectHandle = GLES20.glGetUniformLocation(watermarkProgram, "uWatermarkRect");

        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        watermarkTextureId = textures[0];

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        watermarkBitmap = Bitmap.createBitmap(WATERMARK_WIDTH, WATERMARK_HEIGHT, Bitmap.Config.ARGB_8888);
        updateWatermarkBitmap();

        AppLog.d(TAG, "Camera " + cameraId + " Watermark OpenGL resources initialized, textureId=" + watermarkTextureId);
    }

    private void createBrandTexture() {
        if (brandLine.isEmpty()) {
            return;
        }
        Bitmap bitmap = null;
        try {
            int[] textures = new int[1];
            GLES20.glGenTextures(1, textures, 0);
            brandTextureId = textures[0];

            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, brandTextureId);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

            Paint shadow = new Paint();
            shadow.setColor(Color.BLACK);
            shadow.setTextSize(BRAND_TEXT_SIZE);
            shadow.setAntiAlias(true);
            shadow.setTypeface(Typeface.MONOSPACE);

            Paint text = new Paint();
            text.setColor(Color.WHITE);
            text.setTextSize(BRAND_TEXT_SIZE);
            text.setAntiAlias(true);
            text.setTypeface(Typeface.MONOSPACE);

            brandWidthPx = (int) Math.ceil(text.measureText(brandLine)) + 16;
            bitmap = Bitmap.createBitmap(brandWidthPx, BRAND_HEIGHT, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.TRANSPARENT);
            Canvas canvas = new Canvas(bitmap);

            canvas.drawText(brandLine, 8, 30, shadow);
            canvas.drawText(brandLine, 6, 28, text);

            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
        } catch (Exception e) {
            AppLog.w(TAG, "Camera " + cameraId + " 左上角应用名贴图创建失败，这一路不画应用名: " + e);
            if (brandTextureId != 0) {
                GLES20.glDeleteTextures(1, new int[]{brandTextureId}, 0);
                brandTextureId = 0;
            }
        } finally {
            if (bitmap != null) {
                bitmap.recycle();
            }
        }
    }

    private void drawOverlayQuad(int textureId, int bitmapWidth, int bitmapHeight,
                                 boolean alignRight, int dropPx) {
        if (textureId == 0) {
            return;
        }
        float w = 2.0f * bitmapWidth / width;
        float h = 2.0f * bitmapHeight / contentHeight;
        float margin = 0.02f;
        float left = alignRight ? (1.0f - margin - w) : (-1.0f + margin);
        float right = left + w;
        float top = 1.0f - margin - 2.0f * dropPx / contentHeight;
        float bottom = top - h;

        laneVertexScratch[0] = left;  laneVertexScratch[1] = bottom;
        laneVertexScratch[2] = right; laneVertexScratch[3] = bottom;
        laneVertexScratch[4] = left;  laneVertexScratch[5] = top;
        laneVertexScratch[6] = right; laneVertexScratch[7] = top;

        laneTexScratch[0] = 0f; laneTexScratch[1] = 1f;
        laneTexScratch[2] = 1f; laneTexScratch[3] = 1f;
        laneTexScratch[4] = 0f; laneTexScratch[5] = 0f;
        laneTexScratch[6] = 1f; laneTexScratch[7] = 0f;

        laneVertexBuffer.clear();
        laneVertexBuffer.put(laneVertexScratch);
        laneVertexBuffer.position(0);
        laneTexCoordBuffer.clear();
        laneTexCoordBuffer.put(laneTexScratch);
        laneTexCoordBuffer.position(0);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId);
        GLES20.glUniform1i(overlayTextureHandle, 0);

        GLES20.glEnableVertexAttribArray(overlayPositionHandle);
        GLES20.glVertexAttribPointer(overlayPositionHandle, 2, GLES20.GL_FLOAT, false, 0,
                laneVertexBuffer);
        GLES20.glEnableVertexAttribArray(overlayTexCoordHandle);
        GLES20.glVertexAttribPointer(overlayTexCoordHandle, 2, GLES20.GL_FLOAT, false, 0,
                laneTexCoordBuffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

        GLES20.glDisableVertexAttribArray(overlayPositionHandle);
        GLES20.glDisableVertexAttribArray(overlayTexCoordHandle);
    }

    private void updateWatermarkBitmap() {
        if (watermarkBitmap == null) {
            return;
        }

        String currentTime = watermarkDateFormat.format(new Date());
        
        if (currentTime.equals(lastWatermarkTime)) {
            return;
        }
        lastWatermarkTime = currentTime;

        watermarkBitmap.eraseColor(Color.TRANSPARENT);

        Canvas canvas = new Canvas(watermarkBitmap);

        Paint shadowPaint = new Paint();
        shadowPaint.setColor(Color.BLACK);
        shadowPaint.setTextSize(28);
        shadowPaint.setAntiAlias(true);
        shadowPaint.setTypeface(Typeface.MONOSPACE);

        Paint textPaint = new Paint();
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(28);
        textPaint.setAntiAlias(true);
        textPaint.setTypeface(Typeface.MONOSPACE);

        canvas.drawText(currentTime, 8, 32, shadowPaint);
        canvas.drawText(currentTime, 6, 30, textPaint);

        String info = watermarkInfoLine;
        if (info != null && !info.isEmpty()) {
            shadowPaint.setTextSize(22);
            textPaint.setTextSize(22);
            float baseline = 30 + WATERMARK_LINE_HEIGHT;
            canvas.drawText(info, 8, baseline + 2, shadowPaint);
            canvas.drawText(info, 6, baseline, textPaint);
        }

        if (watermarkTextureId != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, watermarkBitmap, 0);
        }
    }

    private void makeCurrent() {
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            throw new RuntimeException("eglMakeCurrent failed");
        }
    }

    private int createProgram(String vertexSource, String fragmentSource) {
        int vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexSource);
        if (vertexShader == 0) {
            return 0;
        }

        int fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
        if (fragmentShader == 0) {
            GLES20.glDeleteShader(vertexShader);
            return 0;
        }

        int program = GLES20.glCreateProgram();
        if (program == 0) {
            AppLog.e(TAG, "Could not create program");
            return 0;
        }

        GLES20.glAttachShader(program, vertexShader);
        GLES20.glAttachShader(program, fragmentShader);
        GLES20.glLinkProgram(program);

        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] != GLES20.GL_TRUE) {
            AppLog.e(TAG, "Could not link program: " + GLES20.glGetProgramInfoLog(program));
            GLES20.glDeleteProgram(program);
            return 0;
        }

        GLES20.glDeleteShader(vertexShader);
        GLES20.glDeleteShader(fragmentShader);

        return program;
    }

    private int loadShader(int shaderType, String source) {
        int shader = GLES20.glCreateShader(shaderType);
        if (shader == 0) {
            AppLog.e(TAG, "Could not create shader type " + shaderType);
            return 0;
        }

        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);

        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            AppLog.e(TAG, "Could not compile shader " + shaderType + ": " + GLES20.glGetShaderInfoLog(shader));
            GLES20.glDeleteShader(shader);
            return 0;
        }

        return shader;
    }

    private FloatBuffer createFloatBuffer(float[] data) {
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 4);
        bb.order(ByteOrder.nativeOrder());
        FloatBuffer fb = bb.asFloatBuffer();
        fb.put(data);
        fb.position(0);
        return fb;
    }

    private void checkGlError(String op) {
        int error;
        while ((error = GLES20.glGetError()) != GLES20.GL_NO_ERROR) {
            AppLog.e(TAG, "Camera " + cameraId + " " + op + ": glError " + error);
        }
    }
}
