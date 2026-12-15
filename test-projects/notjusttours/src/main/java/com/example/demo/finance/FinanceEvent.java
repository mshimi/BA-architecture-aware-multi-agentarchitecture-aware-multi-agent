package com.example.demo.finance;

import java.time.Instant;
import java.util.UUID;

/**
 * The finance module's first public events — money moving or being restated on an operator's say-so.
 * Published for the audit trail ({@code admin} module), which is why every variant carries the acting
 * admin: the actor reached this module's rows ({@code recorded_by} / {@code created_by}) from the day
 * they were written, but never left it, and a trail fed by events would have seen nothing from the one
 * module the design note named first.
 *
 * <p>Ids and short strings only, house style — amounts ride as display strings because the trail shows
 * figures, it does not compute with them. The rows stay the accounting record; these are announcements.
 */
public sealed interface FinanceEvent {

    Instant at();

    /** A manual Stripe transfer was reconciled against the bookings it covered. */
    record PayoutRecorded(UUID payoutId, String transactionId, String amountEur, UUID recordedBy,
            Instant at) implements FinanceEvent {
    }

    /** A payment to a supplier was recorded, settling the costs and adjustments it rode with. */
    record SupplierPaymentRecorded(UUID paymentId, String transactionId, String amountEur, UUID recordedBy,
            Instant at) implements FinanceEvent {
    }

    /** A signed correction was entered on a supplier's account. {@code amount} is signed, e.g. "-25.00 USD". */
    record AdjustmentEntered(UUID adjustmentId, UUID supplierId, String amount, String reason, UUID createdBy,
            Instant at) implements FinanceEvent {
    }

    /** A wrongly entered correction was withdrawn before it settled. */
    record AdjustmentCancelled(UUID adjustmentId, UUID supplierId, UUID by, Instant at) implements FinanceEvent {
    }
}
