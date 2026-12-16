package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AiQueryResponse;
import com.example.expensetracker.core.domain.model.AiQueryResponse.Source;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.model.IntentPrediction;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.SpendingForecast;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.core.domain.repository.IIntentClassifier;
import com.example.expensetracker.core.domain.usecase.ConversationalQueryDetector.ConversationType;
import com.example.expensetracker.core.domain.usecase.VietnameseEntityExtractor.TimeRange;

import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.inject.Inject;

/**
 * Dual-threshold Hybrid AI orchestrator with conversational pre-routing:
 * - Conversational queries (emotions, greetings, purchase/meal advice): Gemini Multi-turn if allowed & reachable,
 *   otherwise OfflineCompanionResponder (Source.OFFLINE_COMPANION).
 * - Statistical financial queries: >= 0.65 runs Local TFLite + real Room DB facts (< 1ms).
 * - [0.45, 0.65): Prefer Gemini Cloud only if allowCloudFallback is enabled & reachable, otherwise Local TFLite offline.
 * - < 0.45 or OUT_OF_SCOPE: Gemini Cloud if allowCloudFallback is enabled & reachable, otherwise offline fallback.
 */
public class AnalyzeFinancialQueryUseCase {

    public static final float MEDIUM_CONFIDENCE_THRESHOLD = 0.45f;

    private final IIntentClassifier intentClassifier;
    private final DetectSpendingAnomaliesUseCase detectAnomaliesUseCase;
    private final ForecastMonthlySpendingUseCase forecastUseCase;
    private final SendAiChatPromptUseCase sendAiChatPromptUseCase;
    private final PiggyPersonaFormatter formatter;
    private final OfflineCompanionResponder offlineCompanionResponder;

    public AnalyzeFinancialQueryUseCase(IIntentClassifier intentClassifier,
                                        DetectSpendingAnomaliesUseCase detectAnomaliesUseCase,
                                        ForecastMonthlySpendingUseCase forecastUseCase,
                                        SendAiChatPromptUseCase sendAiChatPromptUseCase,
                                        PiggyPersonaFormatter formatter) {
        this(
                intentClassifier,
                detectAnomaliesUseCase,
                forecastUseCase,
                sendAiChatPromptUseCase,
                formatter,
                new OfflineCompanionResponder(formatter)
        );
    }

    @Inject
    public AnalyzeFinancialQueryUseCase(IIntentClassifier intentClassifier,
                                        DetectSpendingAnomaliesUseCase detectAnomaliesUseCase,
                                        ForecastMonthlySpendingUseCase forecastUseCase,
                                        SendAiChatPromptUseCase sendAiChatPromptUseCase,
                                        PiggyPersonaFormatter formatter,
                                        OfflineCompanionResponder offlineCompanionResponder) {
        this.intentClassifier = intentClassifier;
        this.detectAnomaliesUseCase = detectAnomaliesUseCase;
        this.forecastUseCase = forecastUseCase;
        this.sendAiChatPromptUseCase = sendAiChatPromptUseCase;
        this.formatter = formatter;
        this.offlineCompanionResponder = offlineCompanionResponder != null
                ? offlineCompanionResponder
                : new OfflineCompanionResponder(formatter);
    }

