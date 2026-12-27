/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;

import java.util.WeakHashMap;

/** Refracts the IME's own skin or the content already recorded under a raised key. */
final class LiquidKeyLens {
    private final RectF bounds = new RectF();
    private Filter filter;
    private SkinFilter skinFilter;
    private MovingSkin movingSkin;
    private boolean failed;
    private boolean skinFailed;
    private long nextPowerCheck;
    private boolean allowed;

    void clear() {
        if (filter != null) filter.clear();
        clearSkin();
        nextPowerCheck = 0;
    }

    void clearSkin() {
        if (skinFilter != null) skinFilter.clear();
        movingSkin = null;
    }

    static Bitmap skinBitmap(Drawable drawable) {
        if (!(drawable instanceof BitmapDrawable skin) || skin.getGravity() != Gravity.FILL
                || skin.getAlpha() != 255 || skin.getColorFilter() != null
                || skin.getTileModeX() != null || skin.getTileModeY() != null
                || skin.isAutoMirrored() && skin.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) return null;
        Bitmap bitmap = skin.getBitmap();
        // Replacing this small portion of the plate is exact only for an opaque source.
        return bitmap == null || bitmap.isRecycled() || bitmap.hasAlpha() ? null : bitmap;
    }

    boolean drawSkin(Canvas canvas, View view, Bitmap bitmap, RectF skin, RectF face,
                     Path shape, float radius, float density, int opacity, GlassEffect effect) {
        return drawSkin(canvas, view, bitmap, skin, face, shape, radius, density, opacity, effect, false);
    }

    boolean drawViewSkin(Canvas canvas, View view, Bitmap bitmap, RectF skin, RectF face,
                         Path shape, float radius, float density, int opacity, GlassEffect effect) {
        return drawSkin(canvas, view, bitmap, skin, face, shape, radius, density, opacity, effect, true);
    }

    private boolean drawSkin(Canvas canvas, View view, Bitmap bitmap, RectF skin, RectF face,
                             Path shape, float radius, float density, int opacity, GlassEffect effect,
                             boolean followsView) {
        if (bitmap == null || opacity == 0 || face.isEmpty() || effect == GlassEffect.CLEAR
                || skinFailed || Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated()) return false;
        boolean contained = skin.contains(face);
        if (!contained && (!followsView || !RectF.intersects(skin, face))) return false;
        try {
            float depth = KeyOptics.skinLensHeight(density, Math.min(face.width(), face.height())) * effect.photoDepth;
            if (depth < 1f || !powerAllows(view)) return false;
            if (skinFilter == null) skinFilter = new SkinFilter();
            skinFilter.draw(canvas, bitmap, skin, face, shape, radius, depth, effect.photoStrength, opacity,
                    followsView ? view : null, !contained);
            return true;
        } catch (RuntimeException | LinkageError error) {
            skinFailed = true;
            clearSkin();
            Log.w("WeTypeCOUI", "Skin refraction unavailable, keeping direct highlights", error);
            return false;
        }
    }

    void drawMovingSkin(Canvas canvas, View view, Bitmap bitmap, RectF skin, RectF face, Path shape,
                        Matrix pose, float radius, float density, int opacity, GlassEffect effect, boolean animate) {
        float shortSide = Math.min(face.width(), face.height());
        float depth = KeyOptics.skinLensHeight(density, shortSide) * effect.photoDepth;
        boolean refract = animate && effect != GlassEffect.CLEAR && !skinFailed && Build.VERSION.SDK_INT >= 33
                && canvas.isHardwareAccelerated() && depth >= 1f && powerAllows(view)
                && KeyOptics.fits((int) Math.ceil(face.width()), (int) Math.ceil(face.height()));
        if (movingSkin == null) movingSkin = new MovingSkin();
        try {
            movingSkin.draw(canvas, bitmap, skin, face, shape, pose, radius, depth, effect.photoStrength, opacity, refract);
        } catch (RuntimeException | LinkageError error) {
            if (!refract) throw error;
            skinFailed = true;
            Log.w("WeTypeCOUI", "Using the direct photo after moving refraction failed", error);
            movingSkin.draw(canvas, bitmap, skin, face, shape, pose, radius, depth, 0f, opacity, false);
        }
    }

    private boolean powerAllows(View view) {
        // Check only while a key can use refraction. No listener or polling task.
        long now = SystemClock.uptimeMillis();
        if (now >= nextPowerCheck) {
            PowerManager power = view.getContext().getSystemService(PowerManager.class);
            allowed = power != null && !power.isPowerSaveMode()
                    && power.getCurrentThermalStatus() < PowerManager.THERMAL_STATUS_MODERATE;
            nextPowerCheck = now + 1000L;
        }
        return allowed;
    }

