/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import org.junit.Test;

import static org.junit.Assert.*;

public final class KeyOpticsTest {
    @Test public void photoAndKeyStayInsideTheSameFloatingBounds() {
        assertEquals(0f, KeyboardLayers.edgeCorrection(8f, 92f, 100, 8), 0f);
        assertEquals(11f, KeyboardLayers.edgeCorrection(-3f, 42f, 100, 8), 0f);
        assertEquals(-12.5f, KeyboardLayers.edgeCorrection(50f, 104.5f, 100, 8), 0f);
        assertEquals(-4.5f, KeyboardLayers.edgeCorrection(50f, 104.5f, 100, 0), 0f);
        assertEquals(2f, KeyboardLayers.edgeCorrection(-2f, 40f, 80, 0), 0f);
    }

    @Test public void rimIsSubtleAtRestAndWhilePressed() {
        assertEquals(1.2f, KeyOptics.rimWidth(3f, 25f), .0001f);
        assertEquals(.65f, KeyOptics.rimWidth(1f, 8f), .0001f);
        assertEquals(.5f, KeyOptics.rimWidth(4f, 1f), .0001f);
    }

    @Test public void lensScalesLikeControlCenterAndLeavesTheCentreClear() {
        assertEquals(24f, KeyOptics.lensHeight(3f, 68f), .0001f);
        assertEquals(36f, KeyOptics.lensHeight(3f, 120f), .0001f);
        for (int shortSide = 2; shortSide < 600; shortSide++) {
            assertTrue(KeyOptics.lensHeight(4f, shortSide) < shortSide / 2f);
        }
    }

    @Test public void restingLensKeepsTheMiddleOfSmallAndWideKeysClear() {
        assertEquals(18f, KeyOptics.skinLensHeight(3f, 135f), .0001f);
        assertEquals(6f, KeyOptics.skinLensHeight(3f, 30f), .0001f);
        for (int shortSide = 5; shortSide < 600; shortSide++) {
            float inset = KeyOptics.skinLensHeight(4f, shortSide) + .5f;
            assertTrue(2f * inset < shortSide);
        }
    }

    @Test public void tapsMultitouchAndDisabledAnimationsNeverSample() {
        assertEquals(0, KeyOptics.level(true, true, 0f, 1f));
        assertEquals(0, KeyOptics.level(false, true, 1f, 1f));
        assertEquals(0, KeyOptics.level(true, false, 1f, 1f));
        assertEquals(0, KeyOptics.level(true, true, 1f, 0f));
        assertEquals(0, KeyOptics.level(true, true, Float.NaN, 1f));
        assertEquals(0, KeyOptics.level(true, true, 1f, Float.NaN));
    }

    @Test public void aHeldKeyTakesTheLensWhilePreviousKeysReturn() {
        assertTrue(KeyOptics.hasSingleLensTarget(1, 3));
        assertTrue(KeyOptics.hasSingleLensTarget(0, 1));
        assertFalse(KeyOptics.hasSingleLensTarget(2, 3));
        assertFalse(KeyOptics.hasSingleLensTarget(0, 2));
        assertFalse(KeyOptics.hasSingleLensTarget(0, 0));
    }

    @Test public void bendFollowsWeakerOfSpringAndLightAndStopsOnRelease() {
        assertEquals(KeyOptics.STEPS, KeyOptics.level(true, true, 1.1f, 1.2f));
        assertEquals(6, KeyOptics.level(true, true, .5f, 1f));
        assertEquals(6, KeyOptics.level(true, true, 1f, .5f));
        int previous = KeyOptics.STEPS;
        for (int frame = 100; frame >= 0; --frame) {
            int level = KeyOptics.level(true, true, .9f, frame / 100f);
            assertTrue(level >= 0 && level <= previous);
            previous = level;
        }
        assertEquals(0, previous);
    }

    @Test public void pixelBudgetIncludesTheSamplingMarginAndDoesNotOverflow() {
        int pad = KeyOptics.padding(3f, 90f);
        assertEquals(19, pad);
        assertTrue(KeyOptics.fits(90 + 2 * pad, 135 + 2 * pad));
        assertFalse(KeyOptics.fits(450 + 2 * pad, 135 + 2 * pad));
        assertTrue(KeyOptics.fits(256, 256));
        assertFalse(KeyOptics.fits(256, 257));
        assertFalse(KeyOptics.fits(Integer.MAX_VALUE, 100));
        assertFalse(KeyOptics.fits(0, 100));
        assertFalse(KeyOptics.fits(100, -1));
        assertEquals(7, KeyOptics.padding(4f, 30f));
    }

    @Test public void fingerOutsideKeyCannotMoveTheGlintOffTheFace() {
        assertEquals(0f, KeyOptics.tilt(45f, 90f), 0f);
        assertEquals(-1f, KeyOptics.tilt(-1000f, 90f), 0f);
        assertEquals(1f, KeyOptics.tilt(1000f, 90f), 0f);
        assertEquals(.5f, KeyOptics.tilt(67.5f, 90f), 0f);
        assertEquals(0f, KeyOptics.tilt(Float.NaN, 90f), 0f);
        assertEquals(0f, KeyOptics.tilt(1f, 0f), 0f);
    }
}
