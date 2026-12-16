package com.example.expensetracker.core.domain.model;

/**
 * Projected month-end spending summary derived from weighted daily burn rate.
 */
public class SpendingForecast {

    public enum Status {
        SAFE,
        WARNING,
        OVER_BUDGET
    }

    private final double currentMonthSpent;
    private final double projectedMonthEndSpent;
    private final double monthlyBudget;
    private final double weightedDailyBurnRate;
    private final int daysElapsed;
    private final int daysInMonth;
    private final Integer estimatedExceedDay;
    private final Status status;

    public SpendingForecast(double currentMonthSpent,
                            double projectedMonthEndSpent,
                            double monthlyBudget,
                            double weightedDailyBurnRate,
                            int daysElapsed,
                            int daysInMonth,
                            Integer estimatedExceedDay,
                            Status status) {
        this.currentMonthSpent = currentMonthSpent;
        this.projectedMonthEndSpent = projectedMonthEndSpent;
        this.monthlyBudget = monthlyBudget;
        this.weightedDailyBurnRate = weightedDailyBurnRate;
        this.daysElapsed = daysElapsed;
        this.daysInMonth = daysInMonth;
        this.estimatedExceedDay = estimatedExceedDay;
        this.status = status != null ? status : Status.SAFE;
    }

    public double getCurrentMonthSpent() {
        return currentMonthSpent;
    }

    public double getProjectedMonthEndSpent() {
        return projectedMonthEndSpent;
    }

    public double getMonthlyBudget() {
        return monthlyBudget;
    }

    public double getWeightedDailyBurnRate() {
        return weightedDailyBurnRate;
    }

    public int getDaysElapsed() {
        return daysElapsed;
    }

    public int getDaysInMonth() {
        return daysInMonth;
    }

    public Integer getEstimatedExceedDay() {
        return estimatedExceedDay;
    }

    public Status getStatus() {
        return status;
    }
}
