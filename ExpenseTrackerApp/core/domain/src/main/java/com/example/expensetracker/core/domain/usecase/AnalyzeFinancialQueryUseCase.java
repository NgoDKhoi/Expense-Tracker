package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AiQueryResponse;
import com.example.expensetracker.core.domain.model.AiQueryResponse.Source;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.model.IntentPrediction;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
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
 * Unified Smart-Router Hybrid AI orchestrator:
 * - Conversational queries (emotions, greetings, purchase/meal advice): Gemini Multi-turn when reachable,
 *   otherwise OfflineCompanionResponder (Source.OFFLINE_COMPANION).
 * - Statistical financial queries: >= 0.65 runs Local TFLite + real Room DB facts (< 1ms).
 * - [0.45, 0.65): Prefer Gemini Cloud when reachable, otherwise Local TFLite offline.
 * - < 0.45 or OUT_OF_SCOPE (including Loans queries): Gemini Cloud with live Loan context,
 *   otherwise Offline Fallback.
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

        // 1. Conversational & What-If Guard: route greetings, empathy, what-if spending, purchase/meal advice away from template stats.
        ConversationType conversationType = ConversationalQueryDetector.detect(ctx.query);
        if (conversationType != ConversationType.NONE) {
            CloudAttempt cloud = tryCloudReply(ctx, FinancialIntent.OUT_OF_SCOPE, 0f);
            if (cloud.response != null) {
                return cloud.response;
            }
            return offlineCompanionReply(ctx, conversationType, 0L);
        }

        // 2. Loans Fast-Path: handle Ký gửi questions offline in <1ms even while 9-class model assets are upgrading to 10-class.
        IntentPrediction prediction = classifySafely(ctx.query);
        FinancialIntent intent = prediction != null ? prediction.getIntent() : FinancialIntent.OUT_OF_SCOPE;
        float confidence = prediction != null ? prediction.getConfidence() : 0f;
        long latencyMs = prediction != null ? prediction.getLatencyMs() : 0L;
        if (ConversationalQueryDetector.isLoansQuery(ctx.query) && intent != FinancialIntent.QUERY_LOANS) {
            return localReply(ctx, FinancialIntent.QUERY_LOANS, Math.max(confidence, 0.95f), latencyMs);
        }

        float highThreshold = Math.max(MEDIUM_CONFIDENCE_THRESHOLD, intentClassifier.getConfidenceThreshold());
        boolean highConfidenceValid = intent != FinancialIntent.OUT_OF_SCOPE && confidence >= highThreshold;
        boolean mediumConfidenceValid = intent != FinancialIntent.OUT_OF_SCOPE && confidence >= MEDIUM_CONFIDENCE_THRESHOLD;

        if (highConfidenceValid) {
            return localReply(ctx, intent, confidence, latencyMs);
        }

        // 3. Short-Query Safety Net: recover concise 2-6 word Messenger queries when TFLite hesitates.
        FinancialIntent shortMetric = ConversationalQueryDetector.detectShortMetricFallback(ctx.query);
        if (shortMetric != null) {
            return localReply(ctx, shortMetric, Math.max(confidence, highThreshold), latencyMs);
        }

        if (mediumConfidenceValid) {
            CloudAttempt cloud = tryCloudReply(ctx, intent, confidence);
            if (cloud.response != null) {
                return cloud.response;
            }
            return localReply(ctx, intent, confidence, latencyMs);
        }

        CloudAttempt cloud = tryCloudReply(ctx, intent, confidence);
        if (cloud.response != null) {
            return cloud.response;
        }

        return offlineFallback(ctx, intent, confidence, latencyMs, cloud.errorCode);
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
                                            long latencyMs,
                                            String cloudErrorCode) {
        return new AiQueryResponse(
                formatter.formatGeminiErrorFallback(ctx.tone, cloudErrorCode),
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

    private CloudAttempt tryCloudReply(QueryContext ctx, FinancialIntent intent, float confidence) {
        if (sendAiChatPromptUseCase == null || !sendAiChatPromptUseCase.isConfigured()) {
            return new CloudAttempt(null, "GEMINI_NOT_CONFIGURED");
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
                return new CloudAttempt(
                        new AiQueryResponse(text.trim(), Source.GEMINI_CLOUD, intent, confidence, cloudLatencyMs, ctx.tone),
                        null
                );
            }
            return new CloudAttempt(null, "EMPTY_RESPONSE");
        }
        String errorCode = cloudRes != null ? cloudRes.getMessage() : "NETWORK_ERROR";
        return new CloudAttempt(null, errorCode);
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
            case QUERY_LOANS:
                return formatter.formatLoansSummary(ctx.tone, ctx.loans, ctx.nowMillis, ctx.currencySymbol, ctx.currencyRate);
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

        String base = String.format(
                Locale.US,
                "Chi hôm nay=%s, Hạn mức ngày=%s, Chi tháng này=%s, Dự báo cuối tháng=%s, Tổng ví=%s, Streak=%d ngày.",
                PiggyPersonaFormatter.formatAmount(todayStats.expense, ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(ctx.dailyBudgetLimit, ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(monthStats.expense, ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(forecast.getProjectedMonthEndSpent(), ctx.currencySymbol, ctx.currencyRate),
                PiggyPersonaFormatter.formatAmount(walletTotal, ctx.currencySymbol, ctx.currencyRate),
                ctx.streakDays
        );
        String loansSummary = buildOpenLoansSummary(ctx);
        return loansSummary.isEmpty() ? base : base + " " + loansSummary;
    }

    private static String buildOpenLoansSummary(QueryContext ctx) {
        if (ctx.loans == null || ctx.loans.isEmpty()) {
            return "";
        }
        double openLendTotal = 0.0;
        double openBorrowTotal = 0.0;
        int overdueCount = 0;
        StringBuilder details = new StringBuilder();
        int detailCount = 0;

        for (LoanModel loan : ctx.loans) {
            if (loan == null || loan.isDeleted() || loan.getStatus() != LoanStatus.OPEN) {
                continue;
            }
            double remaining = Math.max(0.0, loan.getAmount() - loan.getPaidAmount());
            if (remaining <= 0.0) {
                continue;
            }
            boolean isLend = loan.getType() == null || loan.getType() == LoanType.LEND;
            if (isLend) {
                openLendTotal += remaining;
            } else {
                openBorrowTotal += remaining;
            }
            boolean overdue = loan.getDueDateMillis() > 0 && ctx.nowMillis > loan.getDueDateMillis();
            if (overdue) {
                overdueCount++;
            }
            if (detailCount < 5) {
                if (detailCount > 0) {
                    details.append("; ");
                }
                String name = (loan.getCounterpartyName() != null && !loan.getCounterpartyName().trim().isEmpty())
                        ? loan.getCounterpartyName().trim()
                        : "?";
                details.append(name)
                        .append(": ")
                        .append(isLend ? "cho mượn " : "mượn ")
                        .append(PiggyPersonaFormatter.formatAmount(remaining, ctx.currencySymbol, ctx.currencyRate));
                if (overdue) {
                    long lateDays = Math.max(1L, (ctx.nowMillis - loan.getDueDateMillis()) / 86_400_000L);
                    details.append(" (quá hạn ").append(lateDays).append(" ngày)");
                }
                detailCount++;
            }
        }

        if (detailCount == 0) {
            return "";
        }
        return String.format(
                Locale.US,
                "Ký gửi đang mở: Cho mượn=%s (%d khoản quá hạn), Đang mượn=%s. Chi tiết: %s.",
                PiggyPersonaFormatter.formatAmount(openLendTotal, ctx.currencySymbol, ctx.currencyRate),
                overdueCount,
                PiggyPersonaFormatter.formatAmount(openBorrowTotal, ctx.currencySymbol, ctx.currencyRate),
                details.toString()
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

    private static final class CloudAttempt {
        final AiQueryResponse response;
        final String errorCode;

        CloudAttempt(AiQueryResponse response, String errorCode) {
            this.response = response;
            this.errorCode = errorCode;
        }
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
        final String currencySymbol;
        final double currencyRate;
        final List<TransactionModel> transactions;
        final List<WalletModel> wallets;
        final List<CategoryModel> categories;
        final List<LoanModel> loans;
        final List<ChatTurn> recentHistory;
        final double dailyBudgetLimit;
        final int streakDays;
        final int totalSafeDays;
        final long nowMillis;

        private QueryContext(Builder b) {
            this.query = b.query;
            this.tone = b.tone != null ? b.tone : PiggyTone.GENZ_PLAYFUL;
            this.currencySymbol = (b.currencySymbol != null && !b.currencySymbol.trim().isEmpty())
                    ? b.currencySymbol : "₫";
            this.currencyRate = b.currencyRate > 0 ? b.currencyRate : 1.0;
            this.transactions = b.transactions != null ? b.transactions : Collections.emptyList();
            this.wallets = b.wallets != null ? b.wallets : Collections.emptyList();
            this.categories = b.categories != null ? b.categories : Collections.emptyList();
            this.loans = b.loans != null ? b.loans : Collections.emptyList();
            this.recentHistory = b.recentHistory != null ? b.recentHistory : Collections.emptyList();
            this.dailyBudgetLimit = b.dailyBudgetLimit > 0 ? b.dailyBudgetLimit : 100_000.0;
            this.streakDays = b.streakDays;
            this.totalSafeDays = b.totalSafeDays;
            this.nowMillis = b.nowMillis > 0 ? b.nowMillis : System.currentTimeMillis();
        }

        public static final class Builder {
            private String query;
            private PiggyTone tone = PiggyTone.GENZ_PLAYFUL;
            private String currencySymbol = "₫";
            private double currencyRate = 1.0;
            private List<TransactionModel> transactions;
            private List<WalletModel> wallets;
            private List<CategoryModel> categories;
            private List<LoanModel> loans;
            private List<ChatTurn> recentHistory;
            private double dailyBudgetLimit = 100_000.0;
            private int streakDays = 0;
            private int totalSafeDays = 0;
            private long nowMillis = 0L;

            public Builder query(String query) { this.query = query; return this; }
            public Builder tone(PiggyTone tone) { this.tone = tone; return this; }
            public Builder currencySymbol(String currencySymbol) { this.currencySymbol = currencySymbol; return this; }
            public Builder currencyRate(double currencyRate) { this.currencyRate = currencyRate; return this; }
            public Builder transactions(List<TransactionModel> transactions) { this.transactions = transactions; return this; }
            public Builder wallets(List<WalletModel> wallets) { this.wallets = wallets; return this; }
            public Builder categories(List<CategoryModel> categories) { this.categories = categories; return this; }
            public Builder loans(List<LoanModel> loans) { this.loans = loans; return this; }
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
