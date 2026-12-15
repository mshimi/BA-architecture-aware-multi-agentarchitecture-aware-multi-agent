package com.example.demo.catalog.internal.domain.excursion.publication;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * The publication state of an {@link Excursion} together with the data each transition produces.
 *
 * <p>This value object bundles the {@link ExcursionStatus} with the fields that only make sense alongside it —
 * the {@code rejectionNote} (set when, and only when, the status is {@link ExcursionStatus#REJECTED}) and the
 * publish audit ({@code publishedAt} / {@code publishedBy}). Keeping them together lets a single place own the
 * companion invariant instead of scattering three nullable fields across the aggregate.
 *
 * <p><strong>Immutable.</strong> Each transition method returns a <em>new</em> {@code Publication}; it never
 * mutates the receiver. Legality of a move is delegated to {@link ExcursionStatus#canTransitionTo} — an illegal
 * move throws {@link IllegalStateException}. The methods here guard only the lifecycle's own rules; broader gates
 * (e.g. "publish requires at least one active price rule") and the registration of domain events stay on the
 * {@link Excursion} aggregate root, which calls these methods and reacts to the returned state.
 */
@Embeddable
public record Publication(
        @Enumerated(EnumType.STRING) ExcursionStatus status,
        String rejectionNote,
        String unpublishReason,
        Instant publishedAt,
        String publishedBy)
        implements Serializable {

    public Publication {
        Objects.requireNonNull(status, "status must not be null");
        // rejectionNote is set iff the status is REJECTED.
        if (status == ExcursionStatus.REJECTED) {
            if (rejectionNote == null || rejectionNote.isBlank()) {
                throw new ExcursionException.InvalidPublication("rejectionNote is required when status is REJECTED");
            }
            rejectionNote = rejectionNote.strip();
        } else if (rejectionNote != null) {
            throw new ExcursionException.InvalidPublication(
                    "rejectionNote may only be present when status is REJECTED, but status is " + status);
        }
        // unpublishReason is the (optional) note recorded when the status is UNPUBLISHED — set when an automatic
        // unpublish captures why the excursion was taken down; never present in any other status.
        if (status == ExcursionStatus.UNPUBLISHED) {
            unpublishReason = (unpublishReason == null || unpublishReason.isBlank()) ? null : unpublishReason.strip();
        } else if (unpublishReason != null) {
            throw new ExcursionException.InvalidPublication(
                    "unpublishReason may only be present when status is UNPUBLISHED, but status is " + status);
        }
        // publish audit is present iff the status is PUBLISHED.
        if (status == ExcursionStatus.PUBLISHED) {
            Objects.requireNonNull(publishedAt, "publishedAt is required when status is PUBLISHED");
            if (publishedBy == null || publishedBy.isBlank()) {
                throw new ExcursionException.InvalidPublication("publishedBy is required when status is PUBLISHED");
            }
            publishedBy = publishedBy.strip();
        } else if (publishedAt != null || publishedBy != null) {
            throw new ExcursionException.InvalidPublication(
                    "publish audit may only be present when status is PUBLISHED, but status is " + status);
        }
    }

    /** The state a freshly created excursion starts in: {@link ExcursionStatus#DRAFT}. */
    public static Publication initial() {
        return new Publication(ExcursionStatus.DRAFT, null, null, null, null);
    }

    // ── Transitions (each returns a new Publication; throws on an illegal move) ──────────────────────

    /** {@code DRAFT}/{@code REJECTED} → {@code PENDING}: submit for review. */
    public Publication submit() {
        requireTransition(ExcursionStatus.PENDING);
        return new Publication(ExcursionStatus.PENDING, null, null, null, null);
    }

    /** {@code PENDING}/{@code UNPUBLISHED} → {@code PUBLISHED}: go live, recording who/when. */
    public Publication publish(String publishedBy) {
        requireTransition(ExcursionStatus.PUBLISHED);
        return new Publication(ExcursionStatus.PUBLISHED, null, null, Instant.now(), publishedBy);
    }

    /** {@code PUBLISHED} → {@code UNPUBLISHED}: take it down manually (re-publishable), recording no reason. */
    public Publication unpublish() {
        return unpublish(null);
    }

    /**
     * {@code PUBLISHED} → {@code UNPUBLISHED}: take it down (re-publishable), recording {@code reason} — used by
     * the automatic demotion when a published excursion loses a publish requirement. A {@code null}/blank reason
     * is a manual takedown with no note.
     */
    public Publication unpublish(String reason) {
        requireTransition(ExcursionStatus.UNPUBLISHED);
        return new Publication(ExcursionStatus.UNPUBLISHED, null, reason, null, null);
    }

    /** {@code PENDING} → {@code REJECTED}: reject review with a note explaining why. */
    public Publication reject(String note) {
        requireTransition(ExcursionStatus.REJECTED);
        return new Publication(ExcursionStatus.REJECTED, note, null, null, null);
    }

    private void requireTransition(ExcursionStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new ExcursionException.InvalidPublication(
                    "Illegal publication transition: " + status + " → " + target);
        }
    }

    // ── Predicates ───────────────────────────────────────────────────────────────────────────────

    /** Live and visible to the public. */
    boolean isPublished() {
        return status.isPublished();
    }
}