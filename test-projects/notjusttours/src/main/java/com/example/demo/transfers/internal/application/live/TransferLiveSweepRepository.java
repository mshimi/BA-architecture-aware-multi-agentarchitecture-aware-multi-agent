package com.example.demo.transfers.internal.application.live;

import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read the daily sweep uses over the projection itself: the trip ids that currently have a {@code LIVE} row, so
 * the sweep can also recompute rows whose source trip is no longer sellable (catching any removal an event missed).
 * Package-private — used only by the recompute job in this package.
 */
interface TransferLiveSweepRepository extends Repository<TransferLive, UUID> {

    @Query("select tl.tripId from TransferLive tl where tl.state = :state")
    List<UUID> tripIdsInState(@Param("state") TransferLiveState state);

    default List<UUID> liveTripIds() {
        return tripIdsInState(TransferLiveState.LIVE);
    }
}
