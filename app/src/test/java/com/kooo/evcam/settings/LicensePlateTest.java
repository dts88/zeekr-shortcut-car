/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LicensePlateTest {

    @Test
    public void lowercaseBecomesUppercase() {
        assertEquals("ABC123", LicensePlate.sanitize("abc123"));
    }

    @Test
    public void nonAlphanumericIsDropped() {
        assertEquals("A12345", LicensePlate.sanitize("京 A-12345"));
        assertEquals("AB12", LicensePlate.sanitize("A.B*1 2"));
    }

    @Test
    public void longerThanTenIsTruncated() {
        assertEquals(LicensePlate.MAX_LENGTH,
                LicensePlate.sanitize("ABCDEFGHIJKLMN").length());
        assertEquals("ABCDEFGHIJ", LicensePlate.sanitize("ABCDEFGHIJKLMN"));
    }

    @Test
    public void emptyInputYieldsEmptyOutput() {
        assertEquals("", LicensePlate.sanitize(null));
        assertEquals("", LicensePlate.sanitize(""));
        assertEquals("", LicensePlate.sanitize("   "));
    }

    @Test
    public void usableOnlyWhenSomethingSurvives() {
        assertTrue(LicensePlate.isUsable("苏E88888"));
        assertFalse("全是被过滤掉的字符，等于没填", LicensePlate.isUsable("京·"));
    }

    @Test
    public void alreadyValueIsUnchanged() {
        assertEquals("A88888", LicensePlate.sanitize("A88888"));
    }

    @Test
    public void infoBarDigitsOwnerExamples() {
        assertEquals("2345", LicensePlate.infoBarDigits(LicensePlate.sanitize("粤B12345")));
        assertEquals("1234", LicensePlate.infoBarDigits(LicensePlate.sanitize("SGX1234A")));
        assertEquals("89", LicensePlate.infoBarDigits(LicensePlate.sanitize("WXY 89")));
    }

    @Test
    public void infoBarDigitsIgnoresEverythingButDigits() {
        assertEquals("2345", LicensePlate.infoBarDigits("粤B12345"));
        assertEquals("89", LicensePlate.infoBarDigits("WXY 89"));
        assertEquals("1234", LicensePlate.infoBarDigits("京 A-1·2 3-4"));
    }

    @Test
    public void infoBarDigitsKeepsTheLastFour() {
        assertEquals("7", LicensePlate.infoBarDigits("A7"));
        assertEquals("1234", LicensePlate.infoBarDigits("1234"));
        assertEquals("5678", LicensePlate.infoBarDigits("12345678"));
        assertEquals("0123", LicensePlate.infoBarDigits("9A0B1C2D3"));
        assertEquals("0808", LicensePlate.infoBarDigits("苏E80808"));
    }

    @Test
    public void infoBarDigitsEmptyWhenNoDigits() {
        assertEquals("", LicensePlate.infoBarDigits(null));
        assertEquals("", LicensePlate.infoBarDigits(""));
        assertEquals("", LicensePlate.infoBarDigits("ABC"));
        assertEquals("", LicensePlate.infoBarDigits(LicensePlate.sanitize("京·")));
    }

    @Test
    public void infoBarDigitsAsciiOnly() {
        assertEquals("", LicensePlate.infoBarDigits("１２３"));
        assertEquals("24", LicensePlate.infoBarDigits("１2３4"));
    }
}
