package com.example.demo.getyourguide.internal.domain.inventory;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.LocalDate;
import java.util.UUID;

/** Identity of one channel inventory pool on one activity-local day. */
public record InventoryDayId(
        ChannelEnvironment environment,
        UUID poolId,
        LocalDate date) {
}

