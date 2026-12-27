/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Shader;

/** Cached, translucent key face over the IME's shared blur. No per-key backdrop capture. */
final class LiquidKeyLight {
    private LiquidKeyLight() {}

    static KeySurface.Brushes create(float width, float height, float radius, float density,
                                     boolean dark, boolean hardware) {
        Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        float stroke = KeyOptics.rimWidth(density, radius);
        float inset = stroke * .5f;
        Path outline = CouiCorners.path(width - stroke, height - stroke, radius - inset);
        outline.offset(inset, inset);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(stroke);

        // A light coat over the shared compositor blur. Preserve the colour under the centre.
        // Using the full diagonal also gives the space bar and letter keys the same finish.
        face.setShader(new LinearGradient(0f, 0f, width, height,
                dark ? new int[]{0x24D2E2EA, 0x10121B25, 0x10121B25, 0x20B2C6D6}
                     : new int[]{0x0DF9FCFF, 0x03000000, 0x03000000, 0x10101920},
                new float[]{0f, .24f, .74f, 1f}, Shader.TileMode.CLAMP));
        Shader highlight = hardware ? GlassShaders.highlight(width, height, radius) : null;
        if (!dark || highlight == null) {
            // A faint shaded reflection keeps the same hairline visible on a white background.
            Shader reflection = new LinearGradient(0f, 0f, width, height, dark
                    ? new int[]{0xC0FFFFFF, 0x18FFFFFF, 0x90FFFFFF}
                    : new int[]{0xE0FFFFFF, 0x18FFFFFF, 0x9051636C}, null, Shader.TileMode.CLAMP);
            highlight = highlight == null ? reflection : new ComposeShader(highlight, reflection, PorterDuff.Mode.SRC_IN);
        }
        rim.setShader(highlight);
        return new KeySurface.Brushes(face, rim, outline);
    }
}
