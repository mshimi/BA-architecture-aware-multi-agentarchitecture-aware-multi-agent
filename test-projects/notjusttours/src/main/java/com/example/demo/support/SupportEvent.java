package com.example.demo.support;

import java.time.Instant;
import java.util.UUID;

/**
 * The support module's published domain events — its public API for what happened on a support ticket. Consumed by
 * the {@code notification} module (email the customer on a reply, alert staff on a new ticket); support never depends
 * on its consumers in return. Sealed so consumers can switch exhaustively; payloads are small (ids + strings) as they
 * are persisted in Modulith's {@code event_publication} table, and carry no internal types. The customer's
 * {@code customerEmail} is denormalized onto the ticket at creation and carried here so a listener can address the
 * mail without any user-directory lookup.
 */
public sealed interface SupportEvent {

    /** When the event occurred — every variant stamps this. */
    Instant occurredAt();

    /** A conversation was opened (by the customer's first message, or by an admin starting a chat). */
    record TicketOpened(UUID ticketId, UUID userId, String subject, String category, boolean openedByAdmin,
            Instant occurredAt) implements SupportEvent {

        public TicketOpened(UUID ticketId, UUID userId, String subject, String category, boolean openedByAdmin) {
            this(ticketId, userId, subject, category, openedByAdmin, Instant.now());
        }
    }

    /** The customer posted a message. {@code excerpt} is a short preview of the body. */
    record CustomerMessagePosted(UUID ticketId, UUID userId, String excerpt, Instant occurredAt)
            implements SupportEvent {

        public CustomerMessagePosted(UUID ticketId, UUID userId, String excerpt) {
            this(ticketId, userId, excerpt, Instant.now());
        }
    }

    /**
     * An admin replied to the customer. Carries the {@code customerEmail} so {@code notification} can email the
     * customer directly. (An admin private note is not a reply and raises nothing.)
     */
    record AdminReplied(UUID ticketId, UUID userId, String customerEmail, UUID adminId, String excerpt,
            Instant occurredAt) implements SupportEvent {

        public AdminReplied(UUID ticketId, UUID userId, String customerEmail, UUID adminId, String excerpt) {
            this(ticketId, userId, customerEmail, adminId, excerpt, Instant.now());
        }
    }

    /** The ticket was closed by an admin. Closure is terminal. */
    record TicketClosed(UUID ticketId, UUID userId, UUID closedByAdminId, Instant occurredAt)
            implements SupportEvent {

        public TicketClosed(UUID ticketId, UUID userId, UUID closedByAdminId) {
            this(ticketId, userId, closedByAdminId, Instant.now());
        }
    }
}
