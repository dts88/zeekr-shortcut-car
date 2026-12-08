/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.screen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PersonEvidenceTest {

    private static final long FRESH = ScreenTransitions.EVIDENCE_FRESH_MS;

    @Test
    public void evidenceCountsForAMinute() {
        PersonEvidence e = new PersonEvidence();
        assertFalse(e.door(1_000));
        assertFalse(e.touch(1_000));
        assertEquals(-1, e.doorAgoMs(1_000));
        assertEquals(-1, e.touchAgoMs(1_000));
        assertEquals(0, e.touchAtMs());

        e.doors("door_driver", 1_000);
        e.touched(2_000);
        assertTrue(e.door(1_000 + FRESH));
        assertFalse(e.door(1_001 + FRESH));
        assertTrue(e.touch(2_000 + FRESH));
        assertFalse(e.touch(2_001 + FRESH));
        assertEquals(2_000, e.touchAtMs());
        assertEquals(500, e.doorAgoMs(1_500));
        assertEquals(100, e.touchAgoMs(2_100));
    }

    @Test
    public void aDoorKeptOpenStaysFreshUntilAMinuteAfterItCloses() {
        PersonEvidence e = new PersonEvidence();
        e.doors("door_driver", 1_000);
        e.doors("door_driver", 100_000);
        e.doors(null, 110_000);
        assertTrue(e.door(100_000 + FRESH));
        assertFalse(e.door(100_001 + FRESH));
    }

    @Test
    public void goingDarkVoidsWhatCameBefore() {
        PersonEvidence e = new PersonEvidence();
        e.doors("door_driver", 1_000);
        e.doors(null, 1_500);
        e.touched(1_000);
        e.wentDark(false);
        assertFalse(e.door(2_000));
        assertNull(e.doorWhich());
        assertFalse(e.touch(2_000));
        assertEquals(0, e.touchAtMs());

        e.doors("door_passenger", 5_000);
        e.touched(6_000);
        assertTrue(e.door(5_000));
        assertTrue(e.touch(6_000));
    }

    @Test
    public void aDoorOpenWhenItWentDarkMustCloseFirst() {
        PersonEvidence e = new PersonEvidence();
        e.doors("door_driver", 1_000);
        e.wentDark(true);
        e.doors("door_driver", 2_000);
        e.doors("door_driver", 3_000);
        assertFalse(e.door(3_000));
        assertNull("不算的那一扇不记", e.doorWhich());
        e.doors(null, 4_000);
        assertFalse(e.door(4_000));
        e.doors("door_driver", 5_000);
        assertTrue(e.door(5_000));
    }

    @Test
    public void whichDoorGaveTheEvidenceIsKept() {
        PersonEvidence e = new PersonEvidence();
        assertNull(e.doorWhich());
        e.doors("door_passenger", 1_000);
        assertEquals("door_passenger", e.doorWhich());
        e.doors("door_driver+door_passenger", 2_000);
        assertEquals("door_driver+door_passenger", e.doorWhich());
        e.doors(null, 3_000);
        assertEquals("关上以后证据还在，记的还是那几扇", "door_driver+door_passenger", e.doorWhich());
        e.wentDark(false);
        assertNull(e.doorWhich());
    }
}
