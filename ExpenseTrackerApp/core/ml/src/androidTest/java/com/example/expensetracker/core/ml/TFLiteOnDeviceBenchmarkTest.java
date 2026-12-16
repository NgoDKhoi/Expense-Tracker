package com.example.expensetracker.core.ml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.model.IntentPrediction;
import com.example.expensetracker.core.domain.model.TransactionModel;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Runs real TensorFlow Lite native inference on an Android device/emulator via USB
 * to verify Python<->Android parity across both models and benchmark latency/heap.
 */
@RunWith(AndroidJUnit4.class)
public class TFLiteOnDeviceBenchmarkTest {

    private static final String TAG = "ML_BENCHMARK";
    private static final int WARMUP_RUNS = 10;
    private static final int BENCHMARK_RUNS = 100;

    @Test
    public void intentClassifier_realTfliteParityAndAll9Intents() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        TFLiteIntentClassifier classifier = new TFLiteIntentClassifier(context);
        assertTrue("Intent TFLite model failed to initialize from assets", classifier.isReady());

        // 7 exact Python-exported parity vectors from intent_parity_test_cases.json
        assertIntentParity(classifier, "Hôm nay tôi đã chi bao nhiêu rồi?", FinancialIntent.QUERY_TODAY_SUMMARY, 0.867494f);
        assertIntentParity(classifier, "Tháng này sắp ăn mì tôm chưa bồ ơi?", FinancialIntent.FORECAST_MONTH_END, 0.566283f);
        assertIntentParity(classifier, "tra sua thang nay het bn roi", FinancialIntent.QUERY_CATEGORY_SPEND, 0.962797f);
        assertIntentParity(classifier, "Ví còn thở nổi không Heo ơi?", FinancialIntent.WALLET_HEALTH, 0.999998f);
        assertIntentParity(classifier, "Có giao dịch nào chốt đơn nửa đêm đáng ngờ không?", FinancialIntent.CHECK_ANOMALY, 1.0f);
        assertIntentParity(classifier, "Làm sao để Heo lên cấp Hoàng Gia vậy?", FinancialIntent.STREAK_ADVICE, 0.999994f);
        assertIntentParity(classifier, "Thời tiết Sài Gòn hôm nay thế nào?", FinancialIntent.OUT_OF_SCOPE, 0.953265f);

