package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.inventory.GygInventoryDay;
import com.example.demo.getyourguide.internal.domain.inventory.GygInventoryDayRepository;
import com.example.demo.getyourguide.internal.domain.inventory.InventoryDayId;
import java.time.LocalDate;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL adapter for GygInventoryDay; saves a complete detached aggregate under optimistic version control. */
@Repository
class GygInventoryDayRepositoryAdapter implements GygInventoryDayRepository {
    private static final String TABLE = "gyg_domain_inventory_days";
    private final JdbcAggregateStore store;

    GygInventoryDayRepositoryAdapter(JdbcAggregateStore store) { this.store = store; }

    @Transactional(propagation = Propagation.MANDATORY)
    public GygInventoryDay save(GygInventoryDay aggregate) {
        var s = aggregate.snapshot();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("environment", s.id().environment().name());
        metadata.put("pool_id", s.id().poolId());
        metadata.put("activity_date", s.id().date());
        String storageKey = key(s.id());
        long version = store.save(TABLE, storageKey, aggregate.version(), s, metadata);
        return GygInventoryDay.restore(s, version);
    }

    public Optional<GygInventoryDay> findById(InventoryDayId id) {
        return byKey(key(id), false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<GygInventoryDay> findByIdForUpdate(InventoryDayId id) {
        JdbcAggregateStore.requireTransaction();
        return byKey(key(id), true);
    }

    private Optional<GygInventoryDay> byKey(String key, boolean lock) {
        return store.read(TABLE, "storage_key = :key", Map.of("key", key),
                GygInventoryDay.State.class, GygInventoryDay::restore, lock ? " for update" : "").stream().findFirst();
    }

    private static String key(InventoryDayId id) {
        return JdbcAggregateStore.key(id.environment(), id.poolId()) + ":" + java.util.Objects.requireNonNull(id.date());
    }

    public List<GygInventoryDay> findByPool(ChannelEnvironment environment, UUID poolId,
                                            LocalDate fromInclusive, LocalDate toInclusive, int limit) {
        if (fromInclusive.isAfter(toInclusive)) throw new IllegalArgumentException("Reversed date range");
        return store.read(TABLE, "environment = :environment and pool_id = :pool "
                        + "and activity_date between :from and :to",
                Map.of("environment", environment.name(), "pool", poolId, "from", fromInclusive,
                        "to", toInclusive, "limit", JdbcAggregateStore.limit(limit)),
                GygInventoryDay.State.class, GygInventoryDay::restore, " order by activity_date limit :limit");
    }
}

