package com.example.demo.getyourguide.internal.domain.shared;

import com.example.demo.getyourguide.internal.domain.inventory.InventoryBucketReference;

/** Frozen advertised start, source occurrence, and inventory bucket selected for a reservation. */
public record SelectedDeparture(
        Departure advertisedDeparture,
        SourceDepartureReference source,
        InventoryBucketReference inventoryBucket) {
}

