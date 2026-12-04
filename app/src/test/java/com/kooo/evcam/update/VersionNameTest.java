/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.update;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VersionNameTest {

    @Test
    public void tagPrefixDoesNotCount() {
        assertTrue(VersionName.compare("v0.25.2-alpha", "0.25.2-alpha") == 0);
        assertTrue(VersionName.isNewer("v0.26.0-alpha", "0.25.2-alpha"));
    }

    @Test
    public void twoDigitSegmentsBeatSingleDigitOnes() {
        assertTrue(VersionName.isNewer("0.25.0-alpha", "0.9.0-alpha"));
        assertFalse(VersionName.isNewer("0.9.0-alpha", "0.25.0-alpha"));
    }

    @Test
    public void sameVersionIsNotAnUpdate() {
        assertFalse(VersionName.isNewer("0.25.2-alpha", "0.25.2-alpha"));
        assertFalse(VersionName.isNewer("v0.25.2-alpha", "0.25.2-alpha"));
    }

    @Test
    public void patchAndMinorAndMajorAllCount() {
        assertTrue(VersionName.isNewer("0.25.3-alpha", "0.25.2-alpha"));
        assertTrue(VersionName.isNewer("0.26.0-alpha", "0.25.9-alpha"));
        assertTrue(VersionName.isNewer("1.0.0-alpha", "0.99.99-alpha"));
    }

    @Test
    public void missingSegmentsCountAsZero() {
        assertTrue(VersionName.compare("0.25", "0.25.0") == 0);
        assertTrue(VersionName.isNewer("0.25.1", "0.25"));
    }

    @Test
    public void releaseBeatsPrereleaseOfTheSameNumber() {
        assertTrue(VersionName.isNewer("0.25.2", "0.25.2-alpha"));
        assertFalse(VersionName.isNewer("0.25.2-alpha", "0.25.2"));
    }

    @Test
    public void unparseableVersionsNeverLookLikeAnUpdate() {
        assertFalse(VersionName.isNewer("nightly", "0.25.2-alpha"));
        assertFalse(VersionName.isNewer("0.25.2-alpha", "nightly"));
        assertFalse(VersionName.isNewer(null, "0.25.2-alpha"));
        assertFalse(VersionName.isNewer("0.25.2-alpha", null));
        assertFalse(VersionName.isNewer("", "0.25.2-alpha"));
    }

    @Test
    public void onlyBetaAndReleaseCountAsUpdatable() {
        assertTrue(VersionName.isBetaOrRelease("v0.30.0-beta"));
        assertTrue(VersionName.isBetaOrRelease("0.30.0-beta.2"));
        assertTrue("正式版没有后缀", VersionName.isBetaOrRelease("1.0.0"));
        assertFalse("alpha 不推给在用的车机", VersionName.isBetaOrRelease("0.29.2-alpha"));
    }

    @Test
    public void otherPrereleaseLabelsAreNotAssumedUpdatable() {
        assertFalse(VersionName.isBetaOrRelease("1.0.0-rc1"));
        assertFalse(VersionName.isBetaOrRelease("1.0.0-nightly"));
    }

    @Test
    public void unparseableVersionsBelongToNoChannel() {
        assertFalse(VersionName.isBetaOrRelease("nightly"));
        assertFalse(VersionName.isBetaOrRelease(""));
        assertFalse(VersionName.isBetaOrRelease(null));
    }

    @Test
    public void channelOrderFollowsSemver() {
        assertTrue(VersionName.isNewer("0.30.0-beta", "0.30.0-alpha"));
        assertTrue(VersionName.isNewer("0.30.0", "0.30.0-beta"));
        assertTrue(VersionName.isNewer("0.30.0-beta", "0.29.2-alpha"));
    }

    @Test
    public void buildMetadataIsIgnored() {
        assertTrue(VersionName.compare("0.25.2+abc", "0.25.2") == 0);
    }

    @Test
    public void alphaCountsOnlyThroughItsOwnChannel() {
        assertTrue(VersionName.isAlphaBetaOrRelease("v2.21.0-alpha"));
        assertTrue(VersionName.isAlphaBetaOrRelease("2.11.7-beta"));
        assertTrue(VersionName.isAlphaBetaOrRelease("2.0.0"));
        assertFalse(VersionName.isAlphaBetaOrRelease("1.0.0-rc1"));
        assertFalse(VersionName.isAlphaBetaOrRelease("alpha"));
        assertFalse(VersionName.isAlphaBetaOrRelease(null));
        assertFalse("默认那一档照样不认 alpha", VersionName.isBetaOrRelease("2.21.0-alpha"));
    }

    @Test
    public void onlyReleasesCountWhenBetaIsOff() {
        assertTrue(VersionName.isRelease("1.0.0"));
        assertTrue(VersionName.isRelease("v0.60.1"));
        assertFalse(VersionName.isRelease("0.60.0-beta"));
        assertFalse(VersionName.isRelease("0.60.0-alpha"));
        assertFalse(VersionName.isRelease("nightly"));
        assertFalse(VersionName.isRelease(null));
    }

    @Test
    public void majorIsTheFirstNumber() {
        assertTrue(VersionName.major("2.14.0-alpha") == 2);
        assertTrue(VersionName.major("v10.1") == 10);
        assertTrue(VersionName.major("3.0.0+abc") == 3);
        assertTrue(VersionName.major("nightly") == -1);
        assertTrue(VersionName.major("") == -1);
        assertTrue(VersionName.major(null) == -1);
    }
}
