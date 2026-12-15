package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** UC-13. Release the frozen reservation's claim, independently of current product/source settings.
 * Pool -> reservation -> inventory locks serialize cancellation with reserve, confirmation and expiry.
 * Reservation, claim and inventory-change entry are committed together or rolled back together. */
@Service
@Primary
public class ReleaseOptionReservation implements ReleaseReservationUseCase {
    private final GygReservationRepository reservations;
    private final GygInventoryPoolRepository pools;
    private final GygInventoryDayRepository days;
    private final SharedSeatClaimsUseCase claims;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ReleaseOptionReservation(GygReservationRepository reservations, GygInventoryPoolRepository pools,
            GygInventoryDayRepository days, SharedSeatClaimsUseCase claims, Clock clock, PlatformTransactionManager manager) {
        this.reservations=reservations; this.pools=pools; this.days=days;
        this.claims=claims; this.clock=clock; this.transaction=new TransactionTemplate(manager);
    }
    private static class Rejected extends RuntimeException {
        final FailureKind kind;
        Rejected(FailureKind kind,String message){super(message);this.kind=kind;}
    }
    private static void require(boolean valid,FailureKind kind,String message){
        if(!valid)throw new Rejected(kind,message);
    }

    public Result<Response,Failure> execute(Command command) {
        try {
            validate(command);
            return Result.success(transaction.execute(status -> release(command)));
        } catch(Rejected rejected) {
            return Result.failure(new Failure(rejected.kind,rejected.getMessage(),List.of()));
        }
    }
    private static void validate(Command c) {
        require(c!=null && c.environment()!=null && c.reservationReference()!=null
                && c.reservationReference().value()!=null && !c.reservationReference().value().isBlank()
                && c.reservationReference().value().length()<=200,FailureKind.INVALID_INPUT,"Reservation reference of 1–200 characters required");
        require(c.gygReferences()!=null && c.gygReferences().bookingReference()!=null
                && !c.gygReferences().bookingReference().isBlank() && c.gygReferences().bookingReference().length()<=200,
                FailureKind.INVALID_INPUT,"GYG booking reference of 1–200 characters required");
        var activity=c.gygReferences().activityReference();
        require(activity==null || !activity.isBlank() && activity.length()<=200,
                FailureKind.INVALID_INPUT,"If supplied, activity reference must contain 1–200 characters");
    }
    private Response release(Command c) {
        var initial=reservations.findByReference(c.environment(),c.reservationReference())
                .orElseThrow(() -> new Rejected(FailureKind.NOT_FOUND,"Reservation not found in this environment"));
        var originalDay=day(initial.snapshot());
        require(originalDay.environment()==c.environment(),FailureKind.INTERNAL_FAILURE,"Reservation inventory environment mismatch");
        pools.lock(c.environment(),originalDay.poolId());
        var reservation=reservations.findByIdForUpdate(c.environment(),initial.snapshot().id())
                .orElseThrow(() -> new Rejected(FailureKind.INTERNAL_FAILURE,"Saved reservation is unavailable"));
        var saved=reservation.snapshot();
        require(originalDay.equals(day(saved)),FailureKind.INTERNAL_FAILURE,"Frozen reservation inventory changed");
        require(saved.gygReferences().bookingReference().equals(c.gygReferences().bookingReference())
                && (c.gygReferences().activityReference()==null || Objects.equals(saved.gygReferences().activityReference(),c.gygReferences().activityReference()))
                && (c.supplierProductId()==null || saved.option().supplierProductId().equals(c.supplierProductId())),
                FailureKind.REFERENCE_MISMATCH,"Cancellation references do not belong to this reservation");
        require(saved.state()!=ReservationState.CONSUMED,FailureKind.INVALID_STATE,"Reservation was booked; use booking cancellation");
        if(saved.state()==ReservationState.RELEASED || saved.state()==ReservationState.EXPIRED)
            return new Response(saved.reference(),saved.state(),saved.state());

        var inventory=days.findByIdForUpdate(originalDay)
                .orElseThrow(() -> new Rejected(FailureKind.INTERNAL_FAILURE,"Reserved inventory is missing"));
        var claim=inventory.snapshot().claims().stream().filter(x -> x.id().equals(saved.inventoryClaimId())).findFirst()
                .orElseThrow(() -> new Rejected(FailureKind.INTERNAL_FAILURE,"Reservation claim is missing"));
        require(claim.reservationId().equals(saved.id()) && claim.state()!=ClaimState.CONFIRMED
                && claim.bookingId()==null,FailureKind.INTERNAL_FAILURE,"Inventory claim cannot be released as a reservation");
        reservation.release(clock.instant());
        claims.release(originalDay,saved.inventoryClaimId());
        reservations.save(reservation);
        return new Response(saved.reference(),saved.state(),reservation.snapshot().state());
    }
    private static InventoryDayId day(GygReservation.State saved) {
        var bucket=saved.departure().inventoryBucket();
        if(bucket instanceof InventoryBucketReference.DayPool d)return d.inventoryDayId();
        if(bucket instanceof InventoryBucketReference.DepartureBucket d)return d.inventoryDayId();
        throw new Rejected(FailureKind.INTERNAL_FAILURE,"Frozen reservation bucket is missing");
    }
}
