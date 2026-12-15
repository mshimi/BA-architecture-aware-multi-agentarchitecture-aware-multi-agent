package com.example.demo.getyourguide.internal.domain.inventory;

import java.time.*;
import java.util.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Aggregate root for one day of dedicated channel inventory. Owns its claim entities.
 * Persistence state access is available; business construction and transitions remain deferred.
 */
public class GygInventoryDay {

    private InventoryDayId id;

    private long version = -1;

    private ZoneId zone;

    private CapacityUnit unit;

    private CapacityPolicy capacity; // Legacy snapshot compatibility; new balances use source + channel limit.
    private SourceSeatSnapshot source;
    private GygSeatLimit overrideLimit;
    private String sourceProblem;


    private List<InventoryClaim> claims = new ArrayList<>();

    protected GygInventoryDay() {
    }
    public static GygInventoryDay create(InventoryDayId id) {
        var day=new GygInventoryDay(); day.id=Objects.requireNonNull(id); day.unit=CapacityUnit.PERSON;
        return day;
    }
    /** A complete day snapshot updates facts, never replaces the local claim ledger. */
    public boolean apply(SourceSeatSnapshot incoming, UUID excursionId) {
        if(!incoming.environment().equals(id.environment()) || !incoming.excursionId().equals(excursionId) || !incoming.date().equals(id.date()))
            throw new IllegalArgumentException("Source snapshot does not match this resource day");
        if(source!=null && source.origin()==SourceSeatSnapshot.Origin.GYG_MANAGED
                && incoming.origin()!=SourceSeatSnapshot.Origin.GYG_MANAGED)
            throw new IllegalArgumentException("Source refresh cannot overwrite GYG-managed private inventory");
        if(source!=null && incoming.revision()<source.revision()) return false;
        if(source!=null && incoming.revision()==source.revision()) {
            if(!source.equals(incoming)) { sourceProblem="Conflicting source revision; a newer revision is required"; return true; }
            if(sourceProblem!=null && !sourceProblem.startsWith("Capacity topology") && !sourceProblem.startsWith("Conflicting source")) { sourceProblem=null; return true; }
            return false;
        }
        if(source!=null && (!source.unit().equals(incoming.unit()) || !Objects.equals(source.participantsPerUnit(),incoming.participantsPerUnit()) || !source.scope().equals(incoming.scope()) || !source.zone().equals(incoming.zone())
                || !source.buckets().keySet().equals(incoming.buckets().keySet()))) {
            // Do not silently retarget even expired/historical claims to a different occurrence.
            if(!claims.isEmpty()) { source=incoming; zone=incoming.zone(); sourceProblem="Capacity topology changed; reconcile existing claim history before resuming"; return true; }
        }
        boolean needsReconciliation=sourceProblem!=null && sourceProblem.startsWith("Capacity topology");
        source=incoming; zone=incoming.zone(); unit=incoming.unit();
        if(!needsReconciliation) sourceProblem=null;
        return true;
    }
    /** Renew a matching observation without changing its content revision or publishing a capacity change. */
    public boolean refreshFreshness(SourceSeatSnapshot incoming){
        if(source==null||!source.sameContent(incoming)||incoming.observedAt().isBefore(source.observedAt())||incoming.revision()<source.revision())return false;
        if(!incoming.observedAt().isAfter(source.observedAt()) && !incoming.validUntil().isAfter(source.validUntil()))return false;
        source=new SourceSeatSnapshot(source.environment(),source.excursionId(),source.date(),source.zone(),source.scope(),source.revision(),
                incoming.observedAt(),incoming.validUntil(),source.origin(),source.open(),source.startTimes(),source.buckets(),source.unit(),source.participantsPerUnit());
        if(sourceProblem!=null && !sourceProblem.startsWith("Capacity topology") && !sourceProblem.startsWith("Conflicting source"))sourceProblem=null;
        return true;
    }
    public void sourceUnavailable(String reason) {
        if(source!=null && source.origin()==SourceSeatSnapshot.Origin.GYG_MANAGED)
            throw new IllegalArgumentException("GYG-managed private inventory does not depend on source seat refresh");
        sourceProblem=Objects.requireNonNull(reason);
    }
    public void configureLimit(GygSeatLimit override, GygSeatLimit defaultLimit, Instant now) {
        validateLimit(override==null ? defaultLimit : override, now); overrideLimit=override;
    }
    public void validateLimit(GygSeatLimit limit, Instant now) {
        if(source==null) throw new IllegalStateException("Refresh source capacity before setting a limit");
        for(var entry:source.buckets().entrySet()) limit.validateCapacity(entry.getValue().capacity(),committed(entry.getKey(),now));
    }
    public int committed(String bucket, Instant now) { return Math.addExact(held(bucket,now),booked(bucket)); }
    public int held(String bucket, Instant now) {
        return claims.stream().filter(c->key(c.snapshot().bucket()).equals(bucket) && c.snapshot().state()==ClaimState.HELD && c.active(now))
            .mapToInt(c->c.snapshot().units()).reduce(0,Math::addExact);
    }
    public int booked(String bucket) {
        return claims.stream().filter(c->key(c.snapshot().bucket()).equals(bucket) && c.snapshot().state()==ClaimState.CONFIRMED)
            .mapToInt(c->c.snapshot().units()).reduce(0,Math::addExact);
    }
    public GygSeatLimit effectivePolicy(GygSeatLimit defaultLimit) { return overrideLimit==null ? defaultLimit : overrideLimit; }
    public String blockedReason(boolean paused, Instant now) {
        if(paused) return "Pool sales are paused";
        if(sourceProblem!=null) return sourceProblem;
        return source==null ? "Source seat information has not been loaded" : source.blockedReason(now);
    }
    public int available(String bucket, GygSeatLimit defaultLimit, boolean paused, Instant now) {
        if(blockedReason(paused,now)!=null || !source.buckets().containsKey(bucket)) return 0;
        var seats=source.buckets().get(bucket); int used=committed(bucket,now);
        return (int)Math.max(0,Math.min((long)seats.capacity()-seats.otherChannelCommitted()-used,
            (long)effectivePolicy(defaultLimit).effective(seats.capacity())-used));
    }
    public String bucket(LocalTime time) {
        if(source==null) throw new IllegalStateException("Source seats are unavailable");
        return source.bucket(time);
    }
    /** Caller serializes this resource and persists the claim and reservation in the same transaction. */
    public UUID hold(UUID reservationId, LocalTime time, int seats, Instant expiresAt,
                     GygSeatLimit defaultLimit, boolean paused, Instant now) {
        Objects.requireNonNull(reservationId); Objects.requireNonNull(expiresAt);
        String bucket=bucket(time);
        var previous=claims.stream().filter(c->c.snapshot().reservationId().equals(reservationId)).findFirst();
        if(previous.isPresent()) {
            var saved=previous.get().snapshot();
            if(saved.units()!=seats || !key(saved.bucket()).equals(bucket)) throw new IllegalArgumentException("Conflicting reservation retry");
            if(!previous.get().active(now)) throw new IllegalStateException("Reservation was already released or expired");
            return saved.id();
        }
        if(seats<=0 || !expiresAt.isAfter(now)) throw new IllegalArgumentException("Positive seats and a future expiry are required");
        if(available(bucket,defaultLimit,paused,now)<seats) throw new IllegalStateException("Insufficient shared seats");
        var ref=bucket.equals("DAY") ? new InventoryBucketReference.DayPool(id) : new InventoryBucketReference.DepartureBucket(id,time);
        var claim=InventoryClaim.hold(UUID.randomUUID(),reservationId,ref,seats,expiresAt);
        claims.add(claim); return claim.snapshot().id();
    }
    public void confirm(UUID claimId, UUID bookingId, Instant now) { claim(claimId).confirm(bookingId,now); }
    public void release(UUID claimId) { claim(claimId).release(); }
    public void expire(Instant now) { claims.forEach(c->c.expire(now)); }
    private InventoryClaim claim(UUID id) { return claims.stream().filter(c->c.snapshot().id().equals(id)).findFirst().orElseThrow(); }
    private static String key(InventoryBucketReference ref) {
        return ref instanceof InventoryBucketReference.DayPool ? "DAY" : ((InventoryBucketReference.DepartureBucket)ref).sourceStartTime().toString();
    }
    /** Detached persistence state; owned entities are included through their owner. */
    public State snapshot() {
        return new State(id, zone, unit, capacity, claims.stream().map(InventoryClaim::snapshot).toList(), source, overrideLimit, sourceProblem);
    }

