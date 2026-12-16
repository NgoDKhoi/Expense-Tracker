package com.example.expensetracker.core.domain.repository;

import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.WalletModel;

import java.io.File;
import java.util.List;

/** The on-device side of sync. All calls block; run them off the main thread. */
public interface ISyncLocal {
    enum Table { WALLETS, CATEGORIES, TRANSACTIONS, LOANS }

    List<WalletModel> getPendingWallets();
    List<CategoryModel> getPendingCategories();
    /** Pending transactions with walletUuid filled; rows whose wallet no longer exists are left out. */
    List<TransactionModel> getPendingTransactions();
    /** Pending loans with walletUuid filled; rows whose wallet no longer exists are left out. */
    List<LoanModel> getPendingLoans();

    /** Marks the row SYNCED, but only if it was not edited again since (same updatedAt). */
    void markSynced(Table table, String uuid, long updatedAt);

    /** updatedAt of the local row if it still waits to be pushed, else null (missing or already synced). */
    Long getPendingUpdatedAt(Table table, String uuid);

    /** Insert or overwrite by uuid with a server row, as SYNCED. A transaction whose wallet is unknown is skipped. */
    void saveRemoteWallet(WalletModel wallet);
    void saveRemoteCategory(CategoryModel category);
    void saveRemoteTransaction(TransactionModel transaction);
    void saveRemoteLoan(LoanModel loan);

    /** Deletes soft-deleted rows the server already has. */
    void purgeSyncedDeletes();

    /** Server time (epoch millis) of the newest row pulled so far; 0 before the first pull. */
    long getCursor(Table table);
    void setCursor(Table table, long syncedAtMillis);

    /** Live transactions never synced to any account, e.g. made while signed out. */
    int countUnsyncedTransactions();
    /** Rows with local changes the server doesn't have yet. Untouched default rows don't count. */
    int countPendingChanges();

    /** Epoch millis of the last successful sync; 0 if never. */
    long getLastSyncedAt();
    void setLastSyncedAt(long millis);

    /** Wipes the user's data on this device (rows, cursors, receipt photos) and re-creates the defaults. */
    void clearAll();

    // --- receipt photos; none of these mark the row as changed ---

    /** The transaction's photo file on this phone, or null when it has none (or the file is gone). */
    File getReceiptFile(TransactionModel transaction);

    /** Records where the photo was uploaded (null = not on the server). */
    void setImagePath(String uuid, String imagePath);

    /** Live transactions whose photo is on the server but not on this phone. */
    List<TransactionModel> getMissingReceipts();

    /** Where to save a downloaded photo, named after the last part of its server path. */
    File newReceiptFile(String imagePath);

    /** Points the transaction at a photo that was just downloaded. */
    void setReceiptFile(String uuid, File file);
}
