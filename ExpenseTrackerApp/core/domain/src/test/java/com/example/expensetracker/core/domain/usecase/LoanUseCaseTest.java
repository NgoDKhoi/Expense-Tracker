package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanDisplayState;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncScheduler;

import org.junit.Before;
import org.junit.Test;

public class LoanUseCaseTest {

    private ILoanRepository repository;
    private ISyncScheduler syncScheduler;
    private InsertLoanUseCase insertUseCase;
    private RecordLoanPaymentUseCase paymentUseCase;
    private SettleLoanUseCase settleUseCase;
    private RecordLoanReminderUseCase reminderUseCase;

    @Before
    public void setUp() {
        repository = mock(ILoanRepository.class);
        syncScheduler = mock(ISyncScheduler.class);
        when(repository.insertLoan(any())).thenReturn(Result.success(null));
        when(repository.recordPayment(1L, 100_000.0, 1000L)).thenReturn(Result.success(null));
        when(repository.settleLoan(1L, 2000L)).thenReturn(Result.success(null));
        when(repository.recordReminderSent(1L, 3000L)).thenReturn(Result.success(null));

        insertUseCase = new InsertLoanUseCase(repository, syncScheduler);
        paymentUseCase = new RecordLoanPaymentUseCase(repository, syncScheduler);
        settleUseCase = new SettleLoanUseCase(repository, syncScheduler);
        reminderUseCase = new RecordLoanReminderUseCase(repository, syncScheduler);
    }

    @Test
    public void insertLoan_validatesRequiredFieldsBeforeDelegating() {
        LoanModel invalid = new LoanModel();
        invalid.setCounterpartyName("   ");
        invalid.setAmount(100_000.0);
        invalid.setWalletId(1L);

        assertFalse(insertUseCase.execute(invalid).isSuccess());
        verify(repository, never()).insertLoan(any());
        verify(syncScheduler, never()).requestSync();

        LoanModel valid = new LoanModel();
        valid.setCounterpartyName("  Lan  ");
        valid.setAmount(250_000.0);
        valid.setWalletId(1L);
        assertTrue(insertUseCase.execute(valid).isSuccess());
        assertEquals("Lan", valid.getCounterpartyName());
        verify(repository).insertLoan(valid);
        verify(syncScheduler).requestSync();
    }

    @Test
    public void paymentSettleAndReminder_requestSyncOnSuccess() {
        assertTrue(paymentUseCase.execute(1L, 100_000.0, 1000L).isSuccess());
        assertTrue(settleUseCase.execute(1L, 2000L).isSuccess());
        assertTrue(reminderUseCase.execute(1L, 3000L).isSuccess());
        assertFalse(paymentUseCase.execute(1L, -50.0, 1000L).isSuccess());

        verify(repository).recordPayment(1L, 100_000.0, 1000L);
        verify(repository).settleLoan(1L, 2000L);
        verify(repository).recordReminderSent(1L, 3000L);
    }

    @Test
    public void loanModel_resolvesAllFiveGenZStatesAndRemainingAmount() {
        long now = 10_000_000_000L;
        LoanModel m = new LoanModel();
        m.setType(LoanType.LEND);
        m.setAmount(500_000.0);
        m.setPaidAmount(200_000.0);
        m.setStatus(LoanStatus.OPEN);
        m.setDueDateMillis(now + 86_400_000L);

        assertEquals(300_000.0, m.getRemainingAmount(), 0.01);
        assertEquals(LoanDisplayState.TRAVELING, m.resolveDisplayState(now));

        m.setDueDateMillis(now - 2 * 86_400_000L);
        assertEquals(2, m.getOverdueDays(now));
        assertEquals(LoanDisplayState.DRIFTING, m.resolveDisplayState(now));

        m.setStatus(LoanStatus.SETTLED);
        assertEquals(0.0, m.getRemainingAmount(), 0.01);
        assertEquals(LoanDisplayState.LANDED, m.resolveDisplayState(now));

        m.setType(LoanType.BORROW);
        m.setStatus(LoanStatus.OPEN);
        assertEquals(LoanDisplayState.IN_TRANSIT, m.resolveDisplayState(now));
        m.setStatus(LoanStatus.SETTLED);
        assertEquals(LoanDisplayState.RETURNED, m.resolveDisplayState(now));
    }
}
