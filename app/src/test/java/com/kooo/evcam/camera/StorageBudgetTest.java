/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class StorageBudgetTest {

    @Test
    public void oneStreamAddsUp() {
        assertEquals(4_500_000_000L, StorageBudget.bytesPerHour(10_000_000));
        assertEquals(4.5f, StorageBudget.gigabytesPerHour(
                StorageBudget.bytesPerHour(10_000_000)), 0.01f);
    }

    @Test
    public void streamsAddTogether() {
        long three = StorageBudget.bytesPerHour(10_000_000, 4_000_000, 2_000_000);
        assertEquals(StorageBudget.bytesPerHour(16_000_000), three);
    }

    @Test
    public void junkRatesAreIgnored() {
        assertEquals(StorageBudget.bytesPerHour(10_000_000),
                StorageBudget.bytesPerHour(10_000_000, 0, -5));
        assertEquals(0L, StorageBudget.bytesPerHour());
        assertEquals(0L, StorageBudget.bytesPerHour((int[]) null));
    }

    @Test
    public void hoursMatchWhatIsPrintedOnTheStick() {
        long perHour = StorageBudget.bytesPerHour(15_800_000);
        assertEquals(7.1f, StorageBudget.gigabytesPerHour(perHour), 0.05f);
        assertEquals(18f, StorageBudget.hours(128_000_000_000L, perHour), 0.3f);
    }

    @Test
    public void nothingToDivideByGivesZero() {
        assertEquals(0f, StorageBudget.hours(0, 1000), 0.001f);
        assertEquals(0f, StorageBudget.hours(1000, 0), 0.001f);
        assertEquals(0f, StorageBudget.hours(-1, -1), 0.001f);
    }
}
