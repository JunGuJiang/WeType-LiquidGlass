/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

/** Per-frame limits shared by the keyboard and the standalone rendering test. */
final class KeyOptics {
    static final int MAX_PIXELS = 65536;
    static final int STEPS = 12;

    private KeyOptics() {}

    static float tilt(float touch, float extent) {
        if (!Float.isFinite(touch) || !(extent > 0f)) return 0f;
        return Math.max(-1f, Math.min(1f, 2f * touch / extent - 1f));
    }

    static float rimWidth(float density, float radius) {
        return Math.min(radius * .5f, Math.max(.65f, density * .4f));
    }

    // ControlCenter's 24:68 lens height, capped at LiquidButton's 12 dp.
    static float lensHeight(float density, float shortSide) {
        return Math.min(12f * density, shortSide * (24f / 68f));
    }

    static float skinLensHeight(float density, float shortSide) {
        return Math.min(6f * density, shortSide * .20f);
    }

    static boolean hasSingleLensTarget(int heldKeys, int movingKeys) {
        return heldKeys == 1 || heldKeys == 0 && movingKeys == 1;
    }

    static int level(boolean singleKey, boolean animations, float drag, float press) {
        if (!singleKey || !animations || !(drag > 0f) || !(press > 0f)) return 0;
        return Math.round(STEPS * Math.min(1f, Math.min(drag, press)));
    }

    static int padding(float density, float shortSide) {
        return 1 + (int) Math.ceil(Math.min(6f * density, .20f * shortSide));
    }

    static boolean fits(int width, int height) {
        return width > 0 && height > 0 && (long) width * height <= MAX_PIXELS;
    }
}
