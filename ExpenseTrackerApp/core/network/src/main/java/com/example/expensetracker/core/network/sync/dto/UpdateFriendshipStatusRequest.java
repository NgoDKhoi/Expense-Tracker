package com.example.expensetracker.core.network.sync.dto;

import com.google.gson.annotations.SerializedName;

public class UpdateFriendshipStatusRequest {
    @SerializedName("status")
    public final String status;

    public UpdateFriendshipStatusRequest(String status) {
        this.status = status;
    }
}
