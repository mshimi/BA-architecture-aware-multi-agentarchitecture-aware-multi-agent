package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.domain.booking.GygBooking;
import com.example.demo.getyourguide.internal.domain.booking.GygBookingRepository;
import com.example.demo.getyourguide.internal.domain.booking.SupplierBookingReference;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL adapter for GygBooking; saves a complete detached aggregate under optimistic version control. */
@Repository
class GygBookingRepositoryAdapter implements GygBookingRepository {
    private static final String TABLE = "gyg_domain_bookings";
    private final JdbcAggregateStore store;

    GygBookingRepositoryAdapter(JdbcAggregateStore store) { this.store = store; }

    @Transactional(propagation = Propagation.MANDATORY)
    public GygBooking save(GygBooking aggregate) {
        var s = aggregate.snapshot();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("environment", s.environment().name());
        metadata.put("id", s.id());
        metadata.put("reference", s.reference().value());
        metadata.put("reservation_id", s.reservationId());
        metadata.put("gyg_booking_reference", s.gygReferences().bookingReference());
        String storageKey = JdbcAggregateStore.key(s.environment(), s.id());
        long version = store.save(TABLE, storageKey, aggregate.version(), s, metadata);
        return GygBooking.restore(s, version);
    }

    public Optional<GygBooking> findById(ChannelEnvironment environment, UUID id) {
        return byKey(JdbcAggregateStore.key(environment, id), false);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<GygBooking> findByIdForUpdate(ChannelEnvironment environment, UUID id) {
        JdbcAggregateStore.requireTransaction();
        return byKey(JdbcAggregateStore.key(environment, id), true);
    }

    private Optional<GygBooking> byKey(String key, boolean lock) {
        return store.read(TABLE, "storage_key = :key", Map.of("key", key),
                GygBooking.State.class, GygBooking::restore, lock ? " for update" : "").stream().findFirst();
    }

    public Optional<GygBooking> findByReference(ChannelEnvironment environment, SupplierBookingReference reference) {
        return store.read(TABLE, "environment = :environment and reference = :reference",
                Map.of("environment", environment.name(), "reference", reference.value()),
                GygBooking.State.class, GygBooking::restore, "").stream().findFirst();
    }

    public Optional<GygBooking> findByReservationId(ChannelEnvironment environment, UUID reservationId) {
        return store.read(TABLE, "environment = :environment and reservation_id = :reservation",
                Map.of("environment", environment.name(), "reservation", reservationId),
                GygBooking.State.class, GygBooking::restore, "").stream().findFirst();
    }

    public List<GygBooking> findByGygBookingReference(ChannelEnvironment environment, String reference, int limit) {
        return store.read(TABLE, "environment = :environment and gyg_booking_reference = :reference",
                Map.of("environment", environment.name(), "reference", reference, "limit", JdbcAggregateStore.limit(limit)),
                GygBooking.State.class, GygBooking::restore, " order by id limit :limit");
    }
}

