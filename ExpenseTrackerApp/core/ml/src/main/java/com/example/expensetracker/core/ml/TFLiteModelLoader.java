package com.example.expensetracker.core.ml;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Loads uncompressed .tflite models cleanly via memory mapping from Android assets.
 */
final class TFLiteModelLoader {

    private TFLiteModelLoader() {
    }

    static MappedByteBuffer loadModelFile(AssetManager assets, String modelAssetName) throws IOException {
        try (AssetFileDescriptor afd = assets.openFd(modelAssetName);
             FileInputStream fis = new FileInputStream(afd.getFileDescriptor());
             FileChannel fileChannel = fis.getChannel()) {
            return fileChannel.map(FileChannel.MapMode.READ_ONLY, afd.getStartOffset(), afd.getDeclaredLength());
        }
    }
}
