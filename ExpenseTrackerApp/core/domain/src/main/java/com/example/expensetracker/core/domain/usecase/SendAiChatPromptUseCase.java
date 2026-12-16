package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.ChatTurn;
import com.example.expensetracker.core.domain.repository.IAiChatRepository;

import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

public class SendAiChatPromptUseCase {
    private final IAiChatRepository repository;

    @Inject
    public SendAiChatPromptUseCase(IAiChatRepository repository) {
        this.repository = repository;
    }

    public boolean isConfigured() {
        return repository.isConfigured();
    }

    public Result<String> execute(String systemInstruction, String userMessage) {
        return repository.sendPrompt(systemInstruction, userMessage);
    }

    public Result<String> executeConversation(String systemInstruction, List<ChatTurn> history, String userMessage) {
        List<ChatTurn> safeHistory = history != null ? history : Collections.emptyList();
        return repository.sendConversation(systemInstruction, safeHistory, userMessage);
    }
}
