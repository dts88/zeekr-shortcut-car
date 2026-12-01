/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.kooo.evcam.AppConfig;
import com.kooo.evcam.R;
import com.kooo.evcam.screens.Shots;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;

/**
 * 悬浮按钮中间写限速（「设置 → 按键 → 悬浮按钮显示限速」，项目所有者 2026-11-28）：没在录、在录、等摄像头三种样子，
 * 各画「没有限速」「60」「110」。数字代替中间的点 / 方块，是正文色；没在录、写着限速时外圈整圈录制红，像限速牌
 * （项目所有者 2026-11-29）。
 *
 * <p>车机白天黑夜切换时按钮不重建（项目所有者 2026-11-29：白天时数字是白的，和淡粉的底分不清），
 * 按钮上的颜色都在画的时候照此刻的日夜取。</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FloatingSpeedLimitShotsTest {

    /** 没在录、等摄像头、在录。 */
    private static final boolean[][] STATES = {{false, false}, {true, true}, {true, false}};

    @Test
    public void byDay() {
        shot(Shots.DAY, "day");
    }

    @Test
    public void byNight() {
        shot(Shots.NIGHT, "night");
    }

    /** 给项目所有者看的那一张：上排白天、下排夜间，从左到右没在录、等摄像头、在录，都写 60。 */
    @Test
    public void allColors() {
        RuntimeEnvironment.setQualifiers(Shots.DAY);
        Context context = RuntimeEnvironment.getApplication();
        int size = buttonSize(context);
        int gap = Math.round(24 * context.getResources().getDisplayMetrics().density);
        int band = size + 2 * gap;
        Bitmap bitmap = Bitmap.createBitmap(gap + STATES.length * (size + gap), 2 * band, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        String[] themes = {Shots.DAY, Shots.NIGHT};
        for (int row = 0; row < themes.length; row++) {
            RuntimeEnvironment.setQualifiers(themes[row]);
            canvas.save();
            canvas.translate(0, row * band);
            canvas.clipRect(0, 0, bitmap.getWidth(), band);
            canvas.drawColor(ContextCompat.getColor(context, R.color.bg));
            for (int col = 0; col < STATES.length; col++) {
                RecordingFloatingService.RecordingButtonView button = button(context, size);
                button.setRecording(STATES[col][0], STATES[col][1]);
                button.setProgress(0.35f);
                button.setLimit("60");
                canvas.save();
                canvas.translate(gap + col * (size + gap), gap);
                button.draw(canvas);
                canvas.restore();
            }
            canvas.restore();
        }
        File file = Shots.save(bitmap, "floating-speed-limit-colors");
        assertTrue(file + " 是空的", file.length() > 2_000);
    }

    /**
     * 按钮夜间建出来、车机切到白天再画：数字是白天的正文色（深色），不是夜间的（近白）；再切回夜间又是夜间的。
     * 原来数字的颜色在建按钮那一刻定下，底色每次画时取，于是白天出现白字配淡粉的底。
     */
    @Test
    public void followsDayNightSwitch() {
        RuntimeEnvironment.setQualifiers(Shots.NIGHT);
        Context context = RuntimeEnvironment.getApplication();
        int size = buttonSize(context);
        int dayText = 0xFF2A2B2E;
        int nightText = 0xFFF0F1F2;
        assertEquals(nightText, ContextCompat.getColor(context, R.color.text_primary));
        RecordingFloatingService.RecordingButtonView[] buttons = new RecordingFloatingService.RecordingButtonView[STATES.length];
        for (int i = 0; i < STATES.length; i++) {
            buttons[i] = button(context, size);
            buttons[i].setRecording(STATES[i][0], STATES[i][1]);
            buttons[i].setProgress(0.35f);
            buttons[i].setLimit("60");
        }

        RuntimeEnvironment.setQualifiers(Shots.DAY);
        assertEquals(dayText, ContextCompat.getColor(context, R.color.text_primary));
        Shots.save(row(context, buttons, size), "floating-speed-limit-night-to-day");
        for (RecordingFloatingService.RecordingButtonView button : buttons) {
            Bitmap one = alone(button, size);
            assertTrue("白天是深色的字", count(one, dayText, size) > 50);
            assertEquals("白天没有近白的字", 0, count(one, nightText, size));
        }

        RuntimeEnvironment.setQualifiers(Shots.NIGHT);
        for (RecordingFloatingService.RecordingButtonView button : buttons) {
            Bitmap one = alone(button, size);
            assertTrue("夜间是近白的字", count(one, nightText, size) > 50);
            assertEquals("夜间没有深色的字", 0, count(one, dayText, size));
        }
    }

    /**
     * 外圈（项目所有者 2026-11-29）：没在录、写着限速时整圈录制红；没写限速、等摄像头照旧灰圈；在录照旧是轨道，
     * 红弧从十二点走到 35%，量的是九点钟那一处。白天、夜间各一遍。
     */
    @Test
    public void idleRingIsRedWithLimit() {
        for (String theme : new String[] {Shots.DAY, Shots.NIGHT}) {
            RuntimeEnvironment.setQualifiers(theme);
            Context context = RuntimeEnvironment.getApplication();
            int size = buttonSize(context);
            int red = ContextCompat.getColor(context, R.color.recording);
            int gray = ContextCompat.getColor(context, R.color.text_tertiary);
            int track = ContextCompat.getColor(context, R.color.recording_track);
            assertRing(context, size, false, false, "60", red);
            assertRing(context, size, false, false, null, gray);
            assertRing(context, size, true, true, "60", gray);
            assertRing(context, size, true, false, "60", track);
        }
    }

    private static void assertRing(Context context, int size, boolean recording, boolean waiting, String limit,
            int expected) {
        RecordingFloatingService.RecordingButtonView button = button(context, size);
        button.setRecording(recording, waiting);
        button.setProgress(0.35f);
        button.setLimit(limit);
        Bitmap one = alone(button, size);
        float radius = size / 2f - 6;
        int pixel = one.getPixel(Math.round(size / 2f - radius * 0.72f), Math.round(size / 2f));
        assertTrue(String.format("外圈九点钟那一处是 #%08X，应为 #%08X（在录 %b，等摄像头 %b，限速 %s）",
                pixel, expected, recording, waiting, limit), near(pixel, expected));
    }

    private void shot(String qualifiers, String tag) {
        RuntimeEnvironment.setQualifiers(qualifiers);
        Context context = RuntimeEnvironment.getApplication();
        float density = context.getResources().getDisplayMetrics().density;
        int size = buttonSize(context);
        int gap = Math.round(24 * density);
        String[] limits = {null, "60", "110"};
        boolean[][] states = {{false, false}, {true, false}, {true, true}};  // 没在录、在录、等摄像头
        int width = gap + limits.length * (size + gap);
        int height = gap + states.length * (size + gap);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(ContextCompat.getColor(context, R.color.bg));
        for (int row = 0; row < states.length; row++) {
            for (int col = 0; col < limits.length; col++) {
                RecordingFloatingService.RecordingButtonView button = button(context, size);
                button.setRecording(states[row][0], states[row][1]);
                button.setProgress(0.35f);
                button.setLimit(limits[col]);
                canvas.save();
                canvas.translate(gap + col * (size + gap), gap + row * (size + gap));
                button.draw(canvas);
                canvas.restore();
            }
        }
        File file = Shots.save(bitmap, "floating-speed-limit-" + tag);
        assertTrue(file + " 是空的", file.length() > 2_000);
    }

    private static int buttonSize(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(new AppConfig(context).getRecordingFloatingButtonSizeDp() * density);
    }

    /**
     * 仪表上的限速角标（项目所有者 2026-12-01）：照悬浮按钮画，没有方底和阴影，圈里填按钮的底色，圈的外沿贴着边 ——
     * 左边、上边正中往里半个线宽是圈的颜色，角上（圈外面）透明，圈里数字上面那一段是底色。白天、夜间各量一遍。
     * 图上一行白天、一行夜间：没在录的 80 / 100 / 120 / 140，再一个在录（35%）的 100；底是示意的深色地图。
     */
    @Test
    public void clusterBadge() {
        String[] themes = {Shots.DAY, Shots.NIGHT};
        int[] sizes = {80, 100, 120, 140};
        int gap = 24;
        int cell = 140 + gap;
        Bitmap sheet = Bitmap.createBitmap(gap + (sizes.length + 1) * cell, gap + themes.length * cell,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sheet);
        canvas.drawColor(0xFF1C2530);
        for (int t = 0; t < themes.length; t++) {
            RuntimeEnvironment.setQualifiers(themes[t]);
            Context context = RuntimeEnvironment.getApplication();
            RecordingFloatingService.RecordingButtonView idle = badge(context, 100);
            idle.setLimit("60");
            Bitmap one = alone(idle, 100);
            int red = ContextCompat.getColor(context, R.color.recording);
            assertTrue("圈贴着左边", near(one.getPixel(4, 50), red));
            assertTrue("圈贴着上边", near(one.getPixel(50, 4), red));
            assertEquals("角上是透明的", 0, Color.alpha(one.getPixel(2, 2)));
            assertTrue("圈里是底色", near(one.getPixel(50, 13), ContextCompat.getColor(context, R.color.sunken)));
            int x = gap;
            for (int size : sizes) {
                RecordingFloatingService.RecordingButtonView b = badge(context, size);
                b.setLimit("60");
                place(canvas, alone(b, size), x, gap + t * cell);
                x += cell;
            }
            RecordingFloatingService.RecordingButtonView live = badge(context, 100);
            live.setRecording(true, false);
            live.setProgress(0.35f);
            live.setLimit("60");
            place(canvas, alone(live, 100), x, gap + t * cell);
        }
        File file = Shots.save(sheet, "cluster-limit-badge");
        assertTrue(file + " 是空的", file.length() > 2_000);
    }

    /** 按钮的状态照样给另一处（仪表上的限速角标）：接上时先给一遍，之后每一变都给。 */
    @Test
    public void theBadgeMirrorsTheButton() {
        RuntimeEnvironment.setQualifiers(Shots.DAY);
        Context context = RuntimeEnvironment.getApplication();
        RecordingFloatingService.RecordingButtonView source = button(context, 100);
        source.setLimit("80");
        String[] limit = new String[1];
        boolean[] recording = new boolean[1];
        float[] progress = new float[1];
        source.setMirror(new RecordingFloatingService.RecordingButtonView.Mirror() {
            @Override
            public void setRecording(boolean r, boolean waiting) {
                recording[0] = r;
            }

            @Override
            public void setProgress(float value) {
                progress[0] = value;
            }

            @Override
            public void setLimit(String text) {
                limit[0] = text;
            }
        });
        assertEquals("接上时先给一遍", "80", limit[0]);
        source.setRecording(true, false);
        source.setProgress(0.5f);
        source.setLimit(null);
        assertTrue(recording[0]);
        assertEquals(0.5f, progress[0], 0.001f);
        assertEquals("没有限速也照样给", null, limit[0]);
    }

    /** 原大贴上去：按像素对像素画，不照两张图的密度缩放（图上建在不同的日夜限定之下）。 */
    private static void place(Canvas canvas, Bitmap bitmap, int x, int y) {
        canvas.drawBitmap(bitmap, null, new android.graphics.Rect(x, y, x + bitmap.getWidth(), y + bitmap.getHeight()), null);
    }

    private static RecordingFloatingService.RecordingButtonView badge(Context context, int size) {
        RecordingFloatingService.RecordingButtonView badge = new RecordingFloatingService.RecordingButtonView(context, size, true);
        badge.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        badge.layout(0, 0, size, size);
        return badge;
    }

    private static RecordingFloatingService.RecordingButtonView button(Context context, int size) {
        RecordingFloatingService.RecordingButtonView button = new RecordingFloatingService.RecordingButtonView(context, size);
        button.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY));
        button.layout(0, 0, size, size);
        return button;
    }

    /** 几个按钮排成一行，底是此刻日夜的整屏底色。 */
    private static Bitmap row(Context context, RecordingFloatingService.RecordingButtonView[] buttons, int size) {
        int gap = Math.round(24 * context.getResources().getDisplayMetrics().density);
        Bitmap bitmap = Bitmap.createBitmap(gap + buttons.length * (size + gap), size + 2 * gap, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(ContextCompat.getColor(context, R.color.bg));
        for (int i = 0; i < buttons.length; i++) {
            canvas.save();
            canvas.translate(gap + i * (size + gap), gap);
            buttons[i].draw(canvas);
            canvas.restore();
        }
        return bitmap;
    }

    private static Bitmap alone(RecordingFloatingService.RecordingButtonView button, int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        button.draw(new Canvas(bitmap));
        return bitmap;
    }

    /** 外圈里面（只有底色和数字的那一块）有几个点是这个颜色。 */
    private static int count(Bitmap bitmap, int color, int size) {
        float center = size / 2f;
        float radius = (size / 2f - 6) * 0.6f;
        int n = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                float dx = x + 0.5f - center;
                float dy = y + 0.5f - center;
                if (dx * dx + dy * dy <= radius * radius && near(bitmap.getPixel(x, y), color)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean near(int a, int b) {
        return Color.alpha(a) == 255
                && Math.abs(Color.red(a) - Color.red(b)) <= 3
                && Math.abs(Color.green(a) - Color.green(b)) <= 3
                && Math.abs(Color.blue(a) - Color.blue(b)) <= 3;
    }
}
