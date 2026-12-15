package com.example.demo.review;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code review} module — its public API for what has happened to a review.
 * Published automatically when the {@code Review} aggregate is saved (it extends
 * {@code AbstractAggregateRoot} and {@code registerEvent}s these). Sealed so consumers can exhaustively
 * {@code switch}. Payloads stay small (ids only) — they are persisted in Modulith's
 * {@code event_publication} table, and any personal data a consumer needs is resolved at handling time.
 */
public sealed interface ReviewEvent {

    /** When the event occurred. */
    Instant occurredAt();

    /**
     * A review was opened and is waiting for the customer to fill it in — raised once per review row when
     * the booking-completed listener registers it (one for an excursion, one per leg for a transfer).
     * Carries the {@code reviewId} (so a consumer can deep-link the customer to it), the {@code ownerId}
     * (the customer to reach — address resolved at send time) and the originating {@code bookingReference}.
     *
     * <p><strong>Reacts:</strong> {@code notification} sends the "please review your trip" email.
     */
    record Opened(UUID reviewId, UUID ownerId, String bookingReference, Instant occurredAt)
            implements ReviewEvent {

        public Opened(UUID reviewId, UUID ownerId, String bookingReference) {
            this(reviewId, ownerId, bookingReference, Instant.now());
        }
    }
}