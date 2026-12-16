package com.example.expensetracker.core.domain.model;

/**
 * Hybrid AI assistant response metadata + rendered text for UI badges and bubbles.
 */
public class AiQueryResponse {

    public enum Source {
        LOCAL_TFLITE,
        GEMINI_CLOUD,
        OFFLINE_COMPANION,
        OFFLINE_FALLBACK
    }

    private final String replyText;
    private final Source source;
    private final FinancialIntent intent;
    private final float confidence;
    private final long latencyMs;
    private final PiggyTone tone;

    public AiQueryResponse(String replyText,
                           Source source,
                           FinancialIntent intent,
                           float confidence,
                           long latencyMs,
                           PiggyTone tone) {
        this.replyText = replyText != null ? replyText : "";
        this.source = source != null ? source : Source.OFFLINE_FALLBACK;
        this.intent = intent != null ? intent : FinancialIntent.OUT_OF_SCOPE;
        this.confidence = Math.max(0f, Math.min(1f, confidence));
        this.latencyMs = Math.max(0L, latencyMs);
        this.tone = tone != null ? tone : PiggyTone.GENZ_PLAYFUL;
    }

    public String getReplyText() {
        return replyText;
    }

    public Source getSource() {
        return source;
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

    public PiggyTone getTone() {
        return tone;
    }
}
