/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorSpace;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.util.Size;

import java.io.File;
import java.io.IOException;

/** Composes one bounded, opaque keyboard texture for both paint and refraction. */
final class PhotoBackdrop {
    private static final int MAX_IMAGE_SIDE = 1440;
    private static final int MAX_TEXTURE_PIXELS = 1_200_000;

    private PhotoBackdrop() {}

    static Bitmap decodeSelection(ContentResolver resolver, Uri uri) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
            Size size = info.getSize();
            if ((long) size.getWidth() * size.getHeight() > 128_000_000L) {
                throw new IllegalArgumentException("Image is too large");
            }
            decodeAtMost(decoder, size, MAX_IMAGE_SIDE);
        });
    }

    static Bitmap render(File picture, int width, int height, float density, boolean crop, boolean dark)
            throws IOException {
        Size size = textureSize(width, height);
        Bitmap image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(picture),
                (decoder, info, source) -> decodeAtMost(decoder, info.getSize(),
                        Math.max(size.getWidth(), size.getHeight())));
        try {
            return compose(image, size.getWidth(), size.getHeight(), density * size.getWidth() / width, crop, dark);
        } finally {
            image.recycle();
        }
    }

    static Size textureSize(int width, int height) {
        double aspectScale = MAX_IMAGE_SIDE / (double) Math.max(width, height);
        double areaScale = Math.sqrt(MAX_TEXTURE_PIXELS / ((double) width * height));
        double scale = Math.min(1d, Math.min(aspectScale, areaScale));
        return new Size(Math.max(1, (int) (width * scale)), Math.max(1, (int) (height * scale)));
    }

    private static void decodeAtMost(ImageDecoder decoder, Size size, int maxSide) {
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
        float scale = Math.min(1f, maxSide / (float) Math.max(size.getWidth(), size.getHeight()));
        decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * scale)),
                Math.max(1, Math.round(size.getHeight() * scale)));
    }

    private static Bitmap compose(Bitmap image, int width, int height, float density, boolean crop, boolean dark) {
        Bitmap texture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(texture);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawColor(0xFF18212B);

        float scaleX = width / (float) image.getWidth();
        float scaleY = height / (float) image.getHeight();
        RectF cover = centered(image, width, height, Math.max(scaleX, scaleY));
        RectF fit = centered(image, width, height, Math.min(scaleX, scaleY));
        if (crop || (fit.left < 1f && fit.top < 1f)) {
            canvas.drawBitmap(image, null, cover, paint);
        } else {
            // Extend the same picture softly at the sides while keeping the whole original visible.
            float scale = 28f / Math.max(image.getWidth(), image.getHeight());
            Bitmap edge = Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
                    Math.max(1, Math.round(image.getHeight() * scale)), true);
            canvas.drawBitmap(edge, null, cover, paint);
            if (edge != image) edge.recycle();
            canvas.drawColor(0x380F1620);
            int layer = canvas.saveLayer(fit, null);
            canvas.drawBitmap(image, null, fit, paint);
            boolean horizontal = fit.left > 1f;
            float span = horizontal ? fit.width() : fit.height();
            float fade = Math.min(12f * density / span, .12f);
            paint.setShader(new LinearGradient(fit.left, fit.top, horizontal ? fit.right : fit.left,
                    horizontal ? fit.top : fit.bottom, new int[]{0, Color.WHITE, Color.WHITE, 0},
                    new float[]{0f, fade, 1f - fade, 1f}, Shader.TileMode.CLAMP));
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            canvas.drawRect(fit, paint);
            canvas.restoreToCount(layer);
        }
        // Keep host legends consistent with the selected light or dark theme.
        canvas.drawColor(CouiPalette.photoTint(dark));
        texture.setHasAlpha(false);
        return texture;
    }

    private static RectF centered(Bitmap image, int width, int height, float scale) {
        float drawnWidth = image.getWidth() * scale, drawnHeight = image.getHeight() * scale;
        return new RectF((width - drawnWidth) / 2f, (height - drawnHeight) / 2f,
                (width + drawnWidth) / 2f, (height + drawnHeight) / 2f);
    }
}
