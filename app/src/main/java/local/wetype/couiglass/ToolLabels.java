/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import static local.wetype.couiglass.HostResources.hostId;

import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.Map;
import java.util.WeakHashMap;

/** Keep host state colours and only increase contrast on neutral function captions. */
final class ToolLabels {
    private static final int CAPTION = 0x7f090492;
    private static final int HEADER_CAPTION = 0x7f0901ba;
    private static final int PLUS_OPEN = 0x7f090483;
    private static final int PLUS_COLUMN = 0x7f0903d7;
    private static final int[][] STATES = {
            {-android.R.attr.state_enabled}, {android.R.attr.state_enabled, android.R.attr.state_selected},
            {android.R.attr.state_enabled, android.R.attr.state_activated},
            {android.R.attr.state_enabled, android.R.attr.state_pressed}, {}
    };
    private final Map<TextView, Applied> labels = new WeakHashMap<>();
    private record Applied(ColorStateList original, ColorStateList installed, boolean dark) {}

    void sync(View grid, View header, boolean dark) {
        if (grid == null && header == null) {
            clear();
            return;
        }
        if (grid != null) scan(grid, false, false, false, dark);
        if (header != null) scan(header, true, false, false, dark);
    }

    private void scan(View view, boolean header, boolean card, boolean plus, boolean dark) {
        int id = hostId(view);
        if (!header && !card && (ToolbarPager.isPagerCard(view) || KeyboardChooser.isCard(view))) {
            card = true;
            plus = id == PLUS_OPEN || view.getParent() instanceof View row && hostId(row) == PLUS_COLUMN;
        }
        if (view instanceof TextView text && (header && id == HEADER_CAPTION
                || card && (id == CAPTION || plus && (view.getBackground() == null
                        || ButtonBackground.find(view.getBackground()) != null)))) {
            apply(text, dark);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) scan(group.getChildAt(i), header, card, plus, dark);
        }
    }

    private void apply(TextView text, boolean dark) {
        ColorStateList original = text.getTextColors();
        Applied previous = labels.get(text);
        if (previous != null && original == previous.installed) {
            if (dark == previous.dark) return;
            original = previous.original;
        }
        if (!CouiPalette.neutral(original.getDefaultColor())) return;
        int ink = CouiPalette.toolInk(dark);
        int[] colors = new int[STATES.length];
        for (int i = 0; i < colors.length; i++) {
            int color = i == colors.length - 1 ? original.getDefaultColor()
                    : original.getColorForState(STATES[i], original.getDefaultColor());
            colors[i] = i == 0 || !CouiPalette.neutral(color) ? color : ink;
        }
        ColorStateList replacement = new ColorStateList(STATES, colors);
        labels.put(text, new Applied(original, replacement, dark));
        text.setTextColor(replacement);
    }

    void clear() {
        labels.forEach((text, entry) -> {
            if (text.getTextColors() == entry.installed) text.setTextColor(entry.original);
        });
        labels.clear();
    }
}
