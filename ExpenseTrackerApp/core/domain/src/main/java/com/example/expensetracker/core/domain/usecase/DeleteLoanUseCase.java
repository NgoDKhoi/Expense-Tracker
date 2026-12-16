package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncScheduler;

import javax.inject.Inject;

/** Soft-deletes a loan record and triggers background sync. */
public class DeleteLoanUseCase {
    private final ILoanRepository repository;
    private final ISyncScheduler syncScheduler;

    @Inject
    public DeleteLoanUseCase(ILoanRepository repository, ISyncScheduler syncScheduler) {
        this.repository = repository;
        this.syncScheduler = syncScheduler;
    }

    public Result<Void> execute(long loanId) {
        if (loanId <= 0) {
            return Result.error("Invalid loan id", null);
        }
        Result<Void> res = repository.deleteLoan(loanId);
        if (res != null && res.isSuccess() && syncScheduler != null) {
            syncScheduler.requestSync();
        }
        return res;
    }
}
