package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncScheduler;

import javax.inject.Inject;

/** Validates and updates an existing lend or borrow record. */
public class UpdateLoanUseCase {
    private final ILoanRepository repository;
    private final ISyncScheduler syncScheduler;

    @Inject
    public UpdateLoanUseCase(ILoanRepository repository, ISyncScheduler syncScheduler) {
        this.repository = repository;
        this.syncScheduler = syncScheduler;
    }

    public Result<Void> execute(LoanModel loan) {
        if (loan == null || loan.getId() <= 0) {
            return Result.error("Invalid loan record", null);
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
        Result<Void> res = repository.updateLoan(loan);
        if (res != null && res.isSuccess() && syncScheduler != null) {
            syncScheduler.requestSync();
        }
        return res;
    }
}
