package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.product.GygProduct;
import com.example.demo.getyourguide.internal.domain.product.GygProductRepository;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.GygRepositoryConflictException;
import org.springframework.dao.DuplicateKeyException;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL adapter for GygProduct; saves a complete detached aggregate under optimistic version control. */
@Repository
class GygProductRepositoryAdapter implements GygProductRepository {
    private static final String TABLE = "gyg_domain_products";
    private final JdbcAggregateStore store;

    GygProductRepositoryAdapter(JdbcAggregateStore store) { this.store = store; }

    @Transactional(propagation = Propagation.MANDATORY)
    public GygProduct save(GygProduct aggregate) {
        var s = aggregate.snapshot();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("environment", s.environment().name());
        metadata.put("id", s.id());
        metadata.put("state", s.state().name());
        metadata.put("remote_activity_id", s.remoteActivity() == null ? null : s.remoteActivity().activityId());
        String storageKey = JdbcAggregateStore.key(s.environment(), s.id());
        long version = store.save(TABLE, storageKey, aggregate.version(), s, metadata);
        // Index replacement is in the same caller transaction as the owner document/version update.
        store.jdbc.update("delete from gyg_domain_option_keys where owner_key = :key", Map.of("key", storageKey));
        try {
            for (var option : s.options()) {
                Map<String, Object> entry = new HashMap<>();
                entry.put("owner_key", storageKey);
                entry.put("environment", s.environment().name());
                entry.put("option_id", option.id());
                entry.put("supplier_product_id", option.supplierProductId().value());
                entry.put("excursion_id", option.mapping().excursionId());
                entry.put("remote_option_id", option.remoteOption() == null ? null : option.remoteOption().optionId());
                store.jdbc.update("""
                        insert into gyg_domain_option_keys
                            (owner_key, environment, option_id, supplier_product_id, excursion_id, remote_option_id)
                        values (:owner_key, :environment, :option_id, :supplier_product_id, :excursion_id, :remote_option_id)
                        """, entry);
            }
        } catch (DuplicateKeyException conflict) {
            throw new GygRepositoryConflictException("Duplicate option identity in product " + s.id(), conflict);
        }
        return GygProduct.restore(s, version);
    }

    public Optional<GygProduct> findById(ChannelEnvironment environment, UUID id) {
        return byKey(JdbcAggregateStore.key(environment, id), false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<GygProduct> findByIdForUpdate(ChannelEnvironment environment, UUID id) {
        JdbcAggregateStore.requireTransaction();
        return byKey(JdbcAggregateStore.key(environment, id), true);
    }

    private Optional<GygProduct> byKey(String key, boolean lock) {
        return store.read(TABLE, "storage_key = :key", Map.of("key", key),
                GygProduct.State.class, GygProduct::restore, lock ? " for update" : "").stream().findFirst();
    }

    public Optional<GygProduct> findBySupplierProductId(ChannelEnvironment environment, SupplierProductId id) {
        return store.read(TABLE, "storage_key in (select owner_key from gyg_domain_option_keys "
                        + "where environment = :environment and supplier_product_id = :id)",
                Map.of("environment", environment.name(), "id", id.value()),
                GygProduct.State.class, GygProduct::restore, "").stream().findFirst();
    }

    public Optional<GygProduct> findByRemoteOptionId(ChannelEnvironment environment, long id) {
        return store.read(TABLE, "storage_key in (select owner_key from gyg_domain_option_keys "
                        + "where environment = :environment and remote_option_id = :id)",
                Map.of("environment", environment.name(), "id", id),
                GygProduct.State.class, GygProduct::restore, "").stream().findFirst();
    }

    public List<GygProduct> findByExcursionId(ChannelEnvironment environment, UUID id, int limit) {
        return store.read(TABLE, "storage_key in (select owner_key from gyg_domain_option_keys "
                        + "where environment = :environment and excursion_id = :id)",
                Map.of("environment", environment.name(), "id", id, "limit", JdbcAggregateStore.limit(limit)),
                GygProduct.State.class, GygProduct::restore, " order by storage_key limit :limit");
    }
}

