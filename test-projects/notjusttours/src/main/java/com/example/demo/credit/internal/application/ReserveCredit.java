package com.example.demo.credit.internal.application;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.util.UUID;

/** Holding a customer's credit against an order while they pay. */
public interface ReserveCredit {

    /**
     * Hold up to {@code maxNeeded} for {@code orderId}, and report what was actually held.
     *
     * <p>Idempotent per order — a customer reloading the payment page must not end up with twice their credit
     * committed.
     */
    Money reserve(UUID customerId, UUID orderId, Money maxNeeded, Currency checkoutCurrency);
}
