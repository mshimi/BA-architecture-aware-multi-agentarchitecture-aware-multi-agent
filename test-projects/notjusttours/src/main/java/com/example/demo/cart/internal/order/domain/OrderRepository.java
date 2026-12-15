package com.example.demo.cart.internal.order.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for {@link Order} — implemented over JPA in {@code internal.infrastructure}. */
public interface OrderRepository {

    Order save(Order order);

    /**
     * As {@link #save}, but flushed immediately so the optimistic-lock {@code version} on the returned entity
     * is the one the row will carry after commit. Plain {@code save} defers the flush, and a version read
     * before it is one behind — fatal for a caller that hands the version to ANOTHER transaction as proof the
     * order is unchanged (the payment freeze), which then refuses every order the pricing step wrote to.
     */
    Order saveAndFlush(Order order);

    Optional<Order> findById(UUID id);

    /** An order by id, scoped to its owner — a foreign id yields empty (the owner-scoping guard). */
    Optional<Order> findByIdAndOwner(UUID id, UUID ownerId);

    /**
     * As {@link #findByIdAndOwner} but with the items eagerly loaded, so the caller can assemble the order view
     * without an open session (the items are a lazy {@code @ManyToMany}).
     */
    Optional<Order> findDetailByIdAndOwner(UUID id, UUID ownerId);

    /** An order by its human reference, scoped to its owner — a foreign reference yields empty. */
    Optional<Order> findByReferenceAndOwner(String reference, UUID ownerId);

    /** Whether any order already carries this reference — the checkout's collision pre-check. */
    boolean existsByReference(String reference);

    /**
     * The owner's currently-active orders (CHECKOUT / AWAITING_PAYMENT) that hold any of {@code itemIds} — the
     * orders a new checkout over those items must supersede (single-holder rule).
     */
    List<Order> findActiveHoldingAnyOf(UUID ownerId, List<UUID> itemIds);

    /** The owner's orders, newest first — the "my orders" listing. */
    List<Order> findByOwnerNewestFirst(UUID ownerId);

    /** Active orders whose validity window has elapsed — the expiry sweep's work list. */
    List<Order> findExpired();

    /**
     * Orders that opened a Stripe session but were never confirmed PAID — the startup reconciliation work list:
     * {@code AWAITING_PAYMENT} / {@code EXPIRED} / {@code PAYMENT_FAILED} with a non-null {@code paymentIntentRef}.
     * Whether each was actually paid (and still needs fulfilling) is checked per order against the gateway.
     */
    List<Order> findStranded();

    /**
     * Every on-request order that reached the request branch (items eagerly loaded), unanswered first then
     * newest first — the admin booking-request surface's work list.
     */
    List<Order> findBookingRequests();

    /**
     * Unanswered requests whose deadline is close but not past — CONFIRMATION_REQUESTED, not yet reminded,
     * {@code answerUntil} in {@code (now, threshold]} — the reminder sweep's work list (§6.5). A deadline
     * already behind {@code now} belongs to the expiry sweep, not a reminder.
     */
    List<Order> findDeadlineApproaching(java.time.Instant threshold);
}
