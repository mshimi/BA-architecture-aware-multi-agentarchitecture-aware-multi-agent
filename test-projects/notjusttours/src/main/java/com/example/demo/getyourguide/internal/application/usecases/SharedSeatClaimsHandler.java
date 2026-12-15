package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.InventoryChanges;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class SharedSeatClaimsHandler implements SharedSeatClaimsUseCase {
    private final GygInventoryPoolRepository pools;
    private final GygInventoryDayRepository days;
    private final InventoryChanges changes;
    private final Clock clock;
    public SharedSeatClaimsHandler(GygInventoryPoolRepository pools,GygInventoryDayRepository days,InventoryChanges changes,Clock clock) {
        this.pools=pools;this.days=days;this.changes=changes;this.clock=clock;
    }
    public UUID hold(InventoryDayId id,UUID reservationId,LocalTime start,int seats,Instant expiresAt) {
        pools.lock(id.environment(),id.poolId());
        var pool=pools.find(id.environment(),id.poolId()).orElseThrow();
        var day=days.findByIdForUpdate(id).orElseThrow();
        UUID claim=day.hold(reservationId,start,seats,expiresAt,pool.snapshot().limit(),pool.snapshot().paused(),clock.instant());
        save(day); return claim;
    }
    public void confirm(InventoryDayId id,UUID claimId,UUID bookingId) { var day=locked(id);day.confirm(claimId,bookingId,clock.instant());save(day); }
    public void release(InventoryDayId id,UUID claimId) { var day=locked(id);day.release(claimId);save(day); }
    public void expire(InventoryDayId id) { var day=locked(id);day.expire(clock.instant());save(day); }
    private GygInventoryDay locked(InventoryDayId id) { pools.lock(id.environment(),id.poolId());return days.findByIdForUpdate(id).orElseThrow(); }
    private void save(GygInventoryDay day) {
        days.save(day);var id=day.snapshot().id();changes.record(id.environment(),id.poolId(),id.date());
    }
}
