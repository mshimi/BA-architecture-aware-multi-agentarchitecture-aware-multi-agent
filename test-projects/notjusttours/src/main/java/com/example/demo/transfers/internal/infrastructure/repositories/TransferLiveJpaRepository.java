package com.example.demo.transfers.internal.infrastructure.repositories;

import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link TransferLive}. Package-private — used only by the adapter. */
interface TransferLiveJpaRepository extends JpaRepository<TransferLive, UUID> {

    Optional<TransferLive> findByTripIdAndState(UUID tripId, TransferLiveState state);
}
