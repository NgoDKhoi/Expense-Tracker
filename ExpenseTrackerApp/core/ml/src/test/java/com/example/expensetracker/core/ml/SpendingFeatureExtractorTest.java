package com.example.expensetracker.core.ml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class SpendingFeatureExtractorTest {

    private static final float FEATURE_DELTA = 1e-4f;

    private SpendingFeatureExtractor extractor;
    private List<AnomalyParityCase> parityCases;

    @Before
    public void setUp() throws Exception {
        try (InputStream scalerStream = resource("anomaly_scaler.json")) {
            extractor = SpendingFeatureExtractor.fromReader(
                    new InputStreamReader(scalerStream, StandardCharsets.UTF_8)
            );
        }
        try (InputStream casesStream = resource("anomaly_parity_test_cases.json")) {
            Type listType = new TypeToken<List<AnomalyParityCase>>() {}.getType();
            parityCases = new Gson().fromJson(
                    new InputStreamReader(casesStream, StandardCharsets.UTF_8),
                    listType
            );
        }
    }

    @Test
    public void extractorMatchesAllFiveKaggleParityVectorsAndImprovedXaiAchievesPerfectAttribution() {
        assertNotNull(parityCases);
        assertEquals(5, parityCases.size());

        for (AnomalyParityCase tc : parityCases) {
            float[] raw = SpendingFeatureExtractor.extractRawFeatures(
                    tc.input.amount,
                    tc.input.categoryMean,
                    tc.input.dailyBudgetLimit,
                    tc.input.hour,
                    tc.input.isWeekend,
                    tc.input.sameDayTxCount
            );
            float[] scaled = extractor.scaleFeatures(raw);
            float[] recon = toFloatArray(tc.reconstructedFeatures);

            for (int i = 0; i < SpendingFeatureExtractor.FEATURE_COUNT; i++) {
                assertEquals("Raw feature[" + i + "] mismatch for " + tc.expected,
                        tc.rawFeatures.get(i).floatValue(), raw[i], FEATURE_DELTA);
                assertEquals("Scaled feature[" + i + "] mismatch for " + tc.expected,
                        tc.scaledFeatures.get(i).floatValue(), scaled[i], FEATURE_DELTA);
            }

            double actualMse = SpendingFeatureExtractor.computeMse(scaled, recon);
            double mseTolerance = Math.max(1e-4, tc.tfliteMse * 1e-4);
            assertEquals("MSE mismatch for " + tc.expected, tc.tfliteMse, actualMse, mseTolerance);

            int actualScore = SpendingFeatureExtractor.computeAnomalyScore(actualMse, extractor.getThresholdMse());
            assertEquals("Anomaly score mismatch for " + tc.expected, tc.anomalyScore, actualScore);

            boolean actualAnomalous = actualMse > extractor.getThresholdMse();
            assertEquals("Anomalous flag mismatch for " + tc.expected, tc.isAnomalous, actualAnomalous);

            AnomalyReason actualReason = actualAnomalous
                    ? SpendingFeatureExtractor.attributeReason(tc.input.hour, raw, scaled, recon)
                    : AnomalyReason.NORMAL;
            assertEquals("Improved XAI reason mismatch for " + tc.expected,
                    AnomalyReason.valueOf(tc.expected), actualReason);
        }
    }

    @Test
    public void priorCategoryMeansSupportCaseInsensitiveLookupAndDefaultFallback() {
        assertEquals(55_000.0, extractor.getPriorCategoryMean("food"), 0.01);
        assertEquals(38_000.0, extractor.getPriorCategoryMean("Drink"), 0.01);
        assertEquals(80_000.0, extractor.getPriorCategoryMean("CustomUnknownCategory"), 0.01);
        assertEquals(80_000.0, extractor.getPriorCategoryMean(null), 0.01);
        assertEquals(5, extractor.getColdStartMinTransactions());
    }

    private static float[] toFloatArray(List<Double> values) {
        float[] out = new float[values.size()];
        for (int i = 0; i < values.size(); i++) {
            out[i] = values.get(i).floatValue();
        }
        return out;
    }

    private InputStream resource(String name) {
        InputStream is = getClass().getClassLoader().getResourceAsStream(name);
        assertNotNull("Missing test resource: " + name, is);
        return is;
    }

    private static class AnomalyParityCase {
        @SerializedName("expected")
        String expected;

        @SerializedName("input")
        TxInput input;

        @SerializedName("raw_features")
        List<Double> rawFeatures;

        @SerializedName("scaled_features")
        List<Double> scaledFeatures;

        @SerializedName("reconstructed_features")
        List<Double> reconstructedFeatures;

        @SerializedName("tflite_mse")
        double tfliteMse;

        @SerializedName("anomaly_score")
        int anomalyScore;

        @SerializedName("is_anomalous")
        boolean isAnomalous;
    }

    private static class TxInput {
        @SerializedName("amount")
        double amount;

        @SerializedName("category_mean")
        double categoryMean;

        @SerializedName("daily_budget_limit")
        double dailyBudgetLimit;

        @SerializedName("hour")
        int hour;

        @SerializedName("is_weekend")
        boolean isWeekend;

        @SerializedName("same_day_tx_count")
        int sameDayTxCount;
    }
}
