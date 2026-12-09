package com.jewelwise.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "Please enter a message.")
        @Size(max = 500, message = "Message cannot exceed 500 characters.")
        String message
) {}
