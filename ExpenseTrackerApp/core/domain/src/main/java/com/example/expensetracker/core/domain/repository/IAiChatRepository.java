package com.example.expensetracker.core.domain.repository;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.ChatTurn;

import java.util.List;

/**
 * AI financial advisor chat repository (Gemini REST API implementation in :core:network).
 */
public interface IAiChatRepository {
    boolean isConfigured();

    Result<String> sendPrompt(String systemInstruction, String userMessage);

    default Result<String> sendConversation(String systemInstruction, List<ChatTurn> history, String userMessage) {
        return sendPrompt(systemInstruction, userMessage);
    }
}
