/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;

public class ZeekrMultiPlanTest {

    private static final String[] ZEEKR_IDS = {"0", "1", "2"};

    @Test
    public void putsCompositeInItsSlotAndFillsCabinsWithTheRest() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(ZEEKR_IDS, "2", null, null, null);

        assertEquals("2", plan.compositeId);
        assertTrue(plan.compositeIsReal);
        assertEquals("0", plan.cabin1Id);
        assertEquals("1", plan.cabin2Id);
        assertEquals(3, plan.assignedCount());
    }

    @Test
    public void manualMappingWins() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(ZEEKR_IDS, "2", "1", "2", "0");

        assertEquals("1", plan.compositeId);
        assertEquals("2", plan.cabin1Id);
        assertEquals("0", plan.cabin2Id);
        assertFalse("手动指定的不是探测到的合成流，就不该按合成流拆分",
                plan.compositeIsReal);
    }

    @Test
    public void manualMappingCanRestoreTheDetectedComposite() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(ZEEKR_IDS, "2", "2", "0", "1");

        assertEquals("2", plan.compositeId);
        assertTrue("手动指回探测到的那一路时，仍应按合成流拆分", plan.compositeIsReal);
    }

    @Test
    public void ignoresManualMappingThatNamesAMissingCamera() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(ZEEKR_IDS, "2", "9", null, null);

        assertEquals("指定了不存在的相机时应退回自动分配", "2", plan.compositeId);
        assertTrue(plan.compositeIsReal);
    }

    @Test
    public void borrowsAnOrdinaryCameraWhenNoCompositeWasFound() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(ZEEKR_IDS, null, null, null, null);

        assertEquals("0", plan.compositeId);
        assertFalse("顶替上来的普通相机不能按四联合成流去拆", plan.compositeIsReal);
        assertEquals("1", plan.cabin1Id);
        assertEquals("2", plan.cabin2Id);
    }

    @Test
    public void ignoresADetectedCompositeThatIsNotActuallyAvailable() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(new String[]{"0", "1"}, "2", null, null, null);

        assertEquals("0", plan.compositeId);
        assertFalse(plan.compositeIsReal);
        assertEquals("1", plan.cabin1Id);
        assertNull(plan.cabin2Id);
    }

    @Test
    public void handlesFewerCamerasThanSlots() {
        ZeekrMultiPlan onlyComposite = ZeekrMultiPlan.build(new String[]{"2"}, "2", null, null, null);
        assertEquals("2", onlyComposite.compositeId);
        assertNull(onlyComposite.cabin1Id);
        assertNull(onlyComposite.cabin2Id);
        assertEquals(1, onlyComposite.assignedCount());
    }

    @Test
    public void handlesEmptyAndDuplicateInput() {
        ZeekrMultiPlan empty = ZeekrMultiPlan.build(new String[0], null, null, null, null);
        assertNull(empty.compositeId);
        assertEquals(0, empty.assignedCount());

        ZeekrMultiPlan nullIds = ZeekrMultiPlan.build(null, null, null, null, null);
        assertEquals(0, nullIds.assignedCount());

        ZeekrMultiPlan dupes = ZeekrMultiPlan.build(
                new String[]{"0", "0", "1"}, null, null, null, null);
        assertEquals("0", dupes.compositeId);
        assertEquals("1", dupes.cabin1Id);
        assertNull(dupes.cabin2Id);
    }

    @Test
    public void explanationNamesWhatHappened() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.build(ZEEKR_IDS, "2", null, null, null);
        assertTrue(plan.explanation.contains("可用相机"));
        assertTrue(plan.explanation.contains("合成流"));
    }

    private static ZeekrMultiPlan.Stored stored7x() {
        return ZeekrMultiPlan.Stored.of(ZeekrMultiPlan.build(ZEEKR_IDS, "2", null, null, null), 1280, 5140,
                ZeekrMultiPlan.Stored.overridesKey(null, null, null));
    }

    @Test
    public void aCompleteListIsUsedAndIsTheOneToStore() {
        ZeekrMultiPlan.Stored other = new ZeekrMultiPlan.Stored("5", "6", "7", true, 1280, 5140,
                ZeekrMultiPlan.Stored.overridesKey(null, null, null));
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(ZEEKR_IDS, "2", null, null, null, other);

        assertFalse(plan.fromStored);
        assertTrue(plan.complete());
        assertEquals("2", plan.compositeId);
        assertEquals("0", plan.cabin1Id);
        assertEquals("1", plan.cabin2Id);
        assertTrue(plan.missing.isEmpty());
    }

    @Test
    public void aCameraMissingFromTheListIsStillBuiltFromTheStoredMapping() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(new String[]{"0", "2"}, "2", null, null, null, stored7x());

        assertTrue(plan.fromStored);
        assertFalse("照存下的建的不再存一遍", plan.complete());
        assertEquals("2", plan.compositeId);
        assertTrue(plan.compositeIsReal);
        assertEquals("0", plan.cabin1Id);
        assertEquals("1", plan.cabin2Id);
        assertEquals(3, plan.assignedCount());
        assertEquals(Collections.singletonList("1"), plan.missing);
    }

    @Test
    public void theStoredMappingRemembersTheCompositeWhenItIsNotListed() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(new String[]{"0", "1"}, null, null, null, null, stored7x());

        assertTrue(plan.fromStored);
        assertEquals("2", plan.compositeId);
        assertTrue(plan.compositeIsReal);
        assertEquals(Collections.singletonList("2"), plan.missing);
    }

    @Test
    public void withNothingStoredAnIncompleteListIsUsedAsItIs() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(new String[]{"0", "2"}, "2", null, null, null, null);

        assertFalse(plan.fromStored);
        assertFalse(plan.complete());
        assertEquals("2", plan.compositeId);
        assertEquals("0", plan.cabin1Id);
        assertNull(plan.cabin2Id);
    }

    @Test
    public void changedOverridesVoidTheStoredMapping() {
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(new String[]{"0", "2"}, "2", null, "2", null, stored7x());

        assertFalse(plan.fromStored);
        assertNull(plan.cabin2Id);
    }

    @Test
    public void anIncompleteStoredMappingIsNotUsed() {
        ZeekrMultiPlan.Stored broken = new ZeekrMultiPlan.Stored("2", "0", "0", true, 1280, 5140,
                ZeekrMultiPlan.Stored.overridesKey(null, null, null));
        assertFalse(broken.complete());
        ZeekrMultiPlan plan = ZeekrMultiPlan.choose(new String[]{"0", "2"}, "2", null, null, null, broken);
        assertFalse(plan.fromStored);
    }

    @Test
    public void theStoredMappingRoundTripsAndRejectsGarbage() {
        ZeekrMultiPlan.Stored stored = new ZeekrMultiPlan.Stored("2", "0", "1", true, 1280, 5140,
                ZeekrMultiPlan.Stored.overridesKey("2", null, "1"));
        ZeekrMultiPlan.Stored back = ZeekrMultiPlan.Stored.decode(stored.encode());

        assertEquals(stored.encode(), back.encode());
        assertEquals("2", back.compositeId);
        assertEquals("0", back.cabin1Id);
        assertEquals("1", back.cabin2Id);
        assertTrue(back.compositeIsReal);
        assertEquals(1280, back.compositeWidth);
        assertEquals(5140, back.compositeHeight);
        assertEquals("2||1", back.overrides);

        assertNull(ZeekrMultiPlan.Stored.decode(null));
        assertNull(ZeekrMultiPlan.Stored.decode(""));
        assertNull(ZeekrMultiPlan.Stored.decode("v0;2;0;1;1;1280x5140;||"));
        assertNull(ZeekrMultiPlan.Stored.decode("v1;2;0;1;1;wide;||"));
        assertNull(ZeekrMultiPlan.Stored.decode("v1;2;0;1"));
    }

    @Test
    public void aPlanWithoutTheDetectedCompositeDoesNotReplaceAGoodStoredMapping() {
        String noOverrides = ZeekrMultiPlan.Stored.overridesKey(null, null, null);
        ZeekrMultiPlan missed = ZeekrMultiPlan.build(ZEEKR_IDS, null, null, null, null);
        assertTrue(missed.complete());
        assertFalse(missed.compositeIsReal);
        assertEquals("0", missed.compositeId);

        assertFalse(missed.worthStoring(stored7x(), noOverrides));
        assertTrue(missed.worthStoring(null, noOverrides));
        assertTrue("手动指定变了，存着的那一份本来就作废",
                missed.worthStoring(stored7x(), ZeekrMultiPlan.Stored.overridesKey("2", null, null)));

        ZeekrMultiPlan detected = ZeekrMultiPlan.build(ZEEKR_IDS, "2", null, null, null);
        assertTrue(detected.worthStoring(stored7x(), noOverrides));
        assertTrue(detected.worthStoring(null, noOverrides));

        ZeekrMultiPlan fromStored = ZeekrMultiPlan.choose(new String[]{"0", "2"}, "2", null, null, null, stored7x());
        assertTrue(fromStored.fromStored);
        assertFalse(fromStored.worthStoring(null, noOverrides));
    }
}
