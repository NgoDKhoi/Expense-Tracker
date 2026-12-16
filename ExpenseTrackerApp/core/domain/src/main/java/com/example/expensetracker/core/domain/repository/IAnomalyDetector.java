package com.example.expensetracker.core.domain.repository;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.TransactionModel;

/**
 * Contract for evaluating whether an expense is anomalous using on-device Autoencoder reconstruction error.
 */
public interface IAnomalyDetector {
    boolean isReady();

    int getColdStartMinTransactions();

    double getPriorCategoryMean(String categoryName);

    Result<AnomalyReport> evaluate(TransactionModel transaction,
                                   double categoryMean,
                                   double dailyBudgetLimit,
                                   int sameDayTxCount,
                                   boolean coldStartBaseline);
}
