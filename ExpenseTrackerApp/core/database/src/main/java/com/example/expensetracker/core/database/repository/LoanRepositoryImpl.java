package com.example.expensetracker.core.database.repository;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.example.expensetracker.core.database.dao.LoanDao;
import com.example.expensetracker.core.database.entity.LoanEntity;
import com.example.expensetracker.core.database.entity.SyncStatus;
import com.example.expensetracker.core.database.mapper.EntityMapper;
import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.repository.ILoanRepository;

import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

@Singleton
public class LoanRepositoryImpl implements ILoanRepository {
    private static final String TAG = "LoanRepositoryImpl";
    private final LoanDao loanDao;
    private final ExecutorService executorService;

    @Inject
    public LoanRepositoryImpl(LoanDao loanDao, ExecutorService executorService) {
        this.loanDao = loanDao;
        this.executorService = executorService;
    }

    @Override
    public LiveData<List<LoanModel>> getAllLoans() {
        return Transformations.map(loanDao.getAllLiveLoans(), EntityMapper::toLoanModelList);
    }

    @Override
    public Result<Void> insertLoan(LoanModel loan) {
        executorService.execute(() -> {
            try {
                LoanEntity entity = EntityMapper.toEntity(loan);
                entity.setId(0);
                entity.markDirty();
                loanDao.insert(entity);
            } catch (Exception e) {
                Log.e(TAG, "Error inserting loan", e);
            }
        });
        return Result.success(null);
    }

    @Override
    public Result<Void> updateLoan(LoanModel loan) {
        executorService.execute(() -> {
            try {
                LoanEntity existing = loanDao.findById(loan.getId());
                if (existing == null) return;
                LoanEntity updated = EntityMapper.toEntity(loan);
                updated.setUuid(existing.getUuid());
                updated.setReminderCount(existing.getReminderCount());
                updated.setLastRemindedAtMillis(existing.getLastRemindedAtMillis());
                if (updated.getImageUri() == null) {
                    updated.setImageUri(existing.getImageUri());
                }
                updated.markDirty();
                loanDao.update(updated);
            } catch (Exception e) {
                Log.e(TAG, "Error updating loan", e);
            }
        });
        return Result.success(null);
    }

    @Override
    public Result<Void> recordPayment(long loanId, double deltaAmount, long nowMillis) {
        executorService.execute(() -> {
            try {
                LoanEntity existing = loanDao.findById(loanId);
                if (existing == null || existing.isDeleted()) return;
                double nextPaid = Math.min(existing.getAmount(), Math.max(0.0, existing.getPaidAmount() + deltaAmount));
                existing.setPaidAmount(nextPaid);
                if (nextPaid >= existing.getAmount() - 0.01) {
                    existing.setPaidAmount(existing.getAmount());
                    existing.setStatus(LoanStatus.SETTLED.key());
                    existing.setSettledAtMillis(nowMillis);
                }
                existing.markDirty();
                existing.setUpdatedAt(nowMillis);
                existing.setSyncStatus(SyncStatus.PENDING);
                loanDao.update(existing);
            } catch (Exception e) {
                Log.e(TAG, "Error recording loan payment", e);
            }
        });
        return Result.success(null);
    }

    @Override
    public Result<Void> settleLoan(long loanId, long nowMillis) {
        executorService.execute(() -> {
            try {
                LoanEntity existing = loanDao.findById(loanId);
                if (existing == null || existing.isDeleted()) return;
                existing.setPaidAmount(existing.getAmount());
                existing.setStatus(LoanStatus.SETTLED.key());
                existing.setSettledAtMillis(nowMillis);
                existing.markDirty();
                existing.setUpdatedAt(nowMillis);
                existing.setSyncStatus(SyncStatus.PENDING);
                loanDao.update(existing);
            } catch (Exception e) {
                Log.e(TAG, "Error settling loan", e);
            }
        });
        return Result.success(null);
    }

    @Override
    public Result<Void> recordReminderSent(long loanId, long nowMillis) {
        executorService.execute(() -> {
            try {
                LoanEntity existing = loanDao.findById(loanId);
                if (existing == null || existing.isDeleted()) return;
                existing.setReminderCount(existing.getReminderCount() + 1);
                existing.setLastRemindedAtMillis(nowMillis);
                existing.markDirty();
                existing.setUpdatedAt(nowMillis);
                existing.setSyncStatus(SyncStatus.PENDING);
                loanDao.update(existing);
            } catch (Exception e) {
                Log.e(TAG, "Error recording reminder", e);
            }
        });
        return Result.success(null);
    }

    @Override
    public Result<Void> deleteLoan(long loanId) {
        executorService.execute(() -> {
            try {
                loanDao.softDelete(loanId, System.currentTimeMillis());
            } catch (Exception e) {
                Log.e(TAG, "Error deleting loan", e);
            }
        });
        return Result.success(null);
    }
}
