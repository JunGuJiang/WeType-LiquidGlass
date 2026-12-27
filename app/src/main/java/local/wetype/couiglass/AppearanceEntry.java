/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;

import java.lang.reflect.Method;

/** Adds a settings entry to the WeType launcher and receives only its own picker result. */
final class AppearanceEntry {
    private static final String LAUNCHER = "com.tencent.wetype.plugin.hld.reactnative.activity.ImeMainSettingActivity";
    private static final String ENTRY_TAG = "local.wetype.couiglass.appearance";

    static void install(WeTypeModule module, ClassLoader loader) throws ReflectiveOperationException {
        Class<? extends Activity> launcher = Class.forName(LAUNCHER, false, loader).asSubclass(Activity.class);
        Method resume = activityMethod(launcher, "onPostResume");
        Method result = activityMethod(launcher, "onActivityResult", int.class, int.class, Intent.class);
        module.intercept(result, chain -> {
            if (chain.getThisObject().getClass() == launcher && (int) chain.getArg(0) == GlassAppearance.PICK_IMAGE) {
                AppearanceDialog.receivePhoto((Activity) chain.getThisObject(), (int) chain.getArg(1),
                        (Intent) chain.getArg(2));
                return null;
            }
            return chain.proceed();
        });
        module.intercept(resume, chain -> {
            Object returned = chain.proceed();
            if (chain.getThisObject().getClass() == launcher) {
                Activity activity = (Activity) chain.getThisObject();
                View content = activity.findViewById(android.R.id.content);
                if (content instanceof FrameLayout frame) {
                    frame.post(() -> {
                        try {
                            addButton(activity, frame);
                        } catch (RuntimeException | LinkageError failure) {
                            module.warn("Unable to add the glass appearance entry", failure);
                        }
                    });
                }
            }
            return returned;
        });
    }

    private static Method activityMethod(Class<?> type, String name, Class<?>... args)
            throws NoSuchMethodException {
        for (Class<?> cursor = type; cursor != null && Activity.class.isAssignableFrom(cursor);
                cursor = cursor.getSuperclass()) {
            try {
                return cursor.getDeclaredMethod(name, args);
            } catch (NoSuchMethodException missing) {
                if (cursor == Activity.class) throw missing;
            }
        }
        throw new NoSuchMethodException(name);
    }

    static void addButton(Activity activity, FrameLayout frame) {
        if (activity.isFinishing() || activity.isDestroyed() || frame.findViewWithTag(ENTRY_TAG) != null
                || frame.getChildCount() != 1) return;
        View nativeContent = frame.getChildAt(0);
        if (!(nativeContent.getLayoutParams() instanceof FrameLayout.LayoutParams nativeLayout)) return;
        int originalBottom = nativeLayout.bottomMargin;
        int height = Math.round(52f * activity.getResources().getDisplayMetrics().density);
        Button entry = new Button(activity);
        entry.setText("凝光外观");
        entry.setTag(ENTRY_TAG);
        entry.setOnClickListener(view -> AppearanceDialog.open(activity));
        frame.addView(entry, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height, Gravity.BOTTOM));
        entry.setOnApplyWindowInsetsListener((view, insets) -> {
            layoutButton(frame, entry, nativeContent, originalBottom, height);
            return insets;
        });
        entry.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) ->
                layoutButton(frame, entry, nativeContent, originalBottom, height));
        layoutButton(frame, entry, nativeContent, originalBottom, height);
        entry.requestApplyInsets();
    }

    private static void layoutButton(FrameLayout frame, Button button, View content, int originalBottom, int height) {
        if (button.getParent() != frame || content.getParent() != frame) return;
        WindowInsets window = frame.getRootWindowInsets();
        Insets safe = window == null ? Insets.NONE
                : window.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        boolean imeVisible = window != null && window.isVisible(WindowInsets.Type.ime());
        int uncoveredBottom = Math.max(0, frame.getRootView().getHeight() - frame.getHeight() - frame.getTop());
        int inset = Math.max(0, safe.bottom - uncoveredBottom - frame.getPaddingBottom());
        button.setVisibility(imeVisible ? View.GONE : View.VISIBLE);
        FrameLayout.LayoutParams entry = (FrameLayout.LayoutParams) button.getLayoutParams();
        if (entry.bottomMargin != inset) {
            entry.bottomMargin = inset;
            button.setLayoutParams(entry);
        }
        if (!(content.getLayoutParams() instanceof FrameLayout.LayoutParams nativeLayout)) return;
        int reserve = originalBottom + (imeVisible ? 0 : height + inset);
        if (nativeLayout.bottomMargin != reserve) {
            nativeLayout.bottomMargin = reserve;
            content.setLayoutParams(nativeLayout);
        }
    }
}
