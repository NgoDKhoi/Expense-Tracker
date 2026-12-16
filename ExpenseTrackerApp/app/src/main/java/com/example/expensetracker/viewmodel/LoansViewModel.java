package com.example.expensetracker.viewmodel;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanDisplayState;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.PiggyTone;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

import javax.inject.Inject;

/** ViewModel backing the Loans (Ký gửi) tab: aggregates open/overdue sums, filters, and CRUD. */
public class LoansViewModel extends ViewModel {

    public enum LoanFilter {
        ALL,
        LEND,
        BORROW,
        DRIFTING
    }

    public static final class LoansUiState {
        public final double travelingTotalVnd;
        public final double inTransitTotalVnd;
        public final int driftingCount;
        public final boolean showOpenTab;
        public final LoanFilter filter;
        public final List<LoanModel> loans;
        public final Map<Long, String> walletNames;

        public LoansUiState(double travelingTotalVnd,
                            double inTransitTotalVnd,
                            int driftingCount,
                            boolean showOpenTab,
                            LoanFilter filter,
                            List<LoanModel> loans,
                            Map<Long, String> walletNames) {
            this.travelingTotalVnd = travelingTotalVnd;
            this.inTransitTotalVnd = inTransitTotalVnd;
            this.driftingCount = driftingCount;
            this.showOpenTab = showOpenTab;
            this.filter = filter;
            this.loans = Collections.unmodifiableList(new ArrayList<>(loans));
            this.walletNames = Collections.unmodifiableMap(new HashMap<>(walletNames));
        }
    }

    private final GetAllLoansUseCase getAllLoansUseCase;
    private final GetAllWalletsUseCase getAllWalletsUseCase;
    private final InsertLoanUseCase insertLoanUseCase;
    private final UpdateLoanUseCase updateLoanUseCase;
    private final RecordLoanPaymentUseCase recordLoanPaymentUseCase;
    private final SettleLoanUseCase settleLoanUseCase;
    private final RecordLoanReminderUseCase recordLoanReminderUseCase;
    private final DeleteLoanUseCase deleteLoanUseCase;
    private final LoanReminderFormatter reminderFormatter;
    private final SharedPreferences prefs;
    private final LongSupplier clock;

    private final MediatorLiveData<LoansUiState> uiState = new MediatorLiveData<>();
    private final MutableLiveData<Boolean> showOpenTab = new MutableLiveData<>(true);
    private final MutableLiveData<LoanFilter> activeFilter = new MutableLiveData<>(LoanFilter.ALL);

    private List<LoanModel> latestLoans = Collections.emptyList();
    private List<WalletModel> latestWallets = Collections.emptyList();

    @Inject
    public LoansViewModel(GetAllLoansUseCase getAllLoansUseCase,
                          GetAllWalletsUseCase getAllWalletsUseCase,
                          InsertLoanUseCase insertLoanUseCase,
                          UpdateLoanUseCase updateLoanUseCase,
                          RecordLoanPaymentUseCase recordLoanPaymentUseCase,
                          SettleLoanUseCase settleLoanUseCase,
                          RecordLoanReminderUseCase recordLoanReminderUseCase,
                          DeleteLoanUseCase deleteLoanUseCase,
                          LoanReminderFormatter reminderFormatter,
                          SharedPreferences prefs) {
        this(getAllLoansUseCase, getAllWalletsUseCase, insertLoanUseCase, updateLoanUseCase,
                recordLoanPaymentUseCase, settleLoanUseCase, recordLoanReminderUseCase,
                deleteLoanUseCase, reminderFormatter, prefs, System::currentTimeMillis);
    }

    LoansViewModel(GetAllLoansUseCase getAllLoansUseCase,
                   GetAllWalletsUseCase getAllWalletsUseCase,
                   InsertLoanUseCase insertLoanUseCase,
                   UpdateLoanUseCase updateLoanUseCase,
                   RecordLoanPaymentUseCase recordLoanPaymentUseCase,
                   SettleLoanUseCase settleLoanUseCase,
                   RecordLoanReminderUseCase recordLoanReminderUseCase,
                   DeleteLoanUseCase deleteLoanUseCase,
                   LoanReminderFormatter reminderFormatter,
                   SharedPreferences prefs,
                   LongSupplier clock) {
        this.getAllLoansUseCase = getAllLoansUseCase;
        this.getAllWalletsUseCase = getAllWalletsUseCase;
        this.insertLoanUseCase = insertLoanUseCase;
        this.updateLoanUseCase = updateLoanUseCase;
        this.recordLoanPaymentUseCase = recordLoanPaymentUseCase;
        this.settleLoanUseCase = settleLoanUseCase;
        this.recordLoanReminderUseCase = recordLoanReminderUseCase;
        this.deleteLoanUseCase = deleteLoanUseCase;
        this.reminderFormatter = reminderFormatter != null ? reminderFormatter : new LoanReminderFormatter();
        this.prefs = prefs;
        this.clock = clock != null ? clock : System::currentTimeMillis;

        LiveData<List<LoanModel>> loansSrc = getAllLoansUseCase != null ? getAllLoansUseCase.execute() : null;
        if (loansSrc != null) {
            uiState.addSource(loansSrc, loans -> {
                latestLoans = loans != null ? loans : Collections.emptyList();
                recompute();
            });
        }
        LiveData<List<WalletModel>> walletsSrc = getAllWalletsUseCase != null ? getAllWalletsUseCase.execute() : null;
        if (walletsSrc != null) {
            uiState.addSource(walletsSrc, wallets -> {
                latestWallets = wallets != null ? wallets : Collections.emptyList();
                recompute();
            });
        }
        uiState.addSource(showOpenTab, v -> recompute());
        uiState.addSource(activeFilter, f -> recompute());
        recompute();
    }

