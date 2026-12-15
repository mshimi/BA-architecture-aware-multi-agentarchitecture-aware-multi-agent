package com.example.demo.excursionseats.internal.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * The ledger's persistence port. The two reads mirror the public {@code ExcursionSeatUsage} port: a point sum
 * for one departure and a ranged fetch for a calendar render — both over {@code HELD} rows only.
 */
public interface SeatHoldRepository extends JpaRepository<SeatHold, UUID> {

    /** Seats still held for one departure — {@code 0} when none. */
    @Query("""
            select coalesce(sum(h.seats), 0) from SeatHold h
            where h.excursionId = :excursionId and h.departureDate = :date and h.timeSlot = :timeSlot
              and h.status = com.example.demo.excursionseats.internal.domain.SeatHold.Status.HELD
            """)
    int sumHeld(@Param("excursionId") UUID excursionId, @Param("date") LocalDate date,
            @Param("timeSlot") String timeSlot);

    /** Every standing hold of the excursion in {@code [from, to]} — the calendar render's one query. */
    @Query("""
            select h from SeatHold h
            where h.excursionId = :excursionId and h.departureDate between :from and :to
              and h.status = com.example.demo.excursionseats.internal.domain.SeatHold.Status.HELD
            """)
    List<SeatHold> findHeld(@Param("excursionId") UUID excursionId, @Param("from") LocalDate from,
            @Param("to") LocalDate to);

    /** Whether the excursion has any standing hold at all — the type-change gate's one question. */
    @Query("""
            select count(h) > 0 from SeatHold h
            where h.excursionId = :excursionId
              and h.status = com.example.demo.excursionseats.internal.domain.SeatHold.Status.HELD
            """)
    boolean anyHeld(@Param("excursionId") UUID excursionId);
}
