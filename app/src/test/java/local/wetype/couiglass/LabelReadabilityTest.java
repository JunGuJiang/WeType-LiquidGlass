/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class LabelReadabilityTest {
    private static final String PHOTO = "eac1277b-41f5-455a-94ab-2041c3f1bd9f";

    @Test public void oldPreferencesKeepThePhotoFramingAndEffect() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream old = new DataOutputStream(buffer);
        old.writeInt(1);
        old.writeUTF("original");
        old.writeBoolean(true);
        old.writeUTF(PHOTO);
        var expected = new GlassAppearance.Options(GlassEffect.ORIGINAL, true, PHOTO, LabelReadability.ORIGINAL);
        assertEquals(expected, read(buffer));
        old.writeUTF("future-option");
        assertEquals(expected, read(buffer));
    }

    @Test public void readabilityPersistsAcrossEffectsAndReplacementPhotos() throws IOException {
        var settings = new GlassAppearance.Options(GlassEffect.SOFT, false, null, LabelReadability.SMART);
        for (var mode : LabelReadability.values()) {
            for (var effect : GlassEffect.values()) {
                for (boolean crop : new boolean[]{false, true}) {
                    var changed = settings.readability(mode).effect(effect).crop(crop).photo(PHOTO);
                    var result = roundTrip(changed);
                    assertEquals(new GlassAppearance.Options(effect, crop, PHOTO, mode), result);
                    var removed = roundTrip(result.photo(null));
                    assertEquals(new GlassAppearance.Options(effect, crop, null, mode), removed);
                    assertEquals(result, roundTrip(removed.photo(PHOTO)));
                }
            }
        }
    }

    private static GlassAppearance.Options roundTrip(GlassAppearance.Options options) throws IOException {
        var buffer = new ByteArrayOutputStream();
        GlassAppearance.writeOptions(new DataOutputStream(buffer), options);
        return read(buffer);
    }

    @Test public void invalidPhotoIdDoesNotDiscardOtherChoices() throws IOException {
        var invalid = new GlassAppearance.Options(GlassEffect.CLEAR, true, "../" + PHOTO, LabelReadability.STRONG);
        assertEquals(invalid.photo(null), roundTrip(invalid));
    }

    private static GlassAppearance.Options read(ByteArrayOutputStream bytes) throws IOException {
        return GlassAppearance.readOptions(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test public void smartRespectsBothInkPolaritiesAndQuietRegions() {
        byte[] luma = new byte[25];
        Arrays.fill(luma, (byte) 210);
        assertEquals(0, LabelReadability.SMART.opacity(luma, 5, 0, 0, 5, 5, false));
        assertTrue(LabelReadability.SMART.opacity(luma, 5, 0, 0, 5, 5, true) > 0);
        Arrays.fill(luma, (byte) 65);
        assertEquals(0, LabelReadability.SMART.opacity(luma, 5, 0, 0, 5, 5, true));
        assertTrue(LabelReadability.SMART.opacity(luma, 5, 0, 0, 5, 5, false) > 0);
    }

    @Test public void onlyBusyLettersNeedSofteningAndStrongHasHeadroom() {
        byte[] luma = new byte[8 * 6];
        Arrays.fill(luma, (byte) 180);
        for (int i = 0; i < luma.length; i += 8) {
            luma[i + 1] = 120;
            luma[i + 2] = (byte) 240;
        }
        int smart = LabelReadability.SMART.opacity(luma, 8, 0, 0, 4, 6, false);
        assertTrue(smart > 0);
        assertEquals(0, LabelReadability.SMART.opacity(luma, 8, 4, 0, 8, 6, false));
        assertEquals(0, LabelReadability.ORIGINAL.opacity(luma, 8, 0, 0, 4, 6, false));
        assertTrue(LabelReadability.STRONG.opacity(luma, 8, 0, 0, 4, 6, false) > smart);
        assertTrue(LabelReadability.STRONG.opacity(luma, 8, 4, 0, 8, 6, false) > 0);
    }
}
