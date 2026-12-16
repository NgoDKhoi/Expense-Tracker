package com.example.expensetracker.core.domain.model;

/**
 * Domain model representing a two-way friendship or pending friend request with profile summary.
 */
public class FriendshipModel {

    private final String friendshipId;
    private final String otherUserId;
    private final String displayName;
    private final String username;
    private final int streakDays;
    private final int totalSafeDays;
    private final String stage;
    private final FriendshipStatus status;
    private final String createdAt;

    public FriendshipModel(String friendshipId,
                           String otherUserId,
                           String displayName,
                           String username,
                           int streakDays,
                           int totalSafeDays,
                           String stage,
                           FriendshipStatus status,
                           String createdAt) {
        this.friendshipId = friendshipId;
        this.otherUserId = otherUserId;
        this.displayName = displayName;
        this.username = username;
        this.streakDays = streakDays;
        this.totalSafeDays = totalSafeDays;
        this.stage = stage;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getFriendshipId() {
        return friendshipId;
    }

    public String getOtherUserId() {
        return otherUserId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getUsername() {
        return username;
    }

    public int getStreakDays() {
        return streakDays;
    }

    public int getTotalSafeDays() {
        return totalSafeDays;
    }

    public String getStage() {
        return stage;
    }

    public FriendshipStatus getStatus() {
        return status;
    }

    public String getCreatedAt() {
        return createdAt;
    }
}
