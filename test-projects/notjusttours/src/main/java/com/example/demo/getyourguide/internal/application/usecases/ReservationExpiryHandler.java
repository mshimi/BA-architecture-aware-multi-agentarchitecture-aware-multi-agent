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
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Expires due holds in every environment. Each hold commits independently; pool locks precede
 * reservation locks, matching confirmation and cancellation. Capacity uses the frozen source bucket. */
@Service @Primary
public class ReservationExpiryHandler implements ExpireHoldsUseCase {
    private final GygReservationRepository reservations;
    private final GygInventoryPoolRepository pools;
    private final SharedSeatClaimsUseCase claims;
    private final Clock clock;
    private final TransactionTemplate tx;
    public ReservationExpiryHandler(GygReservationRepository reservations, GygInventoryPoolRepository pools,
            SharedSeatClaimsUseCase claims, Clock clock, PlatformTransactionManager manager) {
        this.reservations=reservations; this.pools=pools; this.claims=claims; this.clock=clock;
        tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    public Result<Response,Failure> execute(Command command) {
        if(command==null || command.environment()==null || command.page()==null || command.page().limit()<1 || command.page().limit()>100)
            return Result.failure(new Failure(FailureKind.INVALID_INPUT,"Expiry batch must be 1–100 with an environment",List.of()));
        var ids=reservations.findExpiredHoldIds(command.environment(),clock.instant(),command.page().limit());
        var outcomes=new ArrayList<HoldOutcome>();
        for(var id:ids) {
            SupplierReservationReference reference=null;
            try {
                var initial=reservations.findById(command.environment(),id).orElseThrow();
                reference=initial.snapshot().reference();
                var day=day(initial.snapshot());
                ReservationState state=tx.execute(status -> {
                    pools.lock(command.environment(),day.poolId());
                    var hold=reservations.findByIdForUpdate(command.environment(),id).orElseThrow();
                    var before=hold.snapshot().state();
                    hold.expire(clock.instant());
                    if(before!=hold.snapshot().state()) { claims.expire(day(hold.snapshot())); reservations.save(hold); }
                    return hold.snapshot().state();
                });
                outcomes.add(new HoldOutcome(reference,Result.success(state)));
            } catch(RuntimeException failure) {
                outcomes.add(new HoldOutcome(reference,Result.failure(new Failure(FailureKind.INTERNAL_FAILURE,
                        "Could not expire hold "+id+"; it will be retried",List.of()))));
            }
        }
        return Result.success(new Response(List.copyOf(outcomes),ids.size()==command.page().limit()?Optional.of("more"):Optional.empty()));
    }
    private static InventoryDayId day(GygReservation.State hold) {
        return switch(hold.departure().inventoryBucket()) {
            case InventoryBucketReference.DayPool bucket -> bucket.inventoryDayId();
            case InventoryBucketReference.DepartureBucket bucket -> bucket.inventoryDayId();
        };
    }
}
