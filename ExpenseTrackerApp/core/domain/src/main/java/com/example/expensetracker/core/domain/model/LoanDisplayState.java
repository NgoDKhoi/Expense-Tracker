package com.example.expensetracker.core.domain.model;

/** Five expressive GenZ states derived dynamically from type, status, and due date. */
public enum LoanDisplayState {
    TRAVELING,   // LEND + OPEN (on schedule): Tien Dang du hanh
    DRIFTING,    // LEND + OPEN (overdue): Tien bi Lac troi
    LANDED,      // LEND + SETTLED: Tien Ha canh an toan
    IN_TRANSIT,  // BORROW + OPEN: Tien Dang qua canh
    RETURNED     // BORROW + SETTLED: Da hoan tra
}
