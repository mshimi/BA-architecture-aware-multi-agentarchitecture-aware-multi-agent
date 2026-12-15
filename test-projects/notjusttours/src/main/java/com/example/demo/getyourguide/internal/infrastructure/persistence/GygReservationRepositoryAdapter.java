package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.reservation.GygReservation;
import com.example.demo.getyourguide.internal.domain.reservation.GygReservationRepository;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import java.time.Instant;
import java.sql.Timestamp;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL adapter for GygReservation; saves a complete detached aggregate under optimistic version control. */
@Repository
class GygReservationRepositoryAdapter implements GygReservationRepository {
    private static final String TABLE = "gyg_domain_reservations";
    private final JdbcAggregateStore store;

    GygReservationRepositoryAdapter(JdbcAggregateStore store) { this.store = store; }

    @Transactional(propagation = Propagation.MANDATORY)
    public GygReservation save(GygReservation aggregate) {
        var s = aggregate.snapshot();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("environment", s.environment().name());
        metadata.put("id", s.id());
        metadata.put("reference", s.reference().value());
        metadata.put("state", s.state().name());
        metadata.put("expires_at", s.expiresAt());
        metadata.put("gyg_booking_reference", s.gygReferences().bookingReference());
        String storageKey = JdbcAggregateStore.key(s.environment(), s.id());
        long version = store.save(TABLE, storageKey, aggregate.version(), s, metadata);
        return GygReservation.restore(s, version);
    }

    public Optional<GygReservation> findById(ChannelEnvironment environment, UUID id) {
        return byKey(JdbcAggregateStore.key(environment, id), false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<GygReservation> findByIdForUpdate(ChannelEnvironment environment, UUID id) {
        JdbcAggregateStore.requireTransaction();
        return byKey(JdbcAggregateStore.key(environment, id), true);
    }

    private Optional<GygReservation> byKey(String key, boolean lock) {
        return store.read(TABLE, "storage_key = :key", Map.of("key", key),
                GygReservation.State.class, GygReservation::restore, lock ? " for update" : "").stream().findFirst();
    }

    public Optional<GygReservation> findByReference(ChannelEnvironment environment, SupplierReservationReference reference) {
        return store.read(TABLE, "environment = :environment and reference = :reference",
                Map.of("environment", environment.name(), "reference", reference.value()),
                GygReservation.State.class, GygReservation::restore, "").stream().findFirst();
    }

    public List<GygReservation> findByGygBookingReference(ChannelEnvironment environment, String reference, int limit) {
        return store.read(TABLE, "environment = :environment and gyg_booking_reference = :reference",
                Map.of("environment", environment.name(), "reference", reference, "limit", JdbcAggregateStore.limit(limit)),
                GygReservation.State.class, GygReservation::restore, " order by expires_at desc, id limit :limit");
    }

    public List<UUID> findExpiredHoldIds(ChannelEnvironment environment, Instant now, int limit) {
        return store.jdbc.query("select id from " + TABLE
                        + " where environment = :environment and state = 'HELD' and expires_at <= :now"
                        + " order by expires_at, id limit :limit",
                Map.of("environment", environment.name(), "now", Timestamp.from(now), "limit", JdbcAggregateStore.limit(limit)),
                (rs, row) -> rs.getObject("id", UUID.class));
    }
}
