package local.wetype.couiglass;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import io.github.libxposed.api.XposedInterface;

final class AlphaKeyLabels {
    private static final String HOST = "com.tencent.wetype.plugin.hld.";
    private static final String KEYS = HOST + "keyboard.selfdraw.";
    private static final int LOWERCASE = 1;
    private static final int SHIFT_ONCE = 2;
    private static final int HELD_SHIFT = 4;
    private static final float LABEL_HALO_DP = 1.15f;

    private final WeTypeModule module;
    private final Method owner;
    private final Method keyData;
    private final Method keyId;
    private final Method bounds;
    private Method labelVisible;
    private final Set<Object> manuallyShifted = Collections.newSetFromMap(new WeakHashMap<>());
    private final ThreadLocal<Object> shiftSource = new ThreadLocal<>();
    private final ThreadLocal<Label> drawing = new ThreadLocal<>();
    private boolean photoHaloFailed;

    AlphaKeyLabels(WeTypeModule module, Method owner, Method keyData, Method keyId, Method bounds) {
        this.module = module;
        this.owner = owner;
        this.keyData = keyData;
        this.keyId = keyId;
        this.bounds = bounds;
    }

    void install(ClassLoader loader, Method keyLookup) throws ReflectiveOperationException {
        Class<?> keyboard = owner.getReturnType();
        Class<?> button = keyData.getDeclaringClass();
        Method upperMode = DrawHooks.method(keyboard, "getUpperMode", int.class);
        Method setUpperMode = DrawHooks.method(keyboard, "n0", void.class, int.class);
        String shiftName = HostMembers.keyAlias(keyLookup, "onShiftClick", "X2", "V2");
        Method shift = DrawHooks.method(Class.forName(KEYS + "b", false, loader), shiftName, void.class, boolean.class);
        Method autoShift = DrawHooks.method(Class.forName(HOST + "utils.Q$a", false, loader),
                "invokeSuspend", Object.class, Object.class);
        Method mainText = DrawHooks.method(button, "R", String.class);
        Method floatDraw = DrawHooks.method(Class.forName(KEYS + "drawmethod.e", false, loader),
                "b", void.class, Canvas.class, button);
        Method normalDraw = DrawHooks.method(Class.forName(KEYS + "drawmethod.i", false, loader),
                "b", void.class, Canvas.class, button);
        LabelPaint floatPaint = labelPaint(floatDraw, button);
        LabelPaint normalPaint = labelPaint(normalDraw, button);
        try {
            labelVisible = DrawHooks.method(button, "l0", boolean.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            module.warn("Keeping the letter halo without local softening", error);
        }

        // Keep the mode setter and text getter calls visible to LSPosed.
        for (Method caller : new Method[]{shift, autoShift, floatDraw, normalDraw}) module.deoptimize(caller);
        module.intercept(shift, chain -> scoped(shiftSource, chain.getThisObject(), chain));
        module.intercept(setUpperMode, this::rememberShift);
        module.intercept(mainText, this::mainText);
        module.intercept(floatDraw, chain -> drawLabel(upperMode, floatPaint, chain));
        module.intercept(normalDraw, chain -> drawLabel(upperMode, normalPaint, chain));
    }

    private LabelPaint labelPaint(Method drawer, Class<?> button) {
        try {
            return new LabelPaint(DrawHooks.field(drawer.getDeclaringClass(), "i", Paint.class),
                    DrawHooks.method(button, "q", int.class));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            module.warn("Keeping original photo key labels", error);
            return null;
        }
    }

    private Object rememberShift(XposedInterface.Chain chain) throws Throwable {
        Object keyboard = chain.getThisObject();
        if (keyPrefix(keyboard.getClass().getName()) == null) return chain.proceed();
        int requestedMode = (int) chain.getArg(0);
        if (requestedMode == SHIFT_ONCE && shiftSource.get() == keyboard) manuallyShifted.add(keyboard);
        else if (requestedMode != SHIFT_ONCE && requestedMode != HELD_SHIFT) manuallyShifted.remove(keyboard);
        // Automatic first-letter capitalization and a Shift tap request the same host mode.
        int mode = requestedMode == SHIFT_ONCE && !manuallyShifted.contains(keyboard) ? LOWERCASE : requestedMode;
        return mode == requestedMode ? chain.proceed() : chain.proceed(new Object[]{mode});
    }

    private Object drawLabel(Method upperMode, LabelPaint colors, XposedInterface.Chain chain) throws Throwable {
        KeyboardStyle style = module.style();
        if (style == null) return chain.proceed();
        View keyboard = (View) owner.invoke(chain.getThisObject());
        String prefix = keyPrefix(keyboard.getClass().getName());
        if (prefix == null || !style.draws(keyboard)) return chain.proceed();
        Object key = chain.getArg(1);
        char letter = keyLetter(prefix, (String) keyId.invoke(keyData.invoke(key)));
        if (letter == 0) return chain.proceed();
        int mode = (int) upperMode.invoke(keyboard);
        Paint outlined = colors == null || photoHaloFailed || !style.hasPhotoBackdrop() ? null
                : applyPhotoHalo(colors, chain, style, keyboard, key, letter);
        try {
            return scoped(drawing, new Label(key, letter, mode, mode == SHIFT_ONCE && manuallyShifted.contains(keyboard)),
                    chain);
        } finally {
            if (outlined != null) outlined.clearShadowLayer();
        }
    }

    private Paint applyPhotoHalo(LabelPaint colors, XposedInterface.Chain chain, KeyboardStyle style,
                                 View keyboard, Object key, char letter) {
        try {
            Paint paint = (Paint) colors.field().get(chain.getThisObject());
            if (paint == null) return null;
            // The native drawer sets the main glyph colour from this getter right before drawing.
            int ink = (int) colors.color().invoke(key);
            if ((ink >>> 24) == 0) return null;
            float density = keyboard.getResources().getDisplayMetrics().density;
            int strength = 0;
            if (labelVisible != null && style.hasLabelBacking()) {
                try {
                    if (!(boolean) labelVisible.invoke(key)) return null;
                    Rect rect = (Rect) bounds.invoke(key);
                    if (rect != null) strength = style.drawLabelBacking((Canvas) chain.getArg(0), keyboard,
                            key, letter, rect, density, lightInk(ink), ink >>> 24);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    labelVisible = null;
                    module.warn("Falling back to the letter halo", error);
                }
            }
            if (paint.getShadowLayerRadius() > 0f) return null;
            int halo = contrastHalo(ink);
            if (strength > 0) halo = (ink & 0xFF000000) | (halo & 0xFFFFFF);
            float radius = LABEL_HALO_DP + .45f * strength / LabelReadability.STRONG_OPACITY;
            paint.setShadowLayer(radius * density, 0f, 0f, halo);
            return paint;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            photoHaloFailed = true;
            module.warn("Keeping original photo key labels", error);
            return null;
        }
    }

    private static boolean lightInk(int ink) {
        int brightness = 299 * (ink >>> 16 & 255) + 587 * (ink >>> 8 & 255) + 114 * (ink & 255);
        return brightness >= 132_000;
    }

    static int contrastHalo(int ink) {
        int outline = lightInk(ink) ? 0x111820 : 0xF9FCFF;
        int alpha = ((ink >>> 24) * 242 + 127) / 255;
        return alpha << 24 | outline;
    }

    private Object mainText(XposedInterface.Chain chain) throws Throwable {
        Object text = chain.proceed();
        Label label = drawing.get();
        if (label == null || label.key() != chain.getThisObject()) return text;
        return display((String) text, label.letter(), label.mode(), label.manual(), module.letterCase());
    }

    private static <T> Object scoped(ThreadLocal<T> scope, T value, XposedInterface.Chain chain) throws Throwable {
        T previous = scope.get();
        scope.set(value);
        try {
            return chain.proceed();
        } finally {
            if (previous == null) scope.remove();
            else scope.set(previous);
        }
    }

    static String keyPrefix(String keyboardClass) {
        return switch (keyboardClass) {
            case KEYS + "S2ChineseQwertyKeyboard", KEYS + "S9DoublePinQwertyKeyboard",
                    KEYS + "S17WuBiQwertyKeyboard" -> "S2_key_";
            case KEYS + "S3EnglishQwertyKeyboard" -> "S3_key_";
            default -> null;
        };
    }

    static char keyLetter(String prefix, String id) {
        if (prefix == null || id == null || id.length() != prefix.length() + 1 || !id.startsWith(prefix)) return 0;
        char letter = id.charAt(prefix.length());
        return letter >= 'a' && letter <= 'z' ? letter : 0;
    }

    static String display(String text, char letter, int mode, boolean manual) {
        return display(text, letter, mode, manual, KeyboardSettings.FOLLOW_SHIFT);
    }

    static String display(String text, char letter, int mode, boolean manual, int preference) {
        if (letter == 0 || text == null || text.length() != 1) return text;
        char original = text.charAt(0);
        char upper = Character.toUpperCase(letter);
        if (original != letter && original != upper) return text;
        if (preference == KeyboardSettings.UPPER) return original == upper ? text : String.valueOf(upper);
        if (preference == KeyboardSettings.LOWER) return original == letter ? text : String.valueOf(letter);
        char glyph = switch (mode) {
            case 1, 5 -> letter; // Lowercase and the pinyin apostrophe key state.
            case SHIFT_ONCE -> manual ? upper : letter;
            case 3, 4 -> upper; // Caps Lock and held Shift.
            default -> original;
        };
        return glyph == original ? text : String.valueOf(glyph);
    }

    private record Label(Object key, char letter, int mode, boolean manual) {}
    private record LabelPaint(Field field, Method color) {}
}
