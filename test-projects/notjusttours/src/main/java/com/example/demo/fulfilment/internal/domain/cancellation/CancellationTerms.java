package com.example.demo.fulfilment.internal.domain.cancellation;

import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.shared.domain.money.Money;

/**
 * Money terms decided by a person instead of the frozen ladder — the admin's override, carried inside a
 * {@link CancellationRequest} when present and absent on every ordinary cancellation.
 *
 * <p><strong>Bases rather than bare amounts, on purpose.</strong> A whole-booking cancellation on a transfer
 * settles every standing ride with the same request, each in its own currency — an absolute figure applied to
 * each would refund the same money several times over. {@code FULL} says "everything this service stands at"
 * and resolves against each service's own figure; {@code AMOUNT} carries an exact figure and is only
 * meaningful where exactly one service settles, which the use case enforces before the request is built.
 *
 * <p>Resolved figures feed {@link com.example.demo.fulfilment.internal.domain.money.Settlement#decided},
 * whose semantics the bases mirror: a {@code null} refund means the customer keeps paying, a {@code null}
 * supplier figure means the supplier is released in full.
 *
 * <p>{@code refundBorneBySupplier} says who eats the refund — {@code true} charges it back to the supplier
 * rather than the platform. A fact for finance to read off the record, not a figure in the arithmetic.
 */
public record CancellationTerms(
        Refund refund,
        Money refundAmount,
        SupplierCharge supplierCharge,
        Money supplierChargeAmount,
        boolean refundBorneBySupplier) {

    /** The customer side — what goes back. */
    public enum Refund {

        /** Nothing back; the customer keeps paying what stands. */
        NONE,

        /** Everything back — the service's full standing sales, resolved per service. */
        FULL,

        /** An exact figure, decided by a person. Only where exactly one service settles. */
        AMOUNT
    }

    /** The supplier side — what they are still owed despite the cancellation. */
    public enum SupplierCharge {

        /** Released in full — a service that will not run is not owed. The ordinary answer. */
        RELEASED,

        /** Owed in full — the platform honours the whole cost even though the service is off. */
        OWED_IN_FULL,

        /** An exact figure, decided by a person. Only where exactly one service settles. */
        AMOUNT
    }

    /** What goes back to the customer, resolved against the service's own standing figure. */
    public Money refundFor(Sales standing) {
        return switch (refund) {
            case NONE -> null;
            case FULL -> standing == null ? null : standing.money();
            case AMOUNT -> refundAmount;
        };
    }

    /** What the supplier is still owed, resolved against the service's own standing figure. */
    public Money owedFor(Cost standing) {
        return switch (supplierCharge) {
            case RELEASED -> null;
            case OWED_IN_FULL -> standing == null ? null : standing.money();
            case AMOUNT -> supplierChargeAmount;
        };
    }
}
