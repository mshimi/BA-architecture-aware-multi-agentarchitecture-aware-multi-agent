package com.example.demo.credit.internal.infrastructure;

import com.example.demo.cart.CreditReservations;
import com.example.demo.credit.internal.application.ReserveCredit;
import com.example.demo.credit.internal.application.UsableCreditPerCustomer;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Credit as checkout sees it — this module's implementation of the cart-owned {@link CreditReservations} SPI.
 *
 * <p>Cart cannot depend on this module without closing the cycle {@code cart → credit → fulfilment → cart},
 * so it owns the interface and we plug in. Same arrangement as {@code excursionseats} plugging into the
 * catalog's {@code SoldSeatsProvider}, and for the same reason.
 *
 * <p>Both halves are live. Reading a balance converts what the customer holds into one figure for display;
 * reserving takes an actual hold, at rates recorded then. The two can disagree, and that is not a defect: the
 * balance is what could be spent in principle, the hold is what was spendable in fact — a lot in a currency
 * no rate covers today shows in one and sits out the other.
 */
@Component
class CartCreditReservationsAdapter implements CreditReservations {

    private final UsableCreditPerCustomer credits;
    private final ReserveCredit reservations;

    CartCreditReservationsAdapter(UsableCreditPerCustomer credits, ReserveCredit reservations) {
        this.credits = credits;
        this.reservations = reservations;
    }

    @Override
    public Money available(UUID customerId, Currency displayCurrency) {
        return credits.getUsableCreditForCustomer(customerId, displayCurrency);
    }

    @Override
    public Reservation reserveFor(UUID customerId, UUID orderId, Money maxNeeded, Currency checkoutCurrency) {
        return new Reservation(reservations.reserve(customerId, orderId, maxNeeded, checkoutCurrency));
    }
}
