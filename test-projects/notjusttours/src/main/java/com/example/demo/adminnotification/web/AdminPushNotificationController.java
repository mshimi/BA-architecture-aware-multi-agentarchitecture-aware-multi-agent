package com.example.demo.adminnotification.web;

import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The admin push-notification stream ({@code GET /api/admin/notifications/stream}) — a Server-Sent-Events channel an
 * admin's console keeps open to receive live notifications for the event kinds they follow, without polling. Under
 * {@code /api/admin/**} it is ROLE_ADMIN-gated; the stream is keyed by the {@link CurrentAdmin admin}'s id, and the
 * push listener only delivers an event to admins who follow its kind (and not to the admin who raised it).
 */
@RestController
@RequestMapping("/api/admin/notifications")
class AdminPushNotificationController {

    private final AdminPushRegistry registry;

    AdminPushNotificationController(AdminPushRegistry registry) {
        this.registry = registry;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(@CurrentAdmin UserRole.AdminRole admin) {
        return registry.open(admin.id());
    }
}
