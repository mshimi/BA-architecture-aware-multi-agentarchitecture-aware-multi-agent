package com.example.demo.getyourguide.internal.domain.inventory;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.*;

/** Complete pool aggregate persistence. Writes/locks require a caller-owned transaction. */
public interface GygInventoryPoolRepository {
    /** Keyset pagination; jobs must advance the cursor rather than silently truncate pools. */
    List<GygInventoryPool> findAll(ChannelEnvironment environment,UUID after,int limit);
    GygInventoryPool save(GygInventoryPool pool);
    Optional<GygInventoryPool> find(ChannelEnvironment environment, UUID poolId);
    /** Serializes the canonical resource even before its first pool/day insert; lock pool before days/products. */
    void lock(ChannelEnvironment environment, UUID poolId);
}
