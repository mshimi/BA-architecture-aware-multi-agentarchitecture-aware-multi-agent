package com.example.demo.cart;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/**
 * The store-credit SPI checkout reserves against — implemented by the {@code credit} module.
 *
 * <p><strong>The direction is deliberately inverted</strong>, exactly as {@link SoldSeatsProvider} is for the
 * catalog: {@code credit} listens to fulfilment's events, and fulfilment already depends on this module, so
 * cart depending on credit directly closes the cycle {@code cart → credit → fulfilment → cart}. Owning the
 * interface here keeps credit a pluggable downstream.
 *
 * <p>When no implementation is on the classpath, checkout quotes full price — applying store credit is an
 * additive refinement, never a hard dependency. That is a better failure mode than the alternative: an
 * absent credit module should mean "no discount", not a 500 on the payment page.
 *
 * <p>Only what checkout needs <em>synchronously</em> is here. Committing a reservation once the order is paid,
 * and giving it back when the order dies, are not on this interface: credit subscribes to {@link OrderEvent}
 * for both. That is not a stylistic choice — a release that a caller must remember to make is a release one
 * caller will forget, and this module already had exactly that bug.
 */
public interface CreditReservations {

    /**
     * What the customer could spend, as one figure in {@code displayCurrency}.
     *
     * <p>For showing, not for promising. Credit is held per currency, so this is a converted total; what can
     * actually be spent is settled by {@link #reserveFor}, at the rates recorded then.
     */
    Money available(UUID customerId, Currency displayCurrency);

    /**
     * Hold up to {@code maxNeeded} against {@code orderId}, locking the rates used.
     *
     * <p><strong>Idempotent per order.</strong> A second call returns the hold that already stands rather than
     * holding more — checkout is deliberately re-entrant, and a customer who reloads the payment page must not
     * end up with twice their credit committed.
     *
     * <p>Holding less than asked is normal, not a failure: the customer may simply not have that much. The
     * caller subtracts what came back and charges the rest.
     */
    Reservation reserveFor(UUID customerId, UUID orderId, Money maxNeeded, Currency checkoutCurrency);

    /**
     * What a reservation came to, in cart's own terms — the amount to take off the charge.
     *
     * <p>No per-lot breakdown, on purpose. Which credit was drawn on is credit's business, and publishing it
     * would invite cart to reason about lots it should know nothing about.
     */
    record Reservation(Money reserved) {
    }
}
