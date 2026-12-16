package com.jewelwise.notification;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class NotificationService {

    private final JdbcTemplate jdbc;

    public NotificationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void createNotification(Long userId, String orderId, String title, String message, String type) {
        if (userId == null || title == null || title.isBlank() || message == null || message.isBlank()) {
            return;
        }
        String safeType = (type == null || type.isBlank()) ? "INFO" : type.trim().toUpperCase();
        jdbc.update(
                """
                INSERT INTO notifications (user_id, order_id, title, message, type, is_read)
                VALUES (?, ?, ?, ?, ?, FALSE)
                """,
                userId,
                (orderId == null || orderId.isBlank()) ? null : orderId.trim(),
                title.trim(),
                message.trim(),
                safeType
        );
    }

    public List<NotificationResponse> getUserNotifications(long userId) {
        return jdbc.query(
                """
                SELECT notification_id, order_id, title, message, type, is_read, created_at
                FROM notifications
                WHERE user_id = ?
                ORDER BY created_at DESC, notification_id DESC
                LIMIT 50
                """,
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new NotificationResponse(
                            rs.getLong("notification_id"),
                            rs.getString("order_id"),
                            rs.getString("title"),
                            rs.getString("message"),
                            rs.getString("type"),
                            rs.getBoolean("is_read"),
                            ts != null ? ts.toInstant().toString() : ""
                    );
                },
                userId
        );
    }

    public int getUnreadCount(long userId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = FALSE",
                Integer.class,
                userId
        );
        return count != null ? count : 0;
    }

    @Transactional
    public int markAsRead(long userId, long notificationId) {
        int updated = jdbc.update(
                "UPDATE notifications SET is_read = TRUE WHERE notification_id = ? AND user_id = ?",
                notificationId,
                userId
        );
        if (updated == 0) {
            throw new NoSuchElementException("Notification was not found for this account.");
        }
        return getUnreadCount(userId);
    }

    @Transactional
    public int markAllAsRead(long userId) {
        jdbc.update(
                "UPDATE notifications SET is_read = TRUE WHERE user_id = ? AND is_read = FALSE",
                userId
        );
        return 0;
    }
}
