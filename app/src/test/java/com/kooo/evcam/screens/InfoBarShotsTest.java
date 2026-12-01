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

/**
 * 录像下面那一条行驶信息条（项目所有者 2026-11-15，wiki 的 Driving info bar 页配图）：勾的是默认那几项
 * （{@link InfoBarLayout#defaultSelection}），各给一组看得懂的示例读数。中英各一张，宽 1920（录像的宽），高 {@link InfoBar#HEIGHT}。
 *
 * <p>经纬度用新加坡市区的一个通用坐标（项目所有者 2026-11-15「经纬度放一个新加坡的经纬度」，不是哪个具体地址）；车牌不填，前灯组的车牌上不写数字。座位照右舵车：主驾（右前）有人系着，副驾、后排没人
 * （后排看有没有人，项目所有者 2026-12-01）。</p>
 */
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

    /**
     * 哨兵那一格的六种样子，从上到下：读不到、关、开、已布防、警戒（黄底感叹号）、报警（红底感叹号）。
     * 警戒、报警 2026-11-28 起读得出来（telemetry.Sentry）。
     */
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

    /**
     * 车厢那一格的座位（项目所有者 2026-12-01），右舵车：左边后排左、右有人（主驾系着、副驾没人）；
     * 右边副驾、后排中间有人，主驾没系（红）。「有人」= 系没系不知道的浅灰实心块：后排读不到安全带，
     * 副驾的不开开发者选项读不到。放大 3 倍一张、原大一张。
     */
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
        // 有人是浅灰实心：座位正中就是轮廓那种浅灰；没人是空心，正中不是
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

    /** 开着车、往左打灯：舒适模式 D 挡，62 km/h，油门 35%，日行灯和近光开着。 */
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
