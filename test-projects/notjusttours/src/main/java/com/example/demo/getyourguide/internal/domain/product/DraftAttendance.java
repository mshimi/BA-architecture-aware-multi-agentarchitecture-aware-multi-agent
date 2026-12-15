package com.example.demo.getyourguide.internal.domain.product;

import java.util.Objects;
import java.util.UUID;

/** Stable source attendance selection, available before complete commercial configuration. */
public record DraftAttendance(Kind kind, UUID areaId, UUID transferRuleId, PickupGroup pickupGroup) {
    public enum Kind { MEETING_POINT, PICKUP, PICKUP_GROUP }

    /** Keeps existing single-area drafts and callers compatible. Old snapshots omit pickupGroup. */
    public DraftAttendance(Kind kind, UUID areaId, UUID transferRuleId) {
        this(kind, areaId, transferRuleId, null);
    }

    public DraftAttendance {
        Objects.requireNonNull(kind, "Attendance kind is required");
        if (kind == Kind.PICKUP && (areaId == null || transferRuleId == null || pickupGroup != null))
            throw new IllegalArgumentException("Pickup requires only the source area and transfer rule");
        if (kind == Kind.MEETING_POINT && (areaId != null || transferRuleId != null || pickupGroup != null))
            throw new IllegalArgumentException("Meeting point cannot contain pickup references");
        if (kind == Kind.PICKUP_GROUP && (pickupGroup == null || areaId != null || transferRuleId != null))
            throw new IllegalArgumentException("Grouped pickup requires a group without single-area references");
    }
}

