/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;

/** A fixed, feathered tint behind the caption, leaving the icon area clear. */
final class ToolLabelShade {
    private final Band regular = new Band();
    private final Band tall = new Band();

    void draw(Canvas canvas, Rect face, Path outline, boolean dark, int alpha) {
        boolean twoRows = face.height() > 1.5f * face.width();
        Band band = twoRows ? tall : regular;
        int tint = CouiPalette.toolShade(dark);
        if (band.height != face.height() || band.tint != tint) {
            int clear = tint & 0x00FFFFFF;
            band.paint.setShader(new LinearGradient(0, 0, 0, face.height(),
                    new int[]{clear, tint, tint, clear},
                    new float[]{twoRows ? .29f : .41f, twoRows ? .43f : .66f, .86f, 1f},
                    Shader.TileMode.CLAMP));
            band.height = face.height();
            band.tint = tint;
        }
        band.paint.setAlpha(alpha);
        int saved = canvas.save();
        try {
            canvas.translate(face.left, face.top);
            canvas.drawPath(outline, band.paint);
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    private static final class Band {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int height, tint;
    }
}
