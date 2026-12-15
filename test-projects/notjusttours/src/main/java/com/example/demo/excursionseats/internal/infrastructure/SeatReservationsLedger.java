package com.example.demo.excursionseats.internal.infrastructure;

import com.example.demo.catalog.SeatReservations;
import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.excursionseats.internal.domain.SeatReservation;
import com.example.demo.excursionseats.internal.domain.SeatReservationRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The {@link SeatReservations} SPI over the reservation table — locks, drops and inserts, never
 * availability (supply math stays in the catalog; see the SPI's atomicity contract).
 *
 * <p>Serialization is {@code pg_advisory_xact_lock} per (excursion, day), keys folded to one {@code bigint}
 * and taken in ascending order so concurrent multi-line orders cannot deadlock. A fold collision between two
 * different departure-days merely over-serializes two unrelated initiations for a moment — never a
 * correctness problem. Every method is {@code MANDATORY}-transactional: an advisory <em>xact</em> lock
 * outside a transaction would be a no-op, which must be a loud error rather than a silent race.
 */
@Component
class SeatReservationsLedger implements SeatReservations {

    private final SeatReservationRepository reservations;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    SeatReservationsLedger(SeatReservationRepository reservations, EntityManager entityManager,
            ApplicationEventPublisher events, Clock clock) {
        this.reservations = reservations;
        this.entityManager = entityManager;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(Collection<DepartureDay> days) {
        // Ascending key order — every competing transaction walks the same sequence, so no deadlock.
        Set<Long> keys = new TreeSet<>();
        for (DepartureDay day : days) {
            keys.add(foldKey(day));
        }
        for (long key : keys) {
            entityManager.createNativeQuery("select pg_advisory_xact_lock(:key)")
                    .setParameter("key", key)
                    .getSingleResult();
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void releaseForOrder(UUID orderId) {
        // Entity removes, NOT a bulk JPQL delete: reserve() may re-insert the same order-item ids in this
        // very transaction, and a bulk delete leaves stale managed instances behind that turn the re-insert
        // into an UPDATE of a row that no longer exists.
        List<SeatReservation> mine = reservations.findByOrderId(orderId);
        if (mine.isEmpty()) {
            return;
        }
        Set<UUID> touched = new HashSet<>();
        mine.forEach(reservation -> touched.add(reservation.excursionId()));
        reservations.deleteAll(mine);
        touched.forEach(excursionId -> events.publishEvent(new SoldSeatsProvider.Changed(excursionId)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(UUID orderId, List<Claim> claims, Instant expiresAt) {
        Instant now = clock.instant();
        Set<UUID> touched = new HashSet<>();
        for (Claim claim : claims) {
            // Housekeeping while we hold the day's lock: expired strangers' rows go for good.
            reservations.purgeExpired(claim.excursionId(), claim.date(), now);
            reservations.save(SeatReservation.claim(claim.orderItemId(), orderId, claim.excursionId(),
                    claim.date(), claim.timeSlot(), claim.seats(), expiresAt, now));
            touched.add(claim.excursionId());
        }
        // Claimed seats vanish from the storefront card like sold ones — same recompute signal.
        touched.forEach(excursionId -> events.publishEvent(new SoldSeatsProvider.Changed(excursionId)));
    }

    /** (excursionId, epochDay) folded to one advisory-lock key — collisions over-serialize, nothing more. */
    private static long foldKey(DepartureDay day) {
        long excursion = day.excursionId().getMostSignificantBits()
                ^ day.excursionId().getLeastSignificantBits();
        return excursion ^ (day.date().toEpochDay() * 0x9E3779B97F4A7C15L);
    }
}
