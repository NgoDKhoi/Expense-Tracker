package com.example.expensetracker.core.ml;

import android.content.res.AssetManager;

import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java feature extractor and Z-Score scaler matching anomaly_training.ipynb 1:1,
 * plus improved normalized per-feature XAI attribution for accurate reason classification.
 */
public class SpendingFeatureExtractor {

    public static final int FEATURE_COUNT = 7;
    private static final double DEFAULT_PRIOR_MEAN = 80_000.0;

    private final float[] mean;
    private final float[] std;
    private final double thresholdMse;
    private final int coldStartMinTransactions;
    private final Map<String, Double> priorCategoryMeansLower;

    public SpendingFeatureExtractor(ScalerConfig config) {
        if (config == null || config.mean == null || config.std == null
                || config.mean.size() != FEATURE_COUNT || config.std.size() != FEATURE_COUNT) {
            throw new IllegalArgumentException("Invalid ScalerConfig: expected 7 feature means and stds");
        }
        this.mean = new float[FEATURE_COUNT];
        this.std = new float[FEATURE_COUNT];
        for (int i = 0; i < FEATURE_COUNT; i++) {
            this.mean[i] = config.mean.get(i).floatValue();
            this.std[i] = Math.max(config.std.get(i).floatValue(), 1e-6f);
        }
        this.thresholdMse = config.thresholdMse > 0 ? config.thresholdMse : 0.4;
        this.coldStartMinTransactions = config.coldStartMinTransactions > 0 ? config.coldStartMinTransactions : 5;

        Map<String, Double> normalizedMap = new HashMap<>();
        if (config.priorCategoryMeans != null) {
            for (Map.Entry<String, Double> e : config.priorCategoryMeans.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    normalizedMap.put(e.getKey().trim().toLowerCase(Locale.ROOT), e.getValue());
                }
            }
        }
        this.priorCategoryMeansLower = Collections.unmodifiableMap(normalizedMap);
    }

    public static SpendingFeatureExtractor fromAssets(AssetManager assets, String assetName) throws IOException {
        try (InputStream is = assets.open(assetName);
             Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            return fromReader(reader);
        }
    }

    public static SpendingFeatureExtractor fromReader(Reader reader) {
        ScalerConfig config = new Gson().fromJson(reader, ScalerConfig.class);
        return new SpendingFeatureExtractor(config);
    }

    public static float[] extractRawFeatures(double amount,
                                             double categoryMean,
                                             double dailyBudgetLimit,
                                             int hour,
                                             boolean isWeekend,
                                             int sameDayTxCount) {
        double safeAmount = Math.max(amount, 0.0);
        double safeCatMean = Math.max(categoryMean, 1.0);
        double safeDailyLimit = Math.max(dailyBudgetLimit, 1.0);
        int safeHour = ((hour % 24) + 24) % 24;
        double angle = 2.0 * Math.PI * (safeHour / 24.0);

        float[] raw = new float[FEATURE_COUNT];
        raw[0] = (float) Math.log10(safeAmount + 1.0);
        raw[1] = (float) clamp(safeAmount / safeCatMean, 0.0, 10.0);
        raw[2] = (float) clamp(safeAmount / safeDailyLimit, 0.0, 10.0);
        raw[3] = (float) Math.sin(angle);
        raw[4] = (float) Math.cos(angle);
        raw[5] = isWeekend ? 1.0f : 0.0f;
        raw[6] = (float) (clamp(sameDayTxCount, 0.0, 20.0) / 20.0);
        return raw;
    }

    public float[] scaleFeatures(float[] rawFeatures) {
        if (rawFeatures == null || rawFeatures.length != FEATURE_COUNT) {
            throw new IllegalArgumentException("Expected 7 raw features");
        }
        float[] scaled = new float[FEATURE_COUNT];
        for (int i = 0; i < FEATURE_COUNT; i++) {
            scaled[i] = (rawFeatures[i] - mean[i]) / std[i];
        }
        return scaled;
    }

    public static double computeMse(float[] scaled, float[] reconstructed) {
        if (scaled == null || reconstructed == null
                || scaled.length != FEATURE_COUNT || reconstructed.length != FEATURE_COUNT) {
            throw new IllegalArgumentException("Expected 7 scaled and reconstructed features");
        }
        double sumSq = 0.0;
        for (int i = 0; i < FEATURE_COUNT; i++) {
            double diff = (double) scaled[i] - (double) reconstructed[i];
            sumSq += diff * diff;
        }
        return sumSq / FEATURE_COUNT;
    }

    public static int computeAnomalyScore(double mse, double thresholdMse) {
        double ratio = mse / Math.max(thresholdMse, 1e-6);
        return (int) Math.round(clamp(ratio * 60.0, 0.0, 100.0));
    }

    /**
     * Improved XAI reason attribution combining feature-normalized reconstruction error and
     * positive-tail standardized Z-score excess so burst frequency and over-limit events are
     * separated cleanly from category amount spikes.
     */
    public static AnomalyReason attributeReason(int hour,
                                                float[] raw,
                                                float[] scaled,
                                                float[] reconstructed) {
        if (raw == null || scaled == null || reconstructed == null
                || raw.length != FEATURE_COUNT || scaled.length != FEATURE_COUNT || reconstructed.length != FEATURE_COUNT) {
            return AnomalyReason.SPIKE_VS_CATEGORY;
        }

        double[] err = new double[FEATURE_COUNT];
        double[] zPosSq = new double[FEATURE_COUNT];
        for (int i = 0; i < FEATURE_COUNT; i++) {
            double d = (double) scaled[i] - (double) reconstructed[i];
            err[i] = d * d;
            double zPos = Math.max(0.0, scaled[i]);
            zPosSq[i] = zPos * zPos;
        }

        int safeHour = ((hour % 24) + 24) % 24;
        double lateNightErr = err[3] + err[4];
        double lateNightZ = Math.hypot(scaled[3], scaled[4]);
        if (safeHour <= 4 && (lateNightErr >= 0.45 || lateNightZ >= 1.5)) {
            return AnomalyReason.LATE_NIGHT_SPEND;
        }

        // High daily transaction burst (6+ same-day txs) when amount itself is not a huge spike
        if (raw[6] >= 0.30f && raw[1] < 2.0f && raw[2] < 2.0f) {
            return AnomalyReason.BURST_FREQUENCY;
        }

        double spikeSignal = 0.5 * ((err[0] + err[1]) * 0.5) + 0.5 * ((zPosSq[0] + zPosSq[1]) * 0.5);
        if (raw[1] < 1.8f) {
            spikeSignal *= 0.25;
        }

        double limitSignal = 0.5 * err[2] + 0.5 * zPosSq[2];
        if (raw[2] < 1.5f) {
            limitSignal *= 0.25;
        }

        double burstSignal = 0.5 * err[6] + 0.5 * zPosSq[6];
        if (raw[6] < 0.25f) {
            burstSignal *= 0.25;
        }

        if (burstSignal >= limitSignal && burstSignal >= spikeSignal) {
            return AnomalyReason.BURST_FREQUENCY;
        }
        if (limitSignal > spikeSignal) {
            return AnomalyReason.OVER_DAILY_LIMIT;
        }
        return AnomalyReason.SPIKE_VS_CATEGORY;
    }

    public double getThresholdMse() {
        return thresholdMse;
    }

    public int getColdStartMinTransactions() {
        return coldStartMinTransactions;
    }

    public double getPriorCategoryMean(String categoryName) {
        if (categoryName != null) {
            Double val = priorCategoryMeansLower.get(categoryName.trim().toLowerCase(Locale.ROOT));
            if (val != null && val > 0.0) {
                return val;
            }
        }
        Double fallback = priorCategoryMeansLower.get("_default");
        return fallback != null && fallback > 0.0 ? fallback : DEFAULT_PRIOR_MEAN;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static class ScalerConfig {
        @SerializedName("version")
        public int version;

        @SerializedName("feature_names")
        public List<String> featureNames;

        @SerializedName("mean")
        public List<Double> mean;

        @SerializedName("std")
        public List<Double> std;

        @SerializedName("threshold_mse")
        public double thresholdMse = 0.41809306;

        @SerializedName("threshold_percentile")
        public int thresholdPercentile = 95;

        @SerializedName("cold_start_min_transactions")
        public int coldStartMinTransactions = 5;

        @SerializedName("prior_category_means")
        public Map<String, Double> priorCategoryMeans;
    }
}
