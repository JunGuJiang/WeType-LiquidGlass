package local.wetype.couiglass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import io.github.libxposed.api.XposedInterface;

/** Draws moving keys above the keyboard and filters the content behind their faces. */
final class KeyboardLayers {
    private final KeyboardStyle style;
    private final RenderNode keyboard = new RenderNode("WeType keyboard content");
    private final CouiBackdropBlur blurred = new CouiBackdropBlur();
    private final LiquidKeyLens lens = new LiquidKeyLens();
    private final CandidateGridBackdrop candidateGrid = new CandidateGridBackdrop();
    private final ExpandedCandidates expandedCandidates;
    private final Map<Object, LiftedKey> lifted = new IdentityHashMap<>();
    private final List<LiftedKey> foreground = new ArrayList<>();
    private final Path blurMask = new Path();
    private final Path facePath = new Path();
    private final Path previewClip = new Path();
    private final ListEdgeFade previewFade = new ListEdgeFade(true);
    private final RectF faceBounds = new RectF();
    private final Rect visibleFace = new Rect();
    private final Matrix previewFit = new Matrix();
    private final Matrix edgeMapping = new Matrix();
    private final RectF edgeBounds = new RectF();
    private final float[] edgeShift = new float[2];
    private View root;
    private View dockedRoot;
    private FloatingKeyboard floating;
    private FloatingKeyboard resize;
    private SymbolPopup popup;
    private boolean recording;

    KeyboardLayers(KeyboardStyle style) {
        this.style = style;
        expandedCandidates = new ExpandedCandidates(style);
        keyboard.setClipToBounds(false);
    }

    void bind(View view) {
        root = view;
        if (view == null) clearFloating();
    }

    boolean hasFloatingRoot() { return floating != null; }

    boolean usingLiveGlass(Object host) {
        return floating != null && floating.usingLiveGlass(host);
    }

    // InputMethodService.setInputView/onWindowShown can run again with just the dock indicator.
    boolean keepFloatingRoot(View input) {
        if (floating == null || input == root) return false;
        dockedRoot = input;
        return true;
    }

    void attachFloating(FloatingKeyboard next) {
        if (next.body instanceof ImageView) {
            if (resize != null) resize.dispose();
            resize = next;
            return;
        }
        View dock = floating == null ? root : dockedRoot;
        clearFloating();
        // Keep the drag strip out of page snapshots, key recording and motion coordinates.
        style.bind(next.body);
        dockedRoot = dock;
        floating = next;
    }

    void detachFloating(FloatingKeyboard old) {
        if (old == resize) {
            resize.dispose();
            resize = null;
        } else if (old == floating) {
            View dock = dockedRoot;
            clearFloating();
            if (dock != null) style.bind(dock);
            else style.unbind();
        }
    }

    private void clearFloating() {
        if (floating != null) floating.dispose();
        if (resize != null) resize.dispose();
        floating = resize = null;
        dockedRoot = null;
    }

    FloatingKeyboard floatingFrame(View view) {
        if (floating != null && view == floating.frame) return floating;
        return resize != null && view == resize.frame ? resize : null;
    }

    void observeFloatingDrag(View view, MotionEvent event, boolean handled) {
        if (floating != null) floating.observeDrag(view, event, handled);
    }

    FloatingKeyboard floatingGrip(View view) {
        if (floating != null && view == floating.grip) return floating;
        return resize != null && view == resize.grip ? resize : null;
    }

    void syncCandidateGrid() {
        expandedCandidates.sync(root);
        candidateGrid.sync(style, root, expandedCandidates.getWordList(), expandedCandidates.getDeleteKey());
    }
    ExpandedCandidates expandedCandidates() { return expandedCandidates; }
    CandidateGridBackdrop candidateGrid() { return candidateGrid; }
    LiquidKeyLens lens() { return lens; }
    boolean isRecording() { return recording; }

