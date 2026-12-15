package com.example.demo.adminnotification.web;

import com.example.demo.adminnotification.application.GetAdminNotificationsUseCase;
import com.example.demo.adminnotification.application.MarkAdminNotificationReadUseCase;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin notification centre ({@code /api/admin/notifications}, ROLE_ADMIN) — reads the persisted broadcast
 * notifications filtered to the kinds the admin follows, complementing the live SSE stream. Each admin sees their own
 * read state (per-admin receipts); notifications an admin raised themselves are excluded.
 */
@RestController
@RequestMapping("/api/admin/notifications")
class AdminNotificationController {

    private final GetAdminNotificationsUseCase notifications;
    private final MarkAdminNotificationReadUseCase markRead;

    AdminNotificationController(GetAdminNotificationsUseCase notifications,
            MarkAdminNotificationReadUseCase markRead) {
        this.notifications = notifications;
        this.markRead = markRead;
    }

    /** The admin's most recent followed notifications (newest first, at most 10), each flagged read/unread. */
    @GetMapping
    List<AdminNotificationView> recent(@CurrentAdmin UserRole.AdminRole admin) {
        return notifications.recent(admin.id()).stream().map(AdminNotificationView::of).toList();
    }

    /** The admin's unread followed notifications (newest first, at most 10). */
    @GetMapping("/unread")
    List<AdminNotificationView> unread(@CurrentAdmin UserRole.AdminRole admin) {
        return notifications.unread(admin.id()).stream().map(AdminNotificationView::of).toList();
    }

    /** How many unread followed notifications the admin has — the badge count. */
    @GetMapping("/unread/count")
    long unreadCount(@CurrentAdmin UserRole.AdminRole admin) {
        return notifications.unreadCount(admin.id());
    }

    /** Mark one notification read for the admin. */
    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@CurrentAdmin UserRole.AdminRole admin, @PathVariable UUID id) {
        markRead.markRead(admin.id(), id);
    }

    /** Mark all the admin's unread followed notifications read. */
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@CurrentAdmin UserRole.AdminRole admin) {
        markRead.markAllRead(admin.id());
    }
}
