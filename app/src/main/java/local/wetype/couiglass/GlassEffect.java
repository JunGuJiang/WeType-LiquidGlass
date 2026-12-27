/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

enum GlassEffect {
    ORIGINAL("original", "原折射", 1f, .85f, 1f),
    SOFT("soft", "柔和折射", .60f, .48f, .60f),
    CLEAR("clear", "透明", 0f, 0f, 0f);

    final String id;
    final String label;
    final float photoDepth;
    final float photoStrength;
    private final float dragScale;

    GlassEffect(String id, String label, float photoDepth, float photoStrength, float dragScale) {
        this.id = id;
        this.label = label;
        this.photoDepth = photoDepth;
        this.photoStrength = photoStrength;
        this.dragScale = dragScale;
    }

    static GlassEffect fromId(String id) {
        for (GlassEffect effect : values()) {
            if (effect.id.equals(id)) return effect;
        }
        return SOFT;
    }

    int dragLevel(int original) {
        return Math.round(original * dragScale);
    }
}
