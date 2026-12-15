package com.example.demo.getyourguide.internal.application.ports;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.function.Supplier;
/** Serializes retries and persists the exact successful response atomically with an inventory command. */
public interface InventoryCommandJournal {
    <T> T execute(ChannelEnvironment environment,String key,Object payload,Class<T> responseType,Supplier<T> operation);
}
