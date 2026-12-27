/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;

/** A small, shared sample of the wallpaper, visible only directly behind the main letters. */
final class PhotoLabels {
    private final Bitmap soft;
    private final Bitmap mask;
    private final byte[] luma;
    private final Brush[] letters = new Brush[26];
    private final Matrix inverse = new Matrix();
    private final Matrix placement = new Matrix();
    private final RectF moved = new RectF();

    // Called on the photo loader. Preserve the detail measurements before smoothing the colour.
    PhotoLabels(Bitmap photo) {
        int width = Math.max(1, photo.getWidth() / 4);
        int height = Math.max(1, photo.getHeight() / 4);
        int[] pixels = new int[width * height];
        Bitmap small = Bitmap.createScaledBitmap(photo, width, height, true);
        try {
            small.getPixels(pixels, 0, width, 0, 0, width, height);
        } finally {
            if (small != photo) small.recycle();
        }
        luma = new byte[pixels.length];
        int[] blurred = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                int rgb = pixels[i];
                luma[i] = (byte) ((77 * (rgb >> 16 & 255) + 150 * (rgb >> 8 & 255) + 29 * (rgb & 255)) >> 8);
                blurred[i] = average(pixels, width, height, x, y);
            }
        }
        soft = Bitmap.createBitmap(blurred, width, height, Bitmap.Config.ARGB_8888);
        soft.setHasAlpha(false);
        // All letters use this one 4 KiB feather. An ALPHA_8 bitmap takes its colour from the paint.
        mask = Bitmap.createBitmap(64, 64, Bitmap.Config.ALPHA_8);
        Paint fade = new Paint();
        fade.setShader(new RadialGradient(32f, 32f, 32f,
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0x88FFFFFF, 0x00FFFFFF},
                new float[]{0f, .42f, .72f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(mask).drawPaint(fade);
    }

    private static int average(int[] pixels, int width, int height, int x, int y) {
        int red = 0, green = 0, blue = 0, count = 0;
        for (int row = Math.max(0, y - 1); row <= Math.min(height - 1, y + 1); row++) {
            for (int col = Math.max(0, x - 1); col <= Math.min(width - 1, x + 1); col++) {
                int color = pixels[row * width + col];
                red += color >> 16 & 255;
                green += color >> 8 & 255;
                blue += color & 255;
                count++;
            }
        }
        return 0xFF000000 | (red / count << 16) | (green / count << 8) | blue / count;
    }

    int draw(Canvas canvas, char letter, Rect face, RectF skin, Matrix pose, float density,
             LabelReadability mode, boolean lightInk, int alpha) {
        if (mode == LabelReadability.ORIGINAL || alpha == 0 || letter < 'a' || letter > 'z'
                || face.isEmpty() || !skin.contains(face.left, face.top, face.right, face.bottom)) return 0;
        int slot = letter - 'a';
        Brush brush = letters[slot];
        if (brush == null || !brush.matches(face, skin, density, mode, lightInk)) {
            brush = new Brush(face, skin, density, mode, lightInk);
            letters[slot] = brush;
        }
        if (brush.opacity == 0) return 0;
        brush.paint.setAlpha((brush.opacity * alpha + 127) / 255);
        if (pose == null) {
            canvas.drawBitmap(mask, null, brush.area, brush.paint);
        } else {
            // The COUI spring applies scale and translation. Move the mask in keyboard coordinates
            // so the photo shader stays at its original position even during overlapping rebounds.
            if (!pose.invert(inverse)) return 0;
            pose.mapRect(moved, brush.area);
            int saved = canvas.save();
            try {
                canvas.concat(inverse);
                canvas.drawBitmap(mask, null, moved, brush.paint);
            } finally {
                canvas.restoreToCount(saved);
            }
        }
        return brush.opacity;
    }

    private final class Brush {
        final Rect key;
        final RectF plate;
        final float density;
        final LabelReadability mode;
        final boolean lightInk;
        final int opacity;
        final RectF area = new RectF();
        final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

        Brush(Rect face, RectF skin, float density, LabelReadability mode, boolean lightInk) {
            key = new Rect(face);
            plate = new RectF(skin);
            this.density = density;
            this.mode = mode;
            this.lightInk = lightInk;
            float cx = face.exactCenterX(), cy = face.exactCenterY();
            float sx = soft.getWidth() / skin.width(), sy = soft.getHeight() / skin.height();
            // Analyse the glyph at rest once. The rating stays with it through the entire spring.
            float dx = face.width() * .22f, dy = face.height() * .18f;
            opacity = mode.opacity(luma, soft.getWidth(),
                    Math.round((cx - dx - skin.left) * sx), Math.round((cy - dy - skin.top) * sy),
                    Math.round((cx + dx - skin.left) * sx), Math.round((cy + dy - skin.top) * sy), lightInk);
            if (opacity == 0) return;

            float edge = KeyOptics.skinLensHeight(density, Math.min(face.width(), face.height()));
            float rx = Math.min(face.width() * .39f, face.width() / 2f - edge);
            float ry = Math.min(face.height() * .34f, face.height() / 2f - edge);
            area.set(cx - rx, cy - ry, cx + rx, cy + ry);
            BitmapShader texture = new BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            if (Build.VERSION.SDK_INT >= 33) texture.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            placement.setScale(1f / sx, 1f / sy);
            placement.postTranslate(skin.left, skin.top);
            texture.setLocalMatrix(placement);
            paint.setShader(texture);
            int tintAlpha = mode == LabelReadability.STRONG ? 144 : 96;
            int tint = tintAlpha << 24 | (lightInk ? 0x111820 : 0xF9FCFF);
            paint.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_ATOP));
        }

        boolean matches(Rect face, RectF skin, float density, LabelReadability mode, boolean lightInk) {
            return this.density == density && this.mode == mode && this.lightInk == lightInk
                    && key.equals(face) && plate.equals(skin);
        }
    }
}
