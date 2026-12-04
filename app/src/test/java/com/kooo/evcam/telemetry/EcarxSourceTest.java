/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.telemetry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Set;

public class EcarxSourceTest {

    @Test
    public void emptyPassesCountUpUntilAReadAnswers() {
        int n = EcarxSource.emptyPassesAfter(0, false, false);
        assertEquals(1, n);
        n = EcarxSource.emptyPassesAfter(n, false, false);
        assertEquals("连着两遍：断了", EcarxSource.DEAD_PASSES, n);
        assertEquals(0, EcarxSource.emptyPassesAfter(n, true, false));
        assertEquals("读到了，睡没睡过都清零", 0, EcarxSource.emptyPassesAfter(n, true, true));
    }

    @Test
    public void aPassBeforeTheSleepAndOneAfterItAreNotInARow() {
        int beforeSleep = EcarxSource.emptyPassesAfter(0, false, false);
        int afterWake = EcarxSource.emptyPassesAfter(beforeSleep, false, true);
        assertEquals(1, afterWake);
        assertTrue(afterWake < EcarxSource.DEAD_PASSES);
        assertEquals("醒来以后又一遍读不到：断了", EcarxSource.DEAD_PASSES,
                EcarxSource.emptyPassesAfter(afterWake, false, false));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void aFailedLinkDropsItsCarObject() throws Exception {
        Field cached = EcarxSource.class.getDeclaredField("cachedCar");
        cached.setAccessible(true);
        Field sensorsField = EcarxSource.class.getDeclaredField("sensorTypesRegistered");
        sensorsField.setAccessible(true);
        Set<Integer> sensors = (Set<Integer>) sensorsField.get(null);
        Object car = new Object();
        try {
            cached.set(null, car);
            sensors.add(0x00100100);

            EcarxSource.forgetCar(null);
            EcarxSource.forgetCar(new Object());
            assertSame("别的车辆对象：不动", car, cached.get(null));
            assertEquals(1, sensors.size());

            EcarxSource.forgetCar(car);
            assertNull("下次再连重新建", cached.get(null));
            assertTrue("传感器在新的那一个上重新挂", sensors.isEmpty());
        } finally {
            cached.set(null, null);
            sensors.clear();
        }
    }
}
