package com.example.expensetracker.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.expensetracker.core.database.entity.LoanEntity;
import com.example.expensetracker.core.database.entity.PendingLoan;

import java.util.List;

@Dao
public interface LoanDao {
    @Query("SELECT * FROM loans WHERE deleted = 0 "
            + "ORDER BY CASE WHEN status = 'OPEN' THEN 0 ELSE 1 END, "
            + "CASE WHEN dueDateMillis > 0 THEN dueDateMillis ELSE 9223372036854775807 END ASC, "
            + "createdAtMillis DESC")
    LiveData<List<LoanEntity>> getAllLiveLoans();

    @Query("SELECT * FROM loans WHERE id = :id")
    LoanEntity findById(long id);

    @Insert
    long insert(LoanEntity loan);

    @Update
    void update(LoanEntity loan);

    @Query("UPDATE loans SET deleted = 1, updatedAt = :now, syncStatus = 'PENDING' WHERE id = :id")
    void softDelete(long id, long now);

    // --- sync ---

    @Query("SELECT l.*, w.uuid AS walletUuid FROM loans l"
            + " INNER JOIN wallet_table w ON l.walletId = w.id"
            + " WHERE l.syncStatus = 'PENDING' AND w.uuid IS NOT NULL")
    List<PendingLoan> getPendingWithWalletUuid();

    @Query("UPDATE loans SET syncStatus = 'SYNCED' WHERE uuid = :uuid AND updatedAt = :updatedAt")
    void markSynced(String uuid, long updatedAt);

    @Query("SELECT * FROM loans WHERE uuid = :uuid")
    LoanEntity findByUuid(String uuid);

    @Query("DELETE FROM loans WHERE deleted = 1 AND syncStatus = 'SYNCED'")
    void purgeSyncedDeletes();

    @Query("SELECT COUNT(*) FROM loans WHERE syncStatus = 'PENDING'")
    int countPendingChanges();
}
