package com.example.demo.transfers.internal.domain.live;

import java.util.UUID;

/**
 * Domain-rule violations of the {@link TransferLive} projection. A sealed hierarchy (all variants in this file),
 * so handlers can exhaustively map failures. Unchecked (extends {@link RuntimeException}). Minimal for now — it
 * grows as the recompute / read side lands.
 */
public abstract sealed class TransferLiveException extends RuntimeException {

    protected TransferLiveException(String message) {
        super(message);
    }

    /** No live row exists for the given trip. */
    public static final class TransferLiveNotFound extends TransferLiveException {
        public TransferLiveNotFound(UUID tripId) {
            super("No live transfer for trip: " + tripId);
        }
    }
}
