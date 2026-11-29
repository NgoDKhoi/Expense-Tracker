package com.example.expensetracker.core.network.auth.dto;

import com.google.gson.annotations.SerializedName;

/** PUT auth/v1/user body: Supabase merges "data" into user_metadata, so the username is kept. */
public class DisplayNameRequest {
    final Data data;

    public DisplayNameRequest(String displayName) {
        this.data = new Data(displayName);
    }

    static class Data {
        @SerializedName("display_name")
        final String displayName;

        Data(String displayName) {
            this.displayName = displayName;
        }
    }
}
