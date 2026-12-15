package com.example.demo.pushnotification.domain;

import java.util.UUID;

/**
 * {@link NotificationType#SUPPORT_REPLY} detail — which support conversation an admin replied on ({@code ticketId})
 * and a short {@code excerpt} of the reply.
 */
public record SupportReplyPayload(UUID ticketId, String excerpt) implements Payload {
}
