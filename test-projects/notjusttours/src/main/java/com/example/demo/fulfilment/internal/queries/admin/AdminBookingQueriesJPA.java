package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * The admin read side's own queries — package-private, reads only, and deliberately NOT the domain's
 * port: {@code BookingRepository} is what the write side needs, and search/board shapes are questions
 * about the table, not about the aggregate's life. Nothing outside this package may hold this type.
 *
 * <p>Board queries take a CLOSED date window — the reader bounds an open-ended ask before it gets here,
 * so no query carries a nullable parameter. Fetch joins, because the mappers walk the children inside
 * the same read-only transaction (open-in-view is off).
 */
interface AdminBookingQueriesJPA extends Repository<Booking, UUID>, JpaSpecificationExecutor<Booking> {

    /** The list page — filters arrive as a specification, paging and sort as the pageable. */
    Page<Booking> findAll(Specification<Booking> spec, Pageable pageable);

    /** Work status × agreement status counts over the whole table — the stats chips' raw material. */
    @Query("select b.state.status, b.agreementStatus, count(b) from FulfilmentBooking b"
            + " group by b.state.status, b.agreementStatus")
    List<Object[]> countByStates();

    /** Every excursion trip departing inside the window, day order. */
    @Query("select b from FulfilmentExcursionBooking b join fetch b.trip t"
            + " where t.schedule.departureDate between :from and :to"
            + " order by t.schedule.departureDate asc, t.schedule.departureAt asc, b.createdAt asc")
    List<ExcursionBooking> excursionsDeparting(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Every drive inside the window, day order. The booking rides along for the row's identity. */
    @Query("select r from FulfilmentRide r join fetch r.booking"
            + " where r.date between :from and :to"
            + " order by r.date asc, r.pickupTime asc, r.id asc")
    List<Ride> ridesDriving(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
