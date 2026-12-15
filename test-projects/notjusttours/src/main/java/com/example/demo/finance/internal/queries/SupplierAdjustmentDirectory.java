package com.example.demo.finance.internal.queries;

import com.example.demo.finance.internal.domain.supplier.AdjustmentStatus;
import com.example.demo.finance.internal.domain.supplier.ServiceType;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustment;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * One supplier's account as the accountant reads it: the signed entries in one status — open ones are what
 * the next payment batch can carry. Loads and maps in memory, like the module's other directories.
 */
@Component
public class SupplierAdjustmentDirectory {

    private final SupplierAdjustmentRepository adjustments;

    SupplierAdjustmentDirectory(SupplierAdjustmentRepository adjustments) {
        this.adjustments = adjustments;
    }

    @Transactional(readOnly = true)
    public List<AdjustmentView> bySupplier(UUID supplierId, AdjustmentStatus status) {
        return adjustments.findBySupplierIdAndStatus(supplierId, status).stream()
                .map(SupplierAdjustmentDirectory::view)
                .toList();
    }

    private static AdjustmentView view(SupplierAdjustment adjustment) {
        return new AdjustmentView(adjustment.id(), adjustment.supplierId(),
                adjustment.amount().amount(), adjustment.amount().currency().name(), adjustment.reason(),
                adjustment.serviceId(), adjustment.serviceType(), adjustment.bookingReference(),
                adjustment.status(), adjustment.supplierPaymentId(), adjustment.settledEur(),
                adjustment.createdAt(), adjustment.statusAt());
    }

    /** One entry as the account screen shows it. */
    public record AdjustmentView(UUID id, UUID supplierId, BigDecimal amount, String currency, String reason,
            UUID serviceId, ServiceType serviceType, String bookingReference, AdjustmentStatus status,
            UUID supplierPaymentId, BigDecimal settledEur, Instant createdAt, Instant statusAt) {
    }
}
