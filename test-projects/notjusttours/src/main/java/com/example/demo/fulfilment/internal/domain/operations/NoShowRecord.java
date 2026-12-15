package com.example.demo.fulfilment.internal.domain.operations;

import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.Settlement;

/**
 * What was settled when the customer did not come — the no-show's own record, deliberately separate from
 * {@link Cancellation}.
 *
 * <p>They look alike and mean opposite things. A cancellation is a trip that never ran: the seats go back, the
 * supplier is released, and the frozen ladder decides the refund. A no-show is a trip that <em>did</em> run —
 * the boat sailed, the crew were paid, the seat was held to the end — and the money question is therefore not
 * "what is the customer owed" but "what, if anything, do we choose to give back, and does the supplier still
 * get paid for a seat nobody sat in". Sharing one set of columns would make the two indistinguishable in the
 * data, and the difference is the whole point.
 *
 * <p>Both sides are decisions, not derivations. No policy applies: the trip ran, so no cancellation tier is in
 * force, and there is nothing to compute. An operator states what the customer gets back (usually nothing) and
 * what the supplier is still owed (usually everything, since they ran it) — see
 * {@link com.example.demo.fulfilment.internal.domain.money.Settlement} for the shape it follows.
 *
 * <p>The customer's own view never reads this: a no-show stays {@code CONFIRMED} to them by design. It is an
 * internal truth about a trip they were sold and did not take.
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NoShowRecord {

    /** When it was recorded — not when the trip ran. */
    @Column(name = "noshow_at")
    private Instant recordedAt;

    @Column(name = "noshow_by")
    private UUID recordedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "noshow_by_role", length = 32)
    private ActorRole recordedByRole;

    /** The operator's words, for colleagues. Never shown to the customer. */
    @Column(name = "noshow_note", length = 1000)
    private String note;

    /** What the customer keeps being charged — the sale minus whatever was handed back. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "noshow_charged_sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "noshow_charged_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "noshow_charged_net_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "noshow_charged_net_sales_eur", precision = 19, scale = 4))
    private Sales chargedSales;

    /** What goes back to the customer. Usually nothing: they were sold a seat and the seat was there. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "noshow_refund_sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "noshow_refund_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "noshow_refund_net_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "noshow_refund_net_sales_eur", precision = 19, scale = 4))
    private Sales refundSales;

    /** What the supplier is still owed. Usually everything: they ran the trip. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "noshow_charged_cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "noshow_charged_cost", precision = 19, scale = 4))
    private Cost chargedCost;

    /** What the supplier gives up — the waived part of the accrual. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "noshow_refund_cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "noshow_refund_cost", precision = 19, scale = 4))
    private Cost refundCost;

    private NoShowRecord(Instant recordedAt, UUID recordedBy, ActorRole recordedByRole, String note,
            Sales chargedSales, Sales refundSales, Cost chargedCost, Cost refundCost) {
        this.recordedAt = recordedAt;
        this.recordedBy = recordedBy;
        this.recordedByRole = recordedByRole;
        this.note = note;
        this.chargedSales = chargedSales;
        this.refundSales = refundSales;
        this.chargedCost = chargedCost;
        this.refundCost = refundCost;
    }

    /**
     * Settle a no-show against what the trip was sold and costed for.
     *
     * @param soldFor      the trip's sales as they stand
     * @param costedAt     the trip's cost as it stands
     * @param refundToCustomer what to hand back; null or zero means the customer keeps paying in full
     * @param stillOwedToSupplier what the supplier keeps; null means everything (they ran it)
     */
    public static NoShowRecord of(Instant at, UUID by, ActorRole role, String note, Sales soldFor, Cost costedAt,
            Money refundToCustomer, Money stillOwedToSupplier) {
        // afterDelivery, not decided: the trip RAN — the seat was held and the supplier stood ready — so an
        // unstated supplier figure means they are owed in full, where on a cancellation it would mean nothing.
        // That difference lived unnamed in two copies of this arithmetic until Settlement was extracted.
        Settlement settled = Settlement.afterDelivery(soldFor, costedAt, refundToCustomer, stillOwedToSupplier);
        return new NoShowRecord(at, by, role, note, settled.kept(), settled.refunded(),
                settled.owed(), settled.released());
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public Instant recordedAt() {
        return recordedAt;
    }

    public UUID recordedBy() {
        return recordedBy;
    }

    public ActorRole recordedByRole() {
        return recordedByRole;
    }

    public String note() {
        return note;
    }

    public Sales chargedSales() {
        return chargedSales;
    }

    public Sales refundSales() {
        return refundSales;
    }

    public Cost chargedCost() {
        return chargedCost;
    }

    public Cost refundCost() {
        return refundCost;
    }

    /** What the customer actually got back — zero rather than null, for arithmetic that must not branch. */
    public Money refundedToCustomer() {
        return refundSales == null ? null : refundSales.money();
    }
}
