package com.example.expensetracker.core.domain.model;

import java.util.Locale;

/** Direction of a personal loan record: lending money out vs borrowing money in. */
public enum LoanType {
    LEND,
    BORROW;

    public static LoanType fromString(String raw) {
        if (raw != null && "BORROW".equalsIgnoreCase(raw.trim())) {
            return BORROW;
        }
        return LEND;
    }

    public String key() {
        return name().toUpperCase(Locale.ROOT);
    }
}
