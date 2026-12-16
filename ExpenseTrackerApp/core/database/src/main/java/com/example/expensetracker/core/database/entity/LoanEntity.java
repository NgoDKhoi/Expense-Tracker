package com.example.expensetracker.core.database.entity;

import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Room entity storing lend and borrow records synced via public.loans. */
@Entity(tableName = "loans", indices = {
        @Index(value = "uuid", unique = true),
        @Index("walletId"),
        @Index("status")})
public class LoanEntity extends SyncableEntity {
    @PrimaryKey(autoGenerate = true)
    private long id;
    private long walletId;
    private String type;
    private String counterpartyName;
    private double amount;
    private double paidAmount;
    private String status;
    private long dueDateMillis;
    private long createdAtMillis;
    private long settledAtMillis;
    private String note;
    private String imageUri;
    private int reminderCount;
    private long lastRemindedAtMillis;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public long getWalletId() { return walletId; }
    public void setWalletId(long walletId) { this.walletId = walletId; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getCounterpartyName() { return counterpartyName; }
    public void setCounterpartyName(String counterpartyName) { this.counterpartyName = counterpartyName; }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }

    public double getPaidAmount() { return paidAmount; }
    public void setPaidAmount(double paidAmount) { this.paidAmount = paidAmount; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public long getDueDateMillis() { return dueDateMillis; }
    public void setDueDateMillis(long dueDateMillis) { this.dueDateMillis = dueDateMillis; }

    public long getCreatedAtMillis() { return createdAtMillis; }
    public void setCreatedAtMillis(long createdAtMillis) { this.createdAtMillis = createdAtMillis; }

    public long getSettledAtMillis() { return settledAtMillis; }
    public void setSettledAtMillis(long settledAtMillis) { this.settledAtMillis = settledAtMillis; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getImageUri() { return imageUri; }
    public void setImageUri(String imageUri) { this.imageUri = imageUri; }

    public int getReminderCount() { return reminderCount; }
    public void setReminderCount(int reminderCount) { this.reminderCount = reminderCount; }

    public long getLastRemindedAtMillis() { return lastRemindedAtMillis; }
    public void setLastRemindedAtMillis(long lastRemindedAtMillis) { this.lastRemindedAtMillis = lastRemindedAtMillis; }
}
