package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncScheduler;

import javax.inject.Inject;

/** Marks a loan record as 100% settled in one action and triggers background sync. */
public class SettleLoanUseCase {
    private final ILoanRepository repository;
    private final ISyncScheduler syncScheduler;

    @Inject
    public SettleLoanUseCase(ILoanRepository repository, ISyncScheduler syncScheduler) {
        this.repository = repository;
        this.syncScheduler = syncScheduler;
    }

    public Result<Void> execute(long loanId) {
        return execute(loanId, System.currentTimeMillis());
    }

    public Result<Void> execute(long loanId, long nowMillis) {
        if (loanId <= 0) {
            return Result.error("Invalid loan id", null);
        }
        Result<Void> res = repository.settleLoan(loanId, nowMillis);
        if (res != null && res.isSuccess() && syncScheduler != null) {
            syncScheduler.requestSync();
        }
        return res;
    }
}
