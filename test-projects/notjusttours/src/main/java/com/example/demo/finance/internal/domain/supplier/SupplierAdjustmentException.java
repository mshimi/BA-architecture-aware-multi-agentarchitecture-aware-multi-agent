package com.example.demo.finance.internal.domain.supplier;

import java.util.Collection;

/** Why a supplier adjustment could not do what was asked. */
public sealed class SupplierAdjustmentException extends RuntimeException {

    private SupplierAdjustmentException(String message) {
        super(message);
    }

    /** Some selected adjustment ids do not exist. */
    public static final class UnknownAdjustments extends SupplierAdjustmentException {
        public UnknownAdjustments(Collection<String> ids) {
            super("no adjustment exists for " + String.join(", ", ids));
        }
    }

    /** The adjustment has already settled or was cancelled — it can no longer move. */
    public static final class NotOpen extends SupplierAdjustmentException {
        public NotOpen(java.util.UUID id, AdjustmentStatus status) {
            super("adjustment " + id + " is " + status + " — only OPEN adjustments can do this");
        }
    }
}
