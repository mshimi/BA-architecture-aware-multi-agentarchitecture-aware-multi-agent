package com.example.demo.excursionseats.internal.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence port for the transient payment-window claims. Every read is expiry-aware — an expired row is
 * dead the moment the clock passes it, whether or not anything has deleted it yet.
 */
public interface SeatReservationRepository extends JpaRepository<SeatReservation, UUID> {

    /** Every ACTIVE claim of the excursion in {@code [from, to]} — merged into the ledger reads. */
    @Query("""
            select r from SeatReservation r
            where r.excursionId = :excursionId and r.departureDate between :from and :to
              and r.expiresAt > :now
            """)
    List<SeatReservation> findActive(@Param("excursionId") UUID excursionId, @Param("from") LocalDate from,
            @Param("to") LocalDate to, @Param("now") Instant now);

    /** Whether the excursion has any active claim — folded into the type-change gate. */
    @Query("""
            select count(r) > 0 from SeatReservation r
            where r.excursionId = :excursionId and r.expiresAt > :now
            """)
    boolean anyActive(@Param("excursionId") UUID excursionId, @Param("now") Instant now);

    /** The order's standing claims — what a release or a retried initiation drops. */
    List<SeatReservation> findByOrderId(UUID orderId);

    @Modifying
    @Query("delete from SeatReservation r where r.orderItemId = :orderItemId")
    int deleteByOrderItem(@Param("orderItemId") UUID orderItemId);

    /** Housekeeping under the reserve lock: expired rows of the touched departure-days go for good. */
    @Modifying
    @Query("""
            delete from SeatReservation r
            where r.excursionId = :excursionId and r.departureDate = :date and r.expiresAt <= :now
            """)
    int purgeExpired(@Param("excursionId") UUID excursionId, @Param("date") LocalDate date,
            @Param("now") Instant now);
}
