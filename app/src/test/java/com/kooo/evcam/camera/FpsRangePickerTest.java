/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.camera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FpsRangePickerTest {

    @Test
    public void prefersAFixedRange() {
        int[][] ranges = {{15, 30}, {30, 30}, {15, 15}};
        FpsRangePicker.Choice choice = FpsRangePicker.pick(ranges, 30);
        assertEquals(new FpsRangePicker.Choice(30, 30), choice);
        assertTrue(choice.isFixed());
    }

    @Test
    public void otherwiseTakesTheHighestLowerBound() {
        int[][] ranges = {{7, 30}, {15, 30}, {24, 30}};
        assertEquals(new FpsRangePicker.Choice(24, 30), FpsRangePicker.pick(ranges, 30));
    }

    @Test
    public void thisHeadUnitOnlyDeclaresOneVariableRange() {
        int[][] ranges = {{15, 30}};
        FpsRangePicker.Choice choice = FpsRangePicker.pick(ranges, 30);
        assertEquals(new FpsRangePicker.Choice(15, 30), choice);
        assertTrue("可变区间意味着 AE 仍可能下滑，这一点要能看出来", !choice.isFixed());
    }

    @Test
    public void fallsBackToTheNearestUpperBound() {
        int[][] ranges = {{10, 15}, {20, 24}};
        assertEquals(new FpsRangePicker.Choice(20, 24), FpsRangePicker.pick(ranges, 30));
    }

    @Test
    public void lowerTargetPicksItsOwnFixedRange() {
        int[][] ranges = {{15, 15}, {15, 30}, {30, 30}};
        assertEquals(new FpsRangePicker.Choice(15, 15), FpsRangePicker.pick(ranges, 15));
    }

    @Test
    public void noDeclaredRangesMeansDoNotSetAnything() {
        assertNull(FpsRangePicker.pick(null, 30));
        assertNull(FpsRangePicker.pick(new int[0][], 30));
    }

    @Test
    public void invalidTargetIsIgnored() {
        assertNull(FpsRangePicker.pick(new int[][]{{15, 30}}, 0));
    }

    @Test
    public void toleratesReversedBounds() {
        assertEquals(new FpsRangePicker.Choice(15, 30),
                FpsRangePicker.pick(new int[][]{{30, 15}}, 30));
    }
}
