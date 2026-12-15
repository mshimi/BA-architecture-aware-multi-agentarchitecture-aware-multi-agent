package com.example.demo.cart.internal.order.domain;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Each order line's gross <strong>in the order's payment currency</strong>, as it stood when the order was frozen
 * for payment — the FX snapshot behind the amount the customer was actually charged.
 *
 * <p>It exists because the charge total alone is not enough to settle the order later. Fulfilment splits the paid
 * amount per line (discount and processor fee apportioned by gross share); without these figures that split has to
 * re-convert each line at whatever the rates are *at fulfilment time*. That is normally seconds later, but the
 * event-retry and startup-reconciliation paths run hours or days later, and a rate move there makes the per-line
 * sales / netSales — and every finance posting derived from them — disagree with what the customer paid.
 *
 * <p><strong>Keyed by item id, not by list position.</strong> An order's items are a {@code @ManyToMany} with no
 * ordering guarantee, so a positional list could silently pair a line's money with a different line.
 *
 * <p>Persisted as a JSON column on {@code orders}. Deliberately <em>not</em> an {@code @Embeddable}: Hibernate's
 * structured-JSON path bypasses the Jackson format mapper.
 */
public record FrozenLineGross(Map<UUID, BigDecimal> byItemId) {

    public FrozenLineGross {
        byItemId = byItemId == null ? Map.of() : Map.copyOf(byItemId);
    }

    /** Nothing frozen — the state of every order created before this snapshot existed. */
    public static FrozenLineGross empty() {
        return new FrozenLineGross(Map.of());
    }

    /** This item's frozen gross, or empty when the order predates the snapshot (or the item was added after it). */
    public Optional<BigDecimal> forItem(UUID itemId) {
        return Optional.ofNullable(byItemId.get(itemId));
    }

    /**
     * Whether every one of {@code itemIds} has a frozen gross. Settlement is all-or-nothing: mixing frozen and
     * freshly-converted lines would apportion the discount and fee over two different rate snapshots, which is the
     * inconsistency this type exists to prevent.
     */
    public boolean covers(Collection<UUID> itemIds) {
        return byItemId.keySet().containsAll(itemIds);
    }
}
