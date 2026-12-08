/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FisheyeProjectionTest {

    private static final float TOLERANCE = 0.0005f;

    private float[] at(float x, float y, float fov) {
        float[] out = new float[2];
        FisheyeProjection.sourcePoint(x, y, fov, out, 0);
        return out;
    }

    @Test
    public void centreStaysAtTheCentre() {
        float[] p = at(0.5f, 0.5f, 110f);
        assertEquals(0.5f, p[0], TOLERANCE);
        assertEquals(0.5f, p[1], TOLERANCE);
    }

    @Test
    public void theEdgeLandsAtExactlyHalfTheStatedFieldOfView() {
        assertEquals(0.5f + (55f / 90f) * 0.5f, at(1f, 0.5f, 110f)[0], TOLERANCE);
        assertEquals(0.5f + (70f / 90f) * 0.5f, at(1f, 0.5f, 140f)[0], TOLERANCE);
        assertEquals(0.5f + (45f / 90f) * 0.5f, at(1f, 0.5f, 90f)[0], TOLERANCE);
    }

    @Test
    public void widerFieldOfViewReachesFurtherIntoTheSource() {
        assertTrue(at(1f, 0.5f, 140f)[0] > at(1f, 0.5f, 110f)[0]);
        assertTrue(at(1f, 0.5f, 110f)[0] > at(1f, 0.5f, 90f)[0]);
    }

    @Test
    public void movingRightInTheOutputMovesRightInTheSource() {
        float previous = -1f;
        for (float x = 0.5f; x <= 1.0001f; x += 0.1f) {
            float current = at(x, 0.5f, 110f)[0];
            assertTrue("应当单调递增，x=" + x, current > previous);
            previous = current;
        }
    }

    @Test
    public void theMappingIsNotLinear() {
        float edge = at(1f, 0.5f, 110f)[0];
        float threeQuarters = at(0.75f, 0.5f, 110f)[0];
        float ifItWereLinear = (0.5f + edge) / 2f;
        assertTrue("非线性差异应当明显", Math.abs(threeQuarters - ifItWereLinear) > 0.02f);
    }

    @Test
    public void samplingNeverLeavesThisLane() {
        for (float fov = FisheyeProjection.MIN_FOV_DEGREES;
                fov <= FisheyeProjection.MAX_FOV_DEGREES; fov += 5f) {
            for (float x = -0.5f; x <= 1.5f; x += 0.25f) {
                for (float y = -0.5f; y <= 1.5f; y += 0.25f) {
                    float[] p = at(x, y, fov);
                    assertTrue("x 越界 fov=" + fov, p[0] >= 0f && p[0] <= 1f);
                    assertTrue("y 越界 fov=" + fov, p[1] >= 0f && p[1] <= 1f);
                }
            }
        }
    }

    @Test
    public void fieldOfViewIsClampedToTheUsableRange() {
        assertEquals(FisheyeProjection.MIN_FOV_DEGREES, FisheyeProjection.clampFov(10f), TOLERANCE);
        assertEquals(FisheyeProjection.MAX_FOV_DEGREES, FisheyeProjection.clampFov(999f), TOLERANCE);
        assertEquals(110f, FisheyeProjection.clampFov(110f), TOLERANCE);
        assertEquals(at(1f, 0.5f, FisheyeProjection.MAX_FOV_DEGREES)[0], at(1f, 0.5f, 999f)[0], TOLERANCE);
    }

    @Test
    public void theCorrectionIsSymmetricAboutTheCentre() {
        for (float offset = 0.1f; offset <= 0.5f; offset += 0.1f) {
            float left = at(0.5f - offset, 0.5f, 110f)[0];
            float right = at(0.5f + offset, 0.5f, 110f)[0];
            assertEquals(0.5f - left, right - 0.5f, TOLERANCE);
        }
    }

    @Test
    public void theOpticalCentreShiftsTheWholeMapping() {
        float[] shifted = new float[2];
        FisheyeProjection.sourcePoint(0.5f, 0.5f, 110f, 0.5f, 0.47f, shifted, 0);
        assertEquals(0.5f, shifted[0], TOLERANCE);
        assertEquals(0.47f, shifted[1], TOLERANCE);
    }

    @Test
    public void meshDivisionsArePositive() {
        assertTrue(FisheyeProjection.MESH_DIVISIONS > 0);
    }

    @Test
    public void thePerPixelHelpersAgreeWithSourcePoint() {
        for (float fov : new float[]{90f, 110f, 140f}) {
            float halfFovTangent = FisheyeProjection.halfFovTangent(fov);
            for (float x = 0f; x <= 1.0001f; x += 0.125f) {
                float planeX = (x * 2f - 1f) * halfFovTangent;
                float planeRadius = Math.abs(planeX);
                float radius = FisheyeProjection.sourceRadius(planeRadius);
                float expected = at(x, 0.5f, fov)[0];
                float actual = 0.5f + Math.signum(planeX) * radius * 0.5f;
                assertEquals("fov=" + fov + " x=" + x, expected, actual, TOLERANCE);
            }
        }
    }

    @Test
    public void aWiderFieldOfViewMeansAWiderImagePlane() {
        assertTrue(FisheyeProjection.halfFovTangent(140f) > FisheyeProjection.halfFovTangent(110f));
        assertTrue(FisheyeProjection.halfFovTangent(110f) > FisheyeProjection.halfFovTangent(90f));
        assertEquals(1f, FisheyeProjection.halfFovTangent(90f), TOLERANCE);
    }

    @Test
    public void theImagePlaneEdgeIsNinetyDegrees() {
        assertEquals(0f, FisheyeProjection.sourceRadius(0f), TOLERANCE);
        assertEquals(0.5f, FisheyeProjection.sourceRadius(1f), TOLERANCE);
        assertTrue(FisheyeProjection.sourceRadius(1000f) < 1f);
    }

    private float[] cylindrical(float x, float y, float fov) {
        float[] out = new float[2];
        FisheyeProjection.cylindricalSourcePoint(x, y, fov, out, 0);
        return out;
    }

    @Test
    public void theCylindricalCentreStaysAtTheCentre() {
        float[] p = cylindrical(0.5f, 0.5f, 140f);
        assertEquals(0.5f, p[0], TOLERANCE);
        assertEquals(0.5f, p[1], TOLERANCE);
    }

    @Test
    public void bothProjectionsReachTheSameAngleAtTheEdge() {
        for (float fov : new float[]{90f, 110f, 140f}) {
            assertEquals("fov=" + fov,
                    at(1f, 0.5f, fov)[0], cylindrical(1f, 0.5f, fov)[0], 0.002f);
        }
    }

    @Test
    public void theCylindricalMappingIsLinearInAngleNotInTangent() {
        for (float fov : new float[]{110f, 140f}) {
            assertTrue("fov=" + fov,
                    cylindrical(0.75f, 0.5f, fov)[0] < at(0.75f, 0.5f, fov)[0]);
        }
    }

    @Test
    public void theCylindricalProjectionReachesTheWholeCircleAtOneEighty() {
        assertEquals(1f, cylindrical(1f, 0.5f, 180f)[0], 0.002f);
        assertEquals(0f, cylindrical(0f, 0.5f, 180f)[0], 0.002f);
    }

    @Test
    public void theCylindricalMappingIsMonotonicAndSymmetric() {
        float previous = -1f;
        for (float x = 0f; x <= 1.0001f; x += 0.1f) {
            float current = cylindrical(x, 0.5f, 140f)[0];
            assertTrue("应当单调递增，x=" + x, current > previous);
            previous = current;
        }
        for (float offset = 0.1f; offset <= 0.5f; offset += 0.1f) {
            float left = cylindrical(0.5f - offset, 0.5f, 140f)[0];
            float right = cylindrical(0.5f + offset, 0.5f, 140f)[0];
            assertEquals(0.5f - left, right - 0.5f, TOLERANCE);
        }
    }

    @Test
    public void theCylindricalSamplingNeverLeavesThisLane() {
        for (float fov = FisheyeProjection.MIN_FOV_DEGREES;
                fov <= FisheyeProjection.MAX_CYLINDRICAL_FOV_DEGREES; fov += 10f) {
            for (float x = -0.5f; x <= 1.5f; x += 0.25f) {
                for (float y = -0.5f; y <= 1.5f; y += 0.25f) {
                    float[] p = cylindrical(x, y, fov);
                    assertTrue("x 越界 fov=" + fov, p[0] >= 0f && p[0] <= 1f);
                    assertTrue("y 越界 fov=" + fov, p[1] >= 0f && p[1] <= 1f);
                }
            }
        }
    }

    @Test
    public void eachProjectionHasItsOwnCeiling() {
        assertEquals(140f, FisheyeProjection.clampFov(
                175f, FisheyeProjection.PROJECTION_RECTILINEAR), TOLERANCE);
        assertEquals(175f, FisheyeProjection.clampFov(
                175f, FisheyeProjection.PROJECTION_CYLINDRICAL), TOLERANCE);
        assertEquals(90f, FisheyeProjection.clampFov(
                10f, FisheyeProjection.PROJECTION_CYLINDRICAL), TOLERANCE);
    }

    @Test
    public void anUnknownProjectionFallsBackToStraightLines() {
        float[] fallback = new float[2];
        FisheyeProjection.sourcePoint(0.75f, 0.5f, 140f, "hyperbolic", fallback, 0);
        assertEquals(at(0.75f, 0.5f, 140f)[0], fallback[0], TOLERANCE);
    }

    @Test
    public void theSettingValuesAreExactlyTheProjectionNames() {
        String[] values = com.kooo.evcam.settings.SettingsRegistry.FISHEYE_PROJECTION.values();
        assertEquals(3, values.length);
        assertEquals(FisheyeProjection.PROJECTION_RECTILINEAR, values[0]);
        assertEquals(FisheyeProjection.PROJECTION_CYLINDRICAL, values[1]);
        assertEquals(FisheyeProjection.PROJECTION_STEREOGRAPHIC, values[2]);
        assertEquals(FisheyeProjection.PROJECTION_RECTILINEAR,
                com.kooo.evcam.settings.SettingsRegistry.FISHEYE_PROJECTION.defaultValue);
    }

    private float[] stereographic(float x, float y, float fov) {
        float[] out = new float[2];
        FisheyeProjection.stereographicSourcePoint(x, y, fov, out, 0);
        return out;
    }

    @Test
    public void theStereographicCentreStaysAtTheCentre() {
        float[] p = stereographic(0.5f, 0.5f, 140f);
        assertEquals(0.5f, p[0], TOLERANCE);
        assertEquals(0.5f, p[1], TOLERANCE);
    }

    @Test
    public void allThreeProjectionsAgreeAtTheEdge() {
        for (float fov : new float[]{90f, 110f, 140f}) {
            float edge = at(1f, 0.5f, fov)[0];
            assertEquals("fov=" + fov, edge, cylindrical(1f, 0.5f, fov)[0], 0.002f);
            assertEquals("fov=" + fov, edge, stereographic(1f, 0.5f, fov)[0], 0.002f);
        }
    }

    @Test
    public void theStereographicMappingSitsBetweenTheOtherTwo() {
        for (float fov : new float[]{110f, 140f}) {
            float rectilinear = at(0.75f, 0.5f, fov)[0];
            float middle = stereographic(0.75f, 0.5f, fov)[0];
            float wide = cylindrical(0.75f, 0.5f, fov)[0];
            assertTrue("fov=" + fov, wide < middle);
            assertTrue("fov=" + fov, middle < rectilinear);
        }
    }

    @Test
    public void theStereographicProjectionAlsoReachesOneEighty() {
        assertEquals(180f, FisheyeProjection.maxFovFor(
                FisheyeProjection.PROJECTION_STEREOGRAPHIC), TOLERANCE);
        assertEquals(140f, FisheyeProjection.maxFovFor(
                FisheyeProjection.PROJECTION_RECTILINEAR), TOLERANCE);
        assertEquals(1f, stereographic(1f, 0.5f, 180f)[0], 0.002f);
    }
}
