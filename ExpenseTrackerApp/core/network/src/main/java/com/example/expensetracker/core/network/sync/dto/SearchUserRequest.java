package com.example.expensetracker.core.network.sync.dto;

import com.google.gson.annotations.SerializedName;

public class SearchUserRequest {
    @SerializedName("p_username")
    public final String username;

    public SearchUserRequest(String username) {
        this.username = username;
    }
}
