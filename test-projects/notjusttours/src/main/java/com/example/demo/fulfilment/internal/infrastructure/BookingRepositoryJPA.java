package com.example.demo.fulfilment.internal.infrastructure;

import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * The only thing standing between the domain's {@link BookingRepository} port and the database.
 *
 * <p>Extends {@code JpaRepository} and implements the port at once, so Spring Data's proxy IS the port's
 * implementation — there is no hand-written adapter in between. That replaces the previous arrangement, where
 * a {@code JpaBookingRepositoryAdapter} delegated to a separate {@code BookingJpa} interface and translated
 * pages, specifications and native-query rows on the way back; two files and a translation layer for what one
 * declaration does.
 *
 * <p><strong>Declares one method, and only under protest.</strong> The intent is that it declares nothing —
 * whatever the port comes to need, Spring Data derives from the method name or a {@code @Query} written here.
 * {@link #existsByReferenceValue} is the exception: {@link RandomBookingReferences} checks a candidate
 * {@code BKG-} reference against the table before handing it out, and without that check a collision surfaces
 * as a constraint violation at flush — which this codebase has already seen misreported once as a bogus
 * "duplicate reference". Delete it and the pre-check goes with it; the unique index still holds the line, but
 * the error stops being readable.
 *
 * <p>Package-private on purpose: nothing outside {@code infrastructure} may hold this type — callers take the
 * port. The one exception is {@link RandomBookingReferences}, which is in this package.
 */
interface BookingRepositoryJPA extends JpaRepository<Booking, UUID>, BookingRepository {

    /** Whether a reference has already been handed out — the generator's collision check. */
    boolean existsByReferenceValue(String reference);

    /**
     * The port's lock, as a default method rather than a query method: {@link #lockOrderForFulfilment} has to
     * project something for Spring Data to run it as a {@code SELECT}, and the port has no business returning
     * a discarded {@code 1}. The two live one line apart so it stays obvious they are the same call.
     */
    @Override
    default void lockForFulfilment(UUID orderId) {
        lockOrderForFulfilment(orderId); // the projected 1 is discarded — the lock is the point
    }

    /**
     * Transaction-scoped advisory lock on the order, in this module's own namespace (4712) so its locks never
     * queue against another family's. Released at commit or rollback, whichever comes first.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(4712, hashtext(cast(:orderId as text)))) locked",
            nativeQuery = true)
    Integer lockOrderForFulfilment(@Param("orderId") UUID orderId);

    /**
     * Native rather than derived: the order link lives on the children, not on {@code Booking}, so there is no
     * {@code orderId} property to derive from and both child tables have to answer together.
     */
    @Override
    @Query(value = "SELECT EXISTS(SELECT 1 FROM fulfilment_trips WHERE order_id = :orderId)"
            + " OR EXISTS(SELECT 1 FROM fulfilment_rides WHERE order_id = :orderId)", nativeQuery = true)
    boolean existsByOrderId(@Param("orderId") UUID orderId);

    /**
     * Spelled out rather than derived: the port asks for {@code findByReference(String)}, but {@code reference}
     * is a {@link com.example.demo.fulfilment.internal.domain.booking.BookingReference} embeddable and the
     * argument is its {@code value}. Deriving from the name would need the method called
     * {@code findByReferenceValue}, and the port should not have to know how the column is wrapped.
     */
    @Override
    @Query("select b from FulfilmentBooking b where b.reference.value = :reference")
    Optional<Booking> findByReference(@Param("reference") String reference);

    /**
     * Spelled out for the same reason as {@link #findByReference}: the port says {@code findByOwner}, the
     * column is the {@code ownerId} property, and newest-booked first is the list's contract, not the caller's
     * sort to remember.
     */
    @Override
    @Query("select b from FulfilmentBooking b where b.ownerId = :ownerId order by b.createdAt desc")
    java.util.List<Booking> findByOwner(@Param("ownerId") UUID ownerId);
}
