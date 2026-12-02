package app.videorotationfixer;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class VideoExport {
    private static final String FOLDER = "Video Rotation Fixer";
    private static final String TAG = "VideoExport";

    private VideoExport() {}

    // A null result means the input was already set to zero degrees.
    static Uri fix(Context context, Uri input, String name) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        return save(context, name, "_fixed", ToolRequest.Format.MP4, output -> {
            try (InputStream source = resolver.openInputStream(input)) {
                if (source == null) {
                    throw new IOException("Couldn't read the selected video.");
                }
                ParcelFileDescriptor descriptor = resolver.openFileDescriptor(output, "rw");
                if (descriptor == null) {
                    throw new IOException("Couldn't open the new file in Downloads.");
                }

                try (var destination = new ParcelFileDescriptor.AutoCloseOutputStream(descriptor)) {
                    copy(source, destination);

                    // Use separate read and write channels on the same pending local file.
                    try (var copiedFile = new ParcelFileDescriptor.AutoCloseInputStream(
                            ParcelFileDescriptor.dup(descriptor.getFileDescriptor()))) {
                        long matrix = Mp4Rotation.findMatrix(copiedFile.getChannel());
                        if (!Mp4Rotation.needsReset(copiedFile.getChannel(), matrix)) {
                            return false;
                        }
                        Mp4Rotation.reset(destination.getChannel(), matrix);
                    }
                }
            }
            return true;
        });
    }

    static Uri saveEncoded(Context context, File video, String name, ToolRequest request)
            throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String suffix = switch (request.tool) {
            case TURN -> "_turned";
            case CROP -> "_cropped";
            case TRIM -> "_trimmed";
            case AUDIO -> "_audio";
            case SPEED -> "_speed";
            case COMPRESS -> "_compressed";
            case CONVERT -> "_converted";
            default -> "_export";
        };
        return save(context, name, suffix, request.format, output -> {
            try (InputStream source = new FileInputStream(video);
                    OutputStream destination = resolver.openOutputStream(output, "wt")) {
                if (destination == null) {
                    throw new IOException("Couldn't open the new file in Downloads.");
                }
                copy(source, destination);
            }
            return true;
        });
    }

    private static Uri save(Context context, String name, String suffix, ToolRequest.Format format,
            PendingWriter writer)
            throws IOException {
        String filename = outputName(name, suffix, format.extension);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveLegacy(context, filename, writer);
        }
        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, filename);
        values.put(MediaStore.Downloads.MIME_TYPE, format.mime);
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri output = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (output == null) {
            throw new IOException("Couldn't create a file in Downloads.");
        }

        boolean published = false;
        try {
            if (!writer.write(output)) {
                return null;
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            if (resolver.update(output, values, null, null) != 1) {
                throw new IOException("Couldn't finish saving the copy.");
            }
            published = true;
            return output;
        } finally {
            if (!published) {
                try {
                    resolver.delete(output, null, null);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Could not remove the pending download", error);
                }
            }
        }
    }

    private static Uri saveLegacy(Context context, String filename, PendingWriter writer)
            throws IOException {
        File downloads = new File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER);
        if (!downloads.isDirectory() && !downloads.mkdirs() && !downloads.isDirectory()) {
            throw new IOException("Couldn't create the export folder in Downloads.");
        }
        int dot = filename.lastIndexOf('.');
        File output = new File(downloads, filename);
        for (int copy = 1; !output.createNewFile(); copy++) {
            output = new File(downloads, filename.substring(0, dot) + " (" + copy + ")"
                    + filename.substring(dot));
        }
        boolean saved = false;
        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".exports", output);
            saved = writer.write(uri);
            return saved ? uri : null;
        } finally {
            if (!saved && !output.delete()) {
                Log.w(TAG, "Could not remove the incomplete download");
            }
        }
    }

    private static void copy(InputStream source, OutputStream destination) throws IOException {
        byte[] buffer = new byte[256 * 1024];
        int count;
        while ((count = source.read(buffer)) != -1) {
            destination.write(buffer, 0, count);
        }
    }

    static void copyTo(ContentResolver resolver, Uri source, Uri destination) throws IOException {
        if (source.equals(destination)) {
            return;
        }
        try (InputStream input = resolver.openInputStream(source);
                OutputStream output = resolver.openOutputStream(destination, "w")) {
            if (input == null || output == null) {
                throw new IOException("Couldn't open the selected save location.");
            }
            copy(input, output);
        } catch (IOException | RuntimeException error) {
            try {
                DocumentsContract.deleteDocument(resolver, destination);
            } catch (IOException | RuntimeException cleanupError) {
                Log.w(TAG, "Could not remove incomplete document", cleanupError);
            }
            throw error;
        }
    }

    static long sourceSize(ContentResolver resolver, Uri input) {
        try (Cursor cursor = resolver.query(input, new String[]{OpenableColumns.SIZE},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return Math.max(0, cursor.getLong(0));
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not read the file size", error);
        }
        return 0;
    }

    static String displayName(ContentResolver resolver, Uri uri, String fallback) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not read the file name", error);
        }
        return fallback;
    }

    private static String outputName(String inputName, String suffix, String extension) {
        String base = inputName;
        int extensionSeparator = base.lastIndexOf('.');
        if (extensionSeparator > 0) {
            base = base.substring(0, extensionSeparator);
        }
        base = base.replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]", "_").trim();
        if (base.isEmpty() || base.startsWith(".")) {
            base = "video";
        }
        if (base.codePointCount(0, base.length()) > 48) {
            base = base.substring(0, base.offsetByCodePoints(0, 48));
        }
        return base + suffix + "." + extension;
    }

    private interface PendingWriter {
        boolean write(Uri output) throws IOException;
    }
}
