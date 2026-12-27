package local.wetype.couiglass;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GlassEffectTest {
    @Test public void savedIdsKeepTheirMeaning() {
        assertEquals(GlassEffect.ORIGINAL, GlassEffect.fromId("original"));
        assertEquals(GlassEffect.SOFT, GlassEffect.fromId("soft"));
        assertEquals(GlassEffect.CLEAR, GlassEffect.fromId("clear"));
        assertEquals(GlassEffect.SOFT, GlassEffect.fromId("unknown"));
        assertEquals(GlassEffect.SOFT, GlassEffect.fromId(null));
    }

    @Test public void transparentModeSkipsBothRefractionPaths() {
        assertEquals(0, GlassEffect.CLEAR.dragLevel(KeyOptics.STEPS));
        assertEquals(0f, GlassEffect.CLEAR.photoStrength, 0f);
        assertTrue(GlassEffect.SOFT.photoDepth < GlassEffect.ORIGINAL.photoDepth);
        assertTrue(GlassEffect.SOFT.photoStrength < GlassEffect.ORIGINAL.photoStrength);
        assertTrue(GlassEffect.SOFT.dragLevel(KeyOptics.STEPS) < KeyOptics.STEPS);
        assertEquals(KeyOptics.STEPS, GlassEffect.ORIGINAL.dragLevel(KeyOptics.STEPS));
    }
}
