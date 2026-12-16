package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncScheduler;

import javax.inject.Inject;

/** Records a partial repayment against a loan and triggers background sync. */
public class RecordLoanPaymentUseCase {
    private final ILoanRepository repository;
    private final ISyncScheduler syncScheduler;

    @Inject
    public RecordLoanPaymentUseCase(ILoanRepository repository, ISyncScheduler syncScheduler) {
        this.repository = repository;
        this.syncScheduler = syncScheduler;
    }

    public Result<Void> execute(long loanId, double deltaAmount) {
        return execute(loanId, deltaAmount, System.currentTimeMillis());
    }

    public Result<Void> execute(long loanId, double deltaAmount, long nowMillis) {
        if (loanId <= 0 || deltaAmount <= 0) {
            return Result.error("Invalid repayment amount", null);
        }
        Result<Void> res = repository.recordPayment(loanId, deltaAmount, nowMillis);
        if (res != null && res.isSuccess() && syncScheduler != null) {
            syncScheduler.requestSync();
        }
        return res;
    }
}
