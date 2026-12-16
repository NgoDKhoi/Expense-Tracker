package com.example.expensetracker.core.network.sync.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Payload with addressee_id only so Postgres server defaults fill requester_id and status.
 */
public class CreateFriendshipRequest {
    @SerializedName("addressee_id")
    public final String addresseeId;

    public CreateFriendshipRequest(String addresseeId) {
        this.addresseeId = addresseeId;
    }
}
