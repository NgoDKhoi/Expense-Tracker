package com.example.expensetracker.core.database.mapper;

import com.example.expensetracker.core.database.entity.CategoryEntity;
import com.example.expensetracker.core.database.entity.CategoryTotal;
import com.example.expensetracker.core.database.entity.LoanEntity;
import com.example.expensetracker.core.database.entity.TransactionEntity;
import com.example.expensetracker.core.database.entity.SyncStatus;
import com.example.expensetracker.core.database.entity.TransactionType;
import com.example.expensetracker.core.database.entity.WalletEntity;
import com.example.expensetracker.core.database.entity.WalletWithBalance;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.CategoryTotalModel;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.WalletModel;

import java.util.ArrayList;
import java.util.List;

public class EntityMapper {

    public static TransactionModel toModel(TransactionEntity entity) {
        if (entity == null) return null;
        TransactionModel model = new TransactionModel();
        model.setId(entity.getId());
        model.setUuid(entity.getUuid());
        model.setAmount(entity.getAmount());
        model.setTitle(entity.getTitle());
        model.setCategory(entity.getCategory());
        model.setImageUri(entity.getImageUri());
        model.setTimestamp(entity.getTimestamp());
        model.setSyncStatus(entity.getSyncStatus() != null ? entity.getSyncStatus().name() : null);
        model.setNote(entity.getNote());
        model.setWalletId(entity.getWalletId());
        model.setType(entity.getType() != null ? entity.getType().name() : null);
        model.setUpdatedAt(entity.getUpdatedAt());
        model.setDeleted(entity.isDeleted());
        model.setImagePath(entity.getImagePath());
        return model;
    }

    public static TransactionEntity toEntity(TransactionModel model) {
        if (model == null) return null;
        TransactionEntity entity = new TransactionEntity();
        entity.setId(model.getId());
        entity.setUuid(model.getUuid());
        entity.setAmount(model.getAmount());
        entity.setTitle(model.getTitle());
        entity.setCategory(model.getCategory());
        entity.setImageUri(model.getImageUri());
        entity.setTimestamp(model.getTimestamp());
        if (model.getSyncStatus() != null) {
            try {
                entity.setSyncStatus(SyncStatus.valueOf(model.getSyncStatus()));
            } catch (IllegalArgumentException e) {
                entity.setSyncStatus(SyncStatus.PENDING);
            }
        }
        entity.setNote(model.getNote());
        entity.setWalletId(model.getWalletId());
        if (model.getType() != null) {
            try {
                entity.setType(TransactionType.valueOf(model.getType()));
            } catch (IllegalArgumentException e) {
                entity.setType(TransactionType.EXPENSE);
            }
        }
        entity.setUpdatedAt(model.getUpdatedAt());
        entity.setDeleted(model.isDeleted());
        entity.setImagePath(model.getImagePath());
        return entity;
    }

    public static WalletModel toModel(WalletWithBalance row) {
        if (row == null) return null;
        WalletModel model = toModel(row.getWallet());
        model.setBalance(row.getBalance());
        return model;
    }

    public static WalletModel toModel(WalletEntity entity) {
        if (entity == null) return null;
        WalletModel model = new WalletModel();
        model.setId(entity.getId());
        model.setUuid(entity.getUuid());
        model.setName(entity.getName());
        model.setInitialBalance(entity.getInitialBalance());
        model.setUpdatedAt(entity.getUpdatedAt());
        model.setDeleted(entity.isDeleted());
        model.setColorHex(entity.getColorHex());
        model.setIconName(entity.getIconName());
        return model;
    }

    public static WalletEntity toEntity(WalletModel model) {
        if (model == null) return null;
        WalletEntity entity = new WalletEntity();
        entity.setId(model.getId());
        entity.setUuid(model.getUuid());
        entity.setName(model.getName());
        entity.setInitialBalance(model.getInitialBalance());
        entity.setUpdatedAt(model.getUpdatedAt());
        entity.setDeleted(model.isDeleted());
        entity.setColorHex(model.getColorHex());
        entity.setIconName(model.getIconName());
        return entity;
    }

    public static CategoryTotalModel toModel(CategoryTotal entity) {
        if (entity == null) return null;
        CategoryTotalModel model = new CategoryTotalModel();
        model.setCategory(entity.getCategory());
        model.setTotal(entity.getTotal());
        return model;
    }

