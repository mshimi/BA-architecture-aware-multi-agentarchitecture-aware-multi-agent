package com.example.demo.transfers.internal.infrastructure.repositories;

import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveRepository;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link TransferLiveRepository} over {@link TransferLiveJpaRepository}. */
@Repository
class TransferLiveRepositoryAdapter implements TransferLiveRepository {

    private final TransferLiveJpaRepository jpa;

    TransferLiveRepositoryAdapter(TransferLiveJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TransferLive save(TransferLive transferLive) {
        return jpa.save(transferLive);
    }

    @Override
    public Optional<TransferLive> findLive(UUID tripId) {
        return jpa.findByTripIdAndState(tripId, TransferLiveState.LIVE);
    }
}
