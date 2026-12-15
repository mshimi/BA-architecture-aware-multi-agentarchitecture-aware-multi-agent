package com.example.demo.finance.internal.application;

import com.example.demo.finance.internal.domain.cost.Cost;
import com.example.demo.finance.internal.domain.cost.CostException;
import com.example.demo.finance.internal.domain.cost.CostRepository;
import com.example.demo.finance.internal.domain.cost.CostStatus;
import com.example.demo.finance.internal.domain.cost.SupplierPayment;
import com.example.demo.finance.internal.domain.cost.SupplierPaymentRepository;
import com.example.demo.finance.internal.domain.supplier.AdjustmentStatus;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustment;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentException;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step two of paying a supplier: the transfer was made, the accountant records it as the bank shows it, and
 * each covered item learns its REAL money.
 *
 * <p>Two amounts, two roles. The supplier-currency amount is CHECKED — it must equal what the selected
 * costs owe plus the selected adjustments (signed: a complaint deducts, a re-payment adds) to the cent, or
 * the selection or the transfer is wrong. The EUR amount is a FACT — what actually left the account,
 * unknowable in advance because the rate floats — and is spread across costs AND adjustments signed
 * pro-rata, remainder-corrected so the shares sum exactly to what left.
 */
@UseCase("financeRecordSupplierPayment")
public class RecordSupplierPayment {

    private final CostRepository costs;
    private final SupplierPaymentRepository payments;
    private final SupplierAdjustmentRepository adjustments;
    private final Clock clock;

    private final org.springframework.context.ApplicationEventPublisher events;

    RecordSupplierPayment(CostRepository costs, SupplierPaymentRepository payments,
            SupplierAdjustmentRepository adjustments, Clock clock,
            org.springframework.context.ApplicationEventPublisher events) {
        this.costs = costs;
        this.payments = payments;
        this.adjustments = adjustments;
        this.clock = clock;
        this.events = events;
    }

