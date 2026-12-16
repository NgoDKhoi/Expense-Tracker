package com.example.expensetracker.core.ml;

import android.content.Context;
import android.content.res.AssetManager;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.repository.IAnomalyDetector;

import org.tensorflow.lite.Interpreter;

import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.util.Calendar;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Thread-safe TensorFlow Lite wrapper for spending Autoencoder reconstruction scoring and XAI attribution.
 */
@Singleton
public class TFLiteAnomalyDetector implements IAnomalyDetector {

    private static final String MODEL_ASSET = "anomaly_autoencoder.tflite";
    private static final String SCALER_ASSET = "anomaly_scaler.json";
    private static final int DEFAULT_COLD_START_MIN = 5;
    private static final double DEFAULT_PRIOR = 80_000.0;

    private final Context appContext;
    private final Object lock = new Object();

    private Interpreter interpreter;
    private SpendingFeatureExtractor extractor;
    private boolean initialized = false;

    @Inject
    public TFLiteAnomalyDetector(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private void ensureInitialized() throws IOException {
        if (initialized) {
            return;
        }
        AssetManager assets = appContext.getAssets();
        extractor = SpendingFeatureExtractor.fromAssets(assets, SCALER_ASSET);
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
                return interpreter != null && extractor != null;
            } catch (Throwable t) {
                return false;
            }
        }
    }

    @Override
    public int getColdStartMinTransactions() {
        synchronized (lock) {
            try {
                ensureInitialized();
                return extractor != null ? extractor.getColdStartMinTransactions() : DEFAULT_COLD_START_MIN;
            } catch (Throwable t) {
                return DEFAULT_COLD_START_MIN;
            }
        }
    }

    @Override
    public double getPriorCategoryMean(String categoryName) {
        synchronized (lock) {
            try {
                ensureInitialized();
                return extractor != null ? extractor.getPriorCategoryMean(categoryName) : DEFAULT_PRIOR;
            } catch (Throwable t) {
                return DEFAULT_PRIOR;
            }
        }
    }

    @Override
    public Result<AnomalyReport> evaluate(TransactionModel transaction,
                                          double categoryMean,
                                          double dailyBudgetLimit,
                                          int sameDayTxCount,
                                          boolean coldStartBaseline) {
        if (transaction == null || transaction.getTimestamp() == null) {
            return Result.error(
                    "Transaction and timestamp are required",
                    new IllegalArgumentException("Transaction and timestamp are required")
            );
        }
        synchronized (lock) {
            try {
                ensureInitialized();
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(transaction.getTimestamp().getTime());
                int hour = cal.get(Calendar.HOUR_OF_DAY);
                int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                boolean isWeekend = (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY);

                long startNs = System.nanoTime();
                float[] raw = SpendingFeatureExtractor.extractRawFeatures(
                        transaction.getAmount(),
                        categoryMean,
                        dailyBudgetLimit,
                        hour,
                        isWeekend,
                        sameDayTxCount
                );
                float[] scaled = extractor.scaleFeatures(raw);
                float[][] input = new float[][]{scaled};
                float[][] output = new float[1][SpendingFeatureExtractor.FEATURE_COUNT];
                interpreter.run(input, output);
                long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);

                float[] recon = output[0];
                double mse = SpendingFeatureExtractor.computeMse(scaled, recon);
                double threshold = extractor.getThresholdMse();
                boolean anomalous = mse > threshold;
                int score = SpendingFeatureExtractor.computeAnomalyScore(mse, threshold);
                AnomalyReason reason = anomalous
                        ? SpendingFeatureExtractor.attributeReason(hour, raw, scaled, recon)
                        : AnomalyReason.NORMAL;

                return Result.success(new AnomalyReport(
                        transaction,
                        score,
                        mse,
                        threshold,
                        anomalous,
                        reason,
                        coldStartBaseline,
                        latencyMs
                ));
            } catch (Throwable t) {
                return Result.error(t.getMessage(), t);
            }
        }
    }
}