    boolean draw(Canvas canvas, View root, RenderNode source, Path mask, float radius, int level) {
        if (level <= 0 || failed || Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated()
                || mask.isEmpty()) return false;
        mask.computeBounds(bounds, true);
        float density = root.getResources().getDisplayMetrics().density;
        int pad = KeyOptics.padding(density, Math.min(bounds.width(), bounds.height()));
        int width = Math.round(bounds.width()) + 2 * pad;
        int height = Math.round(bounds.height()) + 2 * pad;
        if (!KeyOptics.fits(width, height)) return false;
        try {
            if (!powerAllows(root)) return false;
            if (filter == null) filter = new Filter();
            filter.prepare(source, Math.round(bounds.centerX() - width * .5f),
                    Math.round(bounds.centerY() - height * .5f), width, height, pad, radius, density, level);
        } catch (RuntimeException | LinkageError error) {
            // Leave the destination untouched on failure. Do not retry compilation on every frame.
            failed = true;
            Log.w("WeTypeCOUI", "Key refraction unavailable, keeping direct highlights", error);
            return false;
        }
        filter.composite(canvas, source, mask);
        return true;
    }

    @TargetApi(33)
    private static final class SkinFilter {
        private final LruCache<Placement, Brush> brushes = new LruCache<>(64);
        private final WeakHashMap<View, Brush> viewBrushes = new WeakHashMap<>();
        private Bitmap source;

        void draw(Canvas canvas, Bitmap bitmap, RectF skin, RectF face, Path shape,
                  float radius, float depth, float strength, int opacity, View owner, boolean clipped) {
            float faceWidth = face.width(), faceHeight = face.height();
            float x = skin.left - face.left;
            float y = skin.top - face.top;
            float width = skin.width();
            float height = skin.height();
            Brush brush;
            if (owner == null) {
                if (source != bitmap) {
                    brushes.evictAll();
                    source = bitmap;
                }
                Placement placement = new Placement(faceWidth, faceHeight, radius, depth, strength,
                        x, y, width, height);
                brush = brushes.get(placement);
                if (brush == null) {
                    brush = new Brush(faceWidth, faceHeight, radius, depth, strength, shape);
                    brush.bind(bitmap, x, y, width, height);
                    brushes.put(placement, brush);
                }
            } else {
                // A RecyclerView moves the same card each frame. Keep its edge and program, update
                // the texture coordinates, and leave ordinary keys on their stable placement cache.
                brush = viewBrushes.get(owner);
                if (brush == null || !brush.matches(faceWidth, faceHeight, radius, depth, strength)) {
                    brush = new Brush(faceWidth, faceHeight, radius, depth, strength, shape);
                    viewBrushes.put(owner, brush);
                }
                brush.bind(bitmap, x, y, width, height);
            }
            int saved = canvas.save();
            try {
                if (clipped) canvas.clipRect(skin);
                canvas.translate(face.left, face.top);
                brush.draw(canvas, opacity);
            } finally {
                canvas.restoreToCount(saved);
            }
        }

        void clear() {
            brushes.evictAll();
            viewBrushes.clear();
            source = null;
        }

        private record Placement(float faceWidth, float faceHeight, float radius, float depth, float strength,
                                 float x, float y, float skinWidth, float skinHeight) {}

        private static final class Brush {
            private final Path edge;
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RuntimeShader shader = GlassShaders.refraction();
            private final Matrix placement = new Matrix();
            private final float faceWidth, faceHeight, radius, depth, strength;
            private Bitmap source;
            private BitmapShader content;
            private float x, y, width, height;

            Brush(float width, float height, float radius, float depth, float strength, Path shape) {
                faceWidth = width;
                faceHeight = height;
                this.radius = radius;
                this.depth = depth;
                this.strength = strength;
                GlassShaders.setLens(shader, width, height, radius, 0f, depth, strength);
                // The plate is already visible through the centre. Shade only the narrow lens region.
                float inset = depth + .5f;
                float innerRadius = Math.max(0f, radius - inset);
                edge = new Path(shape);
                edge.setFillType(Path.FillType.EVEN_ODD);
                edge.addRoundRect(inset, inset, width - inset, height - inset, innerRadius, innerRadius, Path.Direction.CW);
            }

            boolean matches(float width, float height, float radius, float depth, float strength) {
                return faceWidth == width && faceHeight == height && this.radius == radius
                        && this.depth == depth && this.strength == strength;
            }

            void bind(Bitmap bitmap, float x, float y, float width, float height) {
                if (source == bitmap && this.x == x && this.y == y && this.width == width && this.height == height) return;
                if (source != bitmap) {
                    source = bitmap;
                    content = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    content.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                }
                this.x = x;
                this.y = y;
                this.width = width;
                this.height = height;
                placement.setScale(width / bitmap.getWidth(), height / bitmap.getHeight());
                placement.postTranslate(x, y);
                content.setLocalMatrix(placement);
                shader.setInputShader("content", content);
                paint.setShader(shader);
            }

