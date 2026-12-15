package com.example.demo.transfers;

import java.util.UUID;

/**
 * The domain exceptions raised by the {@code transfers} module's {@code SupplierTransfer} aggregate and its value
 * objects when a business / validation invariant is violated. A sealed hierarchy (all permitted subtypes live in
 * this file), so callers — e.g. a use-case implementation — can exhaustively map each failure onto a
 * {@code Result.failure(...)} or an HTTP response.
 *
 * <p>Unchecked (extends {@link RuntimeException}) so the aggregate's factories and mutators can throw it without
 * polluting every signature; structural {@code null} preconditions stay as {@link java.util.Objects#requireNonNull}
 * (a {@link NullPointerException} signals a programming error, not a domain rule).
 */
public abstract sealed class TransfersException extends RuntimeException {

    protected TransfersException(String message) {
        super(message);
    }

    /** No supplier transfer exists for the given supplier. */
    public static final class SupplierTransferNotFound extends TransfersException {
        public SupplierTransferNotFound(UUID supplierId) {
            super("Supplier transfer not found for supplier: " + supplierId);
        }
    }

    /** The supplier already has a supplier transfer (a supplier has at most one). */
    public static final class SupplierTransferAlreadyExists extends TransfersException {
        public SupplierTransferAlreadyExists(UUID supplierId) {
            super("Supplier transfer already exists for supplier: " + supplierId);
        }
    }

    /** The cancellation policy is invalid (blank name, no tiers, bad ordering, or non-monotonic refunds). */
    public static final class InvalidCancellationPolicy extends TransfersException {
        public InvalidCancellationPolicy(String message) {
            super(message);
        }
    }

    /** The supplier is not an active provider of transfers (unknown, inactive, or does not offer the service). */
    public static final class SupplierNotEligible extends TransfersException {
        public SupplierNotEligible(UUID supplierId) {
            super("Supplier " + supplierId + " is not an active provider of transfers");
        }
    }

    /**
     * A searched-for extra id resolves to nothing in {@code transferref}.
     *
     * <p>Refusing matters more than it looks. An unresolved extra used to be skipped, which <em>lowers</em> the
     * required seat count — so more vehicles qualify, including ones with no room for what the traveller said
     * they were bringing. A wheelchair silently dropped this way ends with a car that cannot take it. Failing
     * the search is the only outcome that does not quietly under-size the journey.
     *
     * <p>Note this is about ids that resolve to <em>nothing</em>. A <em>withdrawn</em> extra still resolves and
     * is still honoured — see {@code TransferQuoteService.resolveExtras}.
     */
    public static final class UnknownTransferExtra extends TransfersException {
        public UnknownTransferExtra(UUID extraId) {
            super("Unknown transfer extra: " + extraId);
        }
    }

    /** The referenced {@code transferref} vehicle is not valid (unknown or inactive). */
    public static final class InvalidVehicle extends TransfersException {
        public InvalidVehicle(UUID vehicleId) {
            super("Vehicle " + vehicleId + " is not a valid active vehicle");
        }
    }
}
