package com.jewelwise.order;

public record OrderStatusHistoryResponse(
        String previousStatus,
        String newStatus,
        String status,
        String note,
        String changedBy,
        String updatedBy,
        String createdAt
) {
    public OrderStatusHistoryResponse(
            String previousStatus,
            String newStatus,
            String note,
            String changedBy,
            String createdAt
    ) {
        this(previousStatus, newStatus, newStatus, note, changedBy, changedBy, createdAt);
    }
}
