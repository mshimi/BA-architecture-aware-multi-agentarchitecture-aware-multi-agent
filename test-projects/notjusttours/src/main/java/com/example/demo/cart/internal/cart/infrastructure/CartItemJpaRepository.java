package com.example.demo.cart.internal.cart.infrastructure;

import com.example.demo.cart.internal.cart.domain.CartItem;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository over the {@code cart_items} table (the whole {@link CartItem} single-table hierarchy).
 * Package-private — reached only through {@code CartItemRepositoryAdapter}. {@code save}/{@code saveAll}/
 * {@code findById} come from {@link JpaRepository}.
 */
interface CartItemJpaRepository extends JpaRepository<CartItem, UUID> {

    /**
     * An owner's active items: status {@code ACTIVE} and still within their {@code valid_until} deadline (not in the
     * past). A native query because the {@code status} enum is private to the {@code State} value object, so it
     * cannot be referenced from HQL; the row values ({@code 'ACTIVE'} / a timestamp) are matched directly instead.
     *
     * <p>The anti-join hides an item whose order has left the cart's world: {@code PAID} (it became a booking) and
     * the ON-REQUEST conversation states ({@code CONFIRMATION_REQUESTED} / {@code CONFIRMED}) — a submitted
     * request is with the supplier, not in the cart; it may be confirmed or it may not, and either way the cart
     * is no longer where it lives (owner decision, 2026-08-27). A CHECKOUT / AWAITING_PAYMENT order deliberately
     * does NOT hide its items — the customer can still walk back to the cart mid-checkout — EXCEPT a
     * request-order paying after its yes ({@code confirmation_required} + {@code AWAITING_PAYMENT}): that item
     * left the cart at submit and must not resurface for the minutes the Stripe session is open.
     */
    @Query(value = """
            SELECT * FROM cart_items c
            WHERE c.owner_id = :ownerId
              AND c.owner_type = :ownerType
              AND c.status = 'ACTIVE'
              AND c.valid_until > :now
              AND NOT EXISTS (
                    SELECT 1 FROM order_items oi
                    JOIN orders o ON o.id = oi.order_id
                    WHERE oi.order_item_id = c.id
                      AND (o.status IN ('PAID', 'CONFIRMATION_REQUESTED', 'CONFIRMED')
                           OR (o.status = 'AWAITING_PAYMENT' AND o.confirmation_required = true)))
            """, nativeQuery = true)
    List<CartItem> findActiveByOwner(@Param("ownerId") UUID ownerId, @Param("ownerType") String ownerType,
            @Param("now") Instant now);

    /**
     * {@link #findActiveByOwner} taking a row lock on the matched {@code cart_items} — the serialization point for
     * checkout (order-shared A2). Two simultaneous {@code POST /api/orders/checkout} calls for one owner otherwise
     * both read "no active holder", both open an order over the same rows, and both can be paid: nothing else stops
     * them, because {@code order_items} deliberately has no unique constraint (supersede history needs the
     * duplicates) and {@code CartItem} carries no {@code @Version}.
     *
     * <p>The second transaction blocks here until the first commits, then re-reads the rows at their new version and
     * takes the ordinary supersede path — i.e. concurrent submits behave exactly like sequential ones, which is what
     * the use case's Javadoc always claimed. {@code FOR UPDATE OF c} locks only the cart-item rows; the
     * {@code NOT EXISTS} sub-select over orders is not locked.
     */
    @Query(value = """
            SELECT * FROM cart_items c
            WHERE c.owner_id = :ownerId
              AND c.owner_type = :ownerType
              AND c.status = 'ACTIVE'
              AND c.valid_until > :now
              AND NOT EXISTS (
                    SELECT 1 FROM order_items oi
                    JOIN orders o ON o.id = oi.order_id
                    WHERE oi.order_item_id = c.id
                      AND (o.status IN ('PAID', 'CONFIRMATION_REQUESTED', 'CONFIRMED')
                           OR (o.status = 'AWAITING_PAYMENT' AND o.confirmation_required = true)))
            FOR UPDATE OF c
            """, nativeQuery = true)
    List<CartItem> findActiveByOwnerForUpdate(@Param("ownerId") UUID ownerId, @Param("ownerType") String ownerType,
            @Param("now") Instant now);

    /**
     * Purge rows that are garbage by every reading: expired (by status, or a {@code valid_until} already
     * past {@code cutoff}) AND referenced by no order line. The anti-join is the correctness condition —
     * an ordered row must survive as the order's history — and the FK from {@code order_items} backstops
     * it at the database. Native for the same reason as the reads: the status enum is private to
     * {@code State}.
     */
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = """
            DELETE FROM cart_items c
            WHERE (c.status = 'EXPIRED' OR c.valid_until < :cutoff)
              AND NOT EXISTS (SELECT 1 FROM order_items oi WHERE oi.order_item_id = c.id)
            """, nativeQuery = true)
    int purgeExpiredUnreferenced(@Param("cutoff") Instant cutoff);
}
