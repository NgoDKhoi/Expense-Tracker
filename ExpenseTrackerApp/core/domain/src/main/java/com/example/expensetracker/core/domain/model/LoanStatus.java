package com.example.expensetracker.core.domain.model;

import java.util.Locale;

/** Storage lifecycle status of a loan record. */
public enum LoanStatus {
    OPEN,
    SETTLED;

    public static LoanStatus fromString(String raw) {
        if (raw != null && "SETTLED".equalsIgnoreCase(raw.trim())) {
            return SETTLED;
        }
        return OPEN;
    }

    public String key() {
        return name().toUpperCase(Locale.ROOT);
    }
}