    public AiQueryResponse execute(QueryContext ctx) {
        if (ctx == null || ctx.query == null || ctx.query.trim().isEmpty()) {
            PiggyTone tone = ctx != null ? ctx.tone : PiggyTone.GENZ_PLAYFUL;
            return new AiQueryResponse(
                    formatter.formatOfflineFallback(tone),
                    Source.OFFLINE_FALLBACK,
                    FinancialIntent.OUT_OF_SCOPE,
                    0f,
                    0L,
                    tone
            );
        }

        // Conversational Guard: route greetings, empathy, purchase/meal advice away from template stats.
        ConversationType conversationType = ctx.forceCloud
                ? ConversationType.NONE
                : ConversationalQueryDetector.detect(ctx.query);
        if (conversationType != ConversationType.NONE) {
            if (ctx.allowCloudFallback) {
                AiQueryResponse cloud = tryCloudReply(ctx, FinancialIntent.OUT_OF_SCOPE, 0f);
                if (cloud != null) {
                    return cloud;
                }
            }
            return offlineCompanionReply(ctx, conversationType, 0L);
        }

        IntentPrediction prediction = classifySafely(ctx.query);
        FinancialIntent intent = prediction != null ? prediction.getIntent() : FinancialIntent.OUT_OF_SCOPE;
        float confidence = prediction != null ? prediction.getConfidence() : 0f;
        long latencyMs = prediction != null ? prediction.getLatencyMs() : 0L;
        float highThreshold = Math.max(MEDIUM_CONFIDENCE_THRESHOLD, intentClassifier.getConfidenceThreshold());
        boolean highConfidenceValid = intent != FinancialIntent.OUT_OF_SCOPE && confidence >= highThreshold;
        boolean mediumConfidenceValid = intent != FinancialIntent.OUT_OF_SCOPE && confidence >= MEDIUM_CONFIDENCE_THRESHOLD;

        if (ctx.forceCloud) {
            AiQueryResponse cloud = tryCloudReply(ctx, intent, confidence);
            if (cloud != null) {
                return cloud;
            }
            if (mediumConfidenceValid) {
                return localReply(ctx, intent, confidence, latencyMs);
            }
            return offlineFallback(ctx, intent, confidence, latencyMs);
        }

        if (highConfidenceValid) {
            return localReply(ctx, intent, confidence, latencyMs);
        }

        if (mediumConfidenceValid) {
            if (ctx.allowCloudFallback) {
                AiQueryResponse cloud = tryCloudReply(ctx, intent, confidence);
                if (cloud != null) {
                    return cloud;
                }
            }
            return localReply(ctx, intent, confidence, latencyMs);
        }

        if (ctx.allowCloudFallback) {
            AiQueryResponse cloud = tryCloudReply(ctx, intent, confidence);
            if (cloud != null) {
                return cloud;
            }
        }

        return offlineFallback(ctx, intent, confidence, latencyMs);
    }

    private AiQueryResponse localReply(QueryContext ctx,
                                       FinancialIntent intent,
                                       float confidence,
                                       long latencyMs) {
        String localReply = buildLocalDbReply(ctx, intent);
        return new AiQueryResponse(localReply, Source.LOCAL_TFLITE, intent, confidence, latencyMs, ctx.tone);
    }

    private AiQueryResponse offlineFallback(QueryContext ctx,
                                            FinancialIntent intent,
                                            float confidence,
                                            long latencyMs) {
        return new AiQueryResponse(
                formatter.formatOfflineFallback(ctx.tone),
                Source.OFFLINE_FALLBACK,
                intent,
                confidence,
                latencyMs,
                ctx.tone
        );
    }

    private AiQueryResponse offlineCompanionReply(QueryContext ctx,
                                                  ConversationType convType,
                                                  long latencyMs) {
        long[] todayBounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.TODAY, ctx.nowMillis);
        PeriodStats todayStats = aggregatePeriod(ctx.transactions, todayBounds[0], todayBounds[1], null);
        double walletTotal = sumWallets(ctx.wallets);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(ctx.nowMillis);
        int hourOfDay = cal.get(Calendar.HOUR_OF_DAY);

