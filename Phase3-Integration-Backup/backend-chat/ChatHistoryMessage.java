package com.jewelwise.chat;

import jakarta.validation.constraints.Size;

import java.util.Locale;

public record ChatHistoryMessage(
        @Size(max = 24, message = "History role is too long.")
        String role,
        @Size(max = 800, message = "History message cannot exceed 800 characters.")
        String content
) {
    public String normalizedRole() {
        if (role == null) return null;
        String clean = role.trim().toLowerCase(Locale.ROOT);
        if ("user".equals(clean)) return "user";
        if ("assistant".equals(clean) || "model".equals(clean)) return "assistant";
        return null;
    }

    public String sanitizedContent() {
        if (content == null) return "";
        String trimmed = content.trim();
        return trimmed.length() <= 800 ? trimmed : trimmed.substring(0, 800);
    }

    public boolean isValidTurn() {
        return normalizedRole() != null && !sanitizedContent().isBlank();
    }
}
