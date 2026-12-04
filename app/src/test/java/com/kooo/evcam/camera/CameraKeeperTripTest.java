/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CameraKeeperTripTest {

    private static final class MemoryStore implements CameraKeeper.Trip.Store {
        boolean used;
        boolean wanted;
        int writes;
        int durableWrites;

        @Override
        public boolean autoStartUsed() {
            return used;
        }

        @Override
        public boolean wanted() {
            return wanted;
        }

        @Override
        public void put(boolean autoStartUsed, boolean wanted, boolean durable) {
            this.used = autoStartUsed;
            this.wanted = wanted;
            writes++;
            if (durable) {
                durableWrites++;
            }
        }
    }

    @Test
    public void autoStartIsLookedAtOncePerTrip() {
        CameraKeeper.Trip trip = new CameraKeeper.Trip(null);
        assertFalse(trip.autoStartUsed());
        trip.useAutoStart();
        assertTrue(trip.autoStartUsed());
        assertFalse(ChannelRules.autoStartMoment(trip.autoStartUsed(), true, false));
    }

    @Test
    public void nothingAutoStartsAfterTheUserPressedStop() {
        CameraKeeper.Trip trip = new CameraKeeper.Trip(null);
        trip.want(true);
        trip.userStopped();
        assertTrue(trip.autoStartUsed());
        assertFalse(trip.wanted());
    }

    @Test
    public void aNewTripClearsTheChoices() {
        CameraKeeper.Trip trip = new CameraKeeper.Trip(null);
        trip.userStopped();
        trip.want(true);
        assertFalse("在录：不撤", trip.reset(true));
        assertFalse(trip.autoStartUsed());
        assertTrue(trip.wanted());
        trip.useAutoStart();
        assertTrue("没在录：撤掉一个立着的", trip.reset(false));
        assertFalse(trip.wanted());
        assertFalse(trip.autoStartUsed());
    }

    @Test
    public void choicesSurviveANewInstanceThroughTheStore() {
        MemoryStore store = new MemoryStore();
        CameraKeeper.Trip first = new CameraKeeper.Trip(store);
        first.want(true);
        first.useAutoStart();

        CameraKeeper.Trip second = new CameraKeeper.Trip(store);
        assertTrue("「这一趟要录」被车机结束进程之后还在", second.wanted());
        assertTrue(second.autoStartUsed());
    }

    @Test
    public void onlyWantedAndUserStopAreWrittenDurably() {
        MemoryStore store = new MemoryStore();
        CameraKeeper.Trip trip = new CameraKeeper.Trip(store);
        trip.useAutoStart();
        assertEquals("看过启动自动录制：异步写", 0, store.durableWrites);
        int writes = store.writes;
        trip.useAutoStart();
        assertEquals("没变就不写", writes, store.writes);

        assertTrue(trip.want(true));
        assertEquals("「这一趟要录」立起来：同步写", 1, store.durableWrites);
        writes = store.writes;
        assertFalse("没变", trip.want(true));
        assertEquals("没变就不写", writes, store.writes);

        trip.userStopped();
        assertEquals("人按了停止：同步写", 2, store.durableWrites);
        writes = store.writes;
        trip.userStopped();
        assertEquals("再按一次停止，没变就不写", writes, store.writes);

        trip.reset(false);
        assertEquals("「这一趟要录」本来就撤了：重置异步写", 2, store.durableWrites);
        writes = store.writes;
        trip.reset(false);
        assertEquals("已经是新的一趟，不写", writes, store.writes);
    }

    @Test
    public void stoppingByHandDropsWantedForTheNextProcessToo() {
        MemoryStore store = new MemoryStore();
        CameraKeeper.Trip trip = new CameraKeeper.Trip(store);
        trip.want(true);
        trip.userStopped();
        assertFalse(new CameraKeeper.Trip(store).wanted());
    }
}
