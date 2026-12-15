package com.example.demo.fulfilment.internal.domain.cancellation;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;

/**
 * How a trip or ride was cancelled — {@code null} on one that is not. On each side, kept plus refunded must
 * equal the entry's total, so nothing goes missing between the two.
 *
 * <p>There is no longer a "kind" saying whether the figures followed the frozen policy or an override. Every
 * cancellation now follows the policy in force at the moment it happens, and a special condition is arranged
 * by changing that policy first — two deliberate acts instead of one act with a flag, each recorded on its
 * own terms.
 */
@Embeddable
public class Cancellation {

    /** When it was cancelled. */
    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    /** Who cancelled it, where a person did. */
    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    /** In what capacity. */
    @Enumerated(EnumType.STRING)
    @Column(name = "cancelled_by_role", length = 32)
    private ActorRole cancelledByRole;

    /**
     * WHY it was cancelled — the structured half, which the customer reads in their own language. It decides
     * no figure on this record; see {@link CancellationReason}.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_reason", length = 32)
    private CancellationReason reason;

    /** Optional — the operator's own words, for colleagues. Never shown to the customer. */
    @Column(name = "cancel_note", length = 1000)
    private String note;

    /** Why the supplier side looks like this — charged or not, the grounds for it. */
    @Column(name = "cancel_supplier_note", length = 1000)
    private String supplierNote;

    /** The policy tier applied, by its id within the frozen policy; {@code null} for a special condition. */
    @Column(name = "cancel_tier")
    private UUID tierId;

    /** Whether the supplier bears the customer refund (a chargeback) rather than the platform. */
    @Column(name = "refund_borne_by_supplier")
    private boolean refundBorneBySupplier;

    /** What is kept — the sales retained from the customer. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "charged_sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "charged_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "charged_net_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "charged_net_sales_eur", precision = 19, scale = 4))
    private Sales chargedSales;

    /** What is kept on the other side — the cost still owed to the supplier. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "charged_cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "charged_cost", precision = 19, scale = 4))
    private Cost chargedCost;

    /** What goes back — the sales returned to the customer. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "refund_sales_currency", length = 3))
    @AttributeOverride(name = "sales", column = @Column(name = "refund_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSales", column = @Column(name = "refund_net_sales", precision = 19, scale = 4))
    @AttributeOverride(name = "netSalesEur", column = @Column(name = "refund_net_sales_eur", precision = 19, scale = 4))
    private Sales refundSales;

    /** What comes back on the other side — the cost recovered from the supplier. */
    @Embedded
    @AttributeOverride(name = "currency", column = @Column(name = "refund_cost_currency", length = 3))
    @AttributeOverride(name = "cost", column = @Column(name = "refund_cost", precision = 19, scale = 4))
    private Cost refundCost;



    // ── the read surface ─────────────────────────────────────────────────────────────────────

    /** When it was cancelled. */
    public Instant cancelledAt() {
        return cancelledAt;
    }

    /** In what capacity it was cancelled — what decides whether the customer is told the reason. */
    public ActorRole cancelledByRole() {
        return cancelledByRole;
    }

    /** Why — the structured half; the note stays internal and has no accessor here on purpose. */
    public CancellationReason reason() {
        return reason;
    }

    // The customer's own money side. What was kept and what came back is THEIR money — the two figures a
    // cancelled customer actually asks about — and the tier is the share of the ladder they agreed to; all
    // three are read by the customer mapper. The cost side (what the supplier keeps or releases) is not theirs
    // and stays below the fence.

    /** The policy tier applied, within the frozen policy — {@code null} for a special condition, or when no tier was open. */
    public UUID tierId() {
        return tierId;
    }

    /** What is kept — the sales retained from the customer: the cancellation fee. */
    public Sales chargedSales() {
        return chargedSales;
    }

    /** What goes back — the sales returned to the customer. */
    public Sales refundSales() {
        return refundSales;
    }

    // ── the admin read surface ───────────────────────────────────────────────────────────────
    // Everything below is for the operator's screen. The customer mapper reads none of it, and the
    // customer view must keep it that way: notes are colleagues' words, the cost side is the supplier's
    // money, and who bears a refund is a matter between us and the supplier.

    /** Who cancelled it, where a person did — {@code null} for the system. */
    public UUID cancelledBy() {
        return cancelledBy;
    }

    /** The operator's own words, for colleagues. Never shown to the customer. */
    public String note() {
        return note;
    }

    /** Why the supplier side looks like this — charged or not, the grounds for it. */
    public String supplierNote() {
        return supplierNote;
    }

    /** Whether the supplier bears the customer refund rather than the platform. */
    public boolean refundBorneBySupplier() {
        return refundBorneBySupplier;
    }

    /** What is kept on the other side — the cost still owed to the supplier. */
    public Cost chargedCost() {
        return chargedCost;
    }

    /** What comes back on the other side — the cost recovered from the supplier. */
    public Cost refundCost() {
        return refundCost;
    }

    public static Cancellation of(Instant cancelledAt, UUID cancelledBy, ActorRole cancelledByRole,
            CancellationReason reason, String note, String supplierNote, UUID tierId,
            boolean refundBorneBySupplier, Sales chargedSales, Cost chargedCost, Sales refundSales,
            Cost refundCost) {
        Cancellation cancellation = new Cancellation();
        cancellation.reason = reason;
        cancellation.refundBorneBySupplier = refundBorneBySupplier;
        cancellation.cancelledAt = cancelledAt;
        cancellation.cancelledBy = cancelledBy;
        cancellation.cancelledByRole = cancelledByRole;
        cancellation.note = note;
        cancellation.supplierNote = supplierNote;
        cancellation.tierId = tierId;
        cancellation.chargedSales = chargedSales;
        cancellation.chargedCost = chargedCost;
        cancellation.refundSales = refundSales;
        cancellation.refundCost = refundCost;
        return cancellation;
    }
}
