package com.example.demo.cart.internal.order.web.views;
import com.example.demo.cart.internal.cart.web.views.CartView;

import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The storefront read model of a checkout order — <strong>sales-only</strong> (its item lines are the same
 * trimmed {@link CartView.CartItemView}s the cart exposes, so no cost / markup / FX ever crosses), plus the
 * order-level checkout state the stepper needs: reference, status, the validity clocks, the chosen payment
 * currency, the applied promo and the totals.
 *
 * @param validUntil end of the CHECKOUT window (drives the countdown); {@code payUntil} the payment window.
 * @param confirmationRequired ON-REQUEST: whether this order must be supplier-confirmed before it may be paid.
 * @param requestedAt when the request was submitted; {@code answerUntil} the supplier's deadline;
 *        {@code confirmedUntil} the customer's pay-after-yes deadline; {@code answerNote} the supplier's
 *        remark (e.g. the decline reason) — all null off the request branch / before their step.
 * @param grossTotal sum of the item totals before discount; {@code chargeTotal} the frozen amount (null pre-freeze).
 * @param creditUsed store credit applied in the payment currency (null if none).
 * @param useCredit whether the customer opted in to applying store credit.
 * @param availableCredit the customer's available credit balance in the payment currency (null if zero).
 */
public record StorefrontOrderView(UUID id, String reference, OrderStatus status, boolean valid, Instant validUntil,
        Instant payUntil, boolean confirmationRequired, Instant requestedAt, Instant answerUntil,
        Instant confirmedUntil, String answerNote,
        Currency paymentCurrency, PromoView promo, BigDecimal discountTotal, BigDecimal creditUsed,
        boolean useCredit, BigDecimal availableCredit, BigDecimal grossTotal, BigDecimal chargeTotal,
        boolean allItemsBookingComplete, List<CartView.CartItemView> items) {

    /** The applied promo — its code id and granted percentage; the discount amount is {@link #discountTotal}. */
    public record PromoView(UUID promoCodeId, int percentage) {
    }
}
