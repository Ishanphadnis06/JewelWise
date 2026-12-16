package com.jewelwise.notification;

public record NotificationResponse(
        long notificationId,
        long id,
        String orderId,
        String referenceOrderId,
        String title,
        String message,
        String type,
        boolean read,
        String createdAt
) {
    public NotificationResponse(
            long notificationId,
            String orderId,
            String title,
            String message,
            String type,
            boolean read,
            String createdAt
    ) {
        this(notificationId, notificationId, orderId, orderId, title, message, type, read, createdAt);
    }
}
