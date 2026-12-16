package com.example.expensetracker.core.domain.model;

/**
 * Relationship state between the signed-in user and another account.
 */
public enum FriendshipStatus {
    PENDING_INCOMING,
    PENDING_OUTGOING,
    ACCEPTED
}
