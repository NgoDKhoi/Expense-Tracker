package com.example.expensetracker.core.domain.model;

/**
 * Immutable conversation turn passed to multi-turn LLM providers (role = "user" or "model").
 */
public final class ChatTurn {

    public static final String ROLE_USER = "user";
    public static final String ROLE_MODEL = "model";

    private final String role;
    private final String text;
    private final long timestampMillis;

    public ChatTurn(String role, String text, long timestampMillis) {
        this.role = ROLE_MODEL.equalsIgnoreCase(role) ? ROLE_MODEL : ROLE_USER;
        this.text = text != null ? text.trim() : "";
        this.timestampMillis = timestampMillis;
    }

    public String getRole() {
        return role;
    }

    public String getText() {
        return text;
    }

    public long getTimestampMillis() {
        return timestampMillis;
    }

    public boolean isUser() {
        return ROLE_USER.equals(role);
    }
}