    public LiveData<LoansUiState> getUiState() {
        return uiState;
    }

    public List<WalletModel> getWalletsSnapshot() {
        return latestWallets;
    }

    public PiggyTone getPreferredTone() {
        if (prefs == null) return PiggyTone.GENZ_PLAYFUL;
        return PiggyTone.fromKey(prefs.getString(GamificationViewModel.KEY_PIGGY_TONE, null));
    }

    public void setShowOpenTab(boolean openTab) {
        showOpenTab.setValue(openTab);
    }

    public void setFilter(@NonNull LoanFilter filter) {
        activeFilter.setValue(filter);
    }

    public Result<Void> addLoan(LoanModel loan) {
        return insertLoanUseCase.execute(loan);
    }

    public Result<Void> updateLoan(LoanModel loan) {
        return updateLoanUseCase.execute(loan);
    }

    public Result<Void> recordPayment(long loanId, double deltaAmount) {
        return recordLoanPaymentUseCase.execute(loanId, deltaAmount, clock.getAsLong());
    }

    public Result<Void> settleLoan(long loanId) {
        return settleLoanUseCase.execute(loanId, clock.getAsLong());
    }

    public Result<Void> recordReminderSent(long loanId) {
        return recordLoanReminderUseCase.execute(loanId, clock.getAsLong());
    }

    public Result<Void> deleteLoan(long loanId) {
        return deleteLoanUseCase.execute(loanId);
    }

    public String buildReminderText(PiggyTone tone, LoanModel loan, String symbol, double vndPerUnit) {
        return reminderFormatter.formatReminder(tone, loan, symbol, vndPerUnit, clock.getAsLong());
    }

    public long currentTimeMillis() {
        return clock.getAsLong();
    }

    private void recompute() {
        long now = clock.getAsLong();
        boolean openTab = showOpenTab.getValue() == null || showOpenTab.getValue();
        LoanFilter filter = activeFilter.getValue() != null ? activeFilter.getValue() : LoanFilter.ALL;

        double travelingTotal = 0.0;
        double inTransitTotal = 0.0;
        int driftingCount = 0;

        List<LoanModel> filtered = new ArrayList<>();
        for (LoanModel loan : latestLoans) {
            if (loan == null || loan.isDeleted()) continue;
            if (loan.getStatus() == LoanStatus.OPEN) {
                double rem = loan.getRemainingAmount();
                if (loan.getType() == LoanType.LEND) {
                    travelingTotal += rem;
                    if (loan.resolveDisplayState(now) == LoanDisplayState.DRIFTING) {
                        driftingCount++;
                    }
                } else {
                    inTransitTotal += rem;
                }
            }

            boolean matchesTab = openTab
                    ? loan.getStatus() == LoanStatus.OPEN
                    : loan.getStatus() == LoanStatus.SETTLED;
            if (!matchesTab) continue;

            if (matchesFilter(loan, filter, now)) {
                filtered.add(loan);
            }
        }

        Map<Long, String> walletNames = new HashMap<>();
        for (WalletModel w : latestWallets) {
            if (w != null) {
                walletNames.put(w.getId(), w.getName());
            }
        }

        uiState.setValue(new LoansUiState(
                travelingTotal,
                inTransitTotal,
                driftingCount,
                openTab,
                filter,
                filtered,
                walletNames
        ));
    }

    private static boolean matchesFilter(LoanModel loan, LoanFilter filter, long now) {
        switch (filter) {
            case LEND:
                return loan.getType() == LoanType.LEND;
            case BORROW:
                return loan.getType() == LoanType.BORROW;
            case DRIFTING:
                return loan.resolveDisplayState(now) == LoanDisplayState.DRIFTING;
            case ALL:
            default:
                return true;
        }
    }
}
