package com.example.demo.getyourguide.internal.domain.inventory;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;

/** Complete, versioned source facts for one resource day. Other commitments EXCLUDE GYG. */
public record SourceSeatSnapshot(ChannelEnvironment environment, UUID excursionId, LocalDate date,
        ZoneId zone, Scope scope, long revision, Instant observedAt, Instant validUntil,
        Origin origin, boolean open, List<LocalTime> startTimes, Map<String, Seats> buckets,
        CapacityUnit unit, Integer participantsPerUnit) {
    public SourceSeatSnapshot(ChannelEnvironment environment, UUID excursionId, LocalDate date, ZoneId zone, Scope scope,
        long revision, Instant observedAt, Instant validUntil, Origin origin, boolean open, List<LocalTime> startTimes, Map<String,Seats> buckets) {
        this(environment,excursionId,date,zone,scope,revision,observedAt,validUntil,origin,open,startTimes,buckets,CapacityUnit.PERSON,null);
    }
    public enum Scope { DAY_POOL, PER_DEPARTURE }
    public enum Origin { FAKE, LIVE, GYG_MANAGED }
    public record Seats(int capacity, int otherChannelCommitted) {
        public Seats {
            if (capacity < 0 || otherChannelCommitted < 0) throw new IllegalArgumentException("Source seats cannot be negative");
        }
    }
    public SourceSeatSnapshot {
        unit=unit==null?CapacityUnit.PERSON:unit;
        if(unit==CapacityUnit.GROUP && (participantsPerUnit==null || participantsPerUnit<1 || participantsPerUnit>100))
            throw new IllegalArgumentException("Group resource facts require passenger capacity per resource");
        Objects.requireNonNull(environment); Objects.requireNonNull(excursionId); Objects.requireNonNull(date);
        Objects.requireNonNull(zone); Objects.requireNonNull(scope); Objects.requireNonNull(origin);
        if (origin == Origin.GYG_MANAGED && (unit != CapacityUnit.GROUP || scope != Scope.PER_DEPARTURE
                || buckets.values().stream().anyMatch(s -> s.otherChannelCommitted() != 0)))
            throw new IllegalArgumentException("GYG-managed inventory counts whole private resources independently per departure");
        Objects.requireNonNull(observedAt); Objects.requireNonNull(validUntil);
        if (revision < 0 || !validUntil.isAfter(observedAt)) throw new IllegalArgumentException("Invalid source revision or freshness");
        startTimes = List.copyOf(startTimes); buckets = Map.copyOf(buckets);
        if (startTimes.isEmpty() || new HashSet<>(startTimes).size() != startTimes.size())
            throw new IllegalArgumentException("Source starting times must be distinct and nonempty");
        var expected = scope == Scope.DAY_POOL ? Set.of("DAY") : startTimes.stream().map(LocalTime::toString).collect(java.util.stream.Collectors.toSet());
        if (!buckets.keySet().equals(expected)) throw new IllegalArgumentException("Incomplete or unsupported source capacity topology");
    }
    /** Content revision is stable when a poll only renews freshness; claims and prepared prices stay valid. */
    public boolean sameContent(SourceSeatSnapshot other){
        return other!=null && environment==other.environment && excursionId.equals(other.excursionId) && date.equals(other.date)
                && zone.equals(other.zone)&&scope==other.scope&&origin==other.origin&&open==other.open&&startTimes.equals(other.startTimes)
                &&buckets.equals(other.buckets)&&unit==other.unit&&Objects.equals(participantsPerUnit,other.participantsPerUnit);
    }
    public String bucket(LocalTime time) {
        if (!startTimes.contains(time)) throw new IllegalArgumentException("Unsupported source departure");
        return scope == Scope.DAY_POOL ? "DAY" : time.toString();
    }
    public String blockedReason(Instant now) {
        if (environment == ChannelEnvironment.PRODUCTION && origin == Origin.FAKE) return "Simulated inventory cannot be sold in Production";
        if (!open) return "Source sales are closed";
        if (observedAt.isAfter(now) || !validUntil.isAfter(now)) return "Source seat information is stale";
        return null;
    }
}
