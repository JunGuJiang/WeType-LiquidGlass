/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

enum LabelReadability {
    ORIGINAL("original", "原始通透"),
    SMART("smart", "智能增强"),
    STRONG("strong", "强可读性");

    static final int STRONG_OPACITY = 224;
    final String id;
    final String label;

    LabelReadability(String id, String label) {
        this.id = id;
        this.label = label;
    }

    static LabelReadability fromId(String id) {
        for (LabelReadability mode : values()) if (mode.id.equals(id)) return mode;
        return ORIGINAL;
    }

    // One cell is roughly a stroke wide. Measure both fine lines and broad light/dark boundaries.
    int opacity(byte[] luma, int stride, int left, int top, int right, int bottom, boolean lightInk) {
        if (this == ORIGINAL || left >= right || top >= bottom) return 0;
        if (this == STRONG) return STRONG_OPACITY;
        int sum = 0, changes = 0, pairs = 0;
        long squares = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int i = y * stride + x;
                int level = luma[i] & 255;
                sum += level;
                squares += level * level;
                if (x > left) {
                    changes += Math.abs(level - (luma[i - 1] & 255));
                    pairs++;
                }
                if (y > top) {
                    changes += Math.abs(level - (luma[i - stride] & 255));
                    pairs++;
                }
            }
        }
        float count = (right - left) * (bottom - top);
        float mean = sum / count;
        float deviation = (float) Math.sqrt(Math.max(0f, squares / count - mean * mean));
        float texture = changes / (float) Math.max(1, pairs);
        float separation = lightInk ? 255f - mean : mean;
        // Preserve quiet, contrasting regions. Reserve the highest blend for the strong preset.
        float risk = Math.max((133f - separation) / 65f, (texture - 10f) / 16f);
        risk = Math.max(risk, (deviation - 30f) / 54f);
        return risk < .1f ? 0 : Math.round(180f * Math.min(1f, risk));
    }
}
