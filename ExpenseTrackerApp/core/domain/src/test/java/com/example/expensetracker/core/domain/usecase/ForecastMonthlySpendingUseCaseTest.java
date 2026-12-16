package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.expensetracker.core.domain.model.SpendingForecast;
import com.example.expensetracker.core.domain.model.SpendingForecast.Status;
import com.example.expensetracker.core.domain.model.TransactionModel;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class ForecastMonthlySpendingUseCaseTest {

    private ForecastMonthlySpendingUseCase useCase;

    @Before
    public void setUp() {
        useCase = new ForecastMonthlySpendingUseCase();
    }

    @Test
    public void emptyTransactionsProduceSafeForecast() {
        long now = millisOf(2026, Calendar.DECEMBER, 10, 12);
        SpendingForecast result = useCase.execute(Collections.emptyList(), 100_000.0, now);

        assertEquals(0.0, result.getCurrentMonthSpent(), 0.01);
        assertEquals(0.0, result.getProjectedMonthEndSpent(), 0.01);
        assertEquals(3_100_000.0, result.getMonthlyBudget(), 0.01);
        assertEquals(31, result.getDaysInMonth());
        assertEquals(10, result.getDaysElapsed());
        assertNull(result.getEstimatedExceedDay());
        assertEquals(Status.SAFE, result.getStatus());
    }

    @Test
    public void overBudgetPaceComputesEstimatedExceedDayAndIgnoresIncomeOrDeleted() {
        long now = millisOf(2026, Calendar.NOVEMBER, 10, 18); // Nov has 30 days -> budget = 3,000,000
        List<TransactionModel> list = new ArrayList<>();

        // Recent 7 days expenses: 7 * 200,000 = 1,400,000 (rate = 200k/day)
        // Plus day 1 expense: 200,000 -> total currentMonthSpent = 1,600,000 (month avg = 160k/day)
        // Weighted burn rate = 0.6 * 200k + 0.4 * 160k = 184,000/day
        list.add(tx("EXPENSE", 200_000, millisOf(2026, Calendar.NOVEMBER, 1, 10), false));
        for (int day = 4; day <= 10; day++) {
            list.add(tx("EXPENSE", 200_000, millisOf(2026, Calendar.NOVEMBER, day, 12), false));
        }
        // Ignored records
        list.add(tx("INCOME", 15_000_000, millisOf(2026, Calendar.NOVEMBER, 5, 9), false));
        list.add(tx("EXPENSE", 9_000_000, millisOf(2026, Calendar.NOVEMBER, 6, 9), true));

        SpendingForecast forecast = useCase.execute(list, 100_000.0, now);

        assertEquals(1_600_000.0, forecast.getCurrentMonthSpent(), 0.01);
        assertEquals(184_000.0, forecast.getWeightedDailyBurnRate(), 0.01);
        assertEquals(1_600_000.0 + 184_000.0 * 20, forecast.getProjectedMonthEndSpent(), 0.01);
        assertEquals(Status.OVER_BUDGET, forecast.getStatus());
        assertNotNull(forecast.getEstimatedExceedDay());
        assertEquals(Integer.valueOf(18), forecast.getEstimatedExceedDay());
    }

    @Test
    public void warningStatusTriggersWhenProjectedBetween85And100PercentOfBudget() {
        long now = millisOf(2026, Calendar.NOVEMBER, 3, 15); // < 7 days elapsed -> uses pure month-to-date avg
        // Nov budget = 30 * 100k = 3,000,000. Spend 270k in 3 days => avg = 90k/day => projected = 2,700,000 (90%)
        List<TransactionModel> list = Collections.singletonList(
                tx("EXPENSE", 270_000, millisOf(2026, Calendar.NOVEMBER, 2, 12), false)
        );
        SpendingForecast forecast = useCase.execute(list, 100_000.0, now);

        assertEquals(90_000.0, forecast.getWeightedDailyBurnRate(), 0.01);
        assertEquals(2_700_000.0, forecast.getProjectedMonthEndSpent(), 0.01);
        assertEquals(Status.WARNING, forecast.getStatus());
        assertNull(forecast.getEstimatedExceedDay());
    }

    private static TransactionModel tx(String type, double amount, long millis, boolean deleted) {
        TransactionModel m = new TransactionModel.Builder()
                .type(type)
                .amount(amount)
                .timestamp(new Date(millis))
                .build();
        m.setDeleted(deleted);
        return m;
    }

    private static long millisOf(int year, int month, int day, int hour) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, month, day, hour, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }
}
