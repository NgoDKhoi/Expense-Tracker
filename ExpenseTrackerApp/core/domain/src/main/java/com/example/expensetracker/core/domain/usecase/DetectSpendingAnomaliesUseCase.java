package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.repository.IAnomalyDetector;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.inject.Inject;

/**
 * Orchestrates on-device anomaly scoring across recent expenses with cold-start prior fallback
 * when fewer than {@link IAnomalyDetector#getColdStartMinTransactions()} expenses exist.
 */
public class DetectSpendingAnomaliesUseCase {

    private static final double DEFAULT_DAILY_LIMIT = 100_000.0;
    private static final long EVALUATION_WINDOW_MILLIS = 30L * 86_400_000L;
    private static final long FUTURE_TOLERANCE_MILLIS = 86_400_000L;

    private final IAnomalyDetector anomalyDetector;

    @Inject
    public DetectSpendingAnomaliesUseCase(IAnomalyDetector anomalyDetector) {
        this.anomalyDetector = anomalyDetector;
    }

    public List<AnomalyReport> execute(List<TransactionModel> allTransactions,
                                       double dailyBudgetLimit,
                                       long nowMillis) {
        if (allTransactions == null || allTransactions.isEmpty()) {
            return Collections.emptyList();
        }
        double safeDailyLimit = dailyBudgetLimit > 0 ? dailyBudgetLimit : DEFAULT_DAILY_LIMIT;

        List<TransactionModel> validExpenses = filterValidExpenses(allTransactions);
        if (validExpenses.isEmpty()) {
            return Collections.emptyList();
        }

        int minPersonalTx = Math.max(1, anomalyDetector.getColdStartMinTransactions());
        boolean coldStart = validExpenses.size() < minPersonalTx;

        Map<String, Integer> sameDayCounts = computeSameDayCounts(validExpenses);
        Map<String, CategoryStats> categoryStatsMap = computeCategoryStats(validExpenses);

        long windowStart = nowMillis - EVALUATION_WINDOW_MILLIS;
        long windowEnd = nowMillis + FUTURE_TOLERANCE_MILLIS;

        List<AnomalyReport> anomalies = new ArrayList<>();
        Calendar cal = Calendar.getInstance();

        for (TransactionModel tx : validExpenses) {
            long ts = tx.getTimestamp().getTime();
            if (ts < windowStart || ts > windowEnd) {
                continue;
            }
            cal.setTimeInMillis(ts);
            String dayKey = dayKey(cal);
            int sameDayCount = sameDayCounts.containsKey(dayKey) ? sameDayCounts.get(dayKey) : 1;
            double catMean = resolveCategoryMean(tx, coldStart, categoryStatsMap);

            Result<AnomalyReport> evalResult = anomalyDetector.evaluate(
                    tx, catMean, safeDailyLimit, sameDayCount, coldStart
            );
            if (evalResult != null && evalResult.isSuccess()) {
                AnomalyReport report = evalResult.getData();
                if (report != null && report.isAnomalous()) {
                    anomalies.add(report);
                }
            }
        }

        Collections.sort(anomalies, (a, b) -> {
            int scoreCmp = Integer.compare(b.getAnomalyScore(), a.getAnomalyScore());
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            long ta = a.getTransaction() != null && a.getTransaction().getTimestamp() != null
                    ? a.getTransaction().getTimestamp().getTime() : 0L;
            long tb = b.getTransaction() != null && b.getTransaction().getTimestamp() != null
                    ? b.getTransaction().getTimestamp().getTime() : 0L;
            return Long.compare(tb, ta);
        });
        return anomalies;
    }

