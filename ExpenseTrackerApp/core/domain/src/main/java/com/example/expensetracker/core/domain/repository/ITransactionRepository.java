package com.example.expensetracker.core.domain.repository;

import androidx.lifecycle.LiveData;
import com.example.expensetracker.core.domain.model.CategoryTotalModel;
import com.example.expensetracker.core.domain.model.TransactionModel;
import java.util.List;

public interface ITransactionRepository {
    void insertExpense(TransactionModel expense);
    void updateExpense(TransactionModel expense);
    LiveData<List<TransactionModel>> getAllExpenses();
    LiveData<List<TransactionModel>> getRecentExpenses(int limit);
    List<TransactionModel> getPendingExpenses();
    LiveData<Double> getTotalExpense(long start, long end);
    LiveData<Double> getTotalIncome(long start, long end);
    void updateSyncStatus(long id, String status);
    LiveData<List<CategoryTotalModel>> getCategoryTotals(long start, long end);
    void deleteExpense(TransactionModel expense);
    void restoreExpense(TransactionModel expense);

    // Blocking reads for places without a lifecycle (the home-screen widget); call off the main thread.
    /** Newest live transaction, or null when there is none. */
    TransactionModel getLatestNow();
    /** Total EXPENSE amount between start and end (epoch millis, inclusive); 0 when none. */
    double getTotalExpenseNow(long start, long end);
}
