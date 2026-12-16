package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.repository.IAnomalyDetector;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

public class DetectSpendingAnomaliesUseCaseTest {

    private IAnomalyDetector anomalyDetector;
    private DetectSpendingAnomaliesUseCase useCase;

    @Before
    public void setUp() {
        anomalyDetector = mock(IAnomalyDetector.class);
        when(anomalyDetector.getColdStartMinTransactions()).thenReturn(5);
        when(anomalyDetector.getPriorCategoryMean("Food")).thenReturn(55_000.0);
        useCase = new DetectSpendingAnomaliesUseCase(anomalyDetector);
    }

    @Test
    public void usesColdStartPriorMeanWhenFewerThanFiveExpensesExist() {
        long now = millisOf(2026, Calendar.DECEMBER, 1, 14);
        TransactionModel spike = tx(1, "Food", 450_000, now);
        TransactionModel normal = tx(2, "Food", 50_000, now - 86_400_000L);

        when(anomalyDetector.evaluate(eq(spike), eq(55_000.0), eq(100_000.0), eq(1), eq(true)))
                .thenReturn(Result.success(new AnomalyReport(
                        spike, 88, 2.2, 0.41, true, AnomalyReason.SPIKE_VS_CATEGORY, true, 1L
                )));
        when(anomalyDetector.evaluate(eq(normal), eq(55_000.0), eq(100_000.0), eq(1), eq(true)))
                .thenReturn(Result.success(new AnomalyReport(
                        normal, 12, 0.08, 0.41, false, AnomalyReason.NORMAL, true, 1L
                )));

        List<AnomalyReport> reports = useCase.execute(Arrays.asList(spike, normal), 100_000.0, now);

        assertEquals(1, reports.size());
        assertTrue(reports.get(0).isColdStartBaseline());
        assertEquals(88, reports.get(0).getAnomalyScore());
        verify(anomalyDetector).evaluate(spike, 55_000.0, 100_000.0, 1, true);
    }

    @Test
    public void usesLeaveOneOutPersonalMeanAndSortsDescendingByScoreWhenPersonalized() {
        long now = millisOf(2026, Calendar.DECEMBER, 1, 18);
        TransactionModel f1 = tx(1, "Food", 40_000, now - 4 * 86_400_000L);
        TransactionModel f2 = tx(2, "Food", 50_000, now - 3 * 86_400_000L);
        TransactionModel f3 = tx(3, "Food", 60_000, now - 2 * 86_400_000L);
        TransactionModel f4 = tx(4, "Food", 50_000, now - 86_400_000L);
        TransactionModel spike = tx(5, "Food", 500_000, now);

        // Personalized (5 >= 5). For spike, leave-one-out mean of the other 4 Food txs = (40+50+60+50)/4 = 50,000
        when(anomalyDetector.evaluate(any(), anyDouble(), anyDouble(), anyInt(), anyBoolean()))
                .thenAnswer(inv -> {
                    TransactionModel argTx = inv.getArgument(0);
                    boolean cold = inv.getArgument(4);
                    if (argTx.getId() == 5) {
                        return Result.success(new AnomalyReport(
                                argTx, 96, 5.0, 0.41, true, AnomalyReason.SPIKE_VS_CATEGORY, cold, 1L
                        ));
                    }
                    if (argTx.getId() == 3) {
                        return Result.success(new AnomalyReport(
                                argTx, 64, 0.5, 0.41, true, AnomalyReason.OVER_DAILY_LIMIT, cold, 1L
                        ));
                    }
                    return Result.success(new AnomalyReport(
                            argTx, 10, 0.05, 0.41, false, AnomalyReason.NORMAL, cold, 1L
                    ));
                });

        List<AnomalyReport> reports = useCase.execute(Arrays.asList(f1, f2, f3, f4, spike), 100_000.0, now);

        assertEquals(2, reports.size());
        assertEquals(96, reports.get(0).getAnomalyScore());
        assertEquals(64, reports.get(1).getAnomalyScore());
        assertFalse(reports.get(0).isColdStartBaseline());
        verify(anomalyDetector).evaluate(spike, 50_000.0, 100_000.0, 1, false);
    }

    private static TransactionModel tx(long id, String category, double amount, long millis) {
        return new TransactionModel.Builder()
                .id(id)
                .type("EXPENSE")
                .category(category)
                .amount(amount)
                .timestamp(new Date(millis))
                .build();
    }

    private static long millisOf(int year, int month, int day, int hour) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, month, day, hour, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}
