package com.example.demo.transferref;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code transferref} aggregates. Two events per aggregate, mirroring the
 * {@code excursionref} convention:
 *
 * <ul>
 *   <li><strong>{@code XxxStateChanged}</strong> — the catch-all "this reference changed", fired on
 *       <em>every</em> mutation (register / rename / image change / activation). Consumers that must react to
 *       any change track this one signal.</li>
 *   <li><strong>{@code XxxContentChanged}</strong> — the finer "the reference's <em>content</em> changed",
 *       fired on register and content edits (rename / image) but <em>not</em> on activate / deactivate. For
 *       consumers that only care about content (e.g. a read-side cache).</li>
 * </ul>
 *
 * <p>Sealed so consumers can exhaustively {@code switch}. Published automatically when the aggregate is saved
 * (each extends {@code AbstractAggregateRoot} and {@code registerEvent}s these).
 */
public sealed interface TransferRefEvent {

    /** When the change occurred. */
    Instant occurredAt();

    /** A vehicle was registered or changed. */
    record VehicleStateChanged(UUID vehicleId, Instant occurredAt) implements TransferRefEvent {
        public VehicleStateChanged(UUID vehicleId) {
            this(vehicleId, Instant.now());
        }
    }

    /** A vehicle's content changed — registered or a content edit (rename / image), not an activation. */
    record VehicleContentChanged(UUID vehicleId, Instant occurredAt) implements TransferRefEvent {
        public VehicleContentChanged(UUID vehicleId) {
            this(vehicleId, Instant.now());
        }
    }

    /** A transfer extra was registered or changed. */
    record TransferExtraStateChanged(UUID transferExtraId, Instant occurredAt) implements TransferRefEvent {
        public TransferExtraStateChanged(UUID transferExtraId) {
            this(transferExtraId, Instant.now());
        }
    }

    /** A transfer extra's content changed — registered or a content / specs edit, not an activation. */
    record TransferExtraContentChanged(UUID transferExtraId, Instant occurredAt) implements TransferRefEvent {
        public TransferExtraContentChanged(UUID transferExtraId) {
            this(transferExtraId, Instant.now());
        }
    }

    /** A transfer review point was registered or changed. */
    record TransferReviewPointStateChanged(UUID transferReviewPointId, Instant occurredAt)
            implements TransferRefEvent {
        public TransferReviewPointStateChanged(UUID transferReviewPointId) {
            this(transferReviewPointId, Instant.now());
        }
    }

    /**
     * A transfer review point's content changed — registered or a label / icon / routes / sort-order edit,
     * not an activation.
     */
    record TransferReviewPointContentChanged(UUID transferReviewPointId, Instant occurredAt)
            implements TransferRefEvent {
        public TransferReviewPointContentChanged(UUID transferReviewPointId) {
            this(transferReviewPointId, Instant.now());
        }
    }
}
