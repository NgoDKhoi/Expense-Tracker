package com.example.expensetracker.core.domain.model;

import java.util.Locale;

/**
 * Defines Piggy AI's response personality modes across local TFLite replies,
 * Gemini Cloud prompts, and Piggy status speech bubbles.
 */
public enum PiggyTone {
    GENZ_PLAYFUL,
    SAVAGE_ROAST,
    FORMAL;

    public static PiggyTone fromKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            return GENZ_PLAYFUL;
        }
        String normalized = key.trim().toUpperCase(Locale.ROOT);
        for (PiggyTone tone : values()) {
            if (tone.name().equals(normalized)) {
                return tone;
            }
        }
        return GENZ_PLAYFUL;
    }
}
