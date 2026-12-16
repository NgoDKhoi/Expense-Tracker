package com.example.expensetracker.core.domain.model;

/**
 * Explainable AI (XAI) primary attribution categories for an evaluated spending transaction.
 */
public enum AnomalyReason {
    NORMAL,
    LATE_NIGHT_SPEND,
    SPIKE_VS_CATEGORY,
    OVER_DAILY_LIMIT,
    BURST_FREQUENCY
}
