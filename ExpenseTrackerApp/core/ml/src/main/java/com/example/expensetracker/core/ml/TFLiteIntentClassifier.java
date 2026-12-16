package com.example.expensetracker.core.ml;

import android.content.Context;
import android.content.res.AssetManager;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.model.IntentPrediction;
import com.example.expensetracker.core.domain.repository.IIntentClassifier;

import org.tensorflow.lite.Interpreter;

import java.io.IOException;
import java.nio.MappedByteBuffer;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Thread-safe TensorFlow Lite wrapper for Vietnamese intent classification.
 */
@Singleton
public class TFLiteIntentClassifier implements IIntentClassifier {

    private static final String MODEL_ASSET = "intent_classifier.tflite";
    private static final String VOCAB_ASSET = "intent_vocab.json";
    private static final float DEFAULT_THRESHOLD = 0.65f;

    private final Context appContext;
    private final Object lock = new Object();

    private Interpreter interpreter;
    private VietnameseTextTokenizer tokenizer;
    private boolean initialized = false;

    @Inject
    public TFLiteIntentClassifier(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private void ensureInitialized() throws IOException {
        if (initialized) {
            return;
        }
        AssetManager assets = appContext.getAssets();
        tokenizer = VietnameseTextTokenizer.fromAssets(assets, VOCAB_ASSET);
        MappedByteBuffer modelBuffer = TFLiteModelLoader.loadModelFile(assets, MODEL_ASSET);
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(2);
        interpreter = new Interpreter(modelBuffer, options);
        initialized = true;
    }

    @Override
    public boolean isReady() {
        synchronized (lock) {
            try {
                ensureInitialized();
                return interpreter != null && tokenizer != null;
            } catch (Throwable t) {
                return false;
            }
        }
    }

    @Override
    public float getConfidenceThreshold() {
        synchronized (lock) {
            try {
                ensureInitialized();
                return tokenizer != null ? tokenizer.getConfidenceThreshold() : DEFAULT_THRESHOLD;
            } catch (Throwable t) {
                return DEFAULT_THRESHOLD;
            }
        }
    }

    @Override
    public Result<IntentPrediction> classify(String rawQuery) {
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return Result.error("Query cannot be empty", new IllegalArgumentException("Query cannot be empty"));
        }
        synchronized (lock) {
            try {
                ensureInitialized();
                long startNs = System.nanoTime();
                int[][] input = new int[][]{tokenizer.encode(rawQuery)};
                int labelCount = Math.max(1, tokenizer.getLabels().size());
                float[][] output = new float[1][labelCount];
                interpreter.run(input, output);
                long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);

                float[] probs = output[0];
                int bestIdx = 0;
                float bestProb = probs[0];
                for (int i = 1; i < probs.length; i++) {
                    if (probs[i] > bestProb) {
                        bestProb = probs[i];
                        bestIdx = i;
                    }
                }
                FinancialIntent intent = FinancialIntent.fromLabel(tokenizer.labelAt(bestIdx));
                return Result.success(new IntentPrediction(intent, bestProb, latencyMs, probs));
            } catch (Throwable t) {
                return Result.error(t.getMessage(), t);
            }
        }
    }
}
