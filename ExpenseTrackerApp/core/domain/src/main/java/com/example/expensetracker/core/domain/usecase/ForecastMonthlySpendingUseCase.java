package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.model.SpendingForecast;
import com.example.expensetracker.core.domain.model.SpendingForecast.Status;
import com.example.expensetracker.core.domain.model.TransactionModel;

import java.util.Calendar;
import java.util.List;

import javax.inject.Inject;

/**
 * Pure Java monthly spending forecaster using weighted daily burn rate
 * (60% recent 7 days + 40% month-to-date average once >= 7 days have elapsed).
 */
public class ForecastMonthlySpendingUseCase {

    private static final double DEFAULT_DAILY_LIMIT = 100_000.0;
    private static final double WARNING_RATIO = 0.85;
    private static final long MILLIS_PER_DAY = 86_400_000L;

    @Inject
    public ForecastMonthlySpendingUseCase() {
    }

    public SpendingForecast execute(List<TransactionModel> transactions,
                                    double dailyBudgetLimit,
                                    long nowMillis) {
        double safeDailyLimit = dailyBudgetLimit > 0 ? dailyBudgetLimit : DEFAULT_DAILY_LIMIT;

        Calendar nowCal = Calendar.getInstance();
        nowCal.setTimeInMillis(nowMillis);
        int targetYear = nowCal.get(Calendar.YEAR);
        int targetMonth = nowCal.get(Calendar.MONTH);
        int daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH);
        int daysElapsed = Math.max(1, nowCal.get(Calendar.DAY_OF_MONTH));

        Calendar weekStartCal = (Calendar) nowCal.clone();
        weekStartCal.add(Calendar.DAY_OF_MONTH, -6);
        weekStartCal.set(Calendar.HOUR_OF_DAY, 0);
        weekStartCal.set(Calendar.MINUTE, 0);
        weekStartCal.set(Calendar.SECOND, 0);
        weekStartCal.set(Calendar.MILLISECOND, 0);
        long rolling7dStart = weekStartCal.getTimeInMillis();
        long rolling7dEnd = nowMillis + MILLIS_PER_DAY;

        double currentMonthSpent = 0.0;
        double last7DaysSpent = 0.0;

        if (transactions != null) {
            Calendar txCal = Calendar.getInstance();
            for (TransactionModel tx : transactions) {
                if (tx == null || tx.isDeleted() || tx.getTimestamp() == null) {
                    continue;
                }
                if (!"EXPENSE".equalsIgnoreCase(tx.getType())) {
                    continue;
                }
                double amount = Math.max(0.0, tx.getAmount());
                long ts = tx.getTimestamp().getTime();
                txCal.setTimeInMillis(ts);

                if (txCal.get(Calendar.YEAR) == targetYear && txCal.get(Calendar.MONTH) == targetMonth) {
                    currentMonthSpent += amount;
                }
                if (ts >= rolling7dStart && ts <= rolling7dEnd) {
                    last7DaysSpent += amount;
                }
            }
        }

        double monthAvgRate = currentMonthSpent / daysElapsed;
        double rolling7dRate = last7DaysSpent / 7.0;
        double weightedBurnRate = (daysElapsed >= 7)
                ? (0.60 * rolling7dRate + 0.40 * monthAvgRate)
                : monthAvgRate;

        int remainingDays = Math.max(0, daysInMonth - daysElapsed);
        double projectedMonthEndSpent = currentMonthSpent + weightedBurnRate * remainingDays;
        double monthlyBudget = safeDailyLimit * daysInMonth;

        Integer estimatedExceedDay = null;
        if (currentMonthSpent > monthlyBudget) {
            estimatedExceedDay = daysElapsed;
        } else if (projectedMonthEndSpent > monthlyBudget && weightedBurnRate > 0.0) {
            double budgetHeadroom = monthlyBudget - currentMonthSpent;
            int daysUntilExceed = (int) Math.ceil(budgetHeadroom / weightedBurnRate);
            int candidateDay = daysElapsed + Math.max(1, daysUntilExceed);
            estimatedExceedDay = Math.min(daysInMonth, candidateDay);
        }

        Status status;
        if (currentMonthSpent > monthlyBudget || projectedMonthEndSpent > monthlyBudget) {
            status = Status.OVER_BUDGET;
        } else if (projectedMonthEndSpent >= monthlyBudget * WARNING_RATIO) {
            status = Status.WARNING;
        } else {
            status = Status.SAFE;
        }

        return new SpendingForecast(
                currentMonthSpent,
                projectedMonthEndSpent,
                monthlyBudget,
                weightedBurnRate,
                daysElapsed,
                daysInMonth,
                estimatedExceedDay,
                status
        );
    }
}
