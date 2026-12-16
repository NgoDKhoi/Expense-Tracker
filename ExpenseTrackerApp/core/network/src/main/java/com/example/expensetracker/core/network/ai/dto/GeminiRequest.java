package com.example.expensetracker.core.network.ai.dto;

import com.example.expensetracker.core.domain.model.ChatTurn;
import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class GeminiRequest {

    public static final int MAX_HISTORY_TURNS = 10;
    public static final float DEFAULT_TEMPERATURE = 0.85f;
    public static final float DEFAULT_TOP_P = 0.92f;
    public static final int DEFAULT_MAX_OUTPUT_TOKENS = 512;

    @SerializedName("system_instruction")
    public final Content systemInstruction;

    @SerializedName("contents")
    public final List<Content> contents;

    @SerializedName("generationConfig")
    public final GenerationConfig generationConfig;

    public GeminiRequest(String systemText, String userText) {
        this(systemText, Collections.emptyList(), userText);
    }

    public GeminiRequest(String systemText, List<ChatTurn> history, String userText) {
        this(systemText, history, userText, false);
    }

    public GeminiRequest(String systemText, List<ChatTurn> history, String userText, boolean disableThinking) {
        this.systemInstruction = new Content(null, Collections.singletonList(new Part(systemText != null ? systemText : "")));
        this.contents = normalizeContents(history, userText);
        ThinkingConfig thinking = disableThinking ? new ThinkingConfig(0) : null;
        this.generationConfig = new GenerationConfig(DEFAULT_TEMPERATURE, DEFAULT_TOP_P, DEFAULT_MAX_OUTPUT_TOKENS, thinking);
    }

    /**
     * Normalizes conversation history for Gemini REST API:
     * keeps up to 10 recent turns, drops leading "model" turns, merges consecutive same-role
     * turns, and guarantees a non-empty list ending with a "user" turn.
     */
    public static List<Content> normalizeContents(List<ChatTurn> history, String userText) {
        List<ChatTurn> cleaned = new ArrayList<>();
        if (history != null) {
            for (ChatTurn turn : history) {
                if (turn != null && turn.getText() != null && !turn.getText().trim().isEmpty()) {
                    cleaned.add(new ChatTurn(turn.getRole(), turn.getText().trim(), turn.getTimestampMillis()));
                }
            }
        }
        if (cleaned.size() > MAX_HISTORY_TURNS) {
            cleaned = new ArrayList<>(cleaned.subList(cleaned.size() - MAX_HISTORY_TURNS, cleaned.size()));
        }

        int firstUserIdx = 0;
        while (firstUserIdx < cleaned.size() && !cleaned.get(firstUserIdx).isUser()) {
            firstUserIdx++;
        }
        List<ChatTurn> merged = new ArrayList<>();
        for (int i = firstUserIdx; i < cleaned.size(); i++) {
            ChatTurn turn = cleaned.get(i);
            appendOrMerge(merged, turn.getRole(), turn.getText(), turn.getTimestampMillis());
        }

        String safeUserText = userText != null ? userText.trim() : "";
        if (!safeUserText.isEmpty()) {
            if (!merged.isEmpty()) {
                ChatTurn last = merged.get(merged.size() - 1);
                if (last.isUser()) {
                    if (!last.getText().equalsIgnoreCase(safeUserText)) {
                        merged.set(
                                merged.size() - 1,
                                new ChatTurn(ChatTurn.ROLE_USER, last.getText() + "\n" + safeUserText, last.getTimestampMillis())
                        );
                    }
                } else {
                    merged.add(new ChatTurn(ChatTurn.ROLE_USER, safeUserText, System.currentTimeMillis()));
                }
            } else {
                merged.add(new ChatTurn(ChatTurn.ROLE_USER, safeUserText, System.currentTimeMillis()));
            }
        }

        if (merged.isEmpty()) {
            merged.add(new ChatTurn(ChatTurn.ROLE_USER, "", System.currentTimeMillis()));
        }

        List<Content> out = new ArrayList<>(merged.size());
        for (ChatTurn turn : merged) {
            out.add(new Content(turn.getRole(), Collections.singletonList(new Part(turn.getText()))));
        }
        return Collections.unmodifiableList(out);
    }

    private static void appendOrMerge(List<ChatTurn> list, String role, String text, long timestamp) {
        if (!list.isEmpty()) {
            ChatTurn prev = list.get(list.size() - 1);
            if (prev.getRole().equals(role)) {
                list.set(list.size() - 1, new ChatTurn(role, prev.getText() + "\n" + text, timestamp));
                return;
            }
        }
        list.add(new ChatTurn(role, text, timestamp));
    }

    public static class GenerationConfig {
        @SerializedName("temperature")
        public final float temperature;

        @SerializedName("topP")
        public final float topP;

        @SerializedName("maxOutputTokens")
        public final int maxOutputTokens;

        @SerializedName("thinkingConfig")
        public final ThinkingConfig thinkingConfig;

        public GenerationConfig(float temperature, float topP, int maxOutputTokens) {
            this(temperature, topP, maxOutputTokens, null);
        }

        public GenerationConfig(float temperature, float topP, int maxOutputTokens, ThinkingConfig thinkingConfig) {
            this.temperature = temperature;
            this.topP = topP;
            this.maxOutputTokens = maxOutputTokens;
            this.thinkingConfig = thinkingConfig;
        }
    }

    public static class ThinkingConfig {
        @SerializedName("thinkingBudget")
        public final int thinkingBudget;

        public ThinkingConfig(int thinkingBudget) {
            this.thinkingBudget = thinkingBudget;
        }
    }

    public static class Content {
        @SerializedName("role")
        public final String role;

        @SerializedName("parts")
        public final List<Part> parts;

        public Content(String role, List<Part> parts) {
            this.role = role;
            this.parts = parts;
        }
    }

    public static class Part {
        @SerializedName("text")
        public final String text;

        public Part(String text) {
            this.text = text;
        }
    }
}
