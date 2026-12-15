package com.example.demo.cart.internal.order.domain;

import java.util.List;
import java.util.UUID;

/**
 * Sealed hierarchy of order-lifecycle rule violations (the {@code MarkupException} pattern) — an
 * {@code abstract sealed class extends RuntimeException} the web layer exhaustively {@code switch}es over.
 * Checkout-time "code / item can't be used" outcomes that the customer branches on are separate typed results,
 * not these exceptions.
 */
public abstract sealed class OrderException extends RuntimeException {

    private OrderException(String message) {
        super(message);
    }

    /** One or more selected items are no longer bookable (whole-order rule → the customer drops them + retries). */
    public static final class ItemsNotBookable extends OrderException {
        private final transient List<UUID> itemIds;

        public ItemsNotBookable(List<UUID> itemIds) {
            super("order: items no longer bookable: " + itemIds);
            this.itemIds = List.copyOf(itemIds);
        }

        public List<UUID> itemIds() {
            return itemIds;
        }
    }

    /** A checkout named no valid cart items (empty cart, or none of the given ids belong to the owner's cart). */
    public static final class NothingToCheckout extends OrderException {
        public NothingToCheckout() {
            super("order: no valid cart items to check out");
        }
    }

    /** A checkout would exceed the per-item extension budget (too many supersede-and-retry cycles). */
    public static final class ExtensionLimitReached extends OrderException {
        public ExtensionLimitReached(int limit) {
            super("order: checkout extension limit (" + limit + ") reached for one or more items");
        }
    }

    /** An operation targeted an order id that does not exist (or not for this owner). */
    public static final class NotFound extends OrderException {
        public NotFound(UUID orderId) {
            super("order: not found: " + orderId);
        }
    }

    /** A mutation was attempted on an order that is no longer in an editable / valid state. */
    public static final class NotEditable extends OrderException {
        public NotEditable(UUID orderId) {
            super("order: no longer editable (expired, superseded or already paid): " + orderId);
        }
    }

    /** Payment was initiated but a gate failed (see {@code InitiatePaymentUseCase}); the detail says which. */
    public static final class NotReadyForPayment extends OrderException {
        public NotReadyForPayment(String detail) {
            super("order: not ready for payment: " + detail);
        }
    }

    /** A booking request was submitted but a gate failed (not a request-order, fields incomplete, …). */
    public static final class RequestNotAllowed extends OrderException {
        public RequestNotAllowed(UUID orderId, String detail) {
            super("order: request not allowed for " + orderId + ": " + detail);
        }
    }
}
