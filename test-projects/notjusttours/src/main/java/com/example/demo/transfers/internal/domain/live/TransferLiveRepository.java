package com.example.demo.transfers.internal.domain.live;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link TransferLive} projection. Deliberately minimal — a projection is
 * written by the recompute and read by the storefront, so it only needs a save and a "current live row" lookup.
 * Implemented by an infrastructure adapter.
 */
public interface TransferLiveRepository {

    TransferLive save(TransferLive transferLive);

    /** The current {@code LIVE} row for a trip (at most one), or empty if the trip is not currently live. */
    Optional<TransferLive> findLive(UUID tripId);
}
