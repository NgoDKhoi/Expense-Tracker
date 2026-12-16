package com.example.expensetracker.core.network.sync.dto;

import com.google.gson.annotations.SerializedName;

public class FriendshipRow {
    @SerializedName("id")
    public String id;
    @SerializedName("requester_id")
    public String requesterId;
    @SerializedName("addressee_id")
    public String addresseeId;
    @SerializedName("status")
    public String status;
    @SerializedName("created_at")
    public String createdAt;
    @SerializedName("other_user_id")
    public String otherUserId;
    @SerializedName("display_name")
    public String displayName;
    @SerializedName("username")
    public String username;
    @SerializedName("streak_days")
    public int streakDays;
    @SerializedName("total_safe_days")
    public int totalSafeDays;
    @SerializedName("stage")
    public String stage;

    public FriendshipRow() {
    }
}
