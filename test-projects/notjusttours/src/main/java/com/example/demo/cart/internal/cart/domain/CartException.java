package com.example.demo.cart.internal.cart.domain;

import java.util.UUID;

/**
 * Sealed hierarchy of {@code cart} domain-rule violations — an {@code abstract sealed class} extending
 * {@link RuntimeException} so it stays throwable/catchable while the closed set lets a use case exhaustively map
 * each failure onto a {@code Result.failure(...)} and the web layer onto an HTTP response. The same design as the
 * catalog exceptions (e.g. {@code ExcursionException}).
 *
 * <p>Structural {@code null} preconditions stay as {@link java.util.Objects#requireNonNull} — a
 * {@link NullPointerException} signals a programming error, not a domain rule.
 */
public abstract sealed class CartException extends RuntimeException {

    protected CartException(String message) {
        super(message);
    }

    /** An item equal by selection is already in the cart. */
    public static final class DuplicateItem extends CartException {
        public DuplicateItem() {
            super("an identical item is already in the cart");
        }
    }

    /** The item could not be priced (the excursion is missing, not published, or not bookable as requested). */
    public static final class NotPriceable extends CartException {
        public NotPriceable(String reason) {
            super("the item could not be priced: " + reason);
        }
    }

    /** The cart already holds the maximum number of items. */
    public static final class CartFull extends CartException {
        public CartFull(int max) {
            super("cart is full: at most " + max + " items are allowed");
        }
    }

    /** The cart already holds the maximum number of excursion items. */
    public static final class TooManyExcursions extends CartException {
        public TooManyExcursions(int max) {
            super("at most " + max + " excursion items are allowed");
        }
    }

    /** The cart already holds the maximum number of transfer items. */
    public static final class TooManyTransfers extends CartException {
        public TooManyTransfers(int max) {
            super("at most " + max + " transfer items are allowed");
        }
    }

    /** No active cart item with the given id belongs to the owner. */
    public static final class ItemNotFound extends CartException {
        public ItemNotFound(UUID itemId) {
            super("no cart item found with id " + itemId);
        }
    }
}
