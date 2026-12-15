package com.example.demo.promocode;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * The promocode module's second public port: record that a paid order consumed a promo code, and give that use
 * back when the order is called off. Separate from {@link PromoCodeProvider} (read/resolve) because it is a write
 * with a different caller — the booking module's on-paid listener calls it directly (a port call, <em>not</em> an
 * event the promocode module listens for), which keeps the dependency one-directional ({@code booking → promocode})
 * and avoids a module cycle.
 *
 * <p>Idempotent per order (unique {@code orderId}); {@code maxRedemptions} therefore counts orders, not lines.
 * Applying a code at checkout does <strong>not</strong> consume it — only {@link #record} , on payment, does.
 */
public interface PromoCodeRedemptions {

    /** Record that {@code orderId} consumed {@code promoCodeId}; a replayed order is a no-op. */
    void record(UUID promoCodeId, UUID orderId);

    /**
     * Record a redemption with everything the attribution report needs: who booked it and what the discount
     * actually took off. Preferred over {@link #record(UUID, UUID)} — without the customer, a customer-scoped
     * code cannot enforce "one use each", and without the amount the report can only count rows, not total money.
     *
     * @param customerId the signed-in booker, or {@code null} for a guest checkout
     */
    void record(UUID promoCodeId, UUID orderId, UUID customerId, BigDecimal discountAmount,
            Currency discountCurrency);

    /**
     * Give back the use {@code orderId} took — the order was called off, so the code is spendable again and the
     * customer's "one use each" allowance is restored.
     *
     * <p>Reverses the audit row in place (a stamp, never a delete: that a code was used and then refunded is the
     * more interesting half of an attribution report) and releases the {@code redeemed_count} slot. Idempotent,
     * and a no-op for an order that never used a code — so a cancellation handler can call it unconditionally
     * rather than first asking whether there was a promo.
     */
    void reverse(UUID orderId);
}
