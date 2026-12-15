package com.example.demo.transfers.internal.application.live;

import com.example.demo.transfers.internal.domain.live.TransferLive;
import com.example.demo.transfers.internal.domain.live.TransferLiveRepository;
import com.example.demo.transfers.internal.domain.live.TransferLiveState;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * A stand-in for the {@code transfer_lives} projection store, so the recompute can be driven without a database.
 *
 * <p>{@link #findLive} honours the real adapter's contract — the single {@code LIVE} row for a trip — because the
 * recompute's whole idempotency story (refresh-don't-mint, the I1 duplicate-LIVE guard) hangs on that lookup. The
 * row has no getters, so state/trip are read reflectively, the same concession the domain tests make.
 */
class InMemoryTransferLives implements TransferLiveRepository {

    private final List<TransferLive> rows = new ArrayList<>();

    /** How many times save was called — lets tests assert a no-op path really did nothing. */
    int saves;

    @Override
    public TransferLive save(TransferLive transferLive) {
        saves++;
        if (!rows.contains(transferLive)) {
            rows.add(transferLive);
        }
        return transferLive;
    }

    @Override
    public Optional<TransferLive> findLive(UUID tripId) {
        return rows.stream()
                .filter(row -> tripId.equals(tripIdOf(row)) && stateOf(row) == TransferLiveState.LIVE)
                .findFirst();
    }

    List<TransferLive> all() {
        return List.copyOf(rows);
    }

    long liveCount(UUID tripId) {
        return rows.stream()
                .filter(row -> tripId.equals(tripIdOf(row)) && stateOf(row) == TransferLiveState.LIVE)
                .count();
    }

    static TransferLiveState stateOf(TransferLive row) {
        return (TransferLiveState) ReflectionTestUtils.getField(row, "state");
    }

    static UUID tripIdOf(TransferLive row) {
        return (UUID) ReflectionTestUtils.getField(row, "tripId");
    }
}
