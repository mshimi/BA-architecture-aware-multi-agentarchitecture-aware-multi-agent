package com.example.demo.finance.internal.queries;

import com.example.demo.finance.internal.domain.revenue.Revenue;
import com.example.demo.finance.internal.domain.revenue.RevenueRepository;
import com.example.demo.finance.internal.domain.revenue.RevenueStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The accountant's working list: every revenue in one status, with the transaction identity to match it to
 * the Stripe dashboard and the figures to reconcile a transfer against. Loads the aggregates and maps in
 * memory — revenues are one table plus a small refund list, well inside the house exception for
 * single-aggregate read sides.
 */
@Component
public class RevenueDirectory {

    private final RevenueRepository revenues;

    RevenueDirectory(RevenueRepository revenues) {
        this.revenues = revenues;
    }

    @Transactional(readOnly = true)
    public List<RevenueView> byStatus(RevenueStatus status) {
        return revenues.findByStatus(status).stream()
                .map(RevenueDirectory::view)
                .toList();
    }

    private static RevenueView view(Revenue revenue) {
        return new RevenueView(revenue.bookingReference(), revenue.status(),
                revenue.sales() == null ? null : revenue.sales().amount(),
                revenue.sales() == null ? null : revenue.sales().currency().name(),
                revenue.netSalesEur(), revenue.refundedEur(), revenue.collectableEur(),
                revenue.orderId(), revenue.orderReference(), revenue.orderItemId(),
                revenue.paymentSessionId(), revenue.paymentIntentId(), revenue.paymentMethod(),
                revenue.payoutId(), revenue.createdAt(), revenue.statusAt());
    }

    /** One revenue as the accountant's screen shows it. */
    public record RevenueView(String bookingReference, RevenueStatus status,
            BigDecimal salesAmount, String salesCurrency,
            BigDecimal netSalesEur, BigDecimal refundedEur, BigDecimal collectableEur,
            UUID orderId, String orderReference, UUID orderItemId,
            String paymentSessionId, String paymentIntentId, String paymentMethod,
            UUID payoutId, Instant createdAt, Instant statusAt) {
    }
}
