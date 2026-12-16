package com.jewelwise.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminOrderStatusRequest(
        @NotBlank(message = "Order status is required.")
        @Size(max = 32, message = "Order status must be under 32 characters.")
        String status,

        @Size(max = 255, message = "Tracking note must be under 255 characters.")
        String trackingNote,

        @Size(max = 255, message = "Note must be under 255 characters.")
        String note
) {
    public String resolvedNote() {
        if (trackingNote != null && !trackingNote.isBlank()) {
            return trackingNote.trim();
        }
        if (note != null && !note.isBlank()) {
            return note.trim();
        }
        return null;
    }
}
