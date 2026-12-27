package local.wetype.couiglass;

final class CouiPalette {
    private CouiPalette() {}

    static float panelBlurDp(boolean dark) {
        // Match the upstream Control Center's background blur on the light keyboard.
        return dark ? 10f : 4f;
    }

    static int panel(boolean dark, boolean blurred) {
        if (dark) return blurred ? 0x9A121821 : 0xFF1C1C1E;
        // Leave a neutral luminance floor for dark labels even over a black app window.
        return blurred ? 0x84FFFFFF : 0xFFE3E5E9;
    }

    static int topBarFill(boolean dark, int opacity) {
        // TopAppBar filters composited through the translucent IME window. Dark's nearly neutral
        // overlay is folded into its source-over tint. Light uses the luminosity tint as the fill.
        return fade(dark ? 0xCC262626 : 0x99F5F5F5, opacity);
    }

    static int toolInk(boolean dark) { return dark ? 0xFFFFFFFF : 0xFF10141A; }

    static int toolShade(boolean dark) { return dark ? 0x50262626 : 0x70F5F5F5; }

    // Applied once to the photo behind reading and keyboard-choice panels.
    static int readingTint(boolean dark) { return dark ? 0x80121620 : 0x78F5F5F5; }

    static int photoTint(boolean dark) { return dark ? 0x42121620 : 0x36FFFFFF; }

    static boolean neutral(int color) {
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        return color >>> 24 != 0 && Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) <= 32;
    }

    static boolean darkKey(boolean darkTheme, int hostFill) {
        if (darkTheme) return true;
        int red = (hostFill >> 16) & 255;
        int green = (hostFill >> 8) & 255;
        int blue = hostFill & 255;
        // WeType's accent keys use light glyphs even in the light keyboard theme.
        return Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) > 40;
    }

    static int pressMask(boolean dark) {
        return dark ? 0x33FFFFFF : 0x1F000000;
    }

    static int fade(int color, int opacity) {
        int alpha = ((color >>> 24) * opacity + 127) / 255;
        return (alpha << 24) | (color & 0xFFFFFF);
    }
}
