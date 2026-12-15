package com.example.demo.catalog.internal.domain.excursion;

import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;

/**
 * The domain exceptions raised by the {@link Excursion} aggregate and its value objects when a business /
 * validation invariant is violated. A sealed hierarchy (all permitted subtypes live in this file), so callers
 * — e.g. a use-case implementation — can exhaustively map
 * each failure onto a {@code Result.failure(...)} or an HTTP response.
 *
 * <p>Unchecked (extends {@link RuntimeException}) so the value objects' compact constructors and {@code of}
 * factories can throw it without polluting every signature; structural {@code null} preconditions stay as
 * {@link java.util.Objects#requireNonNull} (a {@link NullPointerException} signals a programming error, not a
 * domain rule).
 */
public abstract sealed class ExcursionException extends RuntimeException {

    protected ExcursionException(String message) {
        super(message);
    }

    /** An English title was required but not provided. */
    public static final class EnglishTitleRequired extends ExcursionException {
        public EnglishTitleRequired() {
            super("an English title is required");
        }
    }

    /** A content text or ordering value was invalid (blank, too long, or a negative order). */
    public static final class InvalidContent extends ExcursionException {
        public InvalidContent(String message) {
            super(message);
        }
    }

    /** The content has not been initialised yet — its title must be set first. */
    public static final class ContentNotInitialized extends ExcursionException {
        public ContentNotInitialized() {
            super("set the title first");
        }
    }

    /** A locale was approved for indexing without a structurally complete translation to back it. */
    public static final class LocaleNotTranslated extends ExcursionException {
        public LocaleNotTranslated(com.example.demo.language.Language locale) {
            super("the " + locale.name() + " content is not completely translated, so it cannot be approved for indexing");
        }
    }

    /** No admin note with that id on that excursion (also covers a note under a different excursion). */
    public static final class AdminNoteNotFound extends ExcursionException {
        public AdminNoteNotFound(java.util.UUID id) {
            super("no admin note " + id + " on this excursion");
        }
    }

    /** No admin document with that id on that excursion. */
    public static final class AdminDocumentNotFound extends ExcursionException {
        public AdminDocumentNotFound(java.util.UUID id) {
            super("no admin document " + id + " on this excursion");
        }
    }

    /** An admin note failed validation (blank, or over the length cap). */
    public static final class InvalidAdminNote extends ExcursionException {
        public InvalidAdminNote(String message) {
            super(message);
        }
    }

    /** An admin document upload was refused (empty, oversize, or a type the library does not accept). */
    public static final class AdminDocumentRejected extends ExcursionException {
        public AdminDocumentRejected(String message) {
            super(message);
        }
    }

    /** The slug is not in canonical form, or could not be derived from the given text. */
    public static final class InvalidSlug extends ExcursionException {
        public InvalidSlug(String message) {
            super(message);
        }
    }

    /** Another excursion already uses the (title-derived) slug. */
    public static final class SlugAlreadyExists extends ExcursionException {
        public SlugAlreadyExists(String slug) {
            super("an excursion with slug '" + slug + "' already exists");
        }
    }

    /** The supplier information was invalid. */
    public static final class InvalidSupplier extends ExcursionException {
        public InvalidSupplier(String message) {
            super(message);
        }
    }

    /** The pickup time window was invalid. */
    public static final class InvalidPickupWindow extends ExcursionException {
        public InvalidPickupWindow(String message) {
            super(message);
        }
    }

    /** The publication state was invalid, or the requested lifecycle transition is not allowed. */
    public static final class InvalidPublication extends ExcursionException {
        public InvalidPublication(String message) {
            super(message);
        }
    }

    /** A media operation was rejected (duplicate, limit reached, not found, or a missing id). */
    public static final class MediaRejected extends ExcursionException {
        public MediaRejected(String message) {
            super(message);
        }
    }

    /** Uploading a media file was rejected by the media module (e.g. unsupported type or file too large). */
    public static final class MediaUploadFailed extends ExcursionException {
        public MediaUploadFailed(String message) {
            super(message);
        }
    }

    /** A transfer-area rule cannot be assigned because transfer is not offered for the excursion. */
    public static final class TransferNotOffered extends ExcursionException {
        public TransferNotOffered(String message) {
            super(message);
        }
    }

    /** A referenced {@code excursionref} entity (category / tag / info-item / review-point / booking-field)
     *  does not exist or is not active. */
    public static final class InvalidReference extends ExcursionException {
        public InvalidReference(String message) {
            super(message);
        }
    }

