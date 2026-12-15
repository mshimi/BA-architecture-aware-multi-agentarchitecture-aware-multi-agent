package com.example.demo.favorites;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code favorites} module. Published automatically when the
 * {@code FavoriteExcursion} aggregate is saved or deleted (it extends {@code AbstractAggregateRoot} and
 * {@code registerEvent}s these).
 *
 * <p>Sealed so consumers can exhaustively {@code switch}. The {@code userId} is the acting principal's id — a
 * signed-in user's account id or a guest's guest id — referenced by id only (no code coupling).
 */
public sealed interface FavoriteEvent {

    /** When the change occurred. */
    Instant occurredAt();

    /** A visitor liked or unliked an excursion (also fired on both sides of a guest → account merge). */
    record StateChanged(UUID userId, String excursionSlug, boolean liked, Instant occurredAt)
            implements FavoriteEvent {
        public StateChanged(UUID userId, String excursionSlug, boolean liked) {
            this(userId, excursionSlug, liked, Instant.now());
        }
    }
}
