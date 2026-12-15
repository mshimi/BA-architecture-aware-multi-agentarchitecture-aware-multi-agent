package com.example.demo.finance.internal.domain.supplier;

/** Where a supplier adjustment stands. */
public enum AdjustmentStatus {

    /** Waiting to ride along with the supplier's next payment. */
    OPEN,

    /** Settled — it moved with a {@code SupplierPayment} and carries its signed EUR effect. */
    SETTLED,

    /** Entered wrongly and withdrawn before it ever settled. Kept for the audit trail. */
    CANCELLED
}
