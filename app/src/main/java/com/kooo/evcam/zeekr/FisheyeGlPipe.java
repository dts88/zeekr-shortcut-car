/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;

import com.kooo.evcam.AppLog;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class FisheyeGlPipe {

    private static final String TAG = "FisheyeGlPipe";
    private static final long START_TIMEOUT_MS = 1500;
    private static final long RELEASE_TIMEOUT_MS = 1000;
    private static final long WATCH_INTERVAL_MS = 2000;

    public static final float[] GRID_2X2 = {
            0f, 0f, 0.5f, 0.5f,
            0.5f, 0f, 0.5f, 0.5f,
            0f, 0.5f, 0.5f, 0.5f,
            0.5f, 0.5f, 0.5f, 0.5f,
    };
    private static final int MAX_LANES = 4;

    private static final String VERTEX_SHADER =
            "attribute vec2 aPosition;\n" +
            "varying vec2 vPos;\n" +
            "void main() {\n" +
            "    gl_Position = vec4(aPosition, 0.0, 1.0);\n" +
            "    vPos = vec2((aPosition.x + 1.0) * 0.5, (1.0 - aPosition.y) * 0.5);\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision highp float;\n" +
            "varying vec2 vPos;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "uniform mat4 uTexMatrix;\n" +
            "uniform vec4 uLanes[4];\n" +
            "uniform float uLaneCount;\n" +
            "uniform float uOn;\n" +
            "uniform float uProjection;\n" +
            "uniform float uParam;\n" +
            "const float HALF_PI = 1.5707963268;\n" +
            "vec2 corrected(vec2 p) {\n" +
            "    if (uProjection < 0.5) {\n" +
            "        vec2 plane = (p * 2.0 - 1.0) * uParam;\n" +
            "        float r = length(plane);\n" +
            "        if (r < 0.00001) return vec2(0.5);\n" +
            "        float sr = atan(r) / HALF_PI;\n" +
            "        return clamp(0.5 + plane / r * sr * 0.5, 0.0, 1.0);\n" +
            "    } else if (uProjection < 1.5) {\n" +
            "        float az = (p.x * 2.0 - 1.0) * uParam;\n" +
            "        float h = (p.y * 2.0 - 1.0) * uParam;\n" +
            "        float s = sin(az);\n" +
            "        float cosAngle = clamp(cos(az) / sqrt(1.0 + h * h), -1.0, 1.0);\n" +
            "        float sr = acos(cosAngle) / HALF_PI;\n" +
            "        float planar = sqrt(s * s + h * h);\n" +
            "        vec2 dir = planar > 0.00001 ? vec2(s, h) / planar : vec2(0.0);\n" +
            "        return clamp(0.5 + dir * sr * 0.5, 0.0, 1.0);\n" +
            "    } else {\n" +
            "        vec2 d = (p * 2.0 - 1.0) * uParam;\n" +
            "        float r = length(d);\n" +
            "        if (r < 0.00001) return vec2(0.5);\n" +
            "        float sr = 2.0 * atan(r) / HALF_PI;\n" +
            "        return clamp(0.5 + d / r * sr * 0.5, 0.0, 1.0);\n" +
            "    }\n" +
            "}\n" +
            "void main() {\n" +
            "    vec2 src = vPos;\n" +
            "    if (uOn > 0.5) {\n" +
            "        for (int i = 0; i < 4; i++) {\n" +
            "            if (float(i) >= uLaneCount) break;\n" +
            "            vec4 lane = uLanes[i];\n" +
            "            vec2 local = (vPos - lane.xy) / lane.zw;\n" +
            "            if (local.x >= 0.0 && local.x <= 1.0 && local.y >= 0.0 && local.y <= 1.0) {\n" +
            "                vec2 s = corrected(local);\n" +
            "                src = lane.xy + s * lane.zw;\n" +
            "                break;\n" +
            "            }\n" +
            "        }\n" +
            "    }\n" +
            "    vec4 t = uTexMatrix * vec4(src.x, 1.0 - src.y, 0.0, 1.0);\n" +
            "    gl_FragColor = texture2D(sTexture, t.xy);\n" +
            "}\n";

    private static final float[] QUAD = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};

    private static final class Correction {
        final boolean on;
        final float projection;
        final float parameter;

        Correction(boolean on, float projection, float parameter) {
            this.on = on;
            this.projection = projection;
            this.parameter = parameter;
        }
    }

    private final String name;
    private final SurfaceTexture output;
    private final int inputWidth;
    private final int inputHeight;
    private float[] lanes;
    private int laneCount;
    private final HandlerThread thread;
    private final Handler handler;

    private volatile Correction correction = new Correction(false, 0f, 1f);
    private volatile boolean released;
    private volatile boolean outputBroken;
    private volatile Runnable onReleased;

    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surface = EGL14.EGL_NO_SURFACE;
    private int program;
    private int texture;
    private int positionHandle;
    private int texMatrixHandle;
    private int lanesHandle;
    private int laneCountHandle;
    private int onHandle;
    private int projectionHandle;
    private int parameterHandle;
    private SurfaceTexture input;
    private final float[] texMatrix = new float[16];
    private final int[] size = new int[2];
    private FloatBuffer quad;
    private long frames;
    private long startedAtMs;

    private FisheyeGlPipe(String name, SurfaceTexture output, int inputWidth, int inputHeight,
                          float[] lanes) {
        this.name = name;
        this.output = output;
        this.inputWidth = inputWidth;
        this.inputHeight = inputHeight;
        int count = Math.min(MAX_LANES, lanes == null ? 0 : lanes.length / 4);
        this.laneCount = count;
        this.lanes = Arrays.copyOf(lanes == null ? new float[0] : lanes, MAX_LANES * 4);
        this.thread = new HandlerThread("FisheyeGl-" + name);
        this.thread.start();
        this.handler = new Handler(thread.getLooper());
    }

    public static FisheyeGlPipe start(String name, SurfaceTexture output,
                                      int inputWidth, int inputHeight, float[] lanes) {
        if (output == null || inputWidth <= 0 || inputHeight <= 0) {
            return null;
        }
        FisheyeGlPipe pipe = new FisheyeGlPipe(name, output, inputWidth, inputHeight, lanes);
        CountDownLatch ready = new CountDownLatch(1);
        boolean[] ok = new boolean[1];
        pipe.handler.post(() -> {
            try {
                pipe.init();
                ok[0] = true;
            } catch (RuntimeException e) {
                AppLog.e(TAG, name + " 起不来，照旧直连: " + e);
                pipe.teardown();
            } finally {
                ready.countDown();
            }
        });
        try {
            if (!ready.await(START_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                AppLog.e(TAG, name + " " + START_TIMEOUT_MS + "ms 内没准备好，照旧直连");
                pipe.release();
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pipe.release();
            return null;
        }
        if (!ok[0]) {
            pipe.thread.quitSafely();
            return null;
        }
        return pipe;
    }

    public Surface newInputSurface() {
        SurfaceTexture in = input;
        return in == null || released ? null : new Surface(in);
    }

    public boolean isAlive() {
        return !released && !outputBroken;
    }

    public void setLanes(float[] newLanes) {
        final int count = Math.min(MAX_LANES, newLanes == null ? 0 : newLanes.length / 4);
        final float[] copy = Arrays.copyOf(newLanes == null ? new float[0] : newLanes, MAX_LANES * 4);
        if (released) {
            return;
        }
        handler.post(() -> {
            if (Arrays.equals(copy, lanes) && count == laneCount) {
                return;
            }
            lanes = copy;
            laneCount = count;
            drawLatest();
        });
    }

    public static float[] gridLanes(float contentFraction) {
        float f = Math.max(0.01f, Math.min(1f, contentFraction));
        float h = 0.5f * f;
        return new float[]{
                0f, 0f, 0.5f, h,
                0.5f, 0f, 0.5f, h,
                0f, h, 0.5f, h,
                0.5f, h, 0.5f, h,
        };
    }

    public SurfaceTexture output() {
        return output;
    }

    public void setOnReleased(Runnable action) {
        onReleased = action;
    }

    public void setCorrection(boolean on, float fovDegrees, String projection) {
        correction = new Correction(on,
                FisheyeProjection.shaderProjectionCode(projection),
                FisheyeProjection.shaderParameter(fovDegrees, projection));
        if (!released) {
            handler.post(this::drawLatest);
        }
    }

    public void setOutputSize(int width, int height) {
        if (width <= 0 || height <= 0 || released) {
            return;
        }
        handler.post(() -> {
            if (!released && !output.isReleased()) {
                output.setDefaultBufferSize(width, height);
            }
        });
    }

    public void release() {
        if (released) {
            return;
        }
        released = true;
        if (Looper.myLooper() == thread.getLooper()) {
            teardown();
            thread.quitSafely();
            return;
        }
        CountDownLatch done = new CountDownLatch(1);
        handler.post(() -> {
            teardown();
            done.countDown();
        });
        thread.quitSafely();
        try {
            done.await(RELEASE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void init() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (display == EGL14.EGL_NO_DISPLAY) {
            throw new IllegalStateException("no EGL display");
        }
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw new IllegalStateException("eglInitialize failed");
        }
        int[] attributes = {
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] < 1) {
            throw new IllegalStateException("no suitable EGL config");
        }
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        if (context == EGL14.EGL_NO_CONTEXT) {
            throw new IllegalStateException("eglCreateContext failed 0x"
                    + Integer.toHexString(EGL14.eglGetError()));
        }
        surface = EGL14.eglCreateWindowSurface(display, configs[0], output,
                new int[]{EGL14.EGL_NONE}, 0);
        if (surface == EGL14.EGL_NO_SURFACE) {
            throw new IllegalStateException("eglCreateWindowSurface failed 0x"
                    + Integer.toHexString(EGL14.eglGetError()));
        }
        if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
            throw new IllegalStateException("eglMakeCurrent failed");
        }

        program = link(VERTEX_SHADER, FRAGMENT_SHADER);
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        texMatrixHandle = GLES20.glGetUniformLocation(program, "uTexMatrix");
        lanesHandle = GLES20.glGetUniformLocation(program, "uLanes");
        laneCountHandle = GLES20.glGetUniformLocation(program, "uLaneCount");
        onHandle = GLES20.glGetUniformLocation(program, "uOn");
        projectionHandle = GLES20.glGetUniformLocation(program, "uProjection");
        parameterHandle = GLES20.glGetUniformLocation(program, "uParam");
        quad = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        quad.put(QUAD).position(0);

        int[] names = new int[1];
        GLES20.glGenTextures(1, names, 0);
        texture = names[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        input = new SurfaceTexture(texture);
        input.setDefaultBufferSize(inputWidth, inputHeight);
        input.setOnFrameAvailableListener(st -> drawFrame(), handler);
        startedAtMs = SystemClock.elapsedRealtime();
        handler.postDelayed(this::watchOutput, WATCH_INTERVAL_MS);
        AppLog.i(TAG, name + " 准备好：输入 " + inputWidth + "x" + inputHeight
                + "，" + laneCount + " 路，GL " + version[0] + "." + version[1]);
    }

    private void drawFrame() {
        if (released || input == null) {
            return;
        }
        try {
            input.updateTexImage();
            input.getTransformMatrix(texMatrix);
        } catch (RuntimeException e) {
            AppLog.w(TAG, name + " 取帧失败: " + e);
            return;
        }
        frames++;
        if (frames == 1) {
            AppLog.i(TAG, name + " 第一帧，距准备好 "
                    + (SystemClock.elapsedRealtime() - startedAtMs) + "ms");
        }
        drawLatest();
    }

    private void drawLatest() {
        if (released || outputBroken || frames == 0 || surface == EGL14.EGL_NO_SURFACE) {
            return;
        }
        if (output.isReleased()) {
            outputBroken = true;
            AppLog.i(TAG, name + " 屏幕上那一块已经释放，只取帧不画");
            return;
        }
        EGL14.eglQuerySurface(display, surface, EGL14.EGL_WIDTH, size, 0);
        EGL14.eglQuerySurface(display, surface, EGL14.EGL_HEIGHT, size, 1);
        GLES20.glViewport(0, 0, size[0], size[1]);

        Correction c = correction;
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture);
        GLES20.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0);
        GLES20.glUniform4fv(lanesHandle, MAX_LANES, lanes, 0);
        GLES20.glUniform1f(laneCountHandle, laneCount);
        GLES20.glUniform1f(onHandle, c.on ? 1f : 0f);
        GLES20.glUniform1f(projectionHandle, c.projection);
        GLES20.glUniform1f(parameterHandle, c.parameter);
        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, quad);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(positionHandle);

        if (!EGL14.eglSwapBuffers(display, surface)) {
            outputBroken = true;
            AppLog.w(TAG, name + " 画不上屏幕了 0x" + Integer.toHexString(EGL14.eglGetError())
                    + "，之后只取帧不画");
        }
    }

    private void watchOutput() {
        if (released) {
            return;
        }
        if (output.isReleased()) {
            AppLog.i(TAG, name + " 屏幕上那一块没了，收掉（共 " + frames + " 帧）");
            Runnable action = onReleased;
            release();
            if (action != null) {
                action.run();
            }
            return;
        }
        handler.postDelayed(this::watchOutput, WATCH_INTERVAL_MS);
    }

    private void teardown() {
        released = true;
        handler.removeCallbacksAndMessages(null);
        try {
            if (input != null) {
                input.setOnFrameAvailableListener(null);
                input.release();
                input = null;
            }
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (program != 0) {
                    GLES20.glDeleteProgram(program);
                    program = 0;
                }
                if (texture != 0) {
                    GLES20.glDeleteTextures(1, new int[]{texture}, 0);
                    texture = 0;
                }
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT);
                if (surface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, surface);
                    surface = EGL14.EGL_NO_SURFACE;
                }
                if (context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, context);
                    context = EGL14.EGL_NO_CONTEXT;
                }
                EGL14.eglReleaseThread();
            }
        } catch (RuntimeException e) {
            AppLog.w(TAG, name + " 收拾时出错: " + e);
        }
        AppLog.i(TAG, name + " 已收掉，共画 " + frames + " 帧");
    }

    private static int link(String vertexSource, String fragmentSource) {
        int vertex = compile(GLES20.GL_VERTEX_SHADER, vertexSource);
        int fragment = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
        int program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vertex);
        GLES20.glAttachShader(program, fragment);
        GLES20.glLinkProgram(program);
        int[] status = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
        GLES20.glDeleteShader(vertex);
        GLES20.glDeleteShader(fragment);
        if (status[0] != GLES20.GL_TRUE) {
            String log = GLES20.glGetProgramInfoLog(program);
            GLES20.glDeleteProgram(program);
            throw new IllegalStateException("shader link failed: " + log);
        }
        return program;
    }

    private static int compile(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new IllegalStateException("shader compile failed: " + log);
        }
        return shader;
    }
}
