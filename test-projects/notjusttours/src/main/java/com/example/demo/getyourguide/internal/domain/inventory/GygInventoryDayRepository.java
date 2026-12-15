package com.example.demo.getyourguide.internal.domain.inventory;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;

/**
 * DDD repository for the complete GygInventoryDay aggregate; infrastructure supplies the adapter.
 * Child entities are never saved independently. Identities and lookups are environment-scoped.
 * There is no delete operation because commitments and history must remain addressable.
 *
 * <p>Save and locking reads require a caller-owned transaction. Capacity workflows must use one
 * transaction across all involved repositories with consistent lock ordering. An absent row
 * cannot be locked; competing inserts are resolved by database uniqueness and a retried transaction.
 */
public interface GygInventoryDayRepository {
    /**
     * Inserts version -1 as version 0, or updates only the supplied persisted version.
     * Returns a detached aggregate with the new version; the input is not mutated.
     * Stale versions and duplicate identities throw GygRepositoryConflictException.
     * A failed save must roll back the surrounding transaction.
     */
    GygInventoryDay save(GygInventoryDay aggregate);

    /** Detached read, with no lock and no state transition. */
    Optional<GygInventoryDay> findById(InventoryDayId id);

    /** Locks the aggregate row until the caller's transaction completes. */
    Optional<GygInventoryDay> findByIdForUpdate(InventoryDayId id);

    /** Bounded inclusive activity-day range for one pool; no capacity is allocated by a read. */
    List<GygInventoryDay> findByPool(ChannelEnvironment environment, UUID poolId,
                                    LocalDate fromInclusive, LocalDate toInclusive, int limit);
}

