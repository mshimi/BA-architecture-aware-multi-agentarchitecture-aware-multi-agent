package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.CurrencyGateway;
import com.example.demo.cart.internal.external.PromocodeGateway;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies a promo code to an order — the checkout promo step. The code is evaluated <strong>per line</strong>
 * (each line has its own departure / supplier / service type) via the {@link PromocodeGateway}; matching lines are
 * discounted, non-matching lines stay full price. The code applies as long as <em>at least one</em> line matches;
 * when none does, the first line's {@link PromocodeGateway.PromoFailure} is returned so the customer sees why.
 *
 * <p>Nothing is consumed here — redemption happens only on payment. The discount is summed in the order's payment
 * currency (each line's sales total converted) and frozen on the order together with the granted percentage.
 */
@UseCase
public class ApplyPromoUseCase {

    private final OrderRepository orders;
    private final PromocodeGateway promocode;
    private final CatalogGateway catalog;
    private final CurrencyGateway currency;

    private final java.time.Clock clock;

    ApplyPromoUseCase(OrderRepository orders, PromocodeGateway promocode, CatalogGateway catalog,
            CurrencyGateway currency, java.time.Clock clock) {
        this.orders = orders;
        this.promocode = promocode;
        this.catalog = catalog;
        this.currency = currency;
        this.clock = clock;
    }

    /** Back-compat: apply as a guest — no customer identity, so a customer-scoped code is refused. */
    @Transactional
    public Result execute(UUID orderId, UUID ownerId, String code) {
        return execute(orderId, ownerId, code, null);
    }

    /**
     * Apply {@code code} to the order's excursion lines.
     *
     * @param customerId the signed-in booker, or null when a guest is checking out — {@code ownerId} cannot
     *                   stand in for it, since for a guest that is a visitor token, and a token a visitor can
     *                   discard by clearing a cookie would make "one use each" mean nothing
     */
    @Transactional
    public Result execute(UUID orderId, UUID ownerId, String code, UUID customerId) {
        Order order = orders.findByIdAndOwner(orderId, ownerId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));

        LocalDate today = com.example.demo.shared.domain.time.BusinessTime.today(clock);
        Currency payCurrency = order.paymentCurrency();

        // What the customer is spending on excursions, before we know which lines the code covers — a minimum
        // spend is a fact about the basket, so it must be totalled before eligibility narrows it.
        BigDecimal basketTotal = BigDecimal.ZERO;
        for (OrderItem line : order.items()) {
            if (line instanceof ExcursionCartItem excursion) {
                basketTotal = basketTotal.add(currency.convertStrict(
                        excursion.getBreakdown().grandTotal().amount(),
                        excursion.getBreakdown().currency(), payCurrency));
            }
        }

        List<BigDecimal> eligibleLineSales = new ArrayList<>();
        int percentage = 0;
        UUID promoCodeId = null;
        BigDecimal maxDiscount = null;
        Currency capCurrency = null;
        PromocodeGateway.PromoFailure firstFailure = null;

        for (OrderItem line : order.items()) {
            if (!(line instanceof ExcursionCartItem excursion)) {
                continue;
            }
            Optional<UUID> supplierId = catalog.liveCard(excursion.getExcursion().excursionId())
                    .map(CatalogGateway.CardInfo::supplierId);

            var result = promocode.excursionDiscount(code, excursion.getDeparture().date(),
                    excursion.getDeparture().timeSlot(), today, supplierId.orElse(null), customerId,
                    basketTotal, payCurrency);
            if (result.isSuccess()) {
                PromocodeGateway.DiscountInfo discount = result.getSuccess().orElseThrow();
                promoCodeId = discount.promoCodeId();
                percentage = discount.percentage();
                maxDiscount = discount.maxDiscountAmount();
                capCurrency = discount.capCurrency();
                // Strict: this feeds the frozen discountTotal, which is subtracted from the amount charged.
                eligibleLineSales.add(currency.convertStrict(excursion.getBreakdown().grandTotal().amount(),
                        excursion.getBreakdown().currency(), payCurrency));
            } else if (firstFailure == null) {
                firstFailure = result.fold(success -> null, failure -> failure);
            }
        }

        if (promoCodeId == null) {
            return new Result(false, firstFailure);
        }
        order.applyPromo(promoCodeId, code, percentage, eligibleLineSales, maxDiscount, capCurrency,
                clock.instant());
        orders.save(order);
        return new Result(true, null);
    }

    /** Whether the code applied to at least one line, else the failure explaining why none did. */
    public record Result(boolean applied, PromocodeGateway.PromoFailure failure) {
    }
}
