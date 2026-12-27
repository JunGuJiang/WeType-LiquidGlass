/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Objects;

/** Loads the latest appearance, retaining only the texture used by the visible keyboard. */
final class KeyboardPhoto {
    private final Context context;
    private final Runnable refresh;
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context ignored, Intent intent) {
            if (!watching || !GlassAppearance.ACTION_CHANGED.equals(intent.getAction())) return;
            generation++;
            refresh.run();
        }
    };
    private boolean watching;
    private boolean registered;
    private boolean loading;
    private long generation;
    private Request requested;
    private Texture rendered;
    private Bitmap picture;
    private GlassEffect effect = GlassEffect.SOFT;
    private LabelReadability readability = LabelReadability.ORIGINAL;
    private PhotoLabels labels;
    private final Background photo = new Background();
    private final Background upperPlate = new Background();
    private final Background lowerPlate = new Background();
    private final Background candidatePlate = new Background();
    private final Background readingHeader = new Background();
    private final Background readingList = new Background();
    private final Background readingNotice = new Background();
    private final ArrayList<Cover> covers = new ArrayList<>();
    private View panelOwner;
    private PhotoPage page = PhotoPage.HIDDEN;

    KeyboardPhoto(Context context, Runnable refresh) {
        this.context = context;
        this.refresh = refresh;
    }

    // A tinted page must not fall back to the more expensive moving-key filter.
    GlassEffect effect() { return isPanelPhoto() && page != PhotoPage.CLIPBOARD ? GlassEffect.CLEAR : effect; }
    boolean isPanelPhoto() { return page != PhotoPage.KEYBOARD && page != PhotoPage.HIDDEN; }
    boolean isChooser() { return page == PhotoPage.INLINE_CHOICE || page == PhotoPage.FULL_CHOICE; }
    boolean sharesKeyboard() { return page.sharesKeyboard && photo.view != panelOwner; }
    View photoSurface() { return photo.view; }
    Bitmap preparedPicture() { return picture; }
    LabelReadability readability() { return readability; }
    PhotoLabels labels() { return page == PhotoPage.KEYBOARD ? labels : null; }

    void start() {
        if (watching) return;
        watching = true;
        generation++;
        if (Build.VERSION.SDK_INT < 33) return; // Reload after the settings Activity closes.
        var filter = new IntentFilter(GlassAppearance.ACTION_CHANGED);
        try {
            context.registerReceiver(changes, filter, Context.RECEIVER_NOT_EXPORTED);
            registered = true;
        } catch (RuntimeException error) {
            Log.w(GlassAppearance.TAG, "Glass appearance will refresh on the next keyboard opening", error);
        }
    }

    void stop() {
        if (registered) context.unregisterReceiver(changes);
        registered = false;
        watching = false;
        requested = null;
        rendered = null;
        restorePlates();
        picture = null;
        labels = null;
    }

    void sync(View keys, View upper, View candidate, boolean dark, boolean keyboardVisible,
              View panel, boolean layoutChanged) {
        if (!watching) return;
        PhotoPage next = PhotoPage.forPanel(panel == null ? null : panel.getClass().getName());
        // Pages with their own header own the image. Inline pages share the candidate and key plates.
        View stack = next.sharesKeyboard && (keyboardVisible || panel == null) ? sharedBackdrop(keys, upper) : null;
        if (stack != null && stack.getBackgroundTintList() != null) stack = null;
        View plate = stack != null ? stack : panel != null ? panel : keys;
        if (next == PhotoPage.HIDDEN) {
            restorePlates();
            return;
        }
        if (plate != null && (plate.getBackgroundTintList() != null
                || plate == panel && plate.getBackground() != null && plate.getBackground().isStateful())) plate = null;
        int width = plate == null ? 0 : plate.getWidth();
        int height = plate == null ? 0 : plate.getHeight();
        // A page can be unmeasured for one traversal. Detach its surfaces, but keep the last
        // valid request until we know the new size. A settings change must still be consumed.
        if ((width <= 0 || height <= 0) && requested != null && requested.generation() == generation) {
            restorePlates();
            return;
        }
        float density = plate == null ? 0f : plate.getResources().getDisplayMetrics().density;
        if (requested == null || requested.generation() != generation || requested.width() != width
                || requested.height() != height || requested.density() != density || requested.dark() != dark) {
            requested = new Request(generation, width, height, density, dark);
            load();
        }
        if (panel == null && !keyboardVisible || plate == null || picture == null || width <= 0 || height <= 0) {
            restorePlates();
            return;
        }
        if (plate != photo.view) restorePlates();
        boolean rebind = layoutChanged || panel != panelOwner || page != next;
        page = next;
        panelOwner = panel;
        photo.apply(plate, picture, page.tint(dark));
        if (rebind) bindCovers(panel, stack != null, candidate);
        for (int i = 0; i < covers.size(); i++) covers.get(i).sync();
        if (stack == null) return;
        // The two native skin views and the foreground candidate view can each paint an opaque band.
        upperPlate.apply(upper, null, 0);
        lowerPlate.apply(keys, null, 0);
        candidatePlate.apply(candidate, null, 0);
    }

    // Resolve a bounded set of panel containers on layout changes only. Do not walk pager rows on scroll.
    private void bindCovers(View panel, boolean shared, View candidate) {
        int count = 0;
        if (panel != null && shared) bindCover(count++, panel);
        for (int id : page.covers) {
            View view = HostResources.find(panel, id);
            if (view != null) bindCover(count++, view);
        }
        // Voice input inflates into a small candidate stub. Never stretch a second photo over it.
        if (shared && candidate != null) {
            View voice = HostResources.find(candidate, 0x7f090638);
            if (voice != null && PhotoPage.VOICE_BAR.equals(voice.getClass().getName())) bindCover(count++, voice);
        }
        // S21, S31 and S34 construct a header and body without stable IDs. Require the
        // exact pair of direct containers. Their buttons, notices and media stay native.
        if (page == PhotoPage.INFO && panel instanceof ViewGroup group && group.getChildCount() == 2) {
            View header = group.getChildAt(0);
            View body = group.getChildAt(1);
            if (header.getClass().getName().equals("androidx.constraintlayout.widget.ConstraintLayout")
                    && body.getClass().getName().equals("com.tencent.wetype.plugin.hld.view.ImeRadiusConstraintLayout")) {
                bindCover(count++, header);
                bindCover(count++, body);
            }
        }
        while (covers.size() > count) covers.remove(covers.size() - 1).background.restore();
    }

    private void bindCover(int index, View view) {
        if (index == covers.size()) covers.add(new Cover());
        Cover cover = covers.get(index);
        if (cover.target != view) {
            cover.background.restore();
            cover.target = view;
        }
    }

    private static final class Cover {
        View target;
        final Background background = new Background();

        void sync() {
            Drawable current = target.getBackground();
            if (target.getBackgroundTintList() == null && background.owns(target, current)) return;
            // A theme may restore an opaque panel between layouts. Keep stateful controls intact.
            boolean flat = current instanceof ColorDrawable color && Color.alpha(color.getColor()) != 0
                    || current instanceof GradientDrawable || current instanceof BitmapDrawable;
            if (flat && !current.isStateful() && target.getBackgroundTintList() == null) {
                background.apply(target, null, 0);
            } else {
                background.restore();
            }
        }
    }

    private static View sharedBackdrop(View keys, View upper) {
        if (keys == null || upper == null || !(keys.getParent() instanceof LinearLayout stack)
                || upper.getParent() != stack || stack.getOrientation() != LinearLayout.VERTICAL
                || stack.getChildCount() != 2 || stack.getChildAt(0) != upper || stack.getChildAt(1) != keys) return null;
        return stack;
    }

    // Only the visible S15 page owns these surfaces. Buttons inside a notice keep their
    // host-provided enabled, disabled and pressed drawables, including the consent action.
    void syncReadingSurfaces(View header, View list, View notice, boolean dark) {
        readingHeader.apply(header, null, 0);
        readingList.apply(list, null, 0);
        readingNotice.apply(notice, null, CouiPalette.topBarFill(dark, 255));
    }

    private void load() {
        if (!watching || requested == null || loading) return;
        loading = true;
        Request request = requested;
        Texture previous = rendered;
        Bitmap previousPicture = picture;
        PhotoLabels previousLabels = labels;
        GlassAppearance.IO.execute(() -> {
            var options = GlassAppearance.read(context);
            Texture key = request.width() <= 0 || request.height() <= 0 || options.photo() == null ? null
                    : new Texture(options.photo(), request.width(), request.height(), request.density(),
                            options.crop(), request.dark());
            Bitmap prepared = null;
            if (key != null && !key.equals(previous)) {
                try {
                    prepared = PhotoBackdrop.render(GlassAppearance.photoFile(context, options),
                            key.width(), key.height(), key.density(), key.crop(), key.dark());
                } catch (IOException | RuntimeException error) {
                    Log.w(GlassAppearance.TAG, "Could not prepare the keyboard photo", error);
                    key = null;
                }
            }
            Bitmap result = prepared;
            Texture resolved = key;
            PhotoLabels ready = null;
            if (resolved != null && options.readability() != LabelReadability.ORIGINAL) {
                if (result == null) ready = previousLabels;
                if (ready == null) {
                    try {
                        ready = new PhotoLabels(result != null ? result : previousPicture);
                    } catch (RuntimeException error) {
                        Log.w(GlassAppearance.TAG, "Using the original letter halo", error);
                    }
                }
            }
            PhotoLabels resultLabels = ready;
            context.getMainExecutor().execute(() -> {
                loading = false;
                if (!watching || !request.equals(requested)) {
                    if (result != null) result.recycle();
                    load();
                    return;
                }
                boolean changed = effect != options.effect() || readability != options.readability()
                        || labels != resultLabels || !Objects.equals(rendered, resolved);
                effect = options.effect();
                readability = options.readability();
                labels = resultLabels;
                if (!Objects.equals(rendered, resolved)) {
                    rendered = resolved;
                    picture = result;
                }
                if (changed) refresh.run();
            });
        });
    }

    boolean owns(View view, Drawable drawable) {
        for (int i = 0; i < covers.size(); i++) {
            if (covers.get(i).background.owns(view, drawable)) return true;
        }
        return photo.owns(view, drawable) || upperPlate.owns(view, drawable)
                || lowerPlate.owns(view, drawable) || candidatePlate.owns(view, drawable)
                || readingHeader.owns(view, drawable) || readingList.owns(view, drawable)
                || readingNotice.owns(view, drawable);
    }

    void restorePlate(View view) {
        for (int i = 0; i < covers.size(); i++) {
            Cover cover = covers.get(i);
            if (cover.target == view) cover.background.restore();
        }
        if (readingHeader.view == view) readingHeader.restore();
        if (readingList.view == view) readingList.restore();
        if (readingNotice.view == view) readingNotice.restore();
        if (upperPlate.view == view) upperPlate.restore();
        if (lowerPlate.view == view) lowerPlate.restore();
        if (candidatePlate.view == view) candidatePlate.restore();
        if (photo.view == view) photo.restore();
    }

    private void restorePlates() {
        page = PhotoPage.HIDDEN;
        panelOwner = null;
        for (int i = 0; i < covers.size(); i++) covers.get(i).background.restore();
        covers.clear();
        readingHeader.restore();
        readingList.restore();
        readingNotice.restore();
        candidatePlate.restore();
        lowerPlate.restore();
        upperPlate.restore();
        photo.restore();
    }

    private static final class Background {
        private View view;
        private Drawable original;
        private Drawable installed;
        private Bitmap bitmap;
        private int tint;

        boolean owns(View target, Drawable drawable) {
            // View.setBackgroundColor can recolour our transparent ColorDrawable in place.
            return installed != null && view == target && installed == drawable
                    && (!(installed instanceof ColorDrawable color) || Color.alpha(color.getColor()) == 0);
        }

        void apply(View target, Bitmap next, int color) {
            if (view == target) {
                if (target == null) return;
                if (bitmap == next && owns(target, target.getBackground())) {
                    if (tint == color) return;
                    // Shared pages only change the tint. Keep the plate and its original padding.
                    if (installed instanceof BitmapDrawable drawable) {
                        if (color == 0) drawable.clearColorFilter();
                        else drawable.setColorFilter(color, PorterDuff.Mode.SRC_ATOP);
                        tint = color;
                        return;
                    }
                }
            }
            restore();
            if (target == null) return;
            view = target;
            original = target.getBackground();
            bitmap = next;
            tint = color;
            int minWidth = original == null ? 0 : original.getMinimumWidth();
            int minHeight = original == null ? 0 : original.getMinimumHeight();
            if (next == null && color != 0) {
                var card = new GradientDrawable() {
                    @Override public int getMinimumWidth() { return minWidth; }
                    @Override public int getMinimumHeight() { return minHeight; }
                };
                card.setColor(color);
                card.setCornerRadius(CouiGlass.groupRadius(target.getResources().getDisplayMetrics().density));
                installed = card;
            } else if (next == null) {
                installed = new ColorDrawable(Color.TRANSPARENT) {
                    @Override public int getMinimumWidth() { return minWidth; }
                    @Override public int getMinimumHeight() { return minHeight; }
                };
            } else {
                var drawable = new BitmapDrawable(target.getResources(), next) {
                    @Override public int getMinimumWidth() { return minWidth; }
                    @Override public int getMinimumHeight() { return minHeight; }
                };
                drawable.setGravity(Gravity.FILL);
                drawable.setFilterBitmap(true);
                if (color != 0) drawable.setColorFilter(color, PorterDuff.Mode.SRC_ATOP);
                installed = drawable;
            }
            KeyboardStyle.setBackground(target, installed);
        }

        void restore() {
            if (view != null && owns(view, view.getBackground())) KeyboardStyle.setBackground(view, original);
            view = null;
            original = null;
            installed = null;
            bitmap = null;
        }
    }

    private record Request(long generation, int width, int height, float density, boolean dark) {}
    private record Texture(String photo, int width, int height, float density, boolean crop, boolean dark) {}
}