    /** The party-size range was invalid (minPax &lt; 1, or maxPax &lt; minPax). */
    public static final class InvalidPaxRange extends ExcursionException {
        public InvalidPaxRange(String message) {
            super(message);
        }
    }

    /** The duration was invalid (must be a positive number of minutes). */
    public static final class InvalidDuration extends ExcursionException {
        public InvalidDuration(String message) {
            super(message);
        }
    }

    /** The child-admission setting was invalid (negative age, or no minimum age when children are barred). */
    public static final class InvalidChildAdmission extends ExcursionException {
        public InvalidChildAdmission(String message) {
            super(message);
        }
    }

    /** The cancellation policy was invalid (blank name, no tiers, duplicate thresholds, or non-monotonic refunds). */
    public static final class InvalidCancellationPolicy extends ExcursionException {
        public InvalidCancellationPolicy(String message) {
            super(message);
        }
    }

    /** The children policy was invalid (blank name, no bands, or overlapping age ranges). */
    public static final class InvalidChildrenPolicy extends ExcursionException {
        public InvalidChildrenPolicy(String message) {
            super(message);
        }
    }

    /** A children policy would overlap the child-pricing role of one already assigned to the excursion. */
    public static final class ChildrenPolicyUsageConflict extends ExcursionException {
        public ChildrenPolicyUsageConflict(String message) {
            super(message);
        }
    }

    /** No children policy with the given id is assigned to the excursion. */
    public static final class ChildrenPolicyNotFound extends ExcursionException {
        public ChildrenPolicyNotFound(String message) {
            super(message);
        }
    }

    /** No custom info item with the given id exists on the excursion. */
    public static final class CustomInfoItemNotFound extends ExcursionException {
        public CustomInfoItemNotFound(java.util.UUID itemId) {
            super("no custom info item with id " + itemId + " on this excursion");
        }
    }

    /**
     * A per-excursion arrangement that is not a permutation of the assigned ids (missing, not assigned, null or
     * duplicated). The editor always sends the whole list, so this is a stale-client or bug signal — 422.
     */
    public static final class InvalidReorder extends ExcursionException {
        public InvalidReorder(String message) {
            super(message);
        }
    }

    /** No excursion exists with the given id. */
    public static final class ExcursionNotFound extends ExcursionException {
        public ExcursionNotFound(java.util.UUID id) {
            super("Excursion not found: " + id);
        }

        public ExcursionNotFound(String slug) {
            super("Excursion not found for slug: " + slug);
        }
    }

    /**
     * The SHARED ↔ PRIVATE switch was refused because travellers hold seats on this excursion — the two
     * types mean different capacity semantics, and a booked seat must keep meaning what it meant when it
     * was sold. Re-attempt once the standing bookings have run or been cancelled.
     */
    public static final class TypeChangeBlockedByBookings extends ExcursionException {
        public TypeChangeBlockedByBookings(java.util.UUID excursionId) {
            super("The excursion type cannot be changed while travellers hold seats on it — "
                    + "wait for the standing bookings to run or be cancelled (excursion " + excursionId + ")");
        }
    }

    /**
     * A currency change was refused because travellers hold seats. Standing holds were quoted in the old
     * currency; the change wipes every price, and a held seat must keep meaning the money it was sold for.
     * Re-attempt once the standing bookings have run or been cancelled.
     */
    public static final class CurrencyChangeBlockedByBookings extends ExcursionException {
        public CurrencyChangeBlockedByBookings(java.util.UUID excursionId) {
            super("The cost currency cannot be changed while travellers hold seats on this excursion — "
                    + "wait for the standing bookings to run or be cancelled (excursion " + excursionId + ")");
        }
    }

    /**
     * The excursion is not complete enough to be published: it carries the {@link PublishRequirement}s the user
     * must still satisfy (see {@code Excursion.readinessReport()}).
     */
    public static final class NotReadyForPublication extends ExcursionException {

        private final transient java.util.List<PublishRequirement> missing;

        public NotReadyForPublication(java.util.List<PublishRequirement> missing) {
            super("not ready to publish; missing: "
                    + missing.stream().map(PublishRequirement::code).toList());
            this.missing = java.util.List.copyOf(missing);
        }

        /** The requirements the excursion does not yet satisfy. */
        public java.util.List<PublishRequirement> missing() {
            return missing;
        }
    }
}
