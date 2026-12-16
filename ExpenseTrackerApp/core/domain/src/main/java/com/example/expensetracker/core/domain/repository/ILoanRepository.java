package com.example.expensetracker.core.domain.repository;

import androidx.lifecycle.LiveData;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanModel;

import java.util.List;

/** Contract for storing, updating, settling, and reminding personal lend/borrow records. */
public interface ILoanRepository {

    LiveData<List<LoanModel>> getAllLoans();

    Result<Void> insertLoan(LoanModel loan);

    Result<Void> updateLoan(LoanModel loan);

    Result<Void> recordPayment(long loanId, double deltaAmount, long nowMillis);

    Result<Void> settleLoan(long loanId, long nowMillis);

    Result<Void> recordReminderSent(long loanId, long nowMillis);

    Result<Void> deleteLoan(long loanId);
}
