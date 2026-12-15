package com.example.demo.catalog.internal.domain.excursion.transfer;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A single change to an excursion's {@link TransferPolicy} — assign / unassign an area rule, change the overall
 * requirement, wholesale-{@link Configure} the arrangement, or {@link WithdrawTransfer withdraw} transfer
 * entirely. Applied by {@link TransferPolicy#apply}; the aggregate exposes one {@code updateTransfer(TransferEdit)}
 * entry point and turns the returned {@link TransferPolicy.TransferChanges} into domain events.
 */
public sealed interface TransferEdit {

    /** Assign (or replace) the per-area transfer rule for an area, priced in the excursion's cost currency. */
    record AssignArea(UUID areaId, BigDecimal amount, PickupTimeWindow pickupWindow) implements TransferEdit {}

    /** Unassign the per-area transfer rule for an area. */
    record UnassignArea(UUID areaId) implements TransferEdit {}

    /** Make transfer mandatory for booking. */
    record RequireTransfer() implements TransferEdit {}

    /** Allow transfer to be added or skipped at the guest's choice. */
    record AllowOptionalTransfer() implements TransferEdit {}

    /** Stop offering transfer entirely; unassigns every area rule. */
    record WithdrawTransfer() implements TransferEdit {}

    /**
     * Wholesale-replace the transfer arrangement (the {@code PUT /transfer} step): set the requirement and
     * replace all per-area rules. {@code UNAVAILABLE} clears every rule (and rejects any supplied); otherwise
     * the current rules are cleared and the given ones assigned in the excursion's currency.
     */
    record Configure(TransferRequirement requirement, List<AssignArea> areas) implements TransferEdit {}
}