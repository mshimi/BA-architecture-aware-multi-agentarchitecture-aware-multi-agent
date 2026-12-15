package com.example.demo.catalog.internal.application.usecases.commercial.quoting;

import java.util.UUID;

/**
 * The failures a quoting (read / calculation) use case can return when a quote cannot be produced. A sealed
 * hierarchy — all permitted subtypes live in this file — so the web layer can exhaustively map each onto an HTTP
 * status.
 *
 * <p>The quoting-side counterpart of {@code CommercialsException}: kept separate because quoting only reads, and
 * its failures are about <em>availability</em> (the excursion is missing or not sellable to this caller) rather
 * than the editing invariants. Unchecked so the query methods stay free of checked-exception plumbing.
 */
public abstract sealed class QuotingException extends RuntimeException {

    protected QuotingException(String message) {
        super(message);
    }

    /** No excursion — and therefore no commercials to quote — exists for the given id or slug. */
    public static final class ExcursionNotFound extends QuotingException {
        public ExcursionNotFound(UUID excursionId) {
            super("no quotable excursion: " + excursionId);
        }

        public ExcursionNotFound(String slug) {
            super("no quotable excursion for slug: " + slug);
        }
    }

    /**
     * The excursion is not published, so it cannot be quoted for the public storefront. An admin may still quote
     * it via {@code QuotingRules.forAdmin(..., ignorePublished = true, ...)}.
     */
    public static final class NotPublished extends QuotingException {
        public NotPublished(UUID excursionId) {
            super("excursion is not published: " + excursionId);
        }

        public NotPublished(String slug) {
            super("excursion is not published: " + slug);
        }
    }
}
