package com.example.demo.getyourguide.internal.domain.inventory;

import java.util.UUID;

/** Options sharing this pool consume the same GYG allotment. */
public record InventoryBinding(
        UUID poolId,
        CapacityUnit unit,
        CapacityConsumption consumption) {
}

