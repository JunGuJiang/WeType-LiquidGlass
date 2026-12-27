/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.MediaStore;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

final class AppearanceDialog {
    private final Activity activity;
    private final Context context;
    private final AlertDialog dialog;
    private final RadioGroup effects;
    private final RadioGroup framing;
    private final RadioGroup readability;
    private final TextView readabilityTitle;
    private final Button choose, remove;
    private final TextView backgroundStatus;
    private boolean updating;

    static void open(Activity activity) {
        new AppearanceDialog(activity).show();
    }

    private AppearanceDialog(Activity activity) {
        this.activity = activity;
        context = new ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault_DayNight);
        int inset = Math.round(20 * context.getResources().getDisplayMetrics().density);
        var list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(inset, inset / 2, inset, inset / 2);
        list.addView(heading("按键效果"));
        effects = new RadioGroup(context);
        for (GlassEffect effect : GlassEffect.values()) addRadio(effects, effect, effect.label);
        list.addView(effects);
        effects.setOnCheckedChangeListener((group, id) -> {
            if (updating || id == View.NO_ID) return;
            GlassEffect effect = (GlassEffect) group.findViewById(id).getTag();
            save(app -> GlassAppearance.write(app, GlassAppearance.read(app).effect(effect)));
        });
        list.addView(heading("键盘背景"));
        backgroundStatus = new TextView(context);
        backgroundStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        list.addView(backgroundStatus);
        framing = new RadioGroup(context);
        addRadio(framing, false, "保留全图");
        addRadio(framing, true, "裁切铺满");
        list.addView(framing);
        framing.setOnCheckedChangeListener((group, id) -> {
            if (updating || id == View.NO_ID) return;
            boolean crop = (boolean) group.findViewById(id).getTag();
            save(app -> GlassAppearance.write(app, GlassAppearance.read(app).crop(crop)));
        });
        readabilityTitle = heading("字母可读性");
        list.addView(readabilityTitle);
        readability = new RadioGroup(context);
        for (LabelReadability mode : LabelReadability.values()) addRadio(readability, mode, mode.label);
        list.addView(readability);
        readability.setOnCheckedChangeListener((group, id) -> {
            if (updating || id == View.NO_ID) return;
            LabelReadability mode = (LabelReadability) group.findViewById(id).getTag();
            save(app -> GlassAppearance.write(app, GlassAppearance.read(app).readability(mode)));
        });
        choose = new Button(context);
        choose.setText("选择背景图片");
        choose.setOnClickListener(view -> pickPhoto());
        list.addView(choose);
        remove = new Button(context);
        remove.setText("恢复输入法背景");
        remove.setOnClickListener(view -> save(GlassAppearance::removePhoto));
        list.addView(remove);
        if (Build.VERSION.SDK_INT < 33) {
            TextView fallback = new TextView(context);
            fallback.setText("Android 12 使用透明键面。");
            list.addView(fallback);
        }
        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        dialog = new AlertDialog.Builder(context).setTitle("凝光外观").setView(scroll)
                .setPositiveButton("完成", null).create();
    }

    private TextView heading(String text) {
        TextView title = new TextView(context);
        title.setText(text);
        title.setTextAppearance(android.R.style.TextAppearance_Material_Subhead);
        return title;
    }

    private void addRadio(RadioGroup group, Object value, String label) {
        RadioButton radio = new RadioButton(context);
        radio.setId(View.generateViewId());
        radio.setTag(value);
        radio.setText(label);
        radio.setMinHeight(Math.round(44 * context.getResources().getDisplayMetrics().density));
        group.addView(radio);
    }

    private void show() {
        dialog.show();
        save(app -> {});
    }

    private void save(Change change) {
        setBusy(true);
        Context app = activity.getApplicationContext();
        GlassAppearance.IO.execute(() -> {
            boolean saved = true;
            try {
                change.apply(app);
            } catch (IOException | RuntimeException error) {
                saved = false;
            }
            GlassAppearance.Options options = GlassAppearance.read(app);
            boolean success = saved;
            app.getMainExecutor().execute(() -> {
                if (!dialog.isShowing() || activity.isDestroyed()) return;
                updating = true;
                setBusy(false);
                effects.check(effects.findViewWithTag(options.effect()).getId());
                framing.check(framing.findViewWithTag(options.crop()).getId());
                readability.check(readability.findViewWithTag(options.readability()).getId());
                boolean custom = options.photo() != null;
                backgroundStatus.setText(custom ? "正在使用自定义图片" : "正在使用输入法背景");
                framing.setVisibility(custom ? View.VISIBLE : View.GONE);
                readabilityTitle.setVisibility(custom ? View.VISIBLE : View.GONE);
                readability.setVisibility(custom ? View.VISIBLE : View.GONE);
                remove.setEnabled(custom);
                updating = false;
                if (!success) toast(activity, "保存失败，已保留原来的设置");
            });
        });
    }

    private void setBusy(boolean busy) {
        for (int i = 0; i < effects.getChildCount(); i++) effects.getChildAt(i).setEnabled(!busy);
        for (int i = 0; i < framing.getChildCount(); i++) framing.getChildAt(i).setEnabled(!busy);
        for (int i = 0; i < readability.getChildCount(); i++) readability.getChildAt(i).setEnabled(!busy);
        choose.setEnabled(!busy);
        remove.setEnabled(!busy);
    }

    private void pickPhoto() {
        if (Build.VERSION.SDK_INT >= 33 && launch(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"))) return;
        if (!launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) {
            toast(activity, "未找到系统图片选择器");
        }
    }

    private boolean launch(Intent intent) {
        try {
            activity.startActivityForResult(intent, GlassAppearance.PICK_IMAGE);
            dialog.dismiss();
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    static void receivePhoto(Activity activity, int result, Intent data) {
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Context app = activity.getApplicationContext();
        GlassAppearance.IO.execute(() -> {
            boolean imported;
            try {
                GlassAppearance.importPhoto(app, data.getData());
                imported = true;
            } catch (IOException | RuntimeException error) {
                imported = false;
            }
            boolean success = imported;
            app.getMainExecutor().execute(() -> toast(app,
                    success ? "键盘背景已更新" : "无法读取这张图片，已保留原来的背景"));
        });
    }

    private static void toast(Context context, String text) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
    }

    @FunctionalInterface private interface Change {
        void apply(Context context) throws IOException;
    }
}
