package com.example.expensetracker.core.domain.usecase;

import androidx.lifecycle.LiveData;

import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.repository.ILoanRepository;

import java.util.List;

import javax.inject.Inject;

/** Streams all active (non-deleted) lend and borrow records from Room. */
public class GetAllLoansUseCase {
    private final ILoanRepository repository;

    @Inject
    public GetAllLoansUseCase(ILoanRepository repository) {
        this.repository = repository;
    }

    public LiveData<List<LoanModel>> execute() {
        return repository.getAllLoans();
    }
}
