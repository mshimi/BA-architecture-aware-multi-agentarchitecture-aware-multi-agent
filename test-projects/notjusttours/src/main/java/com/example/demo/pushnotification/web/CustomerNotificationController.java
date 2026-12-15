package com.example.demo.pushnotification.web;

import com.example.demo.pushnotification.application.GetCustomerNotificationsUseCase;
import com.example.demo.pushnotification.application.MarkCustomerNotificationReadUseCase;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's notification centre ({@code /api/notifications}) — reads the persisted notifications, complementing
 * the live {@link PushNotificationController} SSE stream (the stream delivers new ones as they happen; these endpoints
 * back-fill the list on load and drive the unread badge), and flips them read again.
 *
 * <p><strong>Customers only.</strong> The {@code /api/notifications/**} rule gates the URL to the {@code CUSTOMER}
 * role and {@link CurrentCustomer} injects (and re-checks) the signed-in customer, so a customer only ever reads their
 * own notifications. The list endpoints are capped at 10 by {@link GetCustomerNotificationsUseCase}; the mark-read
 * endpoints scope every write to the caller via {@link MarkCustomerNotificationReadUseCase}.
 */
@RestController
@RequestMapping("/api/notifications")
class CustomerNotificationController {

    private final GetCustomerNotificationsUseCase notifications;
    private final MarkCustomerNotificationReadUseCase markRead;

    CustomerNotificationController(GetCustomerNotificationsUseCase notifications,
            MarkCustomerNotificationReadUseCase markRead) {
        this.notifications = notifications;
        this.markRead = markRead;
    }

    /** The customer's most recent notifications (newest first, at most 10). */
    @GetMapping
    List<NotificationView> recent(@CurrentCustomer UserRole.CustomerRole customer) {
        return notifications.recent(customer.id()).stream().map(NotificationView::of).toList();
    }

    /** The customer's unread ("new") notifications (newest first, at most 10). */
    @GetMapping("/unread")
    List<NotificationView> unread(@CurrentCustomer UserRole.CustomerRole customer) {
        return notifications.unread(customer.id()).stream().map(NotificationView::of).toList();
    }

    /** How many unread notifications the customer has — the badge count. */
    @GetMapping("/unread/count")
    long unreadCount(@CurrentCustomer UserRole.CustomerRole customer) {
        return notifications.unreadCount(customer.id());
    }

    /** Mark one notification read (idempotent). 404 when it does not exist or is not the caller's. */
    @PostMapping("/{id}/read")
    ResponseEntity<Void> read(@CurrentCustomer UserRole.CustomerRole customer, @PathVariable UUID id) {
        return markRead.markRead(customer.id(), id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    /** Mark all the customer's unread notifications read (bounded per call — repeat to drain a huge backlog). */
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@CurrentCustomer UserRole.CustomerRole customer) {
        markRead.markAllRead(customer.id());
    }
}