    @Transactional
    public Result execute(Command command) {
        payments.findByTransactionId(command.transactionId()).ifPresent(existing -> {
            throw new CostException.DuplicateTransaction(command.transactionId());
        });

        List<Cost> selected = StartCostPayment.loadAll(costs, command.costIds());
        for (Cost cost : selected) {
            if (cost.status() != CostStatus.IN_PAYMENT) {
                throw new CostException.NotInPayment(cost.bookingReference(), cost.status());
            }
        }
        StartCostPayment.requireOneSupplierOneCurrency(selected);
        UUID supplierId = selected.get(0).supplierId();
        Currency currency = selected.get(0).owed().currency();

        List<SupplierAdjustment> riding = loadAdjustments(command.adjustmentIds(), supplierId, currency);

        BigDecimal costTotal = selected.stream()
                .map(cost -> cost.owed().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal adjustmentTotal = riding.stream()
                .map(adjustment -> adjustment.amount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = costTotal.add(adjustmentTotal);
        if (total.signum() <= 0) {
            throw new CostException.NothingToTransfer(total, currency.name());
        }
        if (total.compareTo(command.amount()) != 0) {
            throw new CostException.AmountMismatch(total, command.amount(), currency.name());
        }

        Instant now = clock.instant();
        SupplierPayment payment = payments.save(SupplierPayment.made(command.transactionId(), supplierId,
                command.amount(), currency, command.amountEur(), command.paidAt(), command.recordedBy(), now));

        // One signed weight per covered item, costs first — the EUR spreads over all of them together.
        List<BigDecimal> weights = new ArrayList<>(selected.size() + riding.size());
        selected.forEach(cost -> weights.add(cost.owed().amount()));
        riding.forEach(adjustment -> weights.add(adjustment.amount().amount()));
        BigDecimal[] eurShares = signedShares(command.amountEur(), weights, total);

        List<PaidCost> paidCosts = new ArrayList<>(selected.size());
        for (int i = 0; i < selected.size(); i++) {
            Cost cost = selected.get(i);
            cost.paid(payment, eurShares[i], now);
            costs.save(cost);
            paidCosts.add(new PaidCost(cost.id(), cost.bookingReference(), cost.serviceId(),
                    cost.owed().amount(), currency.name(), eurShares[i]));
        }
        List<SettledAdjustment> settled = new ArrayList<>(riding.size());
        for (int i = 0; i < riding.size(); i++) {
            SupplierAdjustment adjustment = riding.get(i);
            BigDecimal eurEffect = eurShares[selected.size() + i];
            adjustment.settle(payment, eurEffect, now);
            adjustments.save(adjustment);
            settled.add(new SettledAdjustment(adjustment.id(), adjustment.amount().amount(),
                    currency.name(), adjustment.reason(), eurEffect));
        }
        events.publishEvent(new com.example.demo.finance.FinanceEvent.SupplierPaymentRecorded(payment.id(),
                payment.transactionId(), payment.amountEur().toPlainString(), command.recordedBy(), now));
        return new Result(payment.id(), payment.transactionId(), payment.amount(), currency.name(),
                payment.amountEur(), payment.paidAt(), List.copyOf(paidCosts), List.copyOf(settled));
    }

    /** The selected adjustments, verified open and belonging to this batch's supplier and currency. */
    private List<SupplierAdjustment> loadAdjustments(Collection<UUID> ids, UUID supplierId, Currency currency) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<UUID> requested = new LinkedHashSet<>(ids);
        List<SupplierAdjustment> found = adjustments.findAllById(requested);
        if (found.size() != requested.size()) {
            Set<UUID> foundIds = found.stream().map(SupplierAdjustment::id).collect(Collectors.toSet());
            throw new SupplierAdjustmentException.UnknownAdjustments(requested.stream()
                    .filter(id -> !foundIds.contains(id))
                    .map(UUID::toString)
                    .toList());
        }
        for (SupplierAdjustment adjustment : found) {
            if (adjustment.status() != AdjustmentStatus.OPEN) {
                throw new SupplierAdjustmentException.NotOpen(adjustment.id(), adjustment.status());
            }
            if (!adjustment.supplierId().equals(supplierId) || adjustment.amount().currency() != currency) {
                throw new CostException.MixedSuppliersOrCurrencies();
            }
        }
        return found;
    }

    /**
     * The EUR that left, spread over signed weights: {@code share_i = weight_i × E / total}, cent-rounded,
     * with the rounding residue put on the largest item so the shares sum exactly to {@code E}.
     * {@link com.example.demo.shared.domain.money.Money#allocate} cannot take negative ratios, hence this
     * signed variant — same largest-remainder idea.
     */
    private static BigDecimal[] signedShares(BigDecimal amountEur, List<BigDecimal> weights, BigDecimal total) {
        BigDecimal[] shares = new BigDecimal[weights.size()];
        BigDecimal assigned = BigDecimal.ZERO;
        int largest = 0;
        for (int i = 0; i < weights.size(); i++) {
            shares[i] = weights.get(i).multiply(amountEur).divide(total, 2, RoundingMode.HALF_UP);
            assigned = assigned.add(shares[i]);
            if (weights.get(i).abs().compareTo(weights.get(largest).abs()) > 0) {
                largest = i;
            }
        }
        shares[largest] = shares[largest].add(amountEur.subtract(assigned));
        return shares;
    }

    /** One transfer as the bank shows it, and what the accountant says it covered. */
    public record Command(String transactionId, BigDecimal amount, BigDecimal amountEur, Instant paidAt,
            Collection<UUID> costIds, Collection<UUID> adjustmentIds, UUID recordedBy) {
    }

    /** What was recorded — the payment, each service's real EUR cost, and each adjustment's EUR effect. */
    public record Result(UUID paymentId, String transactionId, BigDecimal amount, String currency,
            BigDecimal amountEur, Instant paidAt, List<PaidCost> covered,
            List<SettledAdjustment> adjustments) {
    }

    /** One service's slice: what its supplier was owed, and what it really cost in EUR. */
    public record PaidCost(UUID costId, String bookingReference, UUID serviceId,
            BigDecimal amount, String currency, BigDecimal paidEur) {
    }

    /** One adjustment that rode along: its signed figure and its signed EUR effect. */
    public record SettledAdjustment(UUID adjustmentId, BigDecimal amount, String currency, String reason,
            BigDecimal settledEur) {
    }
}