            void draw(Canvas canvas, int opacity) {
                paint.setAlpha(opacity);
                canvas.drawPath(edge, paint);
            }
        }
    }

    /** Keeps the image anchored through the shared COUI spring, including a second key's press. */
    private static final class MovingSkin {
        private final Matrix inverse = new Matrix();
        private final Matrix intoKey = new Matrix();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private Bitmap source;
        private BitmapShader content;
        private RuntimeShader shader;
        private float width, height, radius, depth, strength;

        void draw(Canvas canvas, Bitmap bitmap, RectF skin, RectF face, Path shape, Matrix pose,
                  float radius, float depth, float strength, int opacity, boolean refract) {
            if (!pose.invert(inverse)) return;
            if (source != bitmap) {
                content = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                if (Build.VERSION.SDK_INT >= 33) content.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
                source = bitmap;
            }
            intoKey.setScale(skin.width() / bitmap.getWidth(), skin.height() / bitmap.getHeight());
            intoKey.postTranslate(skin.left, skin.top);
            intoKey.postConcat(inverse);
            intoKey.postTranslate(-face.left, -face.top);
            content.setLocalMatrix(intoKey);
            if (refract) {
                bindLens(face.width(), face.height(), radius, depth, strength);
                paint.setShader(shader);
            } else {
                paint.setShader(content);
            }
            paint.setAlpha(opacity);
            int saved = canvas.save();
            try {
                canvas.translate(face.left, face.top);
                canvas.drawPath(shape, paint);
            } finally {
                canvas.restoreToCount(saved);
            }
        }

        @TargetApi(33)
        private void bindLens(float width, float height, float radius, float depth, float strength) {
            if (shader == null) shader = GlassShaders.refraction();
            if (this.width != width || this.height != height || this.radius != radius
                    || this.depth != depth || this.strength != strength) {
                GlassShaders.setLens(shader, width, height, radius, 0f, depth, strength);
                this.width = width;
                this.height = height;
                this.radius = radius;
                this.depth = depth;
                this.strength = strength;
            }
            shader.setInputShader("content", content);
        }
    }

    @TargetApi(33)
    private static final class Filter {
        private final RenderNode sample = new RenderNode("WeType key lens");
        private final RuntimeShader shader = GlassShaders.refraction();
        private RenderEffect blur;
        private float lastDensity;
        private int left, top, lastPad, lastLevel;
        private float lastRadius;
        private RenderNode input;

        void prepare(RenderNode source, int x, int y, int width, int height, int pad,
                     float radius, float density, int level) {
            boolean resized = sample.setPosition(0, 0, width, height);
            if (resized || lastLevel != level || lastRadius != radius || lastPad != pad || lastDensity != density) {
                int w = width - 2 * pad, h = height - 2 * pad;
                if (blur == null || lastDensity != density || lastPad != pad) {
                    float sigma = Math.min(1.25f * density, (pad - 1f) / 3f);
                    blur = RenderEffect.createBlurEffect(sigma, sigma, Shader.TileMode.CLAMP);
                }
                GlassShaders.setLens(shader, w, h, radius, pad,
                        KeyOptics.lensHeight(density, Math.min(w, h)), level / (float) KeyOptics.STEPS);
                // LiquidButton applies blur before lens. Only this key gets an offscreen surface.
                RenderEffect lens = RenderEffect.createRuntimeShaderEffect(shader, "content");
                sample.setRenderEffect(RenderEffect.createChainEffect(lens, blur));
                lastDensity = density;
                lastLevel = level;
                lastRadius = radius;
                lastPad = pad;
            }
            if (resized || !sample.hasDisplayList() || input != source || x != left || y != top) {
                RecordingCanvas local = sample.beginRecording();
                try {
                    local.translate(-x, -y);
                    local.drawRenderNode(source);
                } finally {
                    sample.endRecording();
                }
                left = x;
                top = y;
                input = source;
            }
        }

        void composite(Canvas canvas, RenderNode source, Path mask) {
            int saved = canvas.save();
            try {
                canvas.clipOutPath(mask);
                canvas.drawRenderNode(source);
            } finally {
                canvas.restoreToCount(saved);
            }
            saved = canvas.save();
            try {
                canvas.clipPath(mask);
                canvas.translate(left, top);
                canvas.drawRenderNode(sample);
            } finally {
                canvas.restoreToCount(saved);
            }
        }

        void clear() {
            sample.discardDisplayList();
            input = null;
        }
    }
}
