package com.example.demo.fulfilment.internal.domain.agreement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The domain's door to stored bookings — a port, declared here and implemented by {@code infrastructure}. The
 * domain states what it needs and never learns how it is provided.
 *
 * <p><strong>Down to two.</strong> It used to declare fourteen — the lock, the idempotency check, four
 * finders and four searches — and the last of those had grown a filter set per back-office screen. They went
 * with the read and write surfaces they served, and each comes back only when a use case needs it, so the
 * port ends up stating what the domain actually asks for rather than what accumulated.
 *
 * <p>Implemented by {@code BookingRepositoryJPA}, which also extends {@code JpaRepository} — Spring Data's
 * proxy is the implementation, with no hand-written adapter in between.
 */
public interface BookingRepository {

    /**
     * Serialize fulfilment per order — the caller holds an exclusive claim on the order until its transaction
     * ends, so a concurrent redelivery waits rather than racing past {@link #existsByOrderId}.
     *
     * <p>The lock and the check are two halves of one guard and neither works alone: the check is
     * check-then-act, and the listener runs asynchronously, so two deliveries of the same {@code Paid} event
     * would both read "not yet fulfilled" and both fulfil it.
     */
    void lockForFulfilment(UUID orderId);

    /** Whether the order has already been fulfilled — the idempotency check behind the lock. */
    boolean existsByOrderId(UUID orderId);

    /**
     * Store {@code booking}, whichever kind it is, with everything it holds — and publish whatever events the
     * aggregate registered, since publication rides the save.
     *
     * <p>Returns the stored instance rather than {@code void}: that is the signature {@code CrudRepository}
     * already has once its type variable resolves to {@link Booking}, so Spring Data binds this straight to
     * its own implementation instead of trying to derive a query called "save".
     */
    Booking save(Booking booking);

    /** The booking known by this reference ({@code BKG-XXXXXX}), whichever kind — empty when there is none. */
    Optional<Booking> findByReference(String reference);

    /** Every booking this customer owns, newest-booked first — the customer's own list. */
    List<Booking> findByOwner(UUID ownerId);
}
