package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityPolicy;
import com.example.demo.getyourguide.internal.domain.inventory.InventoryBucketReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Private persistence mapper with explicit, stable discriminator names.
 * No default typing, Java class names, global mapper changes or domain annotations.
 * Schema version 1 is stored beside each document; future format changes require migration.
 */
final class GygSnapshotCodec {
    private final JsonMapper mapper = JsonMapper.builder()
            .addMixIn(Attendance.class, AttendanceTypes.class)
            .addMixIn(OptionSchedulePolicy.class, ScheduleTypes.class)
            .addMixIn(TicketingPolicy.class, TicketingTypes.class)
            .addMixIn(RetailPricingPolicy.class, PricingTypes.class)
            .addMixIn(CapacityPolicy.class, CapacityTypes.class)
            .addMixIn(InventoryBucketReference.class, BucketTypes.class)
            .build();

    String write(Object state) { return mapper.writeValueAsString(state); }
    <T> T read(String json, Class<T> type) { return mapper.readValue(json, type); }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Attendance.MeetingPoint.class, name = "meeting-point"),
        @JsonSubTypes.Type(value = Attendance.PickupZoneGroup.class, name = "pickup-zone-group")
    })
    private interface AttendanceTypes {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = OptionSchedulePolicy.InheritSourceDepartures.class, name = "inherit"),
        @JsonSubTypes.Type(value = OptionSchedulePolicy.RestrictSourceDepartures.class, name = "restrict")
    })
    private interface ScheduleTypes {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = TicketingPolicy.Individual.class, name = "individual"),
        @JsonSubTypes.Type(value = TicketingPolicy.Group.class, name = "group")
    })
    private interface TicketingTypes {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = RetailPricingPolicy.Managed.class, name = "managed"),
        @JsonSubTypes.Type(value = RetailPricingPolicy.FromSource.class, name = "from-source")
    })
    private interface PricingTypes {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = CapacityPolicy.Pooled.class, name = "day-pool"),
        @JsonSubTypes.Type(value = CapacityPolicy.PerDeparture.class, name = "per-departure")
    })
    private interface CapacityTypes {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = InventoryBucketReference.DayPool.class, name = "day-pool"),
        @JsonSubTypes.Type(value = InventoryBucketReference.DepartureBucket.class, name = "departure")
    })
    private interface BucketTypes {}
}

