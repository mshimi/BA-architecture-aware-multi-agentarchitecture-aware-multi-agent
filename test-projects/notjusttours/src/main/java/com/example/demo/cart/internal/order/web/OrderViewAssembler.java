package com.example.demo.cart.internal.order.web;
import com.example.demo.cart.internal.cart.web.CartViewAssembler;

import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.CreditReservations;
import org.springframework.beans.factory.ObjectProvider;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.cart.web.views.CartView;
import com.example.demo.cart.internal.order.web.views.StorefrontOrderView;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the {@link StorefrontOrderView} from an {@link Order}. Reuses {@link CartViewAssembler} for the per-item
 * lines — the order holds the very same {@link CartItem} rows (shared-row model), so wrapping them in a transient
 * {@link Cart} and running the cart assembler gives the identical sales-only, enriched item views for free. The
 * order-level fields (reference, status, clocks, promo, totals) are layered on here; the order is priced in its
 * own {@code paymentCurrency}.
 *
 * <p><strong>Two documents, one assembler (W11).</strong> A {@code CHECKOUT} order is a QUOTE: non-live items are
 * dropped (the cart's freshness gate) and the gross is converted at today's rates. Anything past checkout is a
 * RECEIPT: every line renders no matter what happened to its excursion since (fallback card when the live one is
 * gone), and the gross is taken from the {@link com.example.demo.cart.internal.order.domain.FrozenLineGross
 * frozen per-line snapshot} the charge was computed from — so it can never disagree with {@code chargeTotal}
 * beside it. Orders predating the snapshot fall back to live conversion; the per-line breakdown DETAIL is still
 * a display conversion either way (only the totals are contractual).
 */
@Component
class OrderViewAssembler {

    private final CartViewAssembler cartViewAssembler;
    private final ObjectProvider<CreditReservations> credit;
    private final java.time.Clock clock;

    OrderViewAssembler(CartViewAssembler cartViewAssembler, ObjectProvider<CreditReservations> credit,
            java.time.Clock clock) {
        this.cartViewAssembler = cartViewAssembler;
        this.credit = credit;
        this.clock = clock;
    }

    StorefrontOrderView assemble(Order order) {
        List<CartItem> items = order.items().stream().map(CartItem.class::cast).toList();
        Cart pseudoCart = Cart.of(order.ownerId(), OwnerType.CUSTOMER, items);
        boolean receipt = order.status() != com.example.demo.cart.internal.order.domain.OrderStatus.CHECKOUT;
        CartView cartView = receipt
                ? cartViewAssembler.assembleReceipt(pseudoCart, order.paymentCurrency())
                : cartViewAssembler.assemble(pseudoCart, order.paymentCurrency());

        BigDecimal grossTotal = receipt
                ? frozenGross(order, items)
                        .orElseGet(() -> liveGross(cartView)) // pre-snapshot orders: the old approximation
                : liveGross(cartView);

        StorefrontOrderView.PromoView promo = order.promoCodeId() == null ? null
                : new StorefrontOrderView.PromoView(order.promoCodeId(), order.promoPercentage());

        BigDecimal creditUsed = order.creditUsed().amount().signum() > 0 ? order.creditUsed().amount() : null;

        // No credit module on the classpath means no credit to show, not a broken page.
        CreditReservations credits = credit.getIfAvailable();
        Money balance = credits == null
                ? Money.zero(order.paymentCurrency())
                : credits.available(order.ownerId(), order.paymentCurrency());
        BigDecimal availableCredit = balance.amount().signum() > 0 ? balance.amount() : null;

        return new StorefrontOrderView(order.id(), order.reference(), order.status(), order.isValid(clock.instant()),
                order.validUntil(), order.payUntil(),
                order.confirmationRequired(), order.requestedAt(), order.answerUntil(), order.confirmedUntil(),
                order.answerNote(),
                order.paymentCurrency(), promo, order.discountTotal(),
                creditUsed, order.useCredit(), availableCredit, grossTotal, order.chargeTotal(),
                order.allItemsBookingComplete(), cartView.items());
    }

    /** The item totals as rendered — a QUOTE's gross, converted at today's rates. */
    private static BigDecimal liveGross(CartView cartView) {
        return cartView.items().stream()
                .map(CartView.CartItemView::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * The gross the charge was actually computed from — the frozen per-line snapshot summed over ALL the
     * order's items (not the view's: a receipt renders every line, and a frozen figure exists per item, not
     * per card). Empty when the order predates the snapshot or any line is missing from it — mixing frozen
     * and re-converted lines is exactly the inconsistency {@code FrozenLineGross} exists to prevent.
     */
    private static java.util.Optional<BigDecimal> frozenGross(Order order, List<CartItem> items) {
        var frozen = order.frozenLineGross();
        List<UUID> itemIds = items.stream().map(CartItem::id).toList();
        if (frozen == null || !frozen.covers(itemIds)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(itemIds.stream()
                .map(id -> frozen.forItem(id).orElse(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
