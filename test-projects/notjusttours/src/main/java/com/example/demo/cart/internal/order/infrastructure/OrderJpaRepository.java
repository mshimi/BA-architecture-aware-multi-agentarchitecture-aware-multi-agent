package com.example.demo.cart.internal.order.infrastructure;
import com.example.demo.cart.internal.order.domain.OrderStatus;

import com.example.demo.cart.internal.order.domain.Order;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository over the {@code orders} table. Package-private — reached only through
 * {@code OrderRepositoryAdapter}.
 */
interface OrderJpaRepository extends JpaRepository<Order, UUID> {

    boolean existsByReference(String reference);

    Optional<Order> findByIdAndOwnerId(UUID id, UUID ownerId);

    /** As {@link #findByIdAndOwnerId} but eagerly fetches the (lazy {@code @ManyToMany}) items for view assembly. */
    @Query("select distinct o from Order o left join fetch o.items where o.id = :id and o.ownerId = :ownerId")
    Optional<Order> findDetailByIdAndOwnerId(@Param("id") UUID id, @Param("ownerId") UUID ownerId);

    Optional<Order> findByReferenceAndOwnerId(String reference, UUID ownerId);

    List<Order> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    /** The owner's active orders holding any of the given item ids (single-holder / supersede lookup). */
    @Query("""
            select distinct o from Order o join o.items i
            where o.ownerId = :ownerId
              and o.status in ('CHECKOUT', 'CONFIRMATION_REQUESTED', 'CONFIRMED', 'AWAITING_PAYMENT')
              and i.id in :itemIds
            """)
    List<Order> findActiveHoldingAnyOf(@Param("ownerId") UUID ownerId, @Param("itemIds") List<UUID> itemIds);

    /**
     * Active orders past their window: CHECKOUT past valid_until, AWAITING_PAYMENT past pay_until, or — on the
     * ON-REQUEST branch — CONFIRMATION_REQUESTED past answer_until / CONFIRMED past confirmed_until.
     */
    @Query("""
            select o from Order o
            where (o.status = com.example.demo.cart.internal.order.domain.OrderStatus.CHECKOUT
                     and o.validUntil < :now)
               or (o.status = com.example.demo.cart.internal.order.domain.OrderStatus.AWAITING_PAYMENT
                     and o.payUntil < :now)
               or (o.status = com.example.demo.cart.internal.order.domain.OrderStatus.CONFIRMATION_REQUESTED
                     and o.answerUntil < :now)
               or (o.status = com.example.demo.cart.internal.order.domain.OrderStatus.CONFIRMED
                     and o.confirmedUntil < :now)
            """)
    List<Order> findExpired(@Param("now") Instant now);

    /**
     * The reminder sweep's work list (§6.5): unanswered, unreminded, deadline inside {@code (now, threshold]}.
     * The lower bound keeps already-expired requests out — those are the expiry sweep's, not a reminder's.
     */
    @Query("""
            select o from Order o
            where o.status = com.example.demo.cart.internal.order.domain.OrderStatus.CONFIRMATION_REQUESTED
              and o.deadlineReminderSentAt is null
              and o.answerUntil > :now
              and o.answerUntil <= :threshold
            """)
    List<Order> findDeadlineApproaching(@Param("now") Instant now, @Param("threshold") Instant threshold);

    /**
     * The booking-request work list (admin surface, v1): every request-order that reached the request branch,
     * unanswered first, then newest first — items fetched eagerly so the list view can describe the lines.
     *
     * <p>No {@code distinct}: Hibernate de-duplicates the parents of a collection fetch join in memory anyway,
     * and passing DISTINCT down to Postgres breaks the sort — {@code SELECT DISTINCT} demands every
     * {@code ORDER BY} expression in the select list, which the pending-first CASE is not.
     */
    @Query("""
            select o from Order o left join fetch o.items
            where o.confirmationRequired = true and o.requestedAt is not null
            order by case o.status when com.example.demo.cart.internal.order.domain.OrderStatus.CONFIRMATION_REQUESTED
                     then 0 else 1 end, o.requestedAt desc
            """)
    List<Order> findBookingRequests();

    /**
     * Orders that opened a payment session but were never confirmed PAID — the reconciliation work list.
     *
     * <p>Orders whose late payment was already refused are excluded ({@code latePaymentRefusedAt is null}). Without
     * that clause the two paths contradict each other: the payment listener refuses a late payment and tells ops to
     * refund, then the next restart finds the session still {@code paid} at Stripe (a refund does not un-complete a
     * checkout session), fulfils the order, and the customer ends up with the refund *and* the bookings.
     */
    @Query("""
            select o from Order o
            where o.status in (
                    com.example.demo.cart.internal.order.domain.OrderStatus.AWAITING_PAYMENT,
                    com.example.demo.cart.internal.order.domain.OrderStatus.EXPIRED,
                    com.example.demo.cart.internal.order.domain.OrderStatus.PAYMENT_FAILED)
              and o.paymentIntentRef is not null
              and o.latePaymentRefusedAt is null
            """)
    List<Order> findStranded();
}
