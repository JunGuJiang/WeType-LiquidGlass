/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.AtomicFile;
import android.util.Log;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** The settings Activity and the IME use separate processes of the same application. */
final class GlassAppearance {
    static final String ACTION_CHANGED = "local.wetype.couiglass.APPEARANCE_CHANGED";
    static final int PICK_IMAGE = 0x4CE1;
    static final String TAG = "WeTypeCOUI";
    static final Executor IO = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> new Thread(task, "WeType glass appearance"));
    private static final String DIRECTORY = "coui-appearance";
    private static final int FORMAT = 1;
    private static final Options DEFAULT = new Options(GlassEffect.SOFT, false, null, LabelReadability.ORIGINAL);

    record Options(GlassEffect effect, boolean crop, String photo, LabelReadability readability) {
        Options effect(GlassEffect value) { return new Options(value, crop, photo, readability); }
        Options crop(boolean value) { return new Options(effect, value, photo, readability); }
        Options photo(String value) { return new Options(effect, crop, value, readability); }
        Options readability(LabelReadability value) { return new Options(effect, crop, photo, value); }
    }

    private static File directory(Context context) {
        return new File(context.getNoBackupFilesDir(), DIRECTORY);
    }

    private static File optionsFile(Context context) {
        return new File(directory(context), "settings");
    }

    static File photoFile(Context context, Options options) {
        String id = options.photo();
        return id == null ? null : new File(directory(context), id + ".jpg");
    }

    static Options read(Context context) {
        // Read the committed file directly. AtomicFile.openRead can clean up a writer's .new file.
        try (var data = new DataInputStream(new FileInputStream(optionsFile(context)))) {
            return readOptions(data);
        } catch (FileNotFoundException ignored) {
            return DEFAULT;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Could not read glass appearance", error);
            return DEFAULT;
        }
    }

    static Options readOptions(DataInputStream data) throws IOException {
        if (data.readInt() != FORMAT) return DEFAULT;
        GlassEffect effect = GlassEffect.fromId(data.readUTF());
        boolean crop = data.readBoolean();
        String photo = validId(data.readUTF());
        // R5 ends after the photo id. Its reader also ignores the new trailing preference.
        LabelReadability readability;
        try {
            readability = LabelReadability.fromId(data.readUTF());
        } catch (EOFException olderFile) {
            readability = DEFAULT.readability();
        }
        return new Options(effect, crop, photo, readability);
    }

    static void writeOptions(DataOutputStream data, Options options) throws IOException {
        data.writeInt(FORMAT);
        data.writeUTF(options.effect().id);
        data.writeBoolean(options.crop());
        data.writeUTF(options.photo() == null ? "" : options.photo());
        data.writeUTF(options.readability().id);
    }

    private static String validId(String id) {
        if (id.length() != 36) return null;
        try {
            return UUID.fromString(id).toString().equals(id) ? id : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static void write(Context context, Options options) throws IOException {
        File dir = directory(context);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Could not create the appearance directory");
        }
        AtomicFile atomic = new AtomicFile(optionsFile(context));
        FileOutputStream stream = atomic.startWrite();
        try {
            var data = new DataOutputStream(stream);
            writeOptions(data, options);
            data.flush();
            atomic.finishWrite(stream);
        } catch (IOException | RuntimeException error) {
            atomic.failWrite(stream);
            throw error;
        }
        if (!options.equals(read(context))) throw new IOException("Appearance settings could not be saved");
        try {
            context.sendBroadcast(new Intent(ACTION_CHANGED).setPackage(context.getPackageName()));
        } catch (RuntimeException error) {
            Log.w(TAG, "Appearance saved; it will refresh on the next keyboard opening", error);
        }
    }

    static void importPhoto(Context context, Uri uri) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("Invalid image result");
        Bitmap image = PhotoBackdrop.decodeSelection(context.getContentResolver(), uri);
        Options before = read(context);
        Options next = before.photo(UUID.randomUUID().toString());
        File file = photoFile(context, next);
        try {
            File dir = directory(context);
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                throw new IOException("Could not create the appearance directory");
            }
            try (var out = new FileOutputStream(file)) {
                if (!image.compress(Bitmap.CompressFormat.JPEG, 91, out)) throw new IOException("Could not save image");
                out.getFD().sync();
            }
            write(context, next);
        } finally {
            image.recycle();
            // The settings snapshot publishes the photo only after the full file is durable.
            if (!next.equals(read(context))) deletePhoto(file);
        }
        deletePhoto(photoFile(context, before));
    }

    static void removePhoto(Context context) throws IOException {
        Options before = read(context);
        if (before.photo() == null) return;
        write(context, before.photo(null));
        deletePhoto(photoFile(context, before));
    }

    private static void deletePhoto(File file) {
        if (file != null && !file.delete() && file.exists()) Log.w(TAG, "Could not remove an old keyboard photo");
    }
}
