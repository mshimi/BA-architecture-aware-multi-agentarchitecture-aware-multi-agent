package com.example.demo.getyourguide.internal.domain.inventory;

import java.time.LocalTime;

/** References the authoritative pool bucket, independently of an option's displayed pickup time. */
public sealed interface InventoryBucketReference
        permits InventoryBucketReference.DayPool, InventoryBucketReference.DepartureBucket {

    record DayPool(InventoryDayId inventoryDayId) implements InventoryBucketReference {
    }

    record DepartureBucket(InventoryDayId inventoryDayId, LocalTime sourceStartTime)
            implements InventoryBucketReference {
    }
}

