package com.example.expensetracker.core.domain.model;

import java.util.Arrays;

/**
 * Immutable output produced by on-device intent classification.
 */
public class IntentPrediction {
    private final FinancialIntent intent;
    private final float confidence;
    private final long latencyMs;
    private final float[] probabilities;

    public IntentPrediction(FinancialIntent intent, float confidence, long latencyMs, float[] probabilities) {
        this.intent = intent != null ? intent : FinancialIntent.OUT_OF_SCOPE;
        this.confidence = Math.max(0f, Math.min(1f, confidence));
        this.latencyMs = Math.max(0L, latencyMs);
        this.probabilities = probabilities != null
                ? Arrays.copyOf(probabilities, probabilities.length)
                : new float[0];
    }

    public FinancialIntent getIntent() {
        return intent;
    }

    public float getConfidence() {
        return confidence;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public float[] getProbabilities() {
        return Arrays.copyOf(probabilities, probabilities.length);
    }
}