    // Apply exactly the same window limits to sampling and to the lifted display list.
    void correctPhotoPose(View view, RectF face, Matrix pose, float radius) {
        edgeBounds.set(face);
        pose.mapRect(edgeBounds);
        localToRoot(view, root, edgeMapping).mapRect(edgeBounds);
        windowShift(edgeBounds, radius, false);
        if (edgeShift[0] == 0f && edgeShift[1] == 0f) return;
        localToRoot(root, view, edgeMapping).mapVectors(edgeShift);
        pose.postTranslate(edgeShift[0], edgeShift[1]);
    }

    void openPopup(View view, View body, Rect sourceKey) {
        if (root == null || !root.isHardwareAccelerated() || !(view.getParent() instanceof ViewGroup)) return;
        if (popup != null) popup.dispose();
        popup = new SymbolPopup(root, view, body, sourceKey);
        if (view.getVisibility() == View.VISIBLE) popup.open();
    }

    void closePopup(View view) {
        SymbolPopup active = popup;
        if (active == null || active.getView() != view) return;
        active.close(() -> {
            if (popup == active) popup = null;
            active.dispose();
        });
    }

    void popupVisibilityChanging(View view, int visibility) {
        if (popup == null || popup.getView() != view || popup.getClosing() || view.getVisibility() == visibility) return;
        if (visibility == View.VISIBLE) popup.open();
        else if (view.getVisibility() == View.VISIBLE) closePopup(view);
    }

    private SymbolPopup popupFor(View view) {
        if (popup != null && popup.getView() == view) return popup;
        SymbolPopup stroke = expandedCandidates.strokePopup();
        return stroke != null && stroke.getView() == view ? stroke : null;
    }

    boolean ownsPopup(View view) { return popupFor(view) != null; }

    void invalidatePopup(View view) {
        SymbolPopup active = popupFor(view);
        if (active != null) active.invalidate();
    }

    void observePopupTouch(View view, View source, MotionEvent event, int index) {
        SymbolPopup active = popupFor(view);
        if (active != null) active.observeTouch(source, event, index);
    }

    Object drawPopup(XposedInterface.Chain chain) throws Throwable {
        SymbolPopup active = popupFor((View) chain.getThisObject());
        return active == null ? chain.proceed() : active.drawHost(chain);
    }

    void clear() {
        if (popup != null) popup.dispose();
        popup = null;
        lifted.clear();
        foreground.clear();
        blurred.clear();
        lens.clear();
        candidateGrid.clear();
        expandedCandidates.clear();
        keyboard.discardDisplayList();
        if (root != null) root.invalidate();
    }

