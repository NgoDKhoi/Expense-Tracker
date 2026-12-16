package com.example.expensetracker.core.domain.model;

/** Domain model representing a lend or borrow record tracked alongside wallets. */
public class LoanModel {

    private static final long MILLIS_PER_DAY = 86_400_000L;

    private long id;
    private long walletId;
    private String walletUuid;
    private LoanType type = LoanType.LEND;
    private String counterpartyName;
    private double amount;
    private double paidAmount;
    private LoanStatus status = LoanStatus.OPEN;
    private long dueDateMillis;
    private long createdAtMillis;
    private long settledAtMillis;
    private String note;
    private String imageUri;
    private int reminderCount;
    private long lastRemindedAtMillis;
    private String uuid;
    private long updatedAt;
    private boolean deleted;

    public LoanModel() {
    }

    public double getRemainingAmount() {
        if (status == LoanStatus.SETTLED) {
            return 0.0;
        }
        return Math.max(0.0, amount - paidAmount);
    }

    public boolean isOverdue(long nowMillis) {
        return status == LoanStatus.OPEN
                && dueDateMillis > 0L
                && nowMillis > dueDateMillis;
    }

    public int getOverdueDays(long nowMillis) {
        if (!isOverdue(nowMillis)) {
            return 0;
        }
        return (int) Math.max(1L, (nowMillis - dueDateMillis) / MILLIS_PER_DAY);
    }

    public LoanDisplayState resolveDisplayState(long nowMillis) {
        if (type == LoanType.BORROW) {
            return status == LoanStatus.SETTLED
                    ? LoanDisplayState.RETURNED
                    : LoanDisplayState.IN_TRANSIT;
        }
        if (status == LoanStatus.SETTLED) {
            return LoanDisplayState.LANDED;
        }
        return isOverdue(nowMillis)
                ? LoanDisplayState.DRIFTING
                : LoanDisplayState.TRAVELING;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getWalletId() {
        return walletId;
    }

    public void setWalletId(long walletId) {
        this.walletId = walletId;
    }

    public String getWalletUuid() {
        return walletUuid;
    }

    public void setWalletUuid(String walletUuid) {
        this.walletUuid = walletUuid;
    }

    public LoanType getType() {
        return type != null ? type : LoanType.LEND;
    }

    public void setType(LoanType type) {
        this.type = type != null ? type : LoanType.LEND;
    }

    public String getCounterpartyName() {
        return counterpartyName;
    }

    public void setCounterpartyName(String counterpartyName) {
        this.counterpartyName = counterpartyName;
    }

    public double getAmount() {
        return amount;
    }

    public void setAmount(double amount) {
        this.amount = amount;
    }

    public double getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(double paidAmount) {
        this.paidAmount = paidAmount;
    }

    public LoanStatus getStatus() {
        return status != null ? status : LoanStatus.OPEN;
    }

    public void setStatus(LoanStatus status) {
        this.status = status != null ? status : LoanStatus.OPEN;
    }

    public long getDueDateMillis() {
        return dueDateMillis;
    }

    public void setDueDateMillis(long dueDateMillis) {
        this.dueDateMillis = dueDateMillis;
    }

    public long getCreatedAtMillis() {
        return createdAtMillis;
    }

    public void setCreatedAtMillis(long createdAtMillis) {
        this.createdAtMillis = createdAtMillis;
    }

    public long getSettledAtMillis() {
        return settledAtMillis;
    }

    public void setSettledAtMillis(long settledAtMillis) {
        this.settledAtMillis = settledAtMillis;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getImageUri() {
        return imageUri;
    }

    public void setImageUri(String imageUri) {
        this.imageUri = imageUri;
    }

    public int getReminderCount() {
        return reminderCount;
    }

    public void setReminderCount(int reminderCount) {
        this.reminderCount = reminderCount;
    }

    public long getLastRemindedAtMillis() {
        return lastRemindedAtMillis;
    }

    public void setLastRemindedAtMillis(long lastRemindedAtMillis) {
        this.lastRemindedAtMillis = lastRemindedAtMillis;
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }
}
