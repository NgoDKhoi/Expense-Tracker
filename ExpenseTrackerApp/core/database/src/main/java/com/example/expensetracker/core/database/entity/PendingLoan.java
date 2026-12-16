package com.example.expensetracker.core.database.entity;

import androidx.room.Embedded;

/** A pending loan paired with its wallet's global uuid for cloud sync. */
public class PendingLoan {
    @Embedded
    private LoanEntity loan;
    private String walletUuid;

    public LoanEntity getLoan() { return loan; }
    public void setLoan(LoanEntity loan) { this.loan = loan; }

    public String getWalletUuid() { return walletUuid; }
    public void setWalletUuid(String walletUuid) { this.walletUuid = walletUuid; }
}
