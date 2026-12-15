package com.example.demo.finance.internal.application;

import com.example.demo.finance.internal.domain.cost.Cost;
import com.example.demo.finance.internal.domain.cost.CostException;
import com.example.demo.finance.internal.domain.cost.CostRepository;
import com.example.demo.finance.internal.domain.cost.CostStatus;
import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.FulfilmentGateway;
import com.example.demo.shared.annotations.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step one of paying a supplier: freeze every touched booking, then mark the costs as money-in-motion.
 *
 * <p>The freeze comes FIRST and is synchronous — {@code FulfilmentGateway.blockForPayment} refuses any
 * booking that is not {@code CLOSED}, and the whole transaction rolls back on the refusal. That ordering is
 * the guarantee the accountant relies on: by the time a transfer is initiated at the bank, nothing can
 * change the figures it was computed from, permanently ({@code BLOCKED} has no way out).
 *
 * <p>One selection = one future transfer, so it must be one supplier in one currency — mixing them here
 * would only be discovered at recording time, after the money moved.
 */
@UseCase("financeStartCostPayment")
public class StartCostPayment {

    private final CostRepository costs;
    private final FulfilmentGateway fulfilment;
    private final Clock clock;

    StartCostPayment(CostRepository costs, FulfilmentGateway fulfilment, Clock clock) {
        this.costs = costs;
        this.fulfilment = fulfilment;
        this.clock = clock;
    }

    @Transactional
    public List<CostView> execute(Collection<UUID> costIds, UUID adminId) {
        List<Cost> selected = loadAll(costs, costIds);
        for (Cost cost : selected) {
            if (cost.status() != CostStatus.PAYABLE) {
                throw new CostException.NotPayable(cost.bookingReference(), cost.status());
            }
        }
        requireOneSupplierOneCurrency(selected);

        Set<String> bookingReferences = selected.stream()
                .map(Cost::bookingReference)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String reference : bookingReferences) {
            try {
                fulfilment.blockForPayment(reference, adminId);
            } catch (BookingException e) {
                throw new CostException.BookingNotBlockable(reference, e.getMessage());
            }
        }

        Instant now = clock.instant();
        for (Cost cost : selected) {
            cost.startPayment(now);
            costs.save(cost);
        }
        return selected.stream().map(CostView::of).toList();
    }

    /** Load every id or refuse naming the ones that do not exist. */
    static List<Cost> loadAll(CostRepository costs, Collection<UUID> costIds) {
        Set<UUID> requested = new LinkedHashSet<>(costIds);
        List<Cost> found = costs.findAllById(requested);
        if (found.size() != requested.size()) {
            Set<UUID> foundIds = found.stream().map(Cost::id).collect(Collectors.toSet());
            List<String> missing = requested.stream()
                    .filter(id -> !foundIds.contains(id))
                    .map(UUID::toString)
                    .toList();
            throw new CostException.UnknownCosts(missing);
        }
        return found;
    }

    /** One transfer pays one supplier in one currency — refuse a selection that mixes either. */
    static void requireOneSupplierOneCurrency(List<Cost> selected) {
        long suppliers = selected.stream().map(Cost::supplierId).distinct().count();
        long currencies = selected.stream()
                .map(cost -> cost.owed() == null ? null : cost.owed().currency())
                .distinct()
                .count();
        if (suppliers != 1 || currencies != 1) {
            throw new CostException.MixedSuppliersOrCurrencies();
        }
    }

    /** One cost as the screen shows it after the move — plain data, safe outside the transaction. */
    public record CostView(UUID id, String bookingReference, UUID serviceId, UUID supplierId,
            java.math.BigDecimal amount, String currency, CostStatus status,
            java.math.BigDecimal paidEur, UUID supplierPaymentId) {

        static CostView of(Cost cost) {
            return new CostView(cost.id(), cost.bookingReference(), cost.serviceId(), cost.supplierId(),
                    cost.owed() == null ? null : cost.owed().amount(),
                    cost.owed() == null ? null : cost.owed().currency().name(),
                    cost.status(), cost.paidEur(), cost.supplierPaymentId());
        }
    }
}