    Object draw(XposedInterface.Chain chain, View root, Canvas canvas) throws Throwable {
        foreground.clear();
        SymbolPopup visiblePopup = popup != null && (popup.getClosing() || popup.getView().isShown()) ? popup : null;
        SymbolPopup strokePopup = expandedCandidates.strokePopup();
        if (!canvas.isHardwareAccelerated() || root.getWidth() <= 0 || root.getHeight() <= 0
                || (!style.motion().hasOverflow() && visiblePopup == null && strokePopup == null)) {
            lifted.clear();
            return canvas == chain.getArg(0) ? chain.proceed() : chain.proceed(new Object[]{canvas});
        }
        int width = root.getWidth();
        int height = root.getHeight();
        keyboard.setPosition(0, 0, width, height);
        RecordingCanvas input = keyboard.beginRecording();
        recording = true;
        try {
            chain.proceed(new Object[]{input});
        } finally {
            recording = false;
            keyboard.endRecording();
        }

        // Exclude the raised face from the source. The IME window's regional blur is drawn
        // below both passes, so only same-window content is filtered here.
        blurMask.rewind();
        float blurStrength = 0f;
        int heldKeys = 0;
        Object heldKey = null;
        boolean hasViewControl = false;
        var keys = lifted.entrySet().iterator();
        while (keys.hasNext()) {
            var entry = keys.next();
            Object id = entry.getKey();
            IconButtonMotion.Press press = style.motion().sample(id);
            if (press == null || !press.overflows() || !style.visible(entry.getValue().view)) {
                keys.remove();
                continue;
            }
            if (press.getPointerId() >= 0) {
                heldKeys++;
                heldKey = id;
            }
            hasViewControl |= id instanceof View view && !ButtonBackground.usesGlass(view);
        }

        Object lensTarget = null;
        GlassEffect effect = style.glassEffect();
        // A known photo is sampled directly by every moving key, with no offscreen filter.
        if (effect != GlassEffect.CLEAR && !style.hasSkinTexture()
                && !hasViewControl && visiblePopup == null && strokePopup == null
                && KeyOptics.hasSingleLensTarget(heldKeys, lifted.size())) {
            lensTarget = heldKeys == 1 ? heldKey : lifted.keySet().iterator().next();
        }
        int lensLevel = 0;
        LiftedKey lensKey = null;
        for (var entry : lifted.entrySet()) {
            Object id = entry.getKey();
            LiftedKey key = entry.getValue();
            IconButtonMotion.Press press = style.motion().sample(id);
            // Self-drawn keys have model identities. Toolbar controls and cards use Views.
            if (lensTarget != null && id == lensTarget) {
                lensKey = key;
                lensLevel = effect.dragLevel(KeyOptics.level(true, press.getAnimate(),
                        press.backdropStrength(), press.getStrength()));
                placeKey(root, key, lensLevel > 0);
                continue;
            }
            if (id instanceof View view && !ButtonBackground.usesGlass(view)) {
                float strength = candidateGrid.owns(key.view) ? 0f : press.backdropStrength();
                placeKey(root, key, strength > 0f);
                blurStrength = Math.max(blurStrength, strength);
            } else {
                placeKey(root, key, false);
            }
            foreground.add(key);
        }
        if (lensKey != null) foreground.add(lensKey);
        if (visiblePopup != null) {
            visiblePopup.addBackdrop(blurMask);
            blurStrength = Math.max(blurStrength, visiblePopup.getOpacity());
        }
        if (strokePopup != null) {
            strokePopup.addBackdrop(blurMask);
            blurStrength = Math.max(blurStrength, strokePopup.getOpacity());
        }

        boolean filtered = lensKey != null && lensLevel > 0
                ? lens.draw(canvas, root, keyboard, blurMask, lensKey.radius, lensLevel)
                : blurStrength > 0f && !blurMask.isEmpty() && blurred.draw(canvas, keyboard, blurMask, width, height,
                        7f * root.getResources().getDisplayMetrics().density, blurStrength, Color.TRANSPARENT);
        if (!filtered) canvas.drawRenderNode(keyboard);
        for (LiftedKey key : foreground) {
            int saved = canvas.save();
            canvas.concat(key.mapping);
            canvas.drawRenderNode(key.content);
            canvas.restoreToCount(saved);
        }
        // The native stroke labels were excluded from the recording by drawPopup(Chain).
        if (strokePopup != null) strokePopup.drawPopup(canvas);
        return null;
    }

    boolean lift(View view, Object id, RectF face, float radius, IconButtonMotion.Press press,
                 XposedInterface.Chain chain) throws Throwable {
        return lift(view, id, face, radius, press, chain, false);
    }

