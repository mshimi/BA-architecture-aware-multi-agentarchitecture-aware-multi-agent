package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.shared.domain.i18n.Translated;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One row of the admin bookings list — enough for the table to answer "what is it, where does it stand,
 * what is it worth" without a click. The customer's name is joined lazily off {@code ownerId} by the
 * frontend; the detail view carries everything else.
 *
 * @param serviceDate when the (first standing) service runs — the excursion's departure, or the earliest
 *                    ride; {@code null} when nothing carries a date
 * @param title       the excursion's frozen title; {@code null} on a transfer, whose {@code routeSummary}
 *                    speaks instead
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminBookingRowView(
        String reference,
        String kind,
        String agreementStatus,
        AdminBookingView.StampView workState,
        UUID ownerId,
        Instant createdAt,
        LocalDate serviceDate,
        Translated<String> title,
        String routeSummary,
        int serviceCount,
        AdminBookingView.SalesView sales,
        AdminBookingView.MoneyView cost) {
}
