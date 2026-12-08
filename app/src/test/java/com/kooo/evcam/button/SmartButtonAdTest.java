/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.button;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class SmartButtonAdTest {

    private static byte[] advert(int type, int counter, int gesture, int battery) {
        byte[] name = "ZEEKR_button".getBytes(StandardCharsets.US_ASCII);
        byte[] raw = new byte[3 + 9 + 2 + name.length + 8];
        int i = 0;
        raw[i++] = 0x02;
        raw[i++] = 0x01;
        raw[i++] = 0x06;
        raw[i++] = 0x08;
        raw[i++] = (byte) type;
        raw[i++] = (byte) 0xFF;
        raw[i++] = (byte) counter;
        raw[i++] = (byte) gesture;
        raw[i++] = (byte) battery;
        raw[i++] = 0x01;
        raw[i++] = 0x02;
        raw[i++] = 0x01;
        raw[i++] = (byte) (name.length + 1);
        raw[i++] = 0x09;
        System.arraycopy(name, 0, raw, i, name.length);
        return raw;
    }

    @Test
    public void gesturesComeFromTheSeventhByte() {
        assertEquals(SmartButtonAd.SINGLE, SmartButtonAd.parse(advert(0x02, 0x01, 0x00, 0), Accessory.BUTTON).gesture);
        assertEquals(SmartButtonAd.DOUBLE, SmartButtonAd.parse(advert(0x02, 0x01, 0x02, 0), Accessory.BUTTON).gesture);
        assertEquals(SmartButtonAd.LONG, SmartButtonAd.parse(advert(0x02, 0x01, 0x01, 0x32), Accessory.BUTTON).gesture);
        SmartButtonAd.Advert unknown = SmartButtonAd.parse(advert(0x02, 0x01, 0x07, 0), Accessory.BUTTON);
        assertNotNull(unknown);
        assertEquals(0, unknown.gesture);
    }

    @Test
    public void counterAndVersionAreReadAsIs() {
        SmartButtonAd.Advert ad = SmartButtonAd.parse(advert(0x03, 0x10, 0x00, 0), Accessory.BUTTON);
        assertEquals(0x10, ad.counter);
        assertEquals("1.2.1", ad.version);
    }

    @Test
    public void batteryOnlyWhenItIsAMultipleOfTwentyFive() {
        assertEquals(50, SmartButtonAd.parse(advert(0x02, 0x01, 0x01, 0x32), Accessory.BUTTON).battery);
        assertEquals(100, SmartButtonAd.parse(advert(0x02, 0x01, 0x00, 0x64), Accessory.BUTTON).battery);
        assertEquals(-1, SmartButtonAd.parse(advert(0x02, 0x01, 0x00, 0), Accessory.BUTTON).battery);
        assertEquals(-1, SmartButtonAd.parse(advert(0x02, 0x01, 0x00, 0x31), Accessory.BUTTON).battery);
        assertEquals(-1, SmartButtonAd.parse(advert(0x02, 0x01, 0x00, 0xC8), Accessory.BUTTON).battery);
    }

    @Test
    public void otherLayoutsAreNotRead() {
        assertNull(SmartButtonAd.parse(null, Accessory.BUTTON));
        assertNull(SmartButtonAd.parse(new byte[11], Accessory.BUTTON));
        assertNull(SmartButtonAd.parse(advert(0x09, 0x01, 0x00, 0), Accessory.BUTTON));
        byte[] notFf = advert(0x02, 0x01, 0x00, 0);
        notFf[5] = 0x0F;
        assertNull(SmartButtonAd.parse(notFf, Accessory.BUTTON));
    }

    @Test
    public void aNewCounterIsANewPress() {
        assertTrue(SmartButtonAd.isNew(0x01, 0x00));
        assertFalse(SmartButtonAd.isNew(0x01, 0x01));
        assertFalse(SmartButtonAd.isNew(0xFE, 0x01));
        assertTrue(SmartButtonAd.isNew(0x00, -1));
        assertFalse(SmartButtonAd.isNew(0xFE, -1));
    }

    @Test
    public void theSamePressFromTheOtherPathCountsOnce() {
        long at = 1_000_000L;
        assertTrue(SmartButtonAd.samePress(SmartButtonAd.SINGLE, false, at, SmartButtonAd.SINGLE, true, at + 1_499));
        assertFalse(SmartButtonAd.samePress(SmartButtonAd.SINGLE, false, at, SmartButtonAd.SINGLE, true, at + 1_500));
        assertFalse(SmartButtonAd.samePress(SmartButtonAd.SINGLE, true, at, SmartButtonAd.SINGLE, true, at + 100));
        assertFalse(SmartButtonAd.samePress(SmartButtonAd.SINGLE, false, at, SmartButtonAd.DOUBLE, true, at + 100));
        assertTrue(SmartButtonAd.samePress(SmartButtonAd.LONG, false, at, SmartButtonAd.LONG, true, at + 4_999));
        assertFalse(SmartButtonAd.samePress(SmartButtonAd.LONG, false, at, SmartButtonAd.LONG, true, at + 5_000));
    }

    @Test
    public void notificationsCarryGesturesVersionAndSerial() {
        assertEquals(SmartButtonAd.SINGLE, SmartButtonAd.parseNotification(new byte[]{0x31}).gesture);
        assertEquals(SmartButtonAd.DOUBLE, SmartButtonAd.parseNotification(new byte[]{0x32}).gesture);
        assertEquals(SmartButtonAd.LONG, SmartButtonAd.parseNotification(new byte[]{0x33}).gesture);
        assertEquals(SmartButtonAd.RELEASE, SmartButtonAd.parseNotification(new byte[]{0x34}).gesture);
        assertEquals(0, SmartButtonAd.parseNotification(new byte[]{0x39}).gesture);
        assertEquals(0, SmartButtonAd.parseNotification(null).gesture);

        SmartButtonAd.Reply version = SmartButtonAd.parseNotification("zk_v_1_2_1".getBytes(StandardCharsets.US_ASCII));
        assertEquals("1.2.1", version.version);
        assertNull(version.serial);
        assertEquals(0, version.gesture);

        assertEquals("CSB10Z1A0000000001",
                SmartButtonAd.parseNotification("CSB10Z1A0000000001".getBytes(StandardCharsets.US_ASCII)).serial);
        assertEquals("ABC123", SmartButtonAd.parseNotification("psn=ABC123".getBytes(StandardCharsets.US_ASCII)).serial);
    }

    @Test
    public void queriesMatchTheOfficialFrames() {
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x03, 0x06, 0x01, 0x54}, SmartButtonAd.askVersion());
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x03, 0x06, 0x03, 0x56}, SmartButtonAd.askSerial());
        assertEquals("A5 A5 03 06 01 54", SmartButtonAd.hex(SmartButtonAd.askVersion()));
    }

    private static byte[] knobAdvert(int counter, int keyCode, int steps) {
        byte[] name = "ZEEKR_knob".getBytes(StandardCharsets.US_ASCII);
        byte[] raw = new byte[3 + 10 + 2 + name.length + 8];
        int i = 0;
        raw[i++] = 0x02;
        raw[i++] = 0x01;
        raw[i++] = 0x06;
        raw[i++] = 0x09;
        raw[i++] = 0x02;
        raw[i++] = (byte) 0xFF;
        raw[i++] = (byte) counter;
        raw[i++] = (byte) keyCode;
        raw[i++] = 0;
        raw[i++] = 0x01;
        raw[i++] = 0x02;
        raw[i++] = 0x01;
        raw[i++] = (byte) steps;
        raw[i++] = (byte) (name.length + 1);
        raw[i++] = 0x09;
        System.arraycopy(name, 0, raw, i, name.length);
        return raw;
    }

    @Test
    public void knobAdvertsCarryKeyCodesAndSteps() {
        SmartButtonAd.Advert right = SmartButtonAd.parse(knobAdvert(0x10, '5', 3), Accessory.KNOB);
        assertEquals(SmartButtonAd.CLOCKWISE, right.gesture);
        assertEquals(3, right.steps);
        assertEquals(0x10, right.counter);
        assertEquals("1.2.1", right.version);

        SmartButtonAd.Advert left = SmartButtonAd.parse(knobAdvert(0x11, '6', 0), Accessory.KNOB);
        assertEquals(SmartButtonAd.ANTICLOCKWISE, left.gesture);
        assertEquals(1, left.steps);

        SmartButtonAd.Advert click = SmartButtonAd.parse(knobAdvert(0x12, '1', 7), Accessory.KNOB);
        assertEquals(SmartButtonAd.SINGLE, click.gesture);
        assertEquals(1, click.steps);
        assertEquals(SmartButtonAd.DOUBLE, SmartButtonAd.parse(knobAdvert(0x13, '2', 0), Accessory.KNOB).gesture);
        assertEquals(SmartButtonAd.RELEASE, SmartButtonAd.parse(knobAdvert(0x14, '4', 0), Accessory.KNOB).gesture);
        assertEquals(0, SmartButtonAd.parse(knobAdvert(0x15, '9', 0), Accessory.KNOB).gesture);

        assertEquals(0, SmartButtonAd.parse(knobAdvert(0x10, '5', 3), Accessory.BUTTON).gesture);
        assertNull(SmartButtonAd.parse(knobAdvert(0x10, '5', 3), null));
    }

    @Test
    public void knobNotificationsCarryStepsVersionAndSerial() {
        SmartButtonAd.Reply right = SmartButtonAd.parseNotification(new byte[]{0x35, 0x02});
        assertEquals(SmartButtonAd.CLOCKWISE, right.gesture);
        assertEquals(2, right.steps);
        SmartButtonAd.Reply left = SmartButtonAd.parseNotification(new byte[]{0x36, (byte) 0xFF});
        assertEquals(SmartButtonAd.ANTICLOCKWISE, left.gesture);
        assertEquals(1, left.steps);
        assertEquals(1, SmartButtonAd.parseNotification(new byte[]{0x35}).steps);
        assertEquals(1, SmartButtonAd.parseNotification(new byte[]{0x31, 0x05}).steps);

        assertEquals("1.2.1", SmartButtonAd.parseNotification("zk_knob_v_1_2_1".getBytes(StandardCharsets.US_ASCII)).version);
        assertEquals("CCK10Z1A0000000001",
                SmartButtonAd.parseNotification("CCK10Z1A0000000001".getBytes(StandardCharsets.US_ASCII)).serial);
    }

    @Test
    public void knobLightFrames() {
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x01, 0x06, 0x03, 0x54}, SmartButtonAd.lightTS(true));
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x01, 0x06, 0x00, 0x51}, SmartButtonAd.lightTS(false));
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x07, 0x06, 0x00, 0x57}, SmartButtonAd.awakeTS(true));
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x07, 0x06, 0x0F, 0x66}, SmartButtonAd.awakeTS(false));
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x06, 0x06, 0x01, 0x57}, SmartButtonAd.follow(true));
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x06, 0x06, 0x00, 0x56}, SmartButtonAd.follow(false));
        assertArrayEquals(new byte[]{(byte) 0xA5, (byte) 0xA5, 0x05, 0x09, 0x00, 0x00, (byte) 0xFF, (byte) 0xCB, 0x22},
                SmartButtonAd.tintTS(0x00FFCB));
    }

    @Test
    public void turnStepsOnlyCountForTurns() {
        assertEquals(4, SmartButtonAd.turnTS(SmartButtonAd.CLOCKWISE, 4));
        assertEquals(1, SmartButtonAd.turnTS(SmartButtonAd.ANTICLOCKWISE, 0));
        assertEquals(1, SmartButtonAd.turnTS(SmartButtonAd.ANTICLOCKWISE, -1));
        assertEquals(1, SmartButtonAd.turnTS(SmartButtonAd.SINGLE, 4));
    }

    @Test
    public void shortIdIsTheLastTwoBytes() {
        assertEquals("B5:E6", SmartButtonAd.shortId("02:75:91:69:B5:E6"));
        assertEquals("", SmartButtonAd.shortId(null));
    }
}
