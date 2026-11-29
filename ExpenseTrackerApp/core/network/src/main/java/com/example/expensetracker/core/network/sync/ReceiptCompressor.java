package com.example.expensetracker.core.network.sync;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Shrinks a receipt photo before upload so it doesn't eat the free Storage quota. */
final class ReceiptCompressor {
    static final int MAX_SIDE = 1600;
    private static final int JPEG_QUALITY = 80;

    private ReceiptCompressor() {
    }

    /** JPEG bytes with the longer side at most MAX_SIDE; the original bytes if Android can't decode the file. */
    static byte[] compress(File photo) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(photo.getPath(), bounds);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        Bitmap bitmap = bounds.outWidth > 0 ? BitmapFactory.decodeFile(photo.getPath(), options) : null;
        if (bitmap == null) return readAll(photo);

        int longer = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (longer > MAX_SIDE) {
            float scale = (float) MAX_SIDE / longer;
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.round(bitmap.getWidth() * scale), Math.round(bitmap.getHeight() * scale), true);
            bitmap.recycle();
            bitmap = scaled;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
        bitmap.recycle();
        return out.toByteArray();
    }

    /** Largest power of two that keeps the longer side at or above MAX_SIDE (cheap decode, then exact scale). */
    static int sampleSize(int width, int height) {
        int longer = Math.max(width, height);
        int sample = 1;
        while (longer / (sample * 2) >= MAX_SIDE) sample *= 2;
        return sample;
    }

    private static byte[] readAll(File file) throws IOException {
        try (InputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }
}
