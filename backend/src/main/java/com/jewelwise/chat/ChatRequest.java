package com.jewelwise.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChatRequest(
        @NotBlank(message = "Please enter a message.")
        @Size(max = 800, message = "Message cannot exceed 800 characters.")
        String message,
        @Size(max = 12, message = "Conversation history cannot exceed 12 turns.")
        List<@Valid ChatHistoryMessage> history
) {
    public ChatRequest(String message) {
        this(message, List.of());
    }

    public ChatRequest {
        history = history == null ? List.of() : List.copyOf(history);
    }
}
