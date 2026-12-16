package com.example.expensetracker.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.SharedPreferences;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.MutableLiveData;

import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.core.domain.usecase.DeleteLoanUseCase;
import com.example.expensetracker.core.domain.usecase.GetAllLoansUseCase;
import com.example.expensetracker.core.domain.usecase.GetAllWalletsUseCase;
import com.example.expensetracker.core.domain.usecase.InsertLoanUseCase;
import com.example.expensetracker.core.domain.usecase.LoanReminderFormatter;
import com.example.expensetracker.core.domain.usecase.RecordLoanPaymentUseCase;
import com.example.expensetracker.core.domain.usecase.RecordLoanReminderUseCase;
import com.example.expensetracker.core.domain.usecase.SettleLoanUseCase;
import com.example.expensetracker.core.domain.usecase.UpdateLoanUseCase;
import com.example.expensetracker.viewmodel.LoansViewModel.LoanFilter;
import com.example.expensetracker.viewmodel.LoansViewModel.LoansUiState;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class LoansViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private MutableLiveData<List<LoanModel>> loansLiveData;
    private MutableLiveData<List<WalletModel>> walletsLiveData;
    private RecordLoanPaymentUseCase recordPaymentUseCase;
    private SettleLoanUseCase settleLoanUseCase;
    private LoansViewModel viewModel;
    private final long now = 1_760_500_000_000L;

    @Before
    public void setUp() {
        loansLiveData = new MutableLiveData<>();
        walletsLiveData = new MutableLiveData<>();

        GetAllLoansUseCase getAllLoans = mock(GetAllLoansUseCase.class);
        GetAllWalletsUseCase getAllWallets = mock(GetAllWalletsUseCase.class);
        when(getAllLoans.execute()).thenReturn(loansLiveData);
        when(getAllWallets.execute()).thenReturn(walletsLiveData);

        recordPaymentUseCase = mock(RecordLoanPaymentUseCase.class);
        settleLoanUseCase = mock(SettleLoanUseCase.class);

        viewModel = new LoansViewModel(
                getAllLoans,
                getAllWallets,
                mock(InsertLoanUseCase.class),
                mock(UpdateLoanUseCase.class),
                recordPaymentUseCase,
                settleLoanUseCase,
                mock(RecordLoanReminderUseCase.class),
                mock(DeleteLoanUseCase.class),
                new LoanReminderFormatter(),
                mock(SharedPreferences.class),
                () -> now
        );
        viewModel.getUiState().observeForever(state -> {});
    }

    @Test
    public void summaryTotalsAndFilters_separateOpenSettledLendBorrowAndDrifting() {
        WalletModel w = new WalletModel();
        w.setId(1L);
        w.setName("Ví chính");
        walletsLiveData.setValue(Collections.singletonList(w));

        LoanModel traveling = loan(1L, LoanType.LEND, LoanStatus.OPEN, 500_000, 100_000, now + 86_400_000L);
        LoanModel drifting = loan(2L, LoanType.LEND, LoanStatus.OPEN, 300_000, 0, now - 3 * 86_400_000L);
        LoanModel borrow = loan(3L, LoanType.BORROW, LoanStatus.OPEN, 200_000, 50_000, 0L);
        LoanModel settled = loan(4L, LoanType.LEND, LoanStatus.SETTLED, 900_000, 900_000, 0L);
        loansLiveData.setValue(Arrays.asList(traveling, drifting, borrow, settled));

        LoansUiState openAll = viewModel.getUiState().getValue();
        assertNotNull(openAll);
        assertEquals(700_000.0, openAll.travelingTotalVnd, 0.01); // 400k + 300k
        assertEquals(150_000.0, openAll.inTransitTotalVnd, 0.01); // 200k - 50k
        assertEquals(1, openAll.driftingCount);
        assertEquals(3, openAll.loans.size());

        viewModel.setFilter(LoanFilter.DRIFTING);
        LoansUiState onlyDrifting = viewModel.getUiState().getValue();
        assertNotNull(onlyDrifting);
        assertEquals(1, onlyDrifting.loans.size());
        assertEquals(2L, onlyDrifting.loans.get(0).getId());

        viewModel.setFilter(LoanFilter.ALL);
        viewModel.setShowOpenTab(false);
        LoansUiState settledTab = viewModel.getUiState().getValue();
        assertNotNull(settledTab);
        assertEquals(1, settledTab.loans.size());
        assertEquals(4L, settledTab.loans.get(0).getId());
    }

    @Test
    public void actions_forwardFixedClockToUseCases() {
        viewModel.recordPayment(10L, 50_000.0);
        viewModel.settleLoan(10L);

        verify(recordPaymentUseCase).execute(10L, 50_000.0, now);
        verify(settleLoanUseCase).execute(10L, now);
    }

    private static LoanModel loan(long id, LoanType type, LoanStatus status, double amount, double paid, long due) {
        LoanModel m = new LoanModel();
        m.setId(id);
        m.setWalletId(1L);
        m.setCounterpartyName("User " + id);
        m.setType(type);
        m.setStatus(status);
        m.setAmount(amount);
        m.setPaidAmount(paid);
        m.setDueDateMillis(due);
        return m;
    }
}
