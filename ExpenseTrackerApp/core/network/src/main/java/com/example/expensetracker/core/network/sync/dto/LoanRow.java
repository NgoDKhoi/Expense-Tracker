package com.example.expensetracker.core.network.sync.dto;

import com.google.gson.annotations.SerializedName;

/** A row of public.loans (supabase/loans_schema.sql). user_id is filled by the server. */
public class LoanRow {
    public String id;
    @SerializedName("wallet_id")
    public String walletId;
    public String type;
    @SerializedName("counterparty_name")
    public String counterpartyName;
    public double amount;
    @SerializedName("paid_amount")
    public double paidAmount;
    public String status;
    @SerializedName("due_date_millis")
    public long dueDateMillis;
    @SerializedName("created_at_millis")
    public long createdAtMillis;
    @SerializedName("settled_at_millis")
    public long settledAtMillis;
    public String note;
    @SerializedName("reminder_count")
    public int reminderCount;
    @SerializedName("last_reminded_at_millis")
    public long lastRemindedAtMillis;
    @SerializedName("updated_at")
    public long updatedAt;
    public boolean deleted;
    /** Server-only; ignored on push. */
    @SerializedName("synced_at")
    public String syncedAt;
}