    boolean lift(View view, Object id, RectF face, float radius, IconButtonMotion.Press press,
                 XposedInterface.Chain chain, boolean clipboard) throws Throwable {
        if (!recording || !press.overflows() || face.isEmpty()
                || (clipboard && (!view.getLocalVisibleRect(visibleFace)
                    || !visibleFace.contains(0, 0, view.getWidth(), view.getHeight())))
                || view.getWidth() <= 0 || view.getHeight() <= 0) {
            // Android can refresh a child's display list separately from its parent's recording.
            // If this draw stays in place, don't replay an older lifted recording over it.
            if (((Canvas) chain.getArg(0)).isHardwareAccelerated()) lifted.remove(id);
            return false;
        }
        LiftedKey key = lifted.computeIfAbsent(id, ignored -> new LiftedKey(view));
        key.clipboard = clipboard;
        key.face.set(face);
        key.radius = radius;
        boolean clipped = style.clipLiftedPreview(view, key.clip, previewFade);
        float centerX = face.centerX();
        float centerY = face.centerY();
        key.content.setPosition(0, 0, view.getWidth(), view.getHeight());
        RecordingCanvas canvas = key.content.beginRecording();
        int saved = canvas.getSaveCount();
        try {
            if (press != null) press.transform(canvas, centerX, centerY);
            if (clipped) previewFade.save(canvas, view.getHeight());
            Object[] arguments = chain.getArgs().toArray();
            arguments[0] = canvas;
            chain.proceed(arguments);
            if (clipped) previewFade.draw(canvas, view.getHeight());
        } finally {
            canvas.restoreToCount(saved);
            key.content.endRecording();
        }
        if (press == null) key.transform.reset();
        else press.transform(key.transform, centerX, centerY);
        return true;
    }

    private void placeKey(View root, LiftedKey key, boolean blur) {
        RectF face = key.face;
        localToRoot(key.view, root, key.mapping);
        facePath.set(style.material().outline(face.width(), face.height(), key.radius));
        facePath.offset(face.left, face.top);
        if (!key.clip.isEmpty()) {
            previewClip.reset();
            previewClip.addRect(key.clip.left, key.clip.top, key.clip.right, key.clip.bottom, Path.Direction.CW);
            facePath.op(previewClip, Path.Op.INTERSECT);
        }
        facePath.transform(key.transform);
        facePath.transform(key.mapping);
        facePath.computeBounds(faceBounds, true);
        if (style.fitLiftedPreview(key.view, root, faceBounds, previewFit)) {
            key.mapping.postConcat(previewFit);
            facePath.transform(previewFit);
        } else {
            windowShift(faceBounds, key.radius, key.clipboard);
            float horizontal = edgeShift[0], vertical = edgeShift[1];
            if (horizontal != 0f || vertical != 0f) {
                key.mapping.postTranslate(horizontal, vertical);
                facePath.offset(horizontal, vertical);
            }
        }
        if (blur) blurMask.addPath(facePath);
    }

    private void windowShift(RectF bounds, float radius, boolean clipboard) {
        float dy = floating != null || clipboard ? edgeCorrection(bounds.top, bounds.bottom, root.getHeight(), 0) : 0f;
        int inset = floating == null ? 0
                : floating.keyInset(bounds.top + dy, bounds.bottom + dy, radius, bounds.width());
        edgeShift[0] = edgeCorrection(bounds.left, bounds.right, root.getWidth(), inset);
        edgeShift[1] = dy;
    }

    void correctCandidateTransform(Matrix transform, RectF bounds, float radius) {
        windowShift(bounds, radius, false);
        transform.postTranslate(edgeShift[0], edgeShift[1]);
    }

    static float edgeCorrection(float start, float end, int extent, int inset) {
        return Math.max(0f, inset - start) - Math.max(0f, end + inset - extent);
    }

    static Matrix localToRoot(View view, View root, Matrix into) {
        into.reset();
        view.transformMatrixToGlobal(into);
        root.transformMatrixToLocal(into);
        return into;
    }

    private static final class LiftedKey {
        final View view;
        final RenderNode content = new RenderNode("WeType moving key");
        final RectF face = new RectF();
        final Rect clip = new Rect();
        float radius;
        boolean clipboard;
        final Matrix transform = new Matrix();
        final Matrix mapping = new Matrix();

        LiftedKey(View view) {
            this.view = view;
            content.setClipToBounds(false);
        }
    }
}
