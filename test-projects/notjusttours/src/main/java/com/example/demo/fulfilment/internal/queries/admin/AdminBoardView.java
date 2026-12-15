package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.shared.domain.i18n.Translated;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * The day boards — flat rows, one per service on a day, ordered by when the day happens. A board row is
 * a work item, not a booking summary: it carries exactly what an operator scans a day for (who drives /
 * runs it, where the two conversations stand, whether the paperwork is out) and links to the booking
 * detail for everything else.
 */
public final class AdminBoardView {

    private AdminBoardView() {
    }

    /** One excursion trip on the board. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TripRow(
            UUID tripId,
            String bookingReference,
            UUID ownerId,
            String agreementStatus,
            String workStatus,
            LocalDate date,
            String timeSlot,
            LocalDateTime departureAt,
            Translated<String> title,
            String slug,
            String excursionKind,
            UUID supplierId,
            String supplierName,
            AdminBookingView.PartyView party,
            AdminBookingView.StampView customerState,
            AdminBookingView.StampView supplierState,

            /** Whether a pickup stands, and where its time stands — the evening-before checklist. */
            boolean hasPickup,
            LocalTime pickupTime,
            String pickupTimeStatus,
            AdminBookingView.SalesView sales,
            AdminBookingView.MoneyView cost,
            Instant bookedAt) {
    }

    /** One drive on the board. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RideRow(
            UUID rideId,
            String bookingReference,
            UUID ownerId,
            String agreementStatus,
            String workStatus,
            LocalDate date,
            LocalTime pickupTime,
            String pickupTimeStatus,
            LocalDateTime serviceMoment,
            String direction,
            Translated<String> from,
            String fromType,
            Translated<String> to,
            String toType,
            AdminBookingView.FlightView flight,
            String roomNumber,
            String vehicleCategory,
            UUID supplierId,
            String supplierName,
            AdminBookingView.PartyView party,
            AdminBookingView.StampView customerState,
            AdminBookingView.StampView supplierState,
            AdminBookingView.SalesView sales,
            AdminBookingView.MoneyView cost,
            Integer releaseHours,
            Instant bookedAt) {
    }

    /** A whole board response — the rows plus the window they answer for. */
    public record Board<T>(LocalDate from, LocalDate to, List<T> rows) {
    }
}
