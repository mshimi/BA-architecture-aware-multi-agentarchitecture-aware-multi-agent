package com.example.demo.pushnotification.domain;

import java.util.UUID;

/**
 * {@link NotificationType#SUPPORT_CLOSED} detail — which support conversation ({@code ticketId}) an admin closed. The
 * customer's chat refreshes to its closed state on receiving it.
 */
public record SupportClosedPayload(UUID ticketId) implements Payload {
}