        String reply = offlineCompanionResponder.respond(
                convType,
                ctx.tone,
                ctx.query,
                hourOfDay,
                todayStats.expense,
                ctx.dailyBudgetLimit,
                walletTotal,
                ctx.currencySymbol,
                ctx.currencyRate
        );
        return new AiQueryResponse(
                reply,
                Source.OFFLINE_COMPANION,
                FinancialIntent.OUT_OF_SCOPE,
                0f,
                latencyMs,
                ctx.tone
        );
    }

    private IntentPrediction classifySafely(String query) {
        try {
            Result<IntentPrediction> res = intentClassifier.classify(query);
            if (res != null && res.isSuccess()) {
                return res.getData();
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private AiQueryResponse tryCloudReply(QueryContext ctx, FinancialIntent intent, float confidence) {
        if (sendAiChatPromptUseCase == null || !sendAiChatPromptUseCase.isConfigured()) {
            return null;
        }
        String systemPrompt = formatter.buildCloudSystemPrompt(ctx.tone, buildFinancialSummaryContext(ctx));
        long startNs = System.nanoTime();
        Result<String> cloudRes = (ctx.recentHistory != null && !ctx.recentHistory.isEmpty())
                ? sendAiChatPromptUseCase.executeConversation(systemPrompt, ctx.recentHistory, ctx.query)
                : sendAiChatPromptUseCase.execute(systemPrompt, ctx.query);
        long cloudLatencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
        if (cloudRes != null && cloudRes.isSuccess()) {
            String text = cloudRes.getData();
            if (text != null && !text.trim().isEmpty()) {
                return new AiQueryResponse(text.trim(), Source.GEMINI_CLOUD, intent, confidence, cloudLatencyMs, ctx.tone);
            }
        }
        return null;
    }

    private String buildLocalDbReply(QueryContext ctx, FinancialIntent intent) {
        switch (intent) {
            case QUERY_TODAY_SUMMARY:
                return handleTodaySummary(ctx);
            case QUERY_PERIOD_TOTAL:
                return handlePeriodTotal(ctx);
            case QUERY_CATEGORY_SPEND:
                return handleCategorySpend(ctx);
            case QUERY_TOP_CATEGORY:
                return handleTopCategory(ctx);
            case CHECK_ANOMALY:
                return handleCheckAnomaly(ctx);
            case FORECAST_MONTH_END:
                return handleForecast(ctx);
            case WALLET_HEALTH:
                return formatter.formatWalletHealth(ctx.tone, ctx.wallets, ctx.currencySymbol, ctx.currencyRate);
            case STREAK_ADVICE:
                return handleStreakAdvice(ctx);
            case OUT_OF_SCOPE:
            default:
                return formatter.formatOfflineFallback(ctx.tone);
        }
    }

    private String handleTodaySummary(QueryContext ctx) {
        long[] bounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.TODAY, ctx.nowMillis);
        PeriodStats stats = aggregatePeriod(ctx.transactions, bounds[0], bounds[1], null);
        return formatter.formatTodaySummary(
                ctx.tone, stats.expense, stats.income, ctx.dailyBudgetLimit, ctx.currencySymbol, ctx.currencyRate
        );
    }

    private String handlePeriodTotal(QueryContext ctx) {
        TimeRange range = VietnameseEntityExtractor.extractTimeRange(ctx.query, TimeRange.THIS_MONTH);
        long[] bounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(range, ctx.nowMillis);
        PeriodStats stats = aggregatePeriod(ctx.transactions, bounds[0], bounds[1], null);
        return formatter.formatPeriodTotal(
                ctx.tone,
                VietnameseEntityExtractor.timeRangeLabel(range),
                stats.expense,
                stats.income,
                stats.txCount,
                ctx.currencySymbol,
                ctx.currencyRate
        );
    }

    private String handleCategorySpend(QueryContext ctx) {
        TimeRange range = VietnameseEntityExtractor.extractTimeRange(ctx.query, TimeRange.THIS_MONTH);
        long[] bounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(range, ctx.nowMillis);
        String targetCategory = VietnameseEntityExtractor.extractCategory(ctx.query, ctx.categories);
        if (targetCategory == null) {
            return handleTopCategory(ctx);
        }
        PeriodStats allStats = aggregatePeriod(ctx.transactions, bounds[0], bounds[1], null);
        PeriodStats catStats = aggregatePeriod(ctx.transactions, bounds[0], bounds[1], targetCategory);
        double sharePct = allStats.expense > 0.0 ? (catStats.expense / allStats.expense) * 100.0 : 0.0;
        return formatter.formatCategorySpend(
                ctx.tone,
                targetCategory,
                VietnameseEntityExtractor.timeRangeLabel(range),
                catStats.expense,
                catStats.expenseCount,
                sharePct,
                ctx.currencySymbol,
                ctx.currencyRate
        );
    }

    private String handleTopCategory(QueryContext ctx) {
        TimeRange range = VietnameseEntityExtractor.extractTimeRange(ctx.query, TimeRange.THIS_MONTH);
        long[] bounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(range, ctx.nowMillis);
        Map<String, Double> perCat = new HashMap<>();
        double totalExpense = 0.0;

        for (TransactionModel tx : ctx.transactions) {
            if (!isInWindow(tx, bounds[0], bounds[1]) || !"EXPENSE".equalsIgnoreCase(tx.getType())) {
                continue;
            }
            String catName = (tx.getCategory() != null && !tx.getCategory().trim().isEmpty())
                    ? tx.getCategory().trim()
                    : "Other";
            double amt = Math.max(0.0, tx.getAmount());
            totalExpense += amt;
            Double prev = perCat.get(catName);
            perCat.put(catName, (prev == null ? 0.0 : prev) + amt);
        }

        String topCat = null;
        double topAmt = 0.0;
        for (Map.Entry<String, Double> entry : perCat.entrySet()) {
            if (entry.getValue() > topAmt) {
                topAmt = entry.getValue();
                topCat = entry.getKey();
            }
        }
        return formatter.formatTopCategory(
                ctx.tone,
                VietnameseEntityExtractor.timeRangeLabel(range),
                topCat,
                topAmt,
                totalExpense,
                ctx.currencySymbol,
                ctx.currencyRate
        );
    }

    private String handleCheckAnomaly(QueryContext ctx) {
        List<AnomalyReport> reports = detectAnomaliesUseCase.execute(
                ctx.transactions, ctx.dailyBudgetLimit, ctx.nowMillis
        );
        boolean coldStart = countExpenses(ctx.transactions) < 5;
        if (!reports.isEmpty()) {
            coldStart = reports.get(0).isColdStartBaseline();
        }
        return formatter.formatAnomalySummary(ctx.tone, reports, coldStart, ctx.currencySymbol, ctx.currencyRate);
    }

    private String handleForecast(QueryContext ctx) {
        SpendingForecast forecast = forecastUseCase.execute(
                ctx.transactions, ctx.dailyBudgetLimit, ctx.nowMillis
        );
        return formatter.formatForecast(ctx.tone, forecast, ctx.currencySymbol, ctx.currencyRate);
    }

    private String handleStreakAdvice(QueryContext ctx) {
        long[] todayBounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.TODAY, ctx.nowMillis);
        PeriodStats todayStats = aggregatePeriod(ctx.transactions, todayBounds[0], todayBounds[1], null);
        return formatter.formatStreakAdvice(
                ctx.tone,
                ctx.streakDays,
                ctx.totalSafeDays,
                todayStats.expense,
                ctx.dailyBudgetLimit,
                ctx.currencySymbol,
                ctx.currencyRate
        );
    }

    private String buildFinancialSummaryContext(QueryContext ctx) {
        long[] todayBounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.TODAY, ctx.nowMillis);
        PeriodStats todayStats = aggregatePeriod(ctx.transactions, todayBounds[0], todayBounds[1], null);
        long[] monthBounds = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.THIS_MONTH, ctx.nowMillis);
        PeriodStats monthStats = aggregatePeriod(ctx.transactions, monthBounds[0], monthBounds[1], null);
        SpendingForecast forecast = forecastUseCase.execute(ctx.transactions, ctx.dailyBudgetLimit, ctx.nowMillis);
        double walletTotal = sumWallets(ctx.wallets);

        return String.format(
                Locale.US,
                "Chi hôm nay=%s, Hạn mức ngày=%s, Chi tháng này=%s, Dự báo cuối tháng=%s, Tổng ví=%s, Streak=%d ngày.",
                PiggyPersonaFormatter.formatAmount(todayStats.expense, ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(ctx.dailyBudgetLimit, ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(monthStats.expense, ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(forecast.getProjectedMonthEndSpent(), ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(walletTotal, ctx.currencySymbol, ctx.currencyRate),
                ctx.streakDays
        );
    }

    private static double sumWallets(List<WalletModel> wallets) {
        double walletTotal = 0.0;
        if (wallets != null) {
            for (WalletModel w : wallets) {
                if (w != null) {
                    walletTotal += w.getBalance();
                }
            }
        }
        return walletTotal;
    }

    private static PeriodStats aggregatePeriod(List<TransactionModel> transactions,
                                               long startMillis,
                                               long endMillis,
                                               String categoryFilter) {
        PeriodStats stats = new PeriodStats();
        for (TransactionModel tx : transactions) {
            if (!isInWindow(tx, startMillis, endMillis)) {
                continue;
            }
            if (categoryFilter != null) {
                String txCat = tx.getCategory() != null ? tx.getCategory().trim() : "";
                if (!txCat.equalsIgnoreCase(categoryFilter)) {
                    continue;
                }
            }
            stats.txCount++;
            double amt = Math.max(0.0, tx.getAmount());
            if ("INCOME".equalsIgnoreCase(tx.getType())) {
                stats.income += amt;
            } else if ("EXPENSE".equalsIgnoreCase(tx.getType())) {
                stats.expense += amt;
                stats.expenseCount++;
            }
        }
        return stats;
    }

    private static boolean isInWindow(TransactionModel tx, long startMillis, long endMillis) {
        if (tx == null || tx.isDeleted() || tx.getTimestamp() == null) {
            return false;
        }
        long ts = tx.getTimestamp().getTime();
        return ts >= startMillis && ts <= endMillis;
    }

    private static int countExpenses(List<TransactionModel> transactions) {
        int count = 0;
        for (TransactionModel tx : transactions) {
            if (tx != null && !tx.isDeleted() && "EXPENSE".equalsIgnoreCase(tx.getType())) {
                count++;
            }
        }
        return count;
    }

    private static final class PeriodStats {
        double expense = 0.0;
        double income = 0.0;
        int txCount = 0;
        int expenseCount = 0;
    }

    public static final class QueryContext {
        final String query;
        final PiggyTone tone;
        final boolean forceCloud;
        final boolean allowCloudFallback;
        final String currencySymbol;
        final double currencyRate;
        final List<TransactionModel> transactions;
        final List<WalletModel> wallets;
        final List<CategoryModel> categories;
        final List<ChatTurn> recentHistory;
        final double dailyBudgetLimit;
        final int streakDays;
        final int totalSafeDays;
        final long nowMillis;

        private QueryContext(Builder b) {
            this.query = b.query;
            this.tone = b.tone != null ? b.tone : PiggyTone.GENZ_PLAYFUL;
            this.forceCloud = b.forceCloud;
            this.allowCloudFallback = b.allowCloudFallback;
            this.currencySymbol = (b.currencySymbol != null && !b.currencySymbol.trim().isEmpty())
                    ? b.currencySymbol : "₫";
            this.currencyRate = b.currencyRate > 0 ? b.currencyRate : 1.0;
            this.transactions = b.transactions != null ? b.transactions : Collections.emptyList();
            this.wallets = b.wallets != null ? b.wallets : Collections.emptyList();
            this.categories = b.categories != null ? b.categories : Collections.emptyList();
            this.recentHistory = b.recentHistory != null ? b.recentHistory : Collections.emptyList();
            this.dailyBudgetLimit = b.dailyBudgetLimit > 0 ? b.dailyBudgetLimit : 100_000.0;
            this.streakDays = b.streakDays;
            this.totalSafeDays = b.totalSafeDays;
            this.nowMillis = b.nowMillis > 0 ? b.nowMillis : System.currentTimeMillis();
        }

        public static final class Builder {
            private String query;
            private PiggyTone tone = PiggyTone.GENZ_PLAYFUL;
            private boolean forceCloud = false;
            private boolean allowCloudFallback = false;
            private String currencySymbol = "₫";
            private double currencyRate = 1.0;
            private List<TransactionModel> transactions;
            private List<WalletModel> wallets;
            private List<CategoryModel> categories;
            private List<ChatTurn> recentHistory;
            private double dailyBudgetLimit = 100_000.0;
            private int streakDays = 0;
            private int totalSafeDays = 0;
            private long nowMillis = 0L;

            public Builder query(String query) { this.query = query; return this; }
            public Builder tone(PiggyTone tone) { this.tone = tone; return this; }
            public Builder forceCloud(boolean forceCloud) { this.forceCloud = forceCloud; return this; }
            public Builder allowCloudFallback(boolean allowCloudFallback) { this.allowCloudFallback = allowCloudFallback; return this; }
            public Builder currencySymbol(String currencySymbol) { this.currencySymbol = currencySymbol; return this; }
            public Builder currencyRate(double currencyRate) { this.currencyRate = currencyRate; return this; }
            public Builder transactions(List<TransactionModel> transactions) { this.transactions = transactions; return this; }
            public Builder wallets(List<WalletModel> wallets) { this.wallets = wallets; return this; }
            public Builder categories(List<CategoryModel> categories) { this.categories = categories; return this; }
            public Builder recentHistory(List<ChatTurn> recentHistory) { this.recentHistory = recentHistory; return this; }
            public Builder dailyBudgetLimit(double dailyBudgetLimit) { this.dailyBudgetLimit = dailyBudgetLimit; return this; }
            public Builder streakDays(int streakDays) { this.streakDays = streakDays; return this; }
            public Builder totalSafeDays(int totalSafeDays) { this.totalSafeDays = totalSafeDays; return this; }
            public Builder nowMillis(long nowMillis) { this.nowMillis = nowMillis; return this; }

            public QueryContext build() {
                return new QueryContext(this);
            }
        }
    }
}
