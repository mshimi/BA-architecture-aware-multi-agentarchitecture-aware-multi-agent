package com.example.demo.fulfilment.internal.queries.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The trip's recorded revisions as a CHANGE timeline — the shape behind
 * {@code GET /api/admin/fulfilment/bookings/{reference}/trip-versions}.
 *
 * <p><strong>Changes, not snapshots.</strong> Each version carries only what moved against the revision
 * before it ({@code field, from, to}), because that is what an operator reads a timeline for; the current
 * whole-trip truth is the detail endpoint's business. The {@code MINT} revision carries no change lines —
 * it IS the baseline everything after it is measured against.
 *
 * <p><strong>Recorded from the day the audit went live.</strong> The trail behind this is Envers writing
 * {@code fulfilment_trips_aud}; the JPA {@code @Version} counter says HOW MANY times a trip moved but
 * stores nothing about what each move was, so history before the audit existed cannot be reconstructed —
 * {@code recordedRevisions} may be smaller than the entity's version counter, and an empty list on an old
 * trip means "no change since the audit began", not "never changed".
 */
public record TripVersionsView(

        UUID tripId,

        /** How many revisions the audit holds — the honest count, not the entity's {@code @Version}. */
        int recordedRevisions,

        /** Newest first — how a timeline reads. */
        List<VersionView> versions) {

    /** One committed change to the trip. {@code MINT} is the first recorded revision (no diff lines). */
    public record VersionView(int revision, Instant at, Kind kind, ActorView actor, List<ChangeView> changes) {
    }

    /**
     * Who acted, as the revision stamped them — null when the system did (the mint from an order paying,
     * a listener, a job). The name is the one the token carried at the act, never a live join.
     */
    public record ActorView(UUID id, String name, String role) {
    }

    /** What a revision was: the baseline write, or a later modification. */
    public enum Kind {
        MINT,
        CHANGE
    }

    /** One fact that moved: its label, what it read before, what it reads now. */
    public record ChangeView(String field, String from, String to) {
    }
}
