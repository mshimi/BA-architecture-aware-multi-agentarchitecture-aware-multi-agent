package com.example.demo.getyourguide.internal.domain.product;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One local sales-lifecycle change kept on the owning product. A null option ID means the product itself.
 * Stored additively in the product snapshot; older snapshots without transitions read back as an empty history.
 */
public record SalesTransition(UUID optionId, Operation operation, String reason, UUID actor, Instant at) {

    public enum Operation { ENABLE, DISABLE, ARCHIVE }

    public SalesTransition {
        Objects.requireNonNull(operation, "Operation is required");
        Objects.requireNonNull(actor, "Administrator is required");
        Objects.requireNonNull(at, "Transition time is required");
    }
}
