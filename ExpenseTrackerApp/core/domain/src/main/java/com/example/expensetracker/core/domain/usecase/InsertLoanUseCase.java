package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncScheduler;

import javax.inject.Inject;

/** Validates and inserts a new lend or borrow record, then requests background sync. */
public class InsertLoanUseCase {
    private final ILoanRepository repository;
    private final ISyncScheduler syncScheduler;

    @Inject
    public InsertLoanUseCase(ILoanRepository repository, ISyncScheduler syncScheduler) {
        this.repository = repository;
        this.syncScheduler = syncScheduler;
    }

    public Result<Void> execute(LoanModel loan) {
        if (loan == null) {
            return Result.error("Loan is required", null);
        }
        if (loan.getCounterpartyName() == null || loan.getCounterpartyName().trim().isEmpty()) {
            return Result.error("Counterparty name is required", null);
        }
        if (loan.getAmount() <= 0) {
            return Result.error("Amount must be greater than 0", null);
        }
        if (loan.getWalletId() <= 0) {
            return Result.error("Wallet is required", null);
        }
        loan.setCounterpartyName(loan.getCounterpartyName().trim());
        if (loan.getCreatedAtMillis() <= 0) {
            loan.setCreatedAtMillis(System.currentTimeMillis());
        }
        if (loan.getStatus() == null) {
            loan.setStatus(LoanStatus.OPEN);
        }

        Result<Void> res = repository.insertLoan(loan);
        if (res != null && res.isSuccess() && syncScheduler != null) {
            syncScheduler.requestSync();
        }
        return res;
    }
}
