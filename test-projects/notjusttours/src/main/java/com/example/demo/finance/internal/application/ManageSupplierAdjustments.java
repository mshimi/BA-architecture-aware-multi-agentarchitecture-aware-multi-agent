package com.example.demo.finance.internal.application;

import com.example.demo.finance.internal.domain.supplier.ServiceType;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustment;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentException;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entering and withdrawing entries on a supplier's account — the corrections that cannot land on a booking
 * because it is BLOCKED (money already moved against its figures). Settlement is not here: an entry settles
 * only by riding along with a {@code SupplierPayment} ({@link RecordSupplierPayment}).
 */
@UseCase("financeManageSupplierAdjustments")
public class ManageSupplierAdjustments {

    private final SupplierAdjustmentRepository adjustments;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final com.example.demo.shared.idempotency.IdempotencyClaims idempotency;

    ManageSupplierAdjustments(SupplierAdjustmentRepository adjustments, Clock clock,
            org.springframework.context.ApplicationEventPublisher events,
            com.example.demo.shared.idempotency.IdempotencyClaims idempotency) {
        this.adjustments = adjustments;
        this.clock = clock;
        this.events = events;
        this.idempotency = idempotency;
    }

    /**
     * Enter one signed correction; positive adds to the supplier's next payment, negative deducts. The one
     * entry point here with no natural key — nothing distinguishes a double-click from a second, deliberate
     * correction — so the client's Idempotency-Key is claimed first, in this same transaction
     * (docs/features/idempotency-keys.md): a repeat answers 409, a rolled-back attempt frees the key.
     */
    @Transactional
    public UUID enter(UUID supplierId, Money amount, String reason, UUID serviceId, ServiceType serviceType,
            String bookingReference, UUID adminId, String idempotencyKey) {
        idempotency.claim("finance-adjustment", idempotencyKey, adminId);
        if (amount.amount().signum() == 0) {
            throw new IllegalArgumentException("an adjustment of zero moves nothing — enter a signed amount");
        }
        java.time.Instant now = clock.instant();
        SupplierAdjustment adjustment = SupplierAdjustment.open(supplierId, amount, reason, serviceId,
                serviceType, bookingReference, adminId, now);
        UUID id = adjustments.save(adjustment).id();
        events.publishEvent(new com.example.demo.finance.FinanceEvent.AdjustmentEntered(id, supplierId,
                amount.amount().toPlainString() + " " + amount.currency(), reason, adminId, now));
        return id;
    }

    /** Withdraw a wrongly entered entry — open only. {@code by} is the admin doing it, for the trail. */
    @Transactional
    public void cancel(UUID supplierId, UUID adjustmentId, UUID by) {
        SupplierAdjustment adjustment = adjustments.findAllById(List.of(adjustmentId)).stream()
                .filter(found -> found.supplierId().equals(supplierId))
                .findFirst()
                .orElseThrow(() -> new SupplierAdjustmentException.UnknownAdjustments(
                        List.of(adjustmentId.toString())));
        java.time.Instant now = clock.instant();
        adjustment.cancel(now);
        adjustments.save(adjustment);
        events.publishEvent(new com.example.demo.finance.FinanceEvent.AdjustmentCancelled(adjustmentId,
                supplierId, by, now));
    }
}