        // Cover remaining 2 intents so all 9 intents are verified on native TFLite
        assertIntentPredicted(classifier, "Tổng chi tiêu tháng này là bao nhiêu?", FinancialIntent.QUERY_PERIOD_TOTAL, 0.65f);
        assertIntentPredicted(classifier, "Tháng này danh mục nào tốn nhiều tiền nhất?", FinancialIntent.QUERY_TOP_CATEGORY, 0.65f);
    }

    @Test
    public void anomalyDetector_realTfliteParityAndAll5XaiReasons() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        TFLiteAnomalyDetector detector = new TFLiteAnomalyDetector(context);
        assertTrue("Anomaly Autoencoder TFLite model failed to initialize from assets", detector.isReady());

        // 5 exact Python-exported parity vectors from anomaly_parity_test_cases.json
        assertAnomalyParity(
                detector,
                txAt("Food", 50_000.0, 12, false),
                55_000.0, 150_000.0, 2, false,
                false, AnomalyReason.NORMAL, 0.01935622
        );
        assertAnomalyParity(
                detector,
                txAt("Shopping", 420_000.0, 2, false),
                220_000.0, 200_000.0, 1, false,
                true, AnomalyReason.LATE_NIGHT_SPEND, 2.50912452
        );
        assertAnomalyParity(
                detector,
                txAt("Food", 450_000.0, 19, true),
                55_000.0, 300_000.0, 2, false,
                true, AnomalyReason.SPIKE_VS_CATEGORY, 45.03240204
        );
        assertAnomalyParity(
                detector,
                txAt("Utilities", 650_000.0, 15, false),
                180_000.0, 120_000.0, 1, false,
                true, AnomalyReason.OVER_DAILY_LIMIT, 18.60931778
        );
        assertAnomalyParity(
                detector,
                txAt("Drink", 40_000.0, 16, false),
                38_000.0, 200_000.0, 14, false,
                true, AnomalyReason.BURST_FREQUENCY, 2.54106665
        );
    }

    @Test
    public void benchmarkOnDeviceLatencyAndHeap() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        System.gc();
        long heapBeforeKb = usedHeapKb();

        // 1. Cold-start load latency for both TFLite interpreters
        long tLoadIntent0 = System.nanoTime();
        TFLiteIntentClassifier classifier = new TFLiteIntentClassifier(context);
        boolean intentReady = classifier.isReady();
        double intentColdMs = (System.nanoTime() - tLoadIntent0) / 1_000_000.0;
        assertTrue(intentReady);

        long tLoadAnomaly0 = System.nanoTime();
        TFLiteAnomalyDetector detector = new TFLiteAnomalyDetector(context);
        boolean anomalyReady = detector.isReady();
        double anomalyColdMs = (System.nanoTime() - tLoadAnomaly0) / 1_000_000.0;
        assertTrue(anomalyReady);

        long heapAfterLoadKb = usedHeapKb();

        String[] sampleQueries = {
                "Hôm nay tôi đã chi bao nhiêu rồi?",
                "tra sua thang nay het bn roi",
                "Ví còn thở nổi không Heo ơi?",
                "Có giao dịch nào chốt đơn nửa đêm đáng ngờ không?",
                "Tháng này sắp ăn mì tôm chưa bồ ơi?"
        };

        TransactionModel[] sampleTxs = {
                txAt("Food", 50_000.0, 12, false),
                txAt("Shopping", 420_000.0, 2, false),
                txAt("Food", 450_000.0, 19, true),
                txAt("Utilities", 650_000.0, 15, false),
                txAt("Drink", 40_000.0, 16, false)
        };
        double[] sampleMeans = {55_000.0, 220_000.0, 55_000.0, 180_000.0, 38_000.0};
        double[] sampleLimits = {150_000.0, 200_000.0, 300_000.0, 120_000.0, 200_000.0};
        int[] sampleSameDay = {2, 1, 2, 1, 14};

        // 2. Warmup
        for (int i = 0; i < WARMUP_RUNS; i++) {
            int idx = i % sampleQueries.length;
            Result<IntentPrediction> r1 = classifier.classify(sampleQueries[idx]);
            assertTrue(r1.isSuccess());
            Result<AnomalyReport> r2 = detector.evaluate(
                    sampleTxs[idx], sampleMeans[idx], sampleLimits[idx], sampleSameDay[idx], false
            );
            assertTrue(r2.isSuccess());
        }

        // 3. Measure 100 runs each
        double[] intentTimesMs = new double[BENCHMARK_RUNS];
        double[] anomalyTimesMs = new double[BENCHMARK_RUNS];

        for (int i = 0; i < BENCHMARK_RUNS; i++) {
            int idx = i % sampleQueries.length;

            long t0 = System.nanoTime();
            Result<IntentPrediction> intentRes = classifier.classify(sampleQueries[idx]);
            intentTimesMs[i] = (System.nanoTime() - t0) / 1_000_000.0;
            assertTrue(intentRes.isSuccess());

            long t1 = System.nanoTime();
            Result<AnomalyReport> anomalyRes = detector.evaluate(
                    sampleTxs[idx], sampleMeans[idx], sampleLimits[idx], sampleSameDay[idx], false
            );
            anomalyTimesMs[i] = (System.nanoTime() - t1) / 1_000_000.0;
            assertTrue(anomalyRes.isSuccess());
        }

        long heapAfterBenchKb = usedHeapKb();

        LatencyStats intentStats = LatencyStats.from(intentTimesMs);
        LatencyStats anomalyStats = LatencyStats.from(anomalyTimesMs);

        String primaryAbi = Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0
                ? Build.SUPPORTED_ABIS[0]
                : "unknown";

        Log.i(TAG, "============================================================");
        Log.i(TAG, String.format(Locale.US,
                "DEVICE: %s %s | Android %s (API %d) | ABI=%s",
                Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT, primaryAbi));
        Log.i(TAG, String.format(Locale.US,
                "COLD_LOAD_MS: intent=%.2f ms | anomaly=%.2f ms",
                intentColdMs, anomalyColdMs));
        Log.i(TAG, String.format(Locale.US,
                "INTENT_NLU (%d runs): avg=%.3f ms | p50=%.3f ms | p95=%.3f ms | min=%.3f ms | max=%.3f ms",
                BENCHMARK_RUNS, intentStats.avg, intentStats.p50, intentStats.p95, intentStats.min, intentStats.max));
        Log.i(TAG, String.format(Locale.US,
                "ANOMALY_AE (%d runs): avg=%.3f ms | p50=%.3f ms | p95=%.3f ms | min=%.3f ms | max=%.3f ms",
                BENCHMARK_RUNS, anomalyStats.avg, anomalyStats.p50, anomalyStats.p95, anomalyStats.min, anomalyStats.max));
        Log.i(TAG, String.format(Locale.US,
                "JVM_HEAP_KB: before=%d KB | after_load=%d KB | after_bench=%d KB | load_delta=%+d KB",
                heapBeforeKb, heapAfterLoadKb, heapAfterBenchKb, heapAfterLoadKb - heapBeforeKb));
        Log.i(TAG, "============================================================");

        assertTrue("Intent P95 exceeded 100ms: " + intentStats.p95, intentStats.p95 < 100.0);
        assertTrue("Anomaly P95 exceeded 50ms: " + anomalyStats.p95, anomalyStats.p95 < 50.0);
    }

    private static void assertIntentParity(TFLiteIntentClassifier classifier,
                                           String query,
                                           FinancialIntent expectedIntent,
                                           float expectedConfidence) {
        Result<IntentPrediction> result = classifier.classify(query);
        assertTrue("Classify failed for: " + query, result != null && result.isSuccess());
        IntentPrediction pred = result.getData();
        assertNotNull(pred);
        assertEquals("Intent mismatch for: " + query, expectedIntent, pred.getIntent());
        assertEquals(
                "Confidence parity drift for: " + query,
                expectedConfidence,
                pred.getConfidence(),
                1e-3f
        );
    }

    private static void assertIntentPredicted(TFLiteIntentClassifier classifier,
                                              String query,
                                              FinancialIntent expectedIntent,
                                              float minConfidence) {
        Result<IntentPrediction> result = classifier.classify(query);
        assertTrue("Classify failed for: " + query, result != null && result.isSuccess());
        IntentPrediction pred = result.getData();
        assertNotNull(pred);
        assertEquals("Intent mismatch for: " + query, expectedIntent, pred.getIntent());
        assertTrue("Confidence below threshold for: " + query + " -> " + pred.getConfidence(),
                pred.getConfidence() >= minConfidence);
    }

    private static void assertAnomalyParity(TFLiteAnomalyDetector detector,
                                            TransactionModel tx,
                                            double catMean,
                                            double dailyLimit,
                                            int sameDayCount,
                                            boolean coldStart,
                                            boolean expectedAnomalous,
                                            AnomalyReason expectedReason,
                                            double expectedMse) {
        Result<AnomalyReport> result = detector.evaluate(tx, catMean, dailyLimit, sameDayCount, coldStart);
        assertTrue("Evaluate failed", result != null && result.isSuccess());
        AnomalyReport report = result.getData();
        assertNotNull(report);
        assertEquals("MSE parity drift for reason " + expectedReason, expectedMse, report.getMse(), 1e-3);
        assertEquals("Anomalous flag mismatch for " + expectedReason, expectedAnomalous, report.isAnomalous());
        assertEquals("XAI reason mismatch", expectedReason, report.getReason());
    }

    private static TransactionModel txAt(String category, double amount, int hourOfDay, boolean isWeekend) {
        Calendar cal = Calendar.getInstance();
        // 2026-12-02 is Wednesday; 2026-12-05 is Saturday
        cal.set(2026, Calendar.DECEMBER, isWeekend ? 5 : 2, hourOfDay, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return new TransactionModel.Builder()
                .type("EXPENSE")
                .category(category)
                .amount(amount)
                .timestamp(new Date(cal.getTimeInMillis()))
                .build();
    }

    private static long usedHeapKb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / 1024L;
    }

    private static final class LatencyStats {
        final double avg;
        final double p50;
        final double p95;
        final double min;
        final double max;

        private LatencyStats(double avg, double p50, double p95, double min, double max) {
            this.avg = avg;
            this.p50 = p50;
            this.p95 = p95;
            this.min = min;
            this.max = max;
        }

        static LatencyStats from(double[] samples) {
            double[] sorted = Arrays.copyOf(samples, samples.length);
            Arrays.sort(sorted);
            double sum = 0.0;
            for (double v : sorted) {
                sum += v;
            }
            int p50Idx = Math.min(sorted.length - 1, (int) Math.floor(0.50 * (sorted.length - 1)));
            int p95Idx = Math.min(sorted.length - 1, (int) Math.floor(0.95 * (sorted.length - 1)));
            return new LatencyStats(
                    sum / sorted.length,
                    sorted[p50Idx],
                    sorted[p95Idx],
                    sorted[0],
                    sorted[sorted.length - 1]
            );
        }
    }
}
