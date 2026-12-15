package com.example.demo.finance.internal.queries;

import com.example.demo.finance.internal.domain.cost.Cost;
import com.example.demo.finance.internal.domain.cost.CostRepository;
import com.example.demo.finance.internal.domain.cost.CostStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The accountant's cost list: every service's supplier money in one status, optionally narrowed to one
 * supplier — which is how a payment batch is put together, since one transfer pays one supplier in one
 * currency. Loads the aggregates and maps in memory, like {@link RevenueDirectory}.
 */
@Component
public class CostDirectory {

    private final CostRepository costs;

    CostDirectory(CostRepository costs) {
        this.costs = costs;
    }

    @Transactional(readOnly = true)
    public List<CostView> byStatus(CostStatus status, UUID supplierId) {
        List<Cost> found = supplierId == null
                ? costs.findByStatus(status)
                : costs.findBySupplierIdAndStatus(supplierId, status);
        return found.stream().map(CostDirectory::view).toList();
    }

    private static CostView view(Cost cost) {
        return new CostView(cost.id(), cost.bookingReference(), cost.serviceId(), cost.supplierId(),
                cost.owed() == null ? null : cost.owed().amount(),
                cost.owed() == null ? null : cost.owed().currency().name(),
                cost.status(), cost.paidEur(), cost.supplierPaymentId(), cost.createdAt(), cost.statusAt());
    }

    /** One service's cost as the accountant's screen shows it. */
    public record CostView(UUID id, String bookingReference, UUID serviceId, UUID supplierId,
            BigDecimal amount, String currency, CostStatus status,
            BigDecimal paidEur, UUID supplierPaymentId, Instant createdAt, Instant statusAt) {
    }
}