    public static List<TransactionModel> toModelList(List<TransactionEntity> entities) {
        if (entities == null) return null;
        List<TransactionModel> models = new ArrayList<>();
        for (TransactionEntity entity : entities) {
            models.add(toModel(entity));
        }
        return models;
    }

    public static List<WalletModel> toWalletModelList(List<WalletWithBalance> entities) {
        if (entities == null) return null;
        List<WalletModel> models = new ArrayList<>();
        for (WalletWithBalance entity : entities) {
            models.add(toModel(entity));
        }
        return models;
    }

    public static List<CategoryTotalModel> toCategoryTotalModelList(List<CategoryTotal> entities) {
        if (entities == null) return null;
        List<CategoryTotalModel> models = new ArrayList<>();
        for (CategoryTotal entity : entities) {
            models.add(toModel(entity));
        }
        return models;
    }

    public static CategoryModel toModel(CategoryEntity entity) {
        if (entity == null) return null;
        CategoryModel model = new CategoryModel();
        model.setId(entity.getId());
        model.setUuid(entity.getUuid());
        model.setUpdatedAt(entity.getUpdatedAt());
        model.setDeleted(entity.isDeleted());
        model.setName(entity.getName());
        model.setType(entity.getType());
        model.setColorHex(entity.getColorHex());
        model.setIconName(entity.getIconName());
        return model;
    }

    public static CategoryEntity toEntity(CategoryModel model) {
        if (model == null) return null;
        CategoryEntity entity = new CategoryEntity();
        entity.setId(model.getId());
        entity.setUuid(model.getUuid());
        entity.setUpdatedAt(model.getUpdatedAt());
        entity.setDeleted(model.isDeleted());
        entity.setName(model.getName());
        entity.setType(model.getType());
        entity.setColorHex(model.getColorHex());
        entity.setIconName(model.getIconName());
        return entity;
    }

    public static List<CategoryModel> toCategoryModelList(List<CategoryEntity> entities) {
        if (entities == null) return null;
        List<CategoryModel> models = new ArrayList<>();
        for (CategoryEntity entity : entities) {
            models.add(toModel(entity));
        }
        return models;
    }

    public static LoanModel toModel(LoanEntity entity) {
        if (entity == null) return null;
        LoanModel model = new LoanModel();
        model.setId(entity.getId());
        model.setUuid(entity.getUuid());
        model.setUpdatedAt(entity.getUpdatedAt());
        model.setDeleted(entity.isDeleted());
        model.setWalletId(entity.getWalletId());
        model.setType(LoanType.fromString(entity.getType()));
        model.setCounterpartyName(entity.getCounterpartyName());
        model.setAmount(entity.getAmount());
        model.setPaidAmount(entity.getPaidAmount());
        model.setStatus(LoanStatus.fromString(entity.getStatus()));
        model.setDueDateMillis(entity.getDueDateMillis());
        model.setCreatedAtMillis(entity.getCreatedAtMillis());
        model.setSettledAtMillis(entity.getSettledAtMillis());
        model.setNote(entity.getNote());
        model.setImageUri(entity.getImageUri());
        model.setReminderCount(entity.getReminderCount());
        model.setLastRemindedAtMillis(entity.getLastRemindedAtMillis());
        return model;
    }

    public static LoanEntity toEntity(LoanModel model) {
        if (model == null) return null;
        LoanEntity entity = new LoanEntity();
        entity.setId(model.getId());
        entity.setUuid(model.getUuid());
        entity.setUpdatedAt(model.getUpdatedAt());
        entity.setDeleted(model.isDeleted());
        entity.setWalletId(model.getWalletId());
        entity.setType(model.getType().key());
        entity.setCounterpartyName(model.getCounterpartyName());
        entity.setAmount(model.getAmount());
        entity.setPaidAmount(model.getPaidAmount());
        entity.setStatus(model.getStatus().key());
        entity.setDueDateMillis(model.getDueDateMillis());
        entity.setCreatedAtMillis(model.getCreatedAtMillis());
        entity.setSettledAtMillis(model.getSettledAtMillis());
        entity.setNote(model.getNote());
        entity.setImageUri(model.getImageUri());
        entity.setReminderCount(model.getReminderCount());
        entity.setLastRemindedAtMillis(model.getLastRemindedAtMillis());
        return entity;
    }

    public static List<LoanModel> toLoanModelList(List<LoanEntity> entities) {
        if (entities == null) return null;
        List<LoanModel> models = new ArrayList<>();
        for (LoanEntity entity : entities) {
            models.add(toModel(entity));
        }
        return models;
    }
}
