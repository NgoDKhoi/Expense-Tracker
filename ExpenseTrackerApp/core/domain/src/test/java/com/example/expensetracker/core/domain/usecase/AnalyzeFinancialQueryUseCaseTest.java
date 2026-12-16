package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AiQueryResponse;
import com.example.expensetracker.core.domain.model.AiQueryResponse.Source;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.model.IntentPrediction;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.core.domain.repository.IAnomalyDetector;
import com.example.expensetracker.core.domain.repository.IIntentClassifier;
import com.example.expensetracker.core.domain.usecase.AnalyzeFinancialQueryUseCase.QueryContext;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.Random;

public class AnalyzeFinancialQueryUseCaseTest {

    private IIntentClassifier intentClassifier;
    private SendAiChatPromptUseCase sendAiChatPromptUseCase;
    private AnalyzeFinancialQueryUseCase analyzeUseCase;
    private long nowMillis;

    @Before
    public void setUp() {
        intentClassifier = mock(IIntentClassifier.class);
        when(intentClassifier.getConfidenceThreshold()).thenReturn(0.65f);

        IAnomalyDetector anomalyDetector = mock(IAnomalyDetector.class);
        when(anomalyDetector.getColdStartMinTransactions()).thenReturn(5);
        when(anomalyDetector.getPriorCategoryMean(anyString())).thenReturn(50_000.0);

        sendAiChatPromptUseCase = mock(SendAiChatPromptUseCase.class);

        analyzeUseCase = new AnalyzeFinancialQueryUseCase(
                intentClassifier,
                new DetectSpendingAnomaliesUseCase(anomalyDetector),
                new ForecastMonthlySpendingUseCase(),
                sendAiChatPromptUseCase,
                new PiggyPersonaFormatter(new Random(42L))
        );

        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.DECEMBER, 1, 14, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        nowMillis = cal.getTimeInMillis();
    }

    @Test
    public void highConfidenceIntentRunsLocalTfliteDirectlyWithoutCallingCloud() {
        when(intentClassifier.classify("Tháng này trà sữa hết bao nhiêu?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.QUERY_CATEGORY_SPEND, 0.96f, 12L, new float[9]
                )));

        QueryContext ctx = baseBuilder("Tháng này trà sữa hết bao nhiêu?").build();
        AiQueryResponse res = analyzeUseCase.execute(ctx);

