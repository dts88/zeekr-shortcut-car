/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) 2026 FerixzTanz - https://github.com/FerixzTanz
 * Portions Copyright (C) 2026 lelelolo - https://github.com/lelelolo
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.app.Presentation;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.AppLog;
import com.kooo.evcam.AutoFitTextureView;
import com.kooo.evcam.blackbox.BlackBox;

public class SideViewHudWindow extends ViewGroup implements SideViewOutputWindow {

    private static final String TAG = "SideViewHud";

    private static final long TICK_MS = 250L;

    private final class Picture {
        final int lane;
        final SideViewPicture picture;
        final SideViewFade fade;
        boolean shown;
        float alpha = 1f;

        Picture(int lane) {
            this.lane = lane;
            this.picture = new SideViewPicture(appConfig);
            this.fade = new SideViewFade(a -> {
                alpha = a;
                invalidate();
            });
        }
    }

    private final AppConfig appConfig;
    private final Display display;
    private final AutoFitTextureView textureView;
    private final Picture left;
    private final Picture right;
    private final FisheyeMesh.Painter paintTexture = this::drawTextureOnce;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint fadePaint = new Paint();
    private final SideViewEdge edge = new SideViewEdge();

    private Presentation presentation;
    private FrameLayout root;
    private boolean attached;
    private boolean geometryNoted;
    private boolean night;
    private Paint tonePaint;
    private boolean mirrored;
    private int fadePercent;
    private int fadeWidth;
    private int fadeHeight;
    private float fadePx;
    private Shader[] fadeShaders;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isShowing()) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            for (Picture p : new Picture[]{left, right}) {
                if (p.shown && p.picture.checkStale(now)) {
                    if (p.picture.isStale()) {
                        AppLog.i(TAG, (cluster() ? "仪表" : "HUD") + " 盲区画面「" + LaneCycle.labelOf(p.lane) + "」"
                                + SideViewPicture.STALE_MS + " ms 没有新帧：盖上");
                    }
                    invalidate();
                }
            }
            if (edge.tick(left.shown, right.shown)) {
                invalidate();
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    public SideViewHudWindow(Context context, AppConfig appConfig, Display display) {
        super(context);
        this.appConfig = appConfig;
        this.display = display;
        this.left = new Picture(LaneCycle.LEFT);
        this.right = new Picture(LaneCycle.RIGHT);
        setBackgroundColor(0);
        setWillNotDraw(false);
        textureView = new AutoFitTextureView(context);
        addView(textureView);
        fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        readLook();
    }

    public int displayId() {
        return display.getDisplayId();
    }

    @Override
    public AutoFitTextureView getTextureView() {
        return textureView;
    }

    @Override
    public void setSourceSize(Size size) {
        boolean changed = left.picture.setSourceSize(size);
        changed |= right.picture.setSourceSize(size);
        if (changed) {
            invalidate();
        }
    }

    @Override
    public boolean hasGeometry() {
        return left.picture.hasGeometry();
    }

    @Override
    public boolean isAttached() {
        return attached && presentation != null && presentation.isShowing();
    }

    @Override
    public boolean isShowing() {
        return isAttached() && (left.shown || right.shown);
    }

    @Override
    public boolean isShowing(int side) {
        return isAttached() && picture(side).shown;
    }

    @Override
    public void applyAim() {
        invalidate();
    }

    @Override
    public void setAlert(int side, int level) {
        if (edge.set(side, level) && isShowing(side)) {
            invalidate();
        }
    }

    public void setNight(boolean night) {
        if (this.night != night) {
            this.night = night;
            readLook();
            applyWindowAlpha();
            invalidate();
        }
    }

    public void applyConfig() {
        readLook();
        if (isAttached()) {
            requestLayout();
            applyWindowAlpha();
        }
        invalidate();
    }

    private void readLook() {
        int contrast = contrast(night);
        if (HudPicture.toneIsIdentity(contrast)) {
            tonePaint = null;
        } else {
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(HudPicture.toneMatrix(contrast))));
            tonePaint = paint;
        }
        mirrored = mirror();
        fadePercent = edgeFade();
        fadeShaders = null;
    }


    protected boolean cluster() {
        return false;
    }

    protected HudPicture.Rect pictureRect(int width, int height, int side) {
        return HudPicture.place(width, height, appConfig.getHudHeight(), appConfig.getHudShape(), appConfig.getHudEdge(),
                appConfig.getHudVertical(), side == LaneCycle.RIGHT);
    }

    protected int contrast(boolean night) {
        return appConfig.getHudContrast(night);
    }

    protected boolean mirror() {
        return appConfig.isHudMirrored();
    }

    protected int edgeFade() {
        return appConfig.getHudFade();
    }

    protected float opacity(boolean night) {
        return HudPicture.opacity(appConfig.getHudOpacity(), appConfig.getHudNight(), night);
    }

    protected void placeWindow(Window window) {
    }

    protected int presentationTheme() {
        return 0;
    }

    private Picture picture(int side) {
        return side == LaneCycle.RIGHT ? right : left;
    }

    @Override
    public void attachHidden(int side) {
        for (Picture p : new Picture[]{left, right}) {
            p.fade.stop();
            p.shown = false;
        }
        attach();
    }

    @Override
    public void show(int side) {
        Picture p = picture(side);
        p.fade.restore();
        if (!(isAttached() && p.shown)) {
            p.picture.beginShowing(SystemClock.uptimeMillis());
        }
        p.shown = true;
        attach();
    }

    @Override
    public void conceal(int side) {
        Picture p = picture(side);
        p.fade.stop();
        if (!isAttached() || !p.shown) {
            return;
        }
        p.shown = false;
        if (!isShowing()) {
            handler.removeCallbacks(tick);
        }
        applyWindowAlpha();
        syncCanvas();
        invalidate();
    }

    @Override
    public void fadeOut(int side, long durationMs) {
        if (isShowing(side)) {
            picture(side).fade.start(durationMs);
        }
    }

    @Override
    public boolean isFading(int side) {
        return picture(side).fade.isFading();
    }

    @Override
    public void detach() {
        handler.removeCallbacks(tick);
        for (Picture p : new Picture[]{left, right}) {
            p.fade.stop();
            p.shown = false;
        }
        Presentation p = presentation;
        FrameLayout frame = root;
        presentation = null;
        root = null;
        attached = false;
        if (frame != null) {
            try {
                frame.removeView(this);
            } catch (Exception ignored) {
            }
        }
        if (p != null) {
            try {
                p.dismiss();
            } catch (Exception e) {
                AppLog.w(TAG, (cluster() ? "仪表" : "HUD") + " 窗口收起失败: " + e);
            }
        }
    }

    private void attach() {
        if (!isAttached()) {
            if (attached) {
                detach();
                return;
            }
            try {
                int theme = presentationTheme();
                Presentation p = theme == 0 ? new Presentation(getContext(), display)
                        : new Presentation(getContext(), display, theme);
                geometryNoted = false;
                FrameLayout frame = new FrameLayout(p.getContext());
                frame.setBackgroundColor(0);
                frame.addView(this, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                p.setContentView(frame);
                Window window = p.getWindow();
                if (window != null) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    window.setBackgroundDrawable(new ColorDrawable(0));
                    placeWindow(window);
                }
                presentation = p;
                root = frame;
                attached = true;
                applyWindowAlpha();
                syncCanvas();
                p.show();
            } catch (Throwable t) {
                AppLog.e(TAG, (cluster() ? "仪表" : "HUD") + " 窗口添加失败（屏 " + display.getDisplayId() + "）", t);
                detach();
                return;
            }
        } else {
            applyWindowAlpha();
            syncCanvas();
        }
        if (left.shown || right.shown) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, TICK_MS);
        }
        invalidate();
    }

    private HudPicture.Rect placement(int side) {
        return pictureRect(getWidth(), getHeight(), side);
    }

    private void applyWindowAlpha() {
        Presentation p = presentation;
        Window window = p != null ? p.getWindow() : null;
        if (window == null) {
            return;
        }
        WindowManager.LayoutParams attrs = window.getAttributes();
        attrs.alpha = left.shown || right.shown ? opacity(night) : 0f;
        window.setAttributes(attrs);
    }

    @Override
    public void syncCanvas() {
        int visibility = left.shown || right.shown || !textureView.isAvailable() ? View.VISIBLE : View.INVISIBLE;
        if (textureView.getVisibility() != visibility) {
            textureView.setVisibility(visibility);
        }
    }

    @Override
    public void noteFrame() {
        long now = SystemClock.uptimeMillis();
        boolean redraw = left.picture.noteFrame(now, left.shown);
        redraw |= right.picture.noteFrame(now, right.shown);
        if (redraw) {
            invalidate();
        }
    }

    @Override
    public String describe() {
        return "display=" + display.getDisplayId() + " attached=" + attached
                + " presentation=" + (presentation == null ? "none" : presentation.isShowing() ? "showing" : "gone")
                + " left=" + describe(left) + " right=" + describe(right)
                + " canvas=" + (textureView.isAvailable() ? "ready" : "none")
                + " geometry=" + (hasGeometry() ? "known" : "unknown") + " night=" + night;
    }

    private String describe(Picture p) {
        return !p.shown ? "hidden" : (p.picture.covered() ? "covered" : "live") + (p.fade.isFading() ? "+fading" : "")
                + "+edge:" + edge.describe(p.lane);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        HudPicture.Rect rect = pictureRect(getMeasuredWidth(), getMeasuredHeight(), LaneCycle.LEFT);
        textureView.measure(MeasureSpec.makeMeasureSpec(Math.max(1, rect.width), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(1, rect.height), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        textureView.layout(0, 0, textureView.getMeasuredWidth(), textureView.getMeasuredHeight());
        if (attached && !geometryNoted && getWidth() > 0) {
            geometryNoted = true;
            int[] at = new int[2];
            getLocationOnScreen(at);
            BlackBox.note("盲区画面" + (cluster() ? "（仪表）" : "（HUD）") + "窗口：屏 " + display.getDisplayId()
                    + " 上 (" + at[0] + ", " + at[1] + ") 起，" + getWidth() + "×" + getHeight());
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        if (!left.shown && !right.shown) {
            if (!textureView.isAvailable()) {
                drawTextureOnce(canvas);
            }
            return;
        }
        for (Picture p : new Picture[]{left, right}) {
            if (p.shown) {
                drawPicture(canvas, p);
            }
        }
    }

    private void drawPicture(Canvas canvas, Picture p) {
        HudPicture.Rect rect = placement(p.lane);
        int width = rect.width;
        int height = rect.height;
        if (width <= 0 || height <= 0) {
            return;
        }
        int outer = canvas.save();
        canvas.translate(rect.left, rect.top);
        canvas.clipRect(0, 0, width, height);
        if (p.alpha < 1f) {
            canvas.saveLayerAlpha(0f, 0f, width, height, Math.round(255 * Math.max(0f, p.alpha)));
        }
        canvas.drawColor(0xFF000000);
        float edgePx = SideViewAlert.hudStrokePx(width, height);
        if (!p.picture.live()) {
            p.picture.draw(canvas, width, height, p.lane, paintTexture);
            edge.draw(canvas, p.lane, width, height, edgePx);
            canvas.restoreToCount(outer);
            return;
        }
        float fade = HudPicture.fadePx(fadePercent, width, height);
        boolean layer = tonePaint != null || fade > 0f;
        int save = layer ? canvas.saveLayer(0f, 0f, width, height, tonePaint) : canvas.save();
        if (mirrored) {
            canvas.scale(-1f, 1f, width / 2f, height / 2f);
        }
        p.picture.draw(canvas, width, height, p.lane, paintTexture);
        if (fade > 0f) {
            if (mirrored) {
                canvas.scale(-1f, 1f, width / 2f, height / 2f);
            }
            eraseEdges(canvas, width, height, fade);
        }
        canvas.restoreToCount(save);
        edge.draw(canvas, p.lane, width, height, edgePx);
        canvas.restoreToCount(outer);
    }

    private void eraseEdges(Canvas canvas, int width, int height, float fade) {
        if (fadeShaders == null || fadeWidth != width || fadeHeight != height || fadePx != fade) {
            int opaque = 0xFF000000;
            int clear = 0x00000000;
            fadeShaders = new Shader[]{
                    new LinearGradient(0f, 0f, fade, 0f, opaque, clear, Shader.TileMode.CLAMP),
                    new LinearGradient(width, 0f, width - fade, 0f, opaque, clear, Shader.TileMode.CLAMP),
                    new LinearGradient(0f, 0f, 0f, fade, opaque, clear, Shader.TileMode.CLAMP),
                    new LinearGradient(0f, height, 0f, height - fade, opaque, clear, Shader.TileMode.CLAMP)};
            fadeWidth = width;
            fadeHeight = height;
            fadePx = fade;
        }
        fadePaint.setShader(fadeShaders[0]);
        canvas.drawRect(0f, 0f, fade, height, fadePaint);
        fadePaint.setShader(fadeShaders[1]);
        canvas.drawRect(width - fade, 0f, width, height, fadePaint);
        fadePaint.setShader(fadeShaders[2]);
        canvas.drawRect(0f, 0f, width, fade, fadePaint);
        fadePaint.setShader(fadeShaders[3]);
        canvas.drawRect(0f, height - fade, width, height, fadePaint);
        fadePaint.setShader(null);
    }

    private void drawTextureOnce(Canvas canvas) {
        drawChild(canvas, textureView, getDrawingTime());
    }
}
