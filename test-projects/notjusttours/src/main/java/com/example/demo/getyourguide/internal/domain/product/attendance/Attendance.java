package com.example.demo.getyourguide.internal.domain.product.attendance;

import java.util.List;
import java.util.UUID;

/** Attendance is either a source meeting point or a configured pickup-zone group. */
public sealed interface Attendance permits Attendance.MeetingPoint, Attendance.PickupZoneGroup {

    /** Address snapshot of the source meeting point. */
    record MeetingPoint(String address) implements Attendance {
    }

    /** Areas grouped under one advertised option configuration and price promise. */
    record PickupZoneGroup(String name, List<PickupArea> areas) implements Attendance {
        public PickupZoneGroup {
            areas = List.copyOf(areas);
        }
    }

    /** Source references only; no catalog/geography entity association. */
    record PickupArea(UUID areaId, UUID transferRuleId) {
    }
}

