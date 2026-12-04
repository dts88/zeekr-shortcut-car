/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;

import com.kooo.evcam.telemetry.InfoBar;
import com.kooo.evcam.telemetry.InfoBarLayout;
import com.kooo.evcam.telemetry.InfoBarRenderer;
import com.kooo.evcam.telemetry.Signal;
import com.kooo.evcam.telemetry.VehicleState;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InfoBarShotsTest {

    private static final int WIDTH = 1920;

    @Test
    public void infoBarInChinese() {
        shoot(Shots.DAY, "info-bar");
    }

    @Test
    public void infoBarInEnglish() {
        shoot(Shots.DAY_EN, "info-bar-en");
    }

    @Test
    public void sentryStates() {
        RuntimeEnvironment.setQualifiers(Shots.DAY);
        Context context = RuntimeEnvironment.getApplication();
        InfoBar.setSelected(context, Signal.SENTRY_MODE.name(), true);
        Integer[] states = {null, 0, 1, 2, 3, 4};
        android.graphics.Bitmap sheet = null;
        android.graphics.Canvas canvas = null;
        for (int i = 0; i < states.length; i++) {
            InfoBarRenderer renderer = new InfoBarRenderer(context, WIDTH);
            assertTrue(renderer.renderIfDue(sample().edit().sentry(states[i]).build()));
            android.graphics.Bitmap bar = renderer.bitmap();
            if (sheet == null) {
                sheet = android.graphics.Bitmap.createBitmap(bar.getWidth(), bar.getHeight() * states.length,
                        android.graphics.Bitmap.Config.ARGB_8888);
                canvas = new android.graphics.Canvas(sheet);
            }
            canvas.drawBitmap(bar, 0, bar.getHeight() * i, null);
            renderer.recycle();
        }
        File file = Shots.save(sheet, "info-bar-sentry");
        assertTrue(file + " 是空的", file.length() > 5_000);
    }

    @Test
    public void cabinSeatStates() {
        RuntimeEnvironment.setQualifiers(Shots.DAY);
        Context context = RuntimeEnvironment.getApplication();
        VehicleState rear = closedDoors()
                .seat(VehicleState.FRONT_RIGHT, VehicleState.SEAT_BELTED)
                .seat(VehicleState.FRONT_LEFT, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.REAR_LEFT, VehicleState.SEAT_OCCUPIED)
                .seat(VehicleState.REAR_CENTER, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.REAR_RIGHT, VehicleState.SEAT_OCCUPIED)
                .build();
        VehicleState front = closedDoors()
                .seat(VehicleState.FRONT_RIGHT, VehicleState.SEAT_UNBELTED)
                .seat(VehicleState.FRONT_LEFT, VehicleState.SEAT_OCCUPIED)
                .seat(VehicleState.REAR_LEFT, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.REAR_CENTER, VehicleState.SEAT_OCCUPIED)
                .seat(VehicleState.REAR_RIGHT, VehicleState.SEAT_EMPTY)
                .build();
        for (int scale : new int[]{1, 3}) {
            Bitmap left = cabin(context, rear, scale);
            Bitmap right = cabin(context, front, scale);
            int gap = 16 * scale;
            Bitmap sheet = Bitmap.createBitmap(left.getWidth() * 2 + gap, left.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(sheet);
            canvas.drawColor(0xFF2A2C30);
            canvas.drawBitmap(left, 0, 0, null);
            canvas.drawBitmap(right, left.getWidth() + gap, 0, null);
            File file = Shots.save(sheet, scale == 1 ? "info-bar-cabin-seats-x1" : "info-bar-cabin-seats");
            assertTrue(file + " 是空的", file.length() > 1_000);
        }
        Bitmap one = cabin(context, rear, 1);
        int cx = InfoBarLayout.Cell.CABIN.width / 2;
        int cy = InfoBar.HEIGHT / 2;
        assertEquals("后排左有人", 0xFFA3A6AB, one.getPixel(cx - 18, cy + 18));
        assertNotEquals("后排中没人", 0xFFA3A6AB, one.getPixel(cx, cy + 18));
    }

    private static VehicleState.Builder closedDoors() {
        return VehicleState.empty().edit()
                .door(VehicleState.FRONT_LEFT, false)
                .door(VehicleState.FRONT_RIGHT, false)
                .door(VehicleState.REAR_LEFT, false)
                .door(VehicleState.REAR_RIGHT, false);
    }

    private static Bitmap cabin(Context context, VehicleState state, int scale) {
        InfoBarRenderer renderer = new InfoBarRenderer(context, InfoBarLayout.single(InfoBarLayout.Cell.CABIN), scale);
        assertTrue(renderer.renderIfDue(state));
        Bitmap copy = renderer.bitmap().copy(Bitmap.Config.ARGB_8888, false);
        renderer.recycle();
        return copy;
    }

    static VehicleState sample() {
        return VehicleState.empty().edit()
                .turnSignal(VehicleState.TURN_LEFT)
                .hazard(false)
                .steeringDegrees(-12f)
                .gear("D")
                .driveMode(Signal.DRIVE_MODE_COMFORT)
                .brake(0f)
                .throttle(0.35f)
                .speedKmh(62f)
                .autoHold(false)
                .stockSurroundShown(false)
                .sentry(0)
                .door(VehicleState.FRONT_LEFT, false)
                .door(VehicleState.FRONT_RIGHT, false)
                .door(VehicleState.REAR_LEFT, false)
                .door(VehicleState.REAR_RIGHT, false)
                .seat(VehicleState.FRONT_RIGHT, VehicleState.SEAT_BELTED)
                .seat(VehicleState.FRONT_LEFT, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.REAR_LEFT, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.REAR_CENTER, VehicleState.SEAT_EMPTY)
                .seat(VehicleState.REAR_RIGHT, VehicleState.SEAT_EMPTY)
                .daytimeRunningLights(true)
                .lowBeam(true)
                .highBeam(false)
                .fogLights(false)
                .rearPositionLamps(true)
                .stopLamps(false)
                .reverseLamps(false)
                .odometerKm(8642.3f)
                .position(1.290270, 103.851959)
                .build();
    }

    private void shoot(String qualifiers, String name) {
        RuntimeEnvironment.setQualifiers(qualifiers);
        Context context = RuntimeEnvironment.getApplication();
        assertTrue("照默认勾的画", InfoBar.selection(context).containsAll(InfoBarLayout.defaultSelection()));
        InfoBarRenderer renderer = new InfoBarRenderer(context, WIDTH);
        assertTrue(renderer.renderIfDue(sample()));
        assertTrue("格子都放上了：" + renderer.cellCount(), renderer.cellCount() >= 12);
        File file = Shots.save(renderer.bitmap(), name);
        renderer.recycle();
        assertTrue(file + " 是空的", file.length() > 5_000);
    }
}
