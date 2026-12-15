package com.example.demo.getyourguide.internal.application.ports;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.LocalDate;
import java.util.UUID;
/** Durable post-commit work. A future sender resolves every linked option, including other products. */
public interface InventoryChanges {
    void record(ChannelEnvironment environment, UUID poolId, LocalDate date);
}
