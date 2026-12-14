package com.jewelwise.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Locale;

public record ChatRequest(
        @NotBlank(message = "Please enter a message.")
        @Size(max = 800, message = "Message cannot exceed 800 characters.")
        String message,
        @Size(max = 12, message = "Conversation history cannot exceed 12 turns.")
        List<@Valid ChatHistoryMessage> history,
        @Size(max = 32, message = "Context product ID cannot exceed 32 characters.")
        String contextProductId
) {
    public ChatRequest(String message) {
        this(message, List.of(), null);
    }

    public ChatRequest(String message, List<ChatHistoryMessage> history) {
        this(message, history, null);
    }

    public ChatRequest {
        history = history == null ? List.of() : List.copyOf(history);
        contextProductId = (contextProductId == null || contextProductId.isBlank())
                ? null
                : contextProductId.trim().toUpperCase(Locale.ROOT);
    }
}
