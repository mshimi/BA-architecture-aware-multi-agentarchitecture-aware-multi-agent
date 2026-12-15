package com.example.demo.getyourguide.internal.domain.booking;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * DDD repository for the complete GygBooking aggregate; infrastructure supplies the adapter.
 * Child entities are never saved independently. Identities and lookups are environment-scoped.
 * There is no delete operation because commitments and history must remain addressable.
 *
 * <p>Save and locking reads require a caller-owned transaction. Capacity workflows must use one
 * transaction across all involved repositories with consistent lock ordering. An absent row
 * cannot be locked; competing inserts are resolved by database uniqueness and a retried transaction.
 */
public interface GygBookingRepository {
    /**
     * Inserts version -1 as version 0, or updates only the supplied persisted version.
     * Returns a detached aggregate with the new version; the input is not mutated.
     * Stale versions and duplicate identities throw GygRepositoryConflictException.
     * A failed save must roll back the surrounding transaction.
     */
    GygBooking save(GygBooking aggregate);

    /** Detached read, with no lock and no state transition. */
    Optional<GygBooking> findById(ChannelEnvironment environment, UUID id);

    /** Locks the aggregate row until the caller's transaction completes. */
    Optional<GygBooking> findByIdForUpdate(ChannelEnvironment environment, UUID id);

    /** Environment-scoped supplier booking identity. */
    Optional<GygBooking> findByReference(ChannelEnvironment environment, SupplierBookingReference reference);

    /** At most one booking can consume a given reservation in an environment. */
    Optional<GygBooking> findByReservationId(ChannelEnvironment environment, UUID reservationId);

    /** Amendments may produce several bookings under one GYG reference; it is deliberately not unique. */
    List<GygBooking> findByGygBookingReference(ChannelEnvironment environment, String reference, int limit);
}