    /** Reconstitutes stored state without running business transitions. Version -1 denotes an unsaved aggregate. */
    public static GygInventoryDay restore(State state, long version) {
        if (version < -1) throw new IllegalArgumentException("Version must be -1 or nonnegative");
        GygInventoryDay aggregate = new GygInventoryDay();
        aggregate.id = state.id();
        aggregate.zone = state.zone();
        aggregate.unit = state.unit();
        aggregate.capacity = state.capacity();
        aggregate.claims = new ArrayList<>(state.claims().stream().map(InventoryClaim::restore).toList());
        aggregate.source=state.source(); aggregate.overrideLimit=state.overrideLimit(); aggregate.sourceProblem=state.sourceProblem();
        aggregate.version = version;
        return aggregate;
    }

    /** Persistence version; use the instance returned by repository.save for subsequent writes. */
    public long version() {
        return version;
    }

    /** Data required to reconstruct the complete aggregate; not a business creation command. */
    public record State(
            InventoryDayId id,
            ZoneId zone,
            CapacityUnit unit,
            CapacityPolicy capacity,
            List<InventoryClaim.State> claims, SourceSeatSnapshot source, GygSeatLimit overrideLimit, String sourceProblem) {
        public State(InventoryDayId id, ZoneId zone, CapacityUnit unit, CapacityPolicy capacity, List<InventoryClaim.State> claims) {
            this(id,zone,unit,capacity,claims,null,null,null);
        }
        public State {
            claims = List.copyOf(claims);
        }
    }
}

