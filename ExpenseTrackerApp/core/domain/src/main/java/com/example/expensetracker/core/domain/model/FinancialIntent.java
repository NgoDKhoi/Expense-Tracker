package com.example.expensetracker.core.domain.model;

import java.util.Locale;

/**
 * Matches the 10 Vietnamese financial query intents (9 ML v2 + QUERY_LOANS v3).
 */
public enum FinancialIntent {
    QUERY_TODAY_SUMMARY,
    QUERY_PERIOD_TOTAL,
    QUERY_CATEGORY_SPEND,
    QUERY_TOP_CATEGORY,
    CHECK_ANOMALY,
    FORECAST_MONTH_END,
    WALLET_HEALTH,
    STREAK_ADVICE,
    QUERY_LOANS,
    OUT_OF_SCOPE;

    public static FinancialIntent fromLabel(String label) {
        if (label == null || label.trim().isEmpty()) {
            return OUT_OF_SCOPE;
        }
        String normalized = label.trim().toUpperCase(Locale.ROOT);
        for (FinancialIntent intent : values()) {
            if (intent.name().equals(normalized)) {
                return intent;
            }
        }
        return OUT_OF_SCOPE;
    }
}
