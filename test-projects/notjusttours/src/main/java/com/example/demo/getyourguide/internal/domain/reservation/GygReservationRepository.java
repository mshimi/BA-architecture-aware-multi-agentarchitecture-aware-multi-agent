package com.example.demo.getyourguide.internal.domain.reservation;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

/**
 * DDD repository for the complete GygReservation aggregate; infrastructure supplies the adapter.
 * Child entities are never saved independently. Identities and lookups are environment-scoped.
 * There is no delete operation because commitments and history must remain addressable.
 *
 * <p>Save and locking reads require a caller-owned transaction. Capacity workflows must use one
 * transaction across all involved repositories with consistent lock ordering. An absent row
 * cannot be locked; competing inserts are resolved by database uniqueness and a retried transaction.
 */
public interface GygReservationRepository {
    /**
     * Inserts version -1 as version 0, or updates only the supplied persisted version.
     * Returns a detached aggregate with the new version; the input is not mutated.
     * Stale versions and duplicate identities throw GygRepositoryConflictException.
     * A failed save must roll back the surrounding transaction.
     */
    GygReservation save(GygReservation aggregate);

    /** Detached read, with no lock and no state transition. */
    Optional<GygReservation> findById(ChannelEnvironment environment, UUID id);

    /** Locks the aggregate row until the caller's transaction completes. */
    Optional<GygReservation> findByIdForUpdate(ChannelEnvironment environment, UUID id);

    /** Environment-scoped supplier reservation identity. */
    Optional<GygReservation> findByReference(ChannelEnvironment environment, SupplierReservationReference reference);

    /** Bounded amendment/retry history. Caller locks the option's pool before checking or creating a hold. */
    List<GygReservation> findByGygBookingReference(ChannelEnvironment environment, String reference, int limit);

    /** Bounded cleanup candidates ordered by expiry then ID; recheck under a lock before expiring. */
    List<UUID> findExpiredHoldIds(ChannelEnvironment environment, Instant now, int limit);
}
