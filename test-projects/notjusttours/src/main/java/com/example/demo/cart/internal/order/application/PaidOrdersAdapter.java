package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.cart.domain.TransferCartItem;
import com.example.demo.cart.internal.order.domain.FrozenLineGross;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.order.domain.PaymentSettlement;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.CurrencyGateway;
import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.PaidOrder;
import com.example.demo.cart.PaidOrders;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.cart.TransferWay;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@link PaidOrders} snapshot port: freezes a PAID order into the fulfilment-facing {@link PaidOrder} DTO.
 * Settles the per-line money here (each line's gross converted to the charge currency, then the frozen discount
 * and the stored processor fee apportioned by gross share — {@link Order#settle}) and resolves each line's
 * supplier ({@link CatalogGateway#liveCard} for excursions, the outbound way's supplier for transfers), so the
 * booking module needs no catalog / currency / settlement knowledge of its own.
 */
@Component
class PaidOrdersAdapter implements PaidOrders {

    private static final Logger log = LoggerFactory.getLogger(PaidOrdersAdapter.class);

    private final OrderRepository orders;
    private final CatalogGateway catalog;
    private final CurrencyGateway currency;

    PaidOrdersAdapter(OrderRepository orders, CatalogGateway catalog, CurrencyGateway currency) {
        this.orders = orders;
        this.catalog = catalog;
        this.currency = currency;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PaidOrder> snapshot(UUID orderId) {
        return orders.findById(orderId)
                .filter(order -> order.status() == OrderStatus.PAID)
                .map(this::freeze);
    }

    private PaidOrder freeze(Order order) {
        List<OrderItem> items = order.items();
        PaymentSettlement settlement = order.settle(order.processorFee().amount(), lineGross(order, items));

        // ON-REQUEST: a paid request-order was supplier-confirmed before the money moved — the acceptance
        // stamp rides every line so fulfilment can seed the supplier state as already ACCEPTED.
        java.time.Instant supplierAcceptedAt = order.confirmationRequired() ? order.answeredAt() : null;

        List<PaidOrder.Item> lines = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            lines.add(toItem(items.get(i), settlement.lines().get(i), supplierAcceptedAt));
        }
        return new PaidOrder(order.id(), order.reference(), order.ownerId(), order.paymentIntentRef(), lines);
    }

    /**
     * Each line's gross in the payment currency, in item order — the basis the paid amount is split over.
     *
     * <p>Prefers the snapshot frozen when the order was frozen for payment, so the split reflects the FX that
     * produced the charge. Fulfilment usually follows within seconds, but the event-retry and startup-reconciliation
     * paths run hours or days later; re-converting there makes the per-line sales / netSales (and every finance
     * posting derived from them) disagree with what the customer actually paid.
     *
     * <p>Falls back to converting when the snapshot does not cover every item — orders frozen before the snapshot
     * existed. That is the old behaviour and its drift, so it is logged; it drains as those orders complete, since
     * nothing new can be frozen without it. All-or-nothing on purpose: mixing frozen and freshly-converted lines
     * would apportion the discount and fee across two different rate snapshots.
     */
    private List<BigDecimal> lineGross(Order order, List<OrderItem> items) {
        List<UUID> itemIds = items.stream().map(OrderItem::id).toList();
        FrozenLineGross frozen = order.frozenLineGross();
        if (frozen.covers(itemIds)) {
            return itemIds.stream().map(id -> frozen.forItem(id).orElseThrow()).toList();
        }

        log.warn("Order {} has no frozen per-line gross ({} of {} lines covered) — settling at current exchange "
                        + "rates, which may not match what was charged",
                order.id(), itemIds.stream().filter(id -> frozen.forItem(id).isPresent()).count(), itemIds.size());
        Currency payCurrency = order.paymentCurrency();
        // Strict: these per-line grosses become the booking's sales / netSales figures and the finance ledger's
        // postings. An unconverted amount here misstates revenue and supplier payables rather than a displayed price.
        return items.stream()
                .map(item -> currency.convertStrict(item.breakdown().grandTotal().amount(),
                        item.breakdown().currency(), payCurrency))
                .toList();
    }

    private PaidOrder.Item toItem(OrderItem item, PaymentSettlement.Line line,
            java.time.Instant supplierAcceptedAt) {
        if (item instanceof ExcursionCartItem excursion) {
            return new PaidOrder.ExcursionItem(excursion.id(), excursionSupplier(excursion), line.sales(),
                    line.netSales(), line.creditApplied(), excursion.getExcursion().excursionId(), excursion.getExcursion().slug(),
                    excursion.getDeparture().date(), excursion.getDeparture().timeSlot(),
                    excursion.getDeparture().zoneId(), excursion.getParty(),
                    (ExcursionBreakdown) excursion.getBreakdown(), excursion.getPickupSnapshot(),
                    excursion.getCommercials().cancellationSnapshot(), excursion.getBookingFields(),
                    excursion.onRequest(), supplierAcceptedAt);
        }
        if (item instanceof TransferCartItem transfer) {
            return new PaidOrder.TransferItem(transfer.id(), transferSupplier(transfer), line.sales(),
                    line.netSales(), line.creditApplied(), transfer.getDirection(), transfer.getWays(),
                    (TransferBreakdown) transfer.getBreakdown(), transfer.getTransferFields(), transfer.getParty());
        }
        throw new IllegalStateException("unknown order item kind: " + item.getClass().getSimpleName());
    }

    private UUID excursionSupplier(ExcursionCartItem excursion) {
        return catalog.liveCard(excursion.getExcursion().excursionId())
                .map(CatalogGateway.CardInfo::supplierId)
                .orElse(null);
    }

    /** The booking-level supplier is the outbound leg's; each leg's own supplier stays frozen in the ways. */
    private UUID transferSupplier(TransferCartItem transfer) {
        return transfer.getWays().stream()
                .filter(way -> way.leg() == TransferBreakdown.Leg.OUTBOUND)
                .findFirst()
                .or(() -> transfer.getWays().stream().findFirst())
                .map(TransferWay::supplierId)
                .orElse(null);
    }
}
