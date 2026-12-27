package local.wetype.couiglass;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class AppearanceTest {
    @Test public void usesTranslucentPanelOnlyWhenBlurIsAvailable() {
        assertEquals(0xFFE3E5E9, CouiPalette.panel(false, false));
        assertEquals(0x84FFFFFF, CouiPalette.panel(false, true));
        assertEquals(0xFF1C1C1E, CouiPalette.panel(true, false));
        assertEquals(0x9A121821, CouiPalette.panel(true, true));
        for (boolean dark : new boolean[]{true, false}) {
            assertTrue(alpha(CouiPalette.panel(dark, true)) < alpha(CouiPalette.panel(dark, false)));
        }
        assertEquals(4f, CouiPalette.panelBlurDp(false), 0f);
        assertEquals(10f, CouiPalette.panelBlurDp(true), 0f);
    }

    @Test public void keepsTheToolbarFillAndPressColors() {
        assertEquals(0x99F5F5F5, CouiPalette.topBarFill(false, 255));
        assertEquals(0xCC262626, CouiPalette.topBarFill(true, 255));
        assertEquals(0, alpha(CouiPalette.topBarFill(true, 0)));
        assertEquals(0x1F000000, CouiPalette.pressMask(false));
        assertEquals(0x33FFFFFF, CouiPalette.pressMask(true));
    }

    @Test public void givesLightActionGlyphsTheDarkToolbarFill() {
        assertTrue(CouiPalette.darkKey(false, 0xFF07C160));
        assertTrue(CouiPalette.darkKey(true, 0xFF545454));
        assertEquals(false, CouiPalette.darkKey(false, 0xFFF5F5F5));
    }

    @Test public void fitsRoundedRectanglesWithinKeyBounds() {
        assertEquals(25.2f, KeySurface.radius(90f, 135f, 3f), .01f);
        assertEquals(30f, KeySurface.radius(335f, 130f, 3f), .01f);
        assertTrue(KeySurface.radius(90f, 90f, 3f) < 45f);
    }

    @Test public void preservesColouredAccentsAndTransparentLabels() {
        assertTrue(CouiPalette.neutral(0x80152028));
        assertTrue(CouiPalette.neutral(0xFFFFFFFF));
        assertEquals(false, CouiPalette.neutral(0xFF009F64));
        assertEquals(false, CouiPalette.neutral(0));
    }

    @Test public void captionsKeepSomeOfTheWallpaperVisibleInBothThemes() {
        for (boolean dark : new boolean[]{true, false}) {
            int fill = CouiPalette.topBarFill(dark, 255);
            int shade = CouiPalette.toolShade(dark);
            assertEquals(fill & 0xFFFFFF, shade & 0xFFFFFF);
            double behindIcon = 1 - alpha(fill) / 255.;
            double behindCaption = behindIcon * (1 - alpha(shade) / 255.);
            assertTrue(behindCaption >= .12 && behindCaption < behindIcon);
        }
    }

    @Test public void toolTextContrastsWithTheOriginalSurfaceOnEitherPhotoExtreme() {
        for (boolean dark : new boolean[]{false, true}) {
            int fill = CouiPalette.topBarFill(dark, 255);
            int photo = dark ? 255 : 0;
            float opacity = alpha(fill) / 255f;
            int grey = Math.round(photo * (1f - opacity) + (fill & 255) * opacity);
            int ink = CouiPalette.toolInk(dark);
            double text = .2126 * linear(ink >> 16) + .7152 * linear(ink >> 8) + .0722 * linear(ink) + .05;
            double surface = linear(grey) + .05;
            assertTrue(Math.max(surface / text, text / surface) >= 4.5);
        }
    }

    private static double linear(int value) {
        double c = (value & 255) / 255.;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    @Test public void readingPanelKeepsPhotoDetailWhileSupportingHeaderAndNoticeContrast() {
        for (boolean dark : new boolean[]{false, true}) {
            int tint = CouiPalette.readingTint(dark);
            int card = CouiPalette.topBarFill(dark, 255);
            double headerPhoto = 1 - alpha(tint) / 255.;
            double noticePhoto = headerPhoto * (1 - alpha(card) / 255.);
            assertTrue(headerPhoto >= .48 && headerPhoto <= .55);
            assertTrue(noticePhoto >= .09 && noticePhoto < .24);
            // Worst photo for each theme, including PhotoBackdrop's existing base tint.
            int photo = CouiPalette.photoTint(dark);
            int extreme = dark ? 255 : 0;
            double base = extreme + ((photo & 255) - extreme) * alpha(photo) / 255.;
            int header = (int) Math.round(base * headerPhoto + (tint & 255) * (1 - headerPhoto));
            int notice = (int) Math.round(header + ((card & 255) - header) * alpha(card) / 255.);
            for (int background : new int[]{header, notice}) {
                double ink = linear(CouiPalette.toolInk(dark)) + .05;
                double surface = linear(background) + .05;
                assertTrue(Math.max(ink / surface, surface / ink) >= 4.5);
            }
        }
    }

    @Test public void smallSymbolsHaveMoreSeparationThanEmojiOnBrightAndDarkPhotos() {
        for (boolean dark : new boolean[]{false, true}) {
            assertTrue(alpha(PhotoPage.SYMBOLS.tint(dark)) > alpha(PhotoPage.EMOJI.tint(dark)));
            int base = CouiPalette.photoTint(dark);
            int extreme = dark ? 255 : 0;
            for (PhotoPage page : new PhotoPage[]{PhotoPage.EMOJI, PhotoPage.SYMBOLS}) {
                int tint = page.tint(dark);
                double ink = 0, surface = 0;
                for (int shift : new int[]{16, 8, 0}) {
                    double weight = shift == 16 ? .2126 : shift == 8 ? .7152 : .0722;
                    double background = extreme + ((base >> shift & 255) - extreme) * alpha(base) / 255.;
                    int channel = (int) Math.round(background + ((tint >> shift & 255) - background) * alpha(tint) / 255.);
                    surface += weight * linear(channel);
                    ink += weight * linear(CouiPalette.toolInk(dark) >> shift);
                }
                assertTrue((Math.max(surface, ink) + .05) / (Math.min(surface, ink) + .05) >= 4.5);
                assertTrue((1 - alpha(base) / 255.) * (1 - alpha(tint) / 255.) > .30);
            }
        }
    }

    private static int alpha(int argb) {
        return argb >>> 24;
    }
}
