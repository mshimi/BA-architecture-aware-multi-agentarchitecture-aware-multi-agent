package com.example.demo.pushnotification.web;

import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The customer push-notification stream ({@code GET /api/notifications/stream}) — a Server-Sent-Events channel the
 * customer's frontend keeps open (a browser {@code EventSource}) to receive live notifications (support replies,
 * pickup details, …) as they happen, without polling.
 *
 * <p><strong>Customers only.</strong> The {@code /api/notifications/**} rule ({@code NotificationApiRules}) gates the
 * URL to the {@code CUSTOMER} role; this controller reads the {@link CurrentUser current actor} and keys the stream
 * by the customer's id, so a customer only ever receives their own notifications. The push side (registering and
 * emitting) lives in {@link PushNotificationRegistry}.
 */
@RestController
@RequestMapping("/api/notifications")
class PushNotificationController {

    private final PushNotificationRegistry registry;

    PushNotificationController(PushNotificationRegistry registry) {
        this.registry = registry;
    }

    /** Open the caller's live notification stream. Returns {@code text/event-stream}; stays open until closed. */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(@CurrentUser UserRole actor) {
        return registry.open(customerId(actor));
    }

    /** Only a signed-in customer may listen; the URL rule already enforces this, but guard defensively. */
    private static UUID customerId(UserRole actor) {
        if (actor instanceof UserRole.CustomerRole customer) {
            return customer.id();
        }
        throw new AccessDeniedException("only customers can subscribe to push notifications");
    }
}
