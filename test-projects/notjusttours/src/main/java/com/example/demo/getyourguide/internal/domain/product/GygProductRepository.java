package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * DDD repository for the complete GygProduct aggregate; infrastructure supplies the adapter.
 * Child entities are never saved independently. Identities and lookups are environment-scoped.
 * There is no delete operation because commitments and history must remain addressable.
 *
 * <p>Save and locking reads require a caller-owned transaction. Capacity workflows must use one
 * transaction across all involved repositories with consistent lock ordering. An absent row
 * cannot be locked; competing inserts are resolved by database uniqueness and a retried transaction.
 */
public interface GygProductRepository {
    /**
     * Inserts version -1 as version 0, or updates only the supplied persisted version.
     * Returns a detached aggregate with the new version; the input is not mutated.
     * Stale versions and duplicate identities throw GygRepositoryConflictException.
     * A failed save must roll back the surrounding transaction.
     */
    GygProduct save(GygProduct aggregate);

    /** Detached read, with no lock and no state transition. */
    Optional<GygProduct> findById(ChannelEnvironment environment, UUID id);

    /** Locks the aggregate row until the caller's transaction completes. */
    Optional<GygProduct> findByIdForUpdate(ChannelEnvironment environment, UUID id);

    /** Returns the whole owner aggregate for an option-level supplier ID. */
    Optional<GygProduct> findBySupplierProductId(ChannelEnvironment environment, SupplierProductId supplierProductId);

    /** Returns the owner of a connected remote option in this environment. */
    Optional<GygProduct> findByRemoteOptionId(ChannelEnvironment environment, long remoteOptionId);

    /** Bounded source-change reconciliation; IDs are stable catalog excursion UUIDs. */
    List<GygProduct> findByExcursionId(ChannelEnvironment environment, UUID excursionId, int limit);
}

