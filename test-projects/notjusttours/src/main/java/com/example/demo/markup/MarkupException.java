package com.example.demo.markup;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Sealed hierarchy of {@code markup} domain-rule violations — an {@code abstract sealed class} extending
 * {@link RuntimeException} so it stays throwable/catchable while the closed set lets the web layer
 * exhaustively {@code switch} over a {@code MarkupException} when mapping failures to HTTP responses.
 */
public abstract sealed class MarkupException extends RuntimeException {

    private MarkupException(String message) {
        super(message);
    }

    /** A create input carried an unusable percentage: negative, above the cap, or more than 2 decimals (F2). */
    public static final class InvalidPercentage extends MarkupException {
        public InvalidPercentage() {
            super("markup: percentage must be >= 0");
        }

        public InvalidPercentage(String message) {
            super(message);
        }
    }

    /** A create input set {@code serviceId} without {@code serviceType} — a meaningless scope combination. */
    public static final class InvalidScope extends MarkupException {
        public InvalidScope() {
            super("markup: serviceId requires serviceType");
        }
    }

    /** {@code resolve} was called with a null supplier id — the supplier is always known at the call site. */
    public static final class MissingSupplierId extends MarkupException {
        public MissingSupplierId() {
            super("markup: supplier id is required");
        }
    }

    /** A create / deactivate was called without the acting admin's id (feeds the audit trail). */
    public static final class MissingAdminId extends MarkupException {
        public MissingAdminId() {
            super("markup: admin id is required");
        }
    }

    /** Deactivate was called without a markup id — a caller bug (400), not a lookup miss (404) (F4). */
    public static final class MissingMarkupId extends MarkupException {
        public MissingMarkupId() {
            super("markup: markup id is required");
        }
    }

    /**
     * Create with {@code replaceExisting=false} found an active row already covering the same scope (and
     * overlapping the requested validity window). When thrown by the handler it carries the blocking row's
     * essentials so the UI can show what would be replaced; the fields are null when the conflict surfaced
     * as a database constraint race instead.
     */
    public static final class ScopeConflict extends MarkupException {

        private final UUID existingId;
        private final BigDecimal existingPercentage;
        private final Instant existingCreatedAt;

        public ScopeConflict() {
            this(null, null, null);
        }

        public ScopeConflict(UUID existingId, BigDecimal existingPercentage, Instant existingCreatedAt) {
            super("markup: an active markup already exists at this scope");
            this.existingId = existingId;
            this.existingPercentage = existingPercentage;
            this.existingCreatedAt = existingCreatedAt;
        }

        public UUID existingId() {
            return existingId;
        }

        public BigDecimal existingPercentage() {
            return existingPercentage;
        }

        public Instant existingCreatedAt() {
            return existingCreatedAt;
        }
    }

    /** A create input carried an unusable validity window ({@code validFrom} not before {@code validUntil}). */
    public static final class InvalidValidityWindow extends MarkupException {
        public InvalidValidityWindow() {
            super("markup: validFrom must be before validUntil");
        }
    }

    /** Deactivate targeted a markup id that does not exist. */
    public static final class NotFound extends MarkupException {
        public NotFound(UUID markupId) {
            super("markup: not found: " + markupId);
        }
    }

    /** Deactivate targeted a markup that is already inactive. */
    public static final class AlreadyDeactivated extends MarkupException {
        public AlreadyDeactivated(UUID markupId) {
            super("markup: already deactivated: " + markupId);
        }
    }
}
