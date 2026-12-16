package com.jewelwise.notification;

import com.jewelwise.auth.AuthContext;
import com.jewelwise.auth.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listMyNotifications() {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        List<NotificationResponse> list = notificationService.getUserNotifications(user.userId());
        int unread = notificationService.getUnreadCount(user.userId());
        return ResponseEntity.ok(Map.of(
                "notifications", list,
                "unreadCount", unread
        ));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Integer>> getUnreadCount() {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        return ResponseEntity.ok(Map.of("unreadCount", notificationService.getUnreadCount(user.userId())));
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<Map<String, Integer>> markRead(@PathVariable long notificationId) {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        int remaining = notificationService.markAsRead(user.userId(), notificationId);
        return ResponseEntity.ok(Map.of("unreadCount", remaining));
    }

    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Integer>> markAllRead() {
        AuthenticatedUser user = AuthContext.requireAuthenticated();
        int remaining = notificationService.markAllAsRead(user.userId());
        return ResponseEntity.ok(Map.of("unreadCount", remaining));
    }
}