    public Result<AnomalyReport> evaluateLatest(TransactionModel targetTx,
                                              List<TransactionModel> history,
                                              double dailyBudgetLimit) {
        if (targetTx == null || targetTx.getTimestamp() == null) {
            return Result.error(
                    "Transaction and timestamp are required",
                    new IllegalArgumentException("Transaction and timestamp are required")
            );
        }
        double safeDailyLimit = dailyBudgetLimit > 0 ? dailyBudgetLimit : DEFAULT_DAILY_LIMIT;

        List<TransactionModel> combined = new ArrayList<>();
        if (history != null) {
            combined.addAll(filterValidExpenses(history));
        }
        boolean alreadyPresent = false;
        for (TransactionModel existing : combined) {
            if (existing.getId() > 0 && existing.getId() == targetTx.getId()) {
                alreadyPresent = true;
                break;
            }
        }
        if (!alreadyPresent) {
            combined.add(targetTx);
        }

        int minPersonalTx = Math.max(1, anomalyDetector.getColdStartMinTransactions());
        boolean coldStart = combined.size() < minPersonalTx;
        Map<String, Integer> sameDayCounts = computeSameDayCounts(combined);
        Map<String, CategoryStats> categoryStatsMap = computeCategoryStats(combined);

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(targetTx.getTimestamp().getTime());
        String key = dayKey(cal);
        int sameDayCount = sameDayCounts.containsKey(key) ? sameDayCounts.get(key) : 1;
        double catMean = resolveCategoryMean(targetTx, coldStart, categoryStatsMap);

        return anomalyDetector.evaluate(targetTx, catMean, safeDailyLimit, sameDayCount, coldStart);
    }

    private double resolveCategoryMean(TransactionModel tx,
                                       boolean coldStart,
                                       Map<String, CategoryStats> categoryStatsMap) {
        if (!coldStart) {
            String catKey = normalizeCategoryKey(tx.getCategory());
            CategoryStats stats = categoryStatsMap.get(catKey);
            if (stats != null && stats.count >= 2) {
                double leaveOneOut = (stats.sum - tx.getAmount()) / (stats.count - 1);
                if (leaveOneOut >= 1.0) {
                    return leaveOneOut;
                }
            }
        }
        return anomalyDetector.getPriorCategoryMean(tx.getCategory());
    }

    private static List<TransactionModel> filterValidExpenses(List<TransactionModel> transactions) {
        List<TransactionModel> out = new ArrayList<>();
        for (TransactionModel tx : transactions) {
            if (tx != null && !tx.isDeleted() && tx.getTimestamp() != null
                    && "EXPENSE".equalsIgnoreCase(tx.getType())) {
                out.add(tx);
            }
        }
        return out;
    }

    private static Map<String, Integer> computeSameDayCounts(List<TransactionModel> expenses) {
        Map<String, Integer> counts = new HashMap<>();
        Calendar cal = Calendar.getInstance();
        for (TransactionModel tx : expenses) {
            cal.setTimeInMillis(tx.getTimestamp().getTime());
            String key = dayKey(cal);
            Integer prev = counts.get(key);
            counts.put(key, prev == null ? 1 : prev + 1);
        }
        return counts;
    }

    private static Map<String, CategoryStats> computeCategoryStats(List<TransactionModel> expenses) {
        Map<String, CategoryStats> map = new HashMap<>();
        for (TransactionModel tx : expenses) {
            String catKey = normalizeCategoryKey(tx.getCategory());
            CategoryStats stats = map.get(catKey);
            if (stats == null) {
                stats = new CategoryStats();
                map.put(catKey, stats);
            }
            stats.sum += Math.max(0.0, tx.getAmount());
            stats.count += 1;
        }
        return map;
    }

    private static String normalizeCategoryKey(String category) {
        if (category == null || category.trim().isEmpty()) {
            return "other";
        }
        return category.trim().toLowerCase(Locale.ROOT);
    }

    private static String dayKey(Calendar cal) {
        return cal.get(Calendar.YEAR) + "-" + cal.get(Calendar.MONTH) + "-" + cal.get(Calendar.DAY_OF_MONTH);
    }

    private static final class CategoryStats {
        double sum = 0.0;
        int count = 0;
    }
}
