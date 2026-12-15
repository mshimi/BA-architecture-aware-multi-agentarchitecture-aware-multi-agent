package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** UC-15. Cancel a saved channel booking and release only its confirmed claim.
 * Pool -> booking -> inventory locks serialize with confirmation, capacity operations and other cancellations.
 * Booking, capacity and inventory-change entry commit together. No refund or remote call is made. */
@Service
@Primary
public class CancelOptionBooking implements CancelBookingUseCase {
    private final GygBookingRepository bookings;
    private final GygInventoryPoolRepository pools;
    private final GygInventoryDayRepository days;
    private final SharedSeatClaimsUseCase claims;
    private final Clock clock;
    private final TransactionTemplate transaction;
    public CancelOptionBooking(GygBookingRepository bookings,GygInventoryPoolRepository pools,GygInventoryDayRepository days,
            SharedSeatClaimsUseCase claims,Clock clock,PlatformTransactionManager manager) {
        this.bookings=bookings;this.pools=pools;this.days=days;this.claims=claims;this.clock=clock;this.transaction=new TransactionTemplate(manager);
    }
    private static class Rejected extends RuntimeException {
        final FailureKind kind;
        Rejected(FailureKind kind,String message){super(message);this.kind=kind;}
    }
    private static void require(boolean valid,FailureKind kind,String message){if(!valid)throw new Rejected(kind,message);}
    private static boolean text(String value,int max){return value!=null && !value.isBlank() && value.length()<=max;}
    public Result<Response,Failure> execute(Command command) {
        try {
            validate(command);
            return Result.success(transaction.execute(status -> cancel(command)));
        } catch(Rejected rejected) {
            return Result.failure(new Failure(rejected.kind,rejected.getMessage(),List.of()));
        }
    }
    private static void validate(Command c) {
        require(c!=null && c.environment()!=null && c.bookingReference()!=null && text(c.bookingReference().value(),200)
                && c.supplierProductId()!=null && text(c.supplierProductId().value(),255)
                && c.gygReferences()!=null && text(c.gygReferences().bookingReference(),200),
                FailureKind.INVALID_INPUT,"Environment, supplier booking, option and GYG booking references are required");
        require(c.gygReferences().activityReference()==null || text(c.gygReferences().activityReference(),200),
                FailureKind.INVALID_INPUT,"Invalid optional GYG activity reference");
        require(c.reason()==null || c.reason().isEmpty() || c.reason().get().length()<=2000,FailureKind.INVALID_INPUT,"Cancellation reason is too long");
    }
    private Response cancel(Command c) {
        var initial=bookings.findByReference(c.environment(),c.bookingReference())
                .orElseThrow(() -> new Rejected(FailureKind.NOT_FOUND,"Booking not found in this environment"));
        var id=day(initial.snapshot());
        require(id.environment()==c.environment(),FailureKind.INTERNAL_FAILURE,"Frozen inventory environment mismatch");
        pools.lock(c.environment(),id.poolId());
        var booking=bookings.findByIdForUpdate(c.environment(),initial.snapshot().id())
                .orElseThrow(() -> new Rejected(FailureKind.INTERNAL_FAILURE,"Saved booking unavailable"));
        var saved=booking.snapshot();
        require(id.equals(day(saved)),FailureKind.INTERNAL_FAILURE,"Frozen booking inventory changed");
        require(saved.option().supplierProductId().equals(c.supplierProductId())
                && saved.gygReferences().bookingReference().equals(c.gygReferences().bookingReference())
                && (c.gygReferences().activityReference()==null || Objects.equals(saved.gygReferences().activityReference(),c.gygReferences().activityReference())),
                FailureKind.REFERENCE_MISMATCH,"Cancellation references do not belong to this booking");
        // Ownership is checked even on repeats; the first cancellation timestamp/reason stays unchanged.
        if(saved.state()==BookingState.CANCELLED)return new Response(saved.reference(),saved.state(),saved.state());
        require(saved.state()==BookingState.CONFIRMED,FailureKind.INVALID_STATE,"Booking is not confirmed");
        require(saved.tickets().stream().noneMatch(t -> t.redeemedAt()!=null),FailureKind.BOOKING_REDEEMED,"A ticket from this booking was already redeemed");
        var departure=saved.departure().advertisedDeparture();
        var start=OffsetDateTime.of(departure.date(),departure.startTime(),departure.offset()).toInstant();
        require(start.isAfter(clock.instant()),FailureKind.BOOKING_IN_PAST,"The booked departure has already started");
        // This is an upstream-authorized cancellation, not a new evaluation of customer refund/lead-time policy.
        var inventory=days.findByIdForUpdate(id).orElseThrow(() -> new Rejected(FailureKind.INTERNAL_FAILURE,"Booked inventory is missing"));
        var claim=inventory.snapshot().claims().stream().filter(x -> x.id().equals(saved.inventoryClaimId())).findFirst()
                .orElseThrow(() -> new Rejected(FailureKind.INTERNAL_FAILURE,"Booking claim is missing"));
        require(claim.state()==ClaimState.CONFIRMED && Objects.equals(claim.bookingId(),saved.id())
                && Objects.equals(claim.reservationId(),saved.reservationId()) && Objects.equals(claim.bucket(),saved.departure().inventoryBucket()),
                FailureKind.INTERNAL_FAILURE,"Confirmed inventory claim ownership mismatch");
        claims.release(id,saved.inventoryClaimId());
        booking.cancel(c.reason()==null?null:c.reason().orElse(null),clock.instant());
        bookings.save(booking);
        return new Response(saved.reference(),saved.state(),booking.snapshot().state());
    }
    private static InventoryDayId day(GygBooking.State saved) {
        var bucket=saved.departure().inventoryBucket();
        if(bucket instanceof InventoryBucketReference.DayPool d)return d.inventoryDayId();
        if(bucket instanceof InventoryBucketReference.DepartureBucket d)return d.inventoryDayId();
        throw new Rejected(FailureKind.INTERNAL_FAILURE,"Frozen booking inventory bucket is missing");
    }
}