        assertEquals(Source.LOCAL_TFLITE, res.getSource());
        assertEquals(FinancialIntent.QUERY_CATEGORY_SPEND, res.getIntent());
        assertEquals(12L, res.getLatencyMs());
        assertTrue(res.getReplyText().contains("Drink"));
        assertTrue(res.getReplyText().contains("45,000 ₫"));
        verify(sendAiChatPromptUseCase, never()).execute(anyString(), anyString());
    }

    @Test
    public void mediumConfidenceBetween45And65TriesCloudOnlineAndFallsBackToLocalWhenOffline() {
        when(intentClassifier.classify("Tháng này sắp ăn mì tôm chưa bồ ơi?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.FORECAST_MONTH_END, 0.566f, 14L, new float[9]
                )));

        // Case A: Offline / unconfigured Gemini -> seamless Local TFLite Forecast answer!
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(false);
        AiQueryResponse offlineRes = analyzeUseCase.execute(
                baseBuilder("Tháng này sắp ăn mì tôm chưa bồ ơi?").build()
        );
        assertEquals(Source.LOCAL_TFLITE, offlineRes.getSource());
        assertEquals(FinancialIntent.FORECAST_MONTH_END, offlineRes.getIntent());
        assertTrue(offlineRes.getReplyText().contains("3,100,000 ₫"));

        // Case B: Online & configured Gemini -> Hybrid automatically calls Gemini Cloud
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.execute(anyString(), anyString()))
                .thenReturn(Result.success("Cloud Gemini đã phân tích giúp bồ!"));
        AiQueryResponse cloudRes = analyzeUseCase.execute(
                baseBuilder("Tháng này sắp ăn mì tôm chưa bồ ơi?").build()
        );
        assertEquals(Source.GEMINI_CLOUD, cloudRes.getSource());
        assertEquals("Cloud Gemini đã phân tích giúp bồ!", cloudRes.getReplyText());
    }

    @Test
    public void loansQuestionRunsLocallyFastPathAndOpenCloudQuestionReceivesLoansContext() {
        LoanModel overdueLoan = new LoanModel();
        overdueLoan.setId(1L);
        overdueLoan.setType(LoanType.LEND);
        overdueLoan.setStatus(LoanStatus.OPEN);
        overdueLoan.setCounterpartyName("Lan");
        overdueLoan.setAmount(500_000);
        overdueLoan.setPaidAmount(100_000);
        overdueLoan.setDueDateMillis(nowMillis - 2 * 86_400_000L);

        // 1) Explicit loans query resolves locally via QUERY_LOANS even if 9-class TFLite returns OUT_OF_SCOPE
        when(intentClassifier.classify("Ai đang mượn tiền tôi?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.OUT_OF_SCOPE, 0.92f, 8L, new float[9]
                )));
        AiQueryResponse localLoansRes = analyzeUseCase.execute(
                baseBuilder("Ai đang mượn tiền tôi?")
                        .loans(Collections.singletonList(overdueLoan))
                        .build()
        );
        assertEquals(Source.LOCAL_TFLITE, localLoansRes.getSource());
        assertEquals(FinancialIntent.QUERY_LOANS, localLoansRes.getIntent());
        assertTrue(localLoansRes.getReplyText().contains("400,000 ₫"));
        assertTrue(localLoansRes.getReplyText().contains("Lan"));
        verify(sendAiChatPromptUseCase, never()).execute(anyString(), anyString());

        // 2) Open-ended non-loan query goes to Gemini Cloud with live Loans context
        when(intentClassifier.classify("Cuối tuần này nên cân đối ví thế nào?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.OUT_OF_SCOPE, 0.92f, 8L, new float[9]
                )));
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.execute(anyString(), anyString()))
                .thenReturn(Result.success("Lan đang mượn bạn 400,000 ₫ và đã quá hạn rồi đó, nhớ nhắc nhẹ nha!"));

        AiQueryResponse cloudRes = analyzeUseCase.execute(
                baseBuilder("Cuối tuần này nên cân đối ví thế nào?")
                        .loans(Collections.singletonList(overdueLoan))
                        .build()
        );
        assertEquals(Source.GEMINI_CLOUD, cloudRes.getSource());
        ArgumentCaptor<String> sysPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(sendAiChatPromptUseCase).execute(sysPromptCaptor.capture(), anyString());
        assertTrue(sysPromptCaptor.getValue().contains("Lan: cho mượn 400,000 ₫ (quá hạn 2 ngày)"));

        // 3) Unconfigured Gemini reports clear GEMINI_NOT_CONFIGURED message without stale mode wording
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(false);
        AiQueryResponse unconfiguredRes = analyzeUseCase.execute(
                baseBuilder("Cuối tuần này nên cân đối ví thế nào?")
                        .tone(PiggyTone.SAVAGE_ROAST)
                        .build()
        );
        assertEquals(Source.OFFLINE_FALLBACK, unconfiguredRes.getSource());
        assertTrue(unconfiguredRes.getReplyText().contains("GEMINI_API_KEY"));
        assertFalse(unconfiguredRes.getReplyText().contains("chưa bật Hybrid"));

        // 4) Rate-limited 429 & Busy 503 report specific messages (never blame Wi-Fi)
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.execute(anyString(), anyString()))
                .thenReturn(Result.error("HTTP_429", null));
        AiQueryResponse rateLimitedRes = analyzeUseCase.execute(
                baseBuilder("Cuối tuần này nên cân đối ví thế nào?")
                        .tone(PiggyTone.GENZ_PLAYFUL)
                        .build()
        );
        assertEquals(Source.OFFLINE_FALLBACK, rateLimitedRes.getSource());
        assertTrue(rateLimitedRes.getReplyText().contains("429"));

        when(sendAiChatPromptUseCase.execute(anyString(), anyString()))
                .thenReturn(Result.error("HTTP_503", null));
        AiQueryResponse busy503Res = analyzeUseCase.execute(
                baseBuilder("Cuối tuần này nên cân đối ví thế nào?")
                        .tone(PiggyTone.GENZ_PLAYFUL)
                        .build()
        );
        assertEquals(Source.OFFLINE_FALLBACK, busy503Res.getSource());
        assertTrue(busy503Res.getReplyText().contains("503"));
        assertFalse(busy503Res.getReplyText().contains("sóng mạng"));
    }

    @Test
    public void whatIfSpendingAndShortMessengerQueryWorkBothOnlineAndOffline() {
        // Offline what-if "tui tiêu thêm 10k nha" when today already spent 110k >= 100k limit
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(false);
        AiQueryResponse whatIfOffline = analyzeUseCase.execute(baseBuilder("tui tiêu thêm 10k nha").build());
        assertEquals(Source.OFFLINE_COMPANION, whatIfOffline.getSource());
        assertTrue(whatIfOffline.getReplyText().contains("10,000 ₫"));

        // Short Messenger query "nay hết bn" recovered by Short-Query Safety Net when TFLite hesitates
        when(intentClassifier.classify("nay hết bn"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.OUT_OF_SCOPE, 0.40f, 5L, new float[9]
                )));
        AiQueryResponse shortMetric = analyzeUseCase.execute(baseBuilder("nay hết bn").build());
        assertEquals(Source.LOCAL_TFLITE, shortMetric.getSource());
        assertEquals(FinancialIntent.QUERY_TODAY_SUMMARY, shortMetric.getIntent());
        assertTrue(shortMetric.getReplyText().contains("110,000 ₫"));
    }

    @Test
    public void walletHealthRunsLocalTfliteDirectlyInUnifiedHybrid() {
        when(intentClassifier.classify("Ví còn thở nổi không?"))
                .thenReturn(Result.success(new IntentPrediction(
                        FinancialIntent.WALLET_HEALTH, 0.99f, 8L, new float[9]
                )));
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);

        AiQueryResponse res = analyzeUseCase.execute(
                baseBuilder("Ví còn thở nổi không?")
                        .tone(PiggyTone.FORMAL)
                        .build()
        );
        assertEquals(Source.LOCAL_TFLITE, res.getSource());
        assertTrue(res.getReplyText().contains("500,000 ₫"));
        assertTrue(res.getReplyText().contains("Ví chính"));
        verify(sendAiChatPromptUseCase, never()).execute(anyString(), anyString());
    }

    @Test
    public void conversationalGuardRoutesToMultiTurnCloudOrOfflineCompanionAndSyncsCurrency() {
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(true);
        when(sendAiChatPromptUseCase.executeConversation(anyString(), anyList(), anyString()))
                .thenReturn(Result.success("Thở sâu cái nha bồ, Heo luôn ở đây nghe nè!"));

        // 1) Hybrid online + conversation history -> uses executeConversation
        AiQueryResponse cloudCompanion = analyzeUseCase.execute(
                baseBuilder("Hôm nay chạy deadline mệt quá")
                        .recentHistory(Collections.singletonList(new ChatTurn(ChatTurn.ROLE_USER, "Hi Heo", nowMillis)))
                        .build()
        );
        assertEquals(Source.GEMINI_CLOUD, cloudCompanion.getSource());
        verify(sendAiChatPromptUseCase).executeConversation(anyString(), anyList(), anyString());

        // 2) Offline purchase decision -> uses OfflineCompanionResponder in USD!
        when(sendAiChatPromptUseCase.isConfigured()).thenReturn(false);
        AiQueryResponse offlineBuyUsd = analyzeUseCase.execute(
                baseBuilder("Có nên mua trà sữa $2 không?")
                        .currencySymbol("$")
                        .currencyRate(25_000.0)
                        .dailyBudgetLimit(250_000.0)
                        .build()
        );
        assertEquals(Source.OFFLINE_COMPANION, offlineBuyUsd.getSource());
        assertTrue(offlineBuyUsd.getReplyText().contains("$"));
        verify(intentClassifier, never()).classify("Có nên mua trà sữa $2 không?");
    }

    private QueryContext.Builder baseBuilder(String query) {
        TransactionModel drinkTx = new TransactionModel.Builder()
                .id(1)
                .type("EXPENSE")
                .category("Drink")
                .amount(45_000)
                .timestamp(new Date(nowMillis))
                .build();
        TransactionModel foodTx = new TransactionModel.Builder()
                .id(2)
                .type("EXPENSE")
                .category("Food")
                .amount(65_000)
                .timestamp(new Date(nowMillis))
                .build();
        WalletModel mainWallet = new WalletModel(1, "Ví chính", 500_000);
        mainWallet.setBalance(500_000);

        return new QueryContext.Builder()
                .query(query)
                .tone(PiggyTone.GENZ_PLAYFUL)
                .currencySymbol("₫")
                .dailyBudgetLimit(100_000)
                .streakDays(7)
                .totalSafeDays(15)
                .nowMillis(nowMillis)
                .transactions(Arrays.asList(drinkTx, foodTx))
                .wallets(Collections.singletonList(mainWallet))
                .categories(Arrays.asList(
                        new CategoryModel(1, "Food", "EXPENSE", "#4CAF50", "food"),
                        new CategoryModel(2, "Drink", "EXPENSE", "#FF9800", "drink")
                ));
    }
}
